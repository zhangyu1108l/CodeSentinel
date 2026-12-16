package cn.codesentinel.rule;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Portable PATTERN dialect shared by the Java write path (Phase 13.0-B) and
 * the Python gate (Phase 13.0-C).
 *
 * <p>The whitelist is intentionally conservative: a pattern accepted here
 * must be expressible with the same constructs in Java and Python. Java
 * {@link Pattern#compile(String)} is only a final syntax sanity check; it is
 * never the definition of the dialect. The corresponding Python
 * implementation must use the same reason codes from
 * {@code test-vectors/pattern-dialect-vectors.json}.
 *
 * <p>Validation is pure: it never touches the database, the prompt or the
 * network, and it never logs the pattern text.
 */
public final class RulePatternValidator {

    public static final int MAX_PATTERN_CHARS = 200;
    public static final int MAX_QUANTIFIER_BOUND = 1000;

    public static final String REASON_EMPTY = "empty";
    public static final String REASON_TOO_LONG = "too_long";
    public static final String REASON_CODE_FENCE = "code_fence";
    public static final String REASON_PROMPT_BOUNDARY = "prompt_boundary";
    public static final String REASON_NEWLINE = "newline";
    public static final String REASON_CONTROL_CHARACTER = "control_character";
    public static final String REASON_FORBIDDEN_CHARACTER = "forbidden_character";
    public static final String REASON_LOOKAROUND = "lookaround";
    public static final String REASON_BACKREFERENCE = "backreference";
    public static final String REASON_NAMED_GROUP = "named_group";
    public static final String REASON_INLINE_FLAGS = "inline_flags";
    public static final String REASON_ATOMIC_GROUP = "atomic_group";
    public static final String REASON_POSSESSIVE_QUANTIFIER =
            "possessive_quantifier";
    public static final String REASON_CONDITIONAL = "conditional";
    public static final String REASON_RECURSION = "recursion";
    public static final String REASON_UNICODE_PROPERTY = "unicode_property";
    public static final String REASON_UNSUPPORTED_ESCAPE = "unsupported_escape";
    public static final String REASON_POSIX_CLASS = "posix_class";
    public static final String REASON_CHARACTER_CLASS_OPERATION =
            "character_class_operation";
    public static final String REASON_COMMENT = "comment";
    public static final String REASON_CODE_EXECUTION = "code_execution";
    public static final String REASON_UNSUPPORTED_GROUP = "unsupported_group";
    public static final String REASON_NESTED_QUANTIFIER = "nested_quantifier";
    public static final String REASON_INVALID_QUANTIFIER =
            "invalid_quantifier";
    public static final String REASON_QUANTIFIER_RANGE = "quantifier_range";
    public static final String REASON_UNCLOSED_GROUP = "unclosed_group";
    public static final String REASON_UNCLOSED_CLASS = "unclosed_class";
    public static final String REASON_EMPTY_CHARACTER_CLASS =
            "empty_character_class";
    public static final String REASON_DANGLING_ESCAPE = "dangling_escape";
    public static final String REASON_ZERO_WIDTH = "zero_width";
    public static final String REASON_SYNTAX = "syntax";

    /**
     * Backslash escapes that mean the same thing (or are harmless line
     * literals) in Java and Python. {@code \b}/{@code \B} stay allowed but
     * are zero-width and therefore never make a following quantifier legal.
     */
    private static final Set<Character> ALLOWED_ESCAPES = Set.of(
            '\\', '.', '*', '+', '?', '(', ')', '[', ']', '{', '}', '|',
            '^', '$', '-', 'n', 'r', 't', 'd', 'D', 'w', 'W', 's', 'S',
            'b', 'B');

    private RulePatternValidator() {
    }

    public static Validation validate(String rawPattern) {
        if (rawPattern == null) {
            return invalid(REASON_EMPTY);
        }
        String pattern = RuleCanonicalizer.normalize(rawPattern.strip());
        if (pattern.isEmpty()) {
            return invalid(REASON_EMPTY);
        }
        if (pattern.codePointCount(0, pattern.length()) > MAX_PATTERN_CHARS) {
            return invalid(REASON_TOO_LONG);
        }
        if (pattern.contains("```")) {
            return invalid(REASON_CODE_FENCE);
        }
        String lower = pattern.toLowerCase(Locale.ROOT);
        if (lower.contains("<pattern_candidates>")
                || lower.contains("</pattern_candidates>")) {
            return invalid(REASON_PROMPT_BOUNDARY);
        }
        for (int index = 0; index < pattern.length(); index++) {
            char current = pattern.charAt(index);
            if (current == '\n' || current == '\r') {
                return invalid(REASON_NEWLINE);
            }
            if (Character.isISOControl(current)) {
                return invalid(REASON_CONTROL_CHARACTER);
            }
            if (isForbiddenFormatting(current)) {
                return invalid(REASON_FORBIDDEN_CHARACTER);
            }
        }
        String structuralReason = scan(pattern);
        if (structuralReason != null) {
            return invalid(structuralReason);
        }
        try {
            Pattern compiled = Pattern.compile(pattern);
            if (compiled.matcher("").find()) {
                return invalid(REASON_ZERO_WIDTH);
            }
        } catch (PatternSyntaxException error) {
            return invalid(REASON_SYNTAX);
        }
        return new Validation(true, pattern, null);
    }

    private static String scan(String pattern) {
        Deque<GroupFrame> groups = new ArrayDeque<>();
        boolean atomAvailable = false;
        GroupFrame lastClosed = null;
        int index = 0;
        while (index < pattern.length()) {
            char current = pattern.charAt(index);
            if (current == '(') {
                if (index + 1 < pattern.length()
                        && pattern.charAt(index + 1) == '?') {
                    String reason = classifySpecialGroup(pattern, index);
                    if (reason != null) {
                        return reason;
                    }
                    groups.push(new GroupFrame());
                    index += 3;
                } else {
                    groups.push(new GroupFrame());
                    index++;
                }
                atomAvailable = false;
                lastClosed = null;
                continue;
            }
            if (current == ')') {
                if (groups.isEmpty()) {
                    return REASON_UNCLOSED_GROUP;
                }
                GroupFrame frame = groups.pop();
                if (!groups.isEmpty()
                        && (frame.containsQuantifier
                        || frame.containsAlternation)) {
                    groups.peek().containsQuantifier
                            |= frame.containsQuantifier;
                    groups.peek().containsAlternation
                            |= frame.containsAlternation;
                }
                lastClosed = frame;
                atomAvailable = true;
                index++;
                continue;
            }
            if (current == '|') {
                if (!groups.isEmpty()) {
                    groups.peek().containsAlternation = true;
                }
                atomAvailable = false;
                lastClosed = null;
                index++;
                continue;
            }
            if (current == '[') {
                ClassScan scan = scanCharacterClass(pattern, index);
                if (scan.reason() != null) {
                    return scan.reason();
                }
                atomAvailable = true;
                lastClosed = null;
                index = scan.next();
                continue;
            }
            if (current == '\\') {
                EscapeScan scan = scanEscape(pattern, index);
                if (scan.reason() != null) {
                    return scan.reason();
                }
                atomAvailable = scan.atom();
                lastClosed = null;
                index = scan.next();
                continue;
            }
            if (current == '*' || current == '+' || current == '?'
                    || current == '{') {
                QuantifierScan scan = scanQuantifier(pattern, index,
                        atomAvailable, lastClosed, groups);
                if (scan.reason() != null) {
                    return scan.reason();
                }
                atomAvailable = false;
                lastClosed = null;
                index = scan.next();
                continue;
            }
            if (current == '^' || current == '$') {
                atomAvailable = false;
                lastClosed = null;
                index++;
                continue;
            }
            if (current == '.') {
                atomAvailable = true;
                lastClosed = null;
                index++;
                continue;
            }
            // Literal character, including ']', '}' and '-'.
            atomAvailable = true;
            lastClosed = null;
            index++;
        }
        if (!groups.isEmpty()) {
            return REASON_UNCLOSED_GROUP;
        }
        return null;
    }

    private static String classifySpecialGroup(String pattern, int start) {
        if (pattern.startsWith("(?<=", start)
                || pattern.startsWith("(?<!", start)
                || pattern.startsWith("(?=", start)
                || pattern.startsWith("(?!", start)) {
            return REASON_LOOKAROUND;
        }
        if (pattern.startsWith("(?:", start)) {
            return null;
        }
        if (pattern.startsWith("(?P<", start)) {
            return REASON_NAMED_GROUP;
        }
        if (pattern.startsWith("(?P=", start)) {
            return REASON_BACKREFERENCE;
        }
        if (pattern.startsWith("(?<", start)) {
            return REASON_NAMED_GROUP;
        }
        if (pattern.startsWith("(?>", start)) {
            return REASON_ATOMIC_GROUP;
        }
        if (pattern.startsWith("(?#", start)) {
            return REASON_COMMENT;
        }
        if (pattern.startsWith("(?(", start)) {
            return REASON_CONDITIONAL;
        }
        if (pattern.startsWith("(?R", start)
                || pattern.startsWith("(?0", start)) {
            return REASON_RECURSION;
        }
        if (pattern.startsWith("(??{", start)
                || pattern.startsWith("(?{", start)) {
            return REASON_CODE_EXECUTION;
        }
        if (start + 2 < pattern.length()) {
            char flag = pattern.charAt(start + 2);
            if (Character.isLetter(flag) || flag == '-') {
                return REASON_INLINE_FLAGS;
            }
        }
        return REASON_UNSUPPORTED_GROUP;
    }

    private static ClassScan scanCharacterClass(String pattern, int start) {
        int index = start + 1;
        if (index < pattern.length() && pattern.charAt(index) == '^') {
            index++;
        }
        boolean empty = true;
        while (index < pattern.length()) {
            char current = pattern.charAt(index);
            if (current == ']') {
                if (empty) {
                    return ClassScan.error(REASON_EMPTY_CHARACTER_CLASS);
                }
                return new ClassScan(index + 1, null);
            }
            if (current == '\\') {
                if (index + 1 >= pattern.length()) {
                    return ClassScan.error(REASON_UNCLOSED_CLASS);
                }
                char escaped = pattern.charAt(index + 1);
                if (escaped >= '1' && escaped <= '9') {
                    return ClassScan.error(REASON_BACKREFERENCE);
                }
                if (escaped == 'p' || escaped == 'P') {
                    return ClassScan.error(REASON_UNICODE_PROPERTY);
                }
                if (!ALLOWED_ESCAPES.contains(escaped)) {
                    return ClassScan.error(REASON_UNSUPPORTED_ESCAPE);
                }
                index += 2;
                empty = false;
                continue;
            }
            if (current == '[') {
                if (index + 1 < pattern.length()
                        && pattern.charAt(index + 1) == ':') {
                    return ClassScan.error(REASON_POSIX_CLASS);
                }
                return ClassScan.error(REASON_CHARACTER_CLASS_OPERATION);
            }
            if (current == '&' && index + 1 < pattern.length()
                    && pattern.charAt(index + 1) == '&') {
                return ClassScan.error(REASON_CHARACTER_CLASS_OPERATION);
            }
            if (current == '-' && index + 1 < pattern.length()
                    && pattern.charAt(index + 1) == '-') {
                return ClassScan.error(REASON_CHARACTER_CLASS_OPERATION);
            }
            index++;
            empty = false;
        }
        return ClassScan.error(REASON_UNCLOSED_CLASS);
    }

    private static EscapeScan scanEscape(String pattern, int start) {
        if (start + 1 >= pattern.length()) {
            return EscapeScan.error(REASON_DANGLING_ESCAPE);
        }
        char escaped = pattern.charAt(start + 1);
        if (escaped >= '1' && escaped <= '9') {
            return EscapeScan.error(REASON_BACKREFERENCE);
        }
        if (escaped == 'k' && start + 2 < pattern.length()
                && pattern.charAt(start + 2) == '<') {
            return EscapeScan.error(REASON_BACKREFERENCE);
        }
        if (escaped == 'g' && start + 2 < pattern.length()
                && (pattern.charAt(start + 2) == '<'
                || pattern.charAt(start + 2) == '\'')) {
            return EscapeScan.error(REASON_BACKREFERENCE);
        }
        if (escaped == 'p' || escaped == 'P') {
            return EscapeScan.error(REASON_UNICODE_PROPERTY);
        }
        if (!ALLOWED_ESCAPES.contains(escaped)) {
            return EscapeScan.error(REASON_UNSUPPORTED_ESCAPE);
        }
        boolean atom = escaped != 'b' && escaped != 'B';
        return new EscapeScan(start + 2, atom, null);
    }

    private static QuantifierScan scanQuantifier(String pattern, int start,
                                                 boolean atomAvailable,
                                                 GroupFrame lastClosed,
                                                 Deque<GroupFrame> groups) {
        if (!atomAvailable) {
            return QuantifierScan.error(REASON_INVALID_QUANTIFIER);
        }
        if (lastClosed != null
                && (lastClosed.containsQuantifier
                || lastClosed.containsAlternation)) {
            return QuantifierScan.error(REASON_NESTED_QUANTIFIER);
        }
        int index = start;
        char current = pattern.charAt(index);
        if (current == '*' || current == '+' || current == '?') {
            index++;
        } else {
            QuantifierRange range = parseBraceQuantifier(pattern, start);
            if (range.reason() != null) {
                return QuantifierScan.error(range.reason());
            }
            index = range.next();
        }
        if (index < pattern.length() && pattern.charAt(index) == '?') {
            index++;
        } else if (index < pattern.length()
                && pattern.charAt(index) == '+') {
            return QuantifierScan.error(REASON_POSSESSIVE_QUANTIFIER);
        }
        if (!groups.isEmpty()) {
            groups.peek().containsQuantifier = true;
        }
        return new QuantifierScan(index, null);
    }

    private static QuantifierRange parseBraceQuantifier(String pattern,
                                                        int start) {
        int index = start + 1;
        int minStart = index;
        long min = 0;
        while (index < pattern.length() && isAsciiDigit(pattern.charAt(index))) {
            min = boundedValue(min, pattern.charAt(index));
            index++;
        }
        if (index == minStart) {
            return QuantifierRange.error(REASON_INVALID_QUANTIFIER);
        }
        long max;
        if (index < pattern.length() && pattern.charAt(index) == '}') {
            max = min;
            index++;
        } else if (index < pattern.length()
                && pattern.charAt(index) == ',') {
            index++;
            int maxStart = index;
            max = 0;
            while (index < pattern.length()
                    && isAsciiDigit(pattern.charAt(index))) {
                max = boundedValue(max, pattern.charAt(index));
                index++;
            }
            if (index >= pattern.length()
                    || pattern.charAt(index) != '}') {
                return QuantifierRange.error(REASON_INVALID_QUANTIFIER);
            }
            if (index == maxStart) {
                max = -1;
            }
            index++;
        } else {
            return QuantifierRange.error(REASON_INVALID_QUANTIFIER);
        }
        if (min > MAX_QUANTIFIER_BOUND
                || (max >= 0
                && (max > MAX_QUANTIFIER_BOUND || min > max))) {
            return QuantifierRange.error(REASON_QUANTIFIER_RANGE);
        }
        return new QuantifierRange(index, null);
    }

    private static long boundedValue(long current, char digit) {
        long value = current * 10 + (digit - '0');
        return value > MAX_QUANTIFIER_BOUND
                ? MAX_QUANTIFIER_BOUND + 1L : value;
    }

    private static boolean isAsciiDigit(char value) {
        return value >= '0' && value <= '9';
    }

    private static boolean isForbiddenFormatting(char value) {
        return (value >= '\u202A' && value <= '\u202E')
                || (value >= '\u2066' && value <= '\u2069')
                || (value >= '\u200B' && value <= '\u200D')
                || value == '\uFEFF';
    }

    private static Validation invalid(String reason) {
        return new Validation(false, null, reason);
    }

    public record Validation(boolean valid, String pattern, String reason) {
    }

    private static final class GroupFrame {

        private boolean containsQuantifier;
        private boolean containsAlternation;
    }

    private record ClassScan(int next, String reason) {

        private static ClassScan error(String reason) {
            return new ClassScan(-1, reason);
        }
    }

    private record EscapeScan(int next, boolean atom, String reason) {

        private static EscapeScan error(String reason) {
            return new EscapeScan(-1, false, reason);
        }
    }

    private record QuantifierScan(int next, String reason) {

        private static QuantifierScan error(String reason) {
            return new QuantifierScan(-1, reason);
        }
    }

    private record QuantifierRange(int next, String reason) {

        private static QuantifierRange error(String reason) {
            return new QuantifierRange(-1, reason);
        }
    }
}
