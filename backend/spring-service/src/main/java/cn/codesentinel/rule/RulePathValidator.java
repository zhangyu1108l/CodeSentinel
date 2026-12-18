package cn.codesentinel.rule;

import java.util.regex.Pattern;

/**
 * Shared repository-relative path validation (Phase 13.0-J).
 *
 * <p>A valid path is a non-empty POSIX repository-relative path: backslashes,
 * absolute paths, Windows drive prefixes, leading/trailing Unicode space
 * separators, empty segments, {@code .} / {@code ..} segments (including a
 * trailing slash) are rejected. Characters in the explicit Unicode general
 * categories Cc (controls), Cf (formatting/bidi/zero-width/BOM), Cs
 * (unpaired surrogates), Zl (line separator) and Zp (paragraph separator)
 * are rejected as well. Ordinary Unicode letters, emoji and interior spaces
 * remain valid. The same predicate also guards {@code path_globs} because
 * glob characters are ordinary path characters here.
 *
 * <p>The Python counterpart is
 * {@code app.schemas.static_analysis.is_repo_relative_path}; shared vectors
 * live in {@code test-vectors/repo-path-vectors.json}.
 */
public final class RulePathValidator {

    private static final Pattern DRIVE_PREFIX = Pattern.compile("^[A-Za-z]:");

    private RulePathValidator() {
    }

    public static boolean isRepositoryRelativePath(String path) {
        if (path == null || path.isEmpty()) {
            return false;
        }
        if (path.indexOf('\\') >= 0) {
            return false;
        }
        if (path.startsWith("/")
                || DRIVE_PREFIX.matcher(path).lookingAt()) {
            return false;
        }
        int first = path.codePointAt(0);
        int last = path.codePointBefore(path.length());
        if (Character.getType(first) == Character.SPACE_SEPARATOR
                || Character.getType(last) == Character.SPACE_SEPARATOR) {
            return false;
        }
        for (int index = 0; index < path.length(); ) {
            int codePoint = path.codePointAt(index);
            index += Character.charCount(codePoint);
            int type = Character.getType(codePoint);
            if (type == Character.CONTROL
                    || type == Character.FORMAT
                    || type == Character.SURROGATE
                    || type == Character.LINE_SEPARATOR
                    || type == Character.PARAGRAPH_SEPARATOR) {
                return false;
            }
        }
        for (String segment : path.split("/", -1)) {
            if (segment.isEmpty() || ".".equals(segment)
                    || "..".equals(segment)) {
                return false;
            }
        }
        return true;
    }
}
