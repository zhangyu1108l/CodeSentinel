package cn.codesentinel.rule;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;

/**
 * Cross-language canonical rule hash (REV 3.2 §8.4).
 *
 * <p>The canonical form is an explicit tab-separated text, never a JSON
 * serialization: key order, escaping and number formatting must be
 * byte-identical in Java and Python. The first line is the format
 * version. Only backslash, newline and tab are escaped.
 * {@link #canonical(List)} and {@link #hash(List)} use the stored strings
 * unchanged and do not apply NFC normalization; NFC is a write-time
 * constraint enforced by {@link RuleValidationService} (REV 3.2 §8.4).
 * {@link #normalize(String)} exists only for write validation and budget
 * length measurement and must never be inserted into the hashed text.
 */
public final class RuleCanonicalizer {

    public static final String FORMAT_VERSION = "v1";

    private RuleCanonicalizer() {
    }

    public static String canonical(List<RulePayloadItem> items) {
        StringBuilder builder = new StringBuilder();
        builder.append(FORMAT_VERSION).append('\n');
        items.stream()
                .sorted(Comparator.comparing(RulePayloadItem::ruleKey))
                .forEach(item -> append(builder, item));
        return builder.toString();
    }

    public static String hash(List<RulePayloadItem> items) {
        byte[] digest = sha256(
                canonical(items).getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder(digest.length * 2);
        for (byte value : digest) {
            hex.append(Character.forDigit((value >> 4) & 0xF, 16));
            hex.append(Character.forDigit(value & 0xF, 16));
        }
        return hex.toString();
    }

    /**
     * Text length of one rule for the 8000-character budget (REV 3
     * §6.2 step 7.4). The eight fixed separators are counted even
     * though the real canonical line has more; the formula is part of
     * the cross-implementation contract and must not be "fixed".
     */
    public static int budgetLength(RulePayloadItem item) {
        return length(item.ruleKey()) + length(item.title())
                + length(item.description()) + length(item.instruction()) + 8;
    }

    private static void append(StringBuilder builder, RulePayloadItem item) {
        builder.append(escape(item.ruleKey())).append('\t')
                .append(item.ruleVersion()).append('\t')
                .append(item.category()).append('\t')
                .append(item.severity()).append('\t')
                .append(escape(String.join(",", item.languages()))).append('\t')
                .append(escape(String.join("|", item.pathGlobs()))).append('\t')
                .append(item.detectionType()).append('\t')
                .append(escape(item.title())).append('\t')
                .append(escape(item.description())).append('\t')
                .append(escape(item.instruction())).append('\t')
                .append(escape(item.pattern())).append('\t')
                .append(escape(String.join("|", item.references()))).append('\n');
    }

    static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\")
                .replace("\n", "\\n")
                .replace("\t", "\\t");
    }

    public static String normalize(String value) {
        return value == null ? null : Normalizer.normalize(value,
                Normalizer.Form.NFC);
    }

    private static int length(String value) {
        return value == null ? 0 : normalize(value).length();
    }

    private static byte[] sha256(byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input);
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is not available", error);
        }
    }
}
