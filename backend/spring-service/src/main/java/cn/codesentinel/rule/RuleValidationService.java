package cn.codesentinel.rule;

import cn.codesentinel.config.ReviewRulesProperties;
import cn.codesentinel.rule.dto.RuleDefinitionRequest;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Static validation / normalization of rule write requests
 * (REV 3 §9.2, §14.4). This service never parses rules and never
 * touches the database.
 */
@Service
public class RuleValidationService {

    static final Pattern RULE_KEY =
            Pattern.compile("^[A-Z][A-Z0-9_-]{2,63}$");
    private static final int MAX_RULE_KEY_CHARS = 64;
    private static final int MAX_PATH_GLOB_CHARS = 200;
    private static final int MAX_REFERENCE_CHARS = 512;
    private static final int MAX_REFERENCES = 20;
    private static final int MAX_LANGUAGE_TOKEN = 10;

    private final ReviewRulesProperties properties;

    public RuleValidationService(ReviewRulesProperties properties) {
        this.properties = properties;
    }

    public NormalizedRule validate(RuleDefinitionRequest request) {
        if (request == null) {
            throw RuleApiException.invalid("body", "required");
        }
        String ruleKey = text(request.ruleKey(), "rule_key", 64, true);
        if (!RULE_KEY.matcher(ruleKey).matches()) {
            throw RuleApiException.invalid("rule_key", "pattern");
        }
        RuleCategory category = RuleCategory.parse(request.category());
        if (category == null) {
            throw RuleApiException.invalid("category", "unsupported");
        }
        RuleSeverity severity = RuleSeverity.parse(request.severity());
        if (severity == null) {
            throw RuleApiException.invalid("severity", "unsupported");
        }
        List<String> languages = validateLanguages(request.languages());
        List<String> pathGlobs = validatePathGlobs(request.pathGlobs());
        RuleDetectionType detectionType = RuleDetectionType.PROMPT;
        if (request.detectionType() != null
                && !request.detectionType().isBlank()) {
            detectionType = parseDetectionType(request.detectionType());
        }
        if (detectionType == RuleDetectionType.PATTERN
                && !properties.patternEnabled()) {
            throw RuleApiException.invalid("detection_type",
                    "pattern_disabled");
        }
        String title = promptText(request.title(), "title",
                properties.maxTitleChars());
        String description = promptText(request.description(), "description",
                properties.maxDescriptionChars());
        String instruction = promptText(request.instruction(), "instruction",
                properties.maxInstructionChars());
        String pattern = null;
        if (detectionType == RuleDetectionType.PATTERN) {
            RulePatternValidator.Validation validation =
                    RulePatternValidator.validate(request.pattern());
            if (!validation.valid()) {
                throw RuleApiException.invalid("pattern",
                        validation.reason());
            }
            pattern = validation.pattern();
        } else {
            String rejectedPattern = text(request.pattern(), "pattern",
                    MAX_PATH_GLOB_CHARS, false);
            if (rejectedPattern != null) {
                throw RuleApiException.invalid("pattern", "unsupported");
            }
        }
        List<String> references = validateReferences(request.references());
        return new NormalizedRule(ruleKey, category, severity, languages,
                pathGlobs, detectionType, title, description, instruction,
                pattern, references);
    }

    private static List<String> validateLanguages(List<String> values) {
        if (values == null || values.isEmpty()) {
            throw RuleApiException.invalid("languages", "required");
        }
        List<String> normalized = new ArrayList<>(values.size());
        for (String value : values) {
            String language = text(value, "languages", MAX_LANGUAGE_TOKEN,
                    true).toUpperCase(Locale.ROOT);
            if (!language.equals("JAVA") && !language.equals("PYTHON")
                    && !language.equals("ANY")) {
                throw RuleApiException.invalid("languages", "unsupported");
            }
            if (!normalized.contains(language)) {
                normalized.add(language);
            }
        }
        if (normalized.contains("ANY") && normalized.size() > 1) {
            throw RuleApiException.invalid("languages", "any_mixed");
        }
        normalized.sort(String::compareTo);
        return List.copyOf(normalized);
    }

    private List<String> validatePathGlobs(List<String> values) {
        if (values == null) {
            return List.of();
        }
        if (values.size() > properties.maxPathGlobs()) {
            throw RuleApiException.invalid("path_globs", "too_many");
        }
        List<String> normalized = new ArrayList<>(values.size());
        for (String value : values) {
            if (value == null || value.isBlank()) {
                throw RuleApiException.invalid("path_globs", "required");
            }
            String glob = RuleCanonicalizer.normalize(value);
            if (!RulePathValidator.isRepositoryRelativePath(glob)) {
                throw RuleApiException.invalid("path_globs", "invalid");
            }
            if (glob.length() > MAX_PATH_GLOB_CHARS) {
                throw RuleApiException.invalid("path_globs", "too_long");
            }
            normalized.add(glob);
        }
        return List.copyOf(normalized);
    }

    private static List<String> validateReferences(List<String> values) {
        if (values == null) {
            return List.of();
        }
        if (values.size() > MAX_REFERENCES) {
            throw RuleApiException.invalid("references", "too_many");
        }
        List<String> normalized = new ArrayList<>(values.size());
        for (String value : values) {
            normalized.add(text(value, "references", MAX_REFERENCE_CHARS,
                    true));
        }
        return List.copyOf(normalized);
    }

    private static RuleDetectionType parseDetectionType(String value) {
        try {
            return RuleDetectionType.valueOf(
                    value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException error) {
            throw RuleApiException.invalid("detection_type", "unsupported");
        }
    }

    private static String promptText(String value, String field, int maxChars) {
        String normalized = text(value, field, maxChars, true);
        String lower = normalized.toLowerCase(Locale.ROOT);
        if (normalized.contains("```")) {
            throw RuleApiException.invalid(field, "code_fence");
        }
        if (lower.contains("<project_rules>")
                || lower.contains("</project_rules>")
                || lower.contains("<pattern_candidates>")
                || lower.contains("</pattern_candidates>")) {
            throw RuleApiException.invalid(field, "prompt_boundary");
        }
        return normalized;
    }

    private static String text(String value, String field, int maxChars,
                               boolean required) {
        if (value == null || value.isBlank()) {
            if (required) {
                throw RuleApiException.invalid(field, "required");
            }
            return null;
        }
        rejectUnsafeCharacters(value, field);
        String normalized = RuleCanonicalizer.normalize(value.strip());
        normalized = normalized.replaceAll("\n{3,}", "\n\n");
        if (normalized.length() > maxChars) {
            throw RuleApiException.invalid(field, "too_long");
        }
        return normalized;
    }

    /**
     * Reject unsafe Unicode general categories rather than finite lists:
     * Cc controls (LF is the only allowed control), Cf formatting characters
     * (bidi, zero-width, BOM, soft hyphen, ...), Cs unpaired surrogates and
     * Zl/Zp line and paragraph separators.
     */
    private static void rejectUnsafeCharacters(String value, String field) {
        for (int index = 0; index < value.length(); ) {
            int codePoint = value.codePointAt(index);
            index += Character.charCount(codePoint);
            if (codePoint == '\n') {
                continue;
            }
            int type = Character.getType(codePoint);
            if (type == Character.CONTROL) {
                throw RuleApiException.invalid(field, "control_character");
            }
            if (type == Character.FORMAT
                    || type == Character.SURROGATE
                    || type == Character.LINE_SEPARATOR
                    || type == Character.PARAGRAPH_SEPARATOR) {
                throw RuleApiException.invalid(field, "forbidden_character");
            }
        }
    }

    public record NormalizedRule(
            String ruleKey,
            RuleCategory category,
            RuleSeverity severity,
            List<String> languages,
            List<String> pathGlobs,
            RuleDetectionType detectionType,
            String title,
            String description,
            String instruction,
            String pattern,
            List<String> references) {
    }
}
