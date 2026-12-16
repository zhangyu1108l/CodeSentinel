package cn.codesentinel.rule;

import cn.codesentinel.task.ReviewResultFinding;
import cn.codesentinel.task.ReviewResultRejectedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RuleFindingValidatorTest {

    private static final long TASK_ID = 5L;

    private RuleSnapshotService snapshotService;
    private RuleFindingValidator validator;

    @BeforeEach
    void setUp() {
        snapshotService = mock(RuleSnapshotService.class);
        validator = new RuleFindingValidator(snapshotService);
    }

    @Test
    void shouldAcceptLegacyFindingWithoutAttribution() {
        assertDoesNotThrow(() -> validator.validate(TASK_ID,
                List.of(finding(null, null, "BUG", "generic"))));
    }

    @Test
    void shouldRejectVersionWithoutSource() {
        ReviewResultRejectedException error = assertThrows(
                ReviewResultRejectedException.class,
                () -> validator.validate(TASK_ID,
                        List.of(finding(null, 1, "BUG", "generic"))));
        assertEquals(422, error.getStatus());
    }

    @Test
    void shouldRejectUnsupportedSource() {
        assertThrows(ReviewResultRejectedException.class,
                () -> validator.validate(TASK_ID,
                        List.of(finding("UNKNOWN", null, "BUG", "generic"))));
    }

    @Test
    void shouldRejectVersionOnNonCustomSource() {
        assertThrows(ReviewResultRejectedException.class,
                () -> validator.validate(TASK_ID,
                        List.of(finding("SEMGREP", 1, "SECURITY",
                                "java.lang.Thread.sleep"))));
    }

    @Test
    void shouldRejectNonCustomSourceAttributedToSnapshotRule() {
        when(snapshotService.getSnapshotResponse(TASK_ID)).thenReturn(
                snapshotResponse(payloadItem(RuleSeverity.HIGH.name(), 3)));

        assertThrows(ReviewResultRejectedException.class,
                () -> validator.validate(TASK_ID,
                        List.of(finding("SEMGREP", null, "SECURITY",
                                "PROJ-AUTH-001"))));
    }

    @Test
    void shouldAcceptCustomFindingMatchingSnapshot() {
        when(snapshotService.getSnapshotResponse(TASK_ID)).thenReturn(
                snapshotResponse(payloadItem(RuleSeverity.HIGH.name(), 3)));

        assertDoesNotThrow(() -> validator.validate(TASK_ID,
                List.of(finding("CUSTOM", 3, "HIGH", "PROJ-AUTH-001"))));
    }

    @Test
    void shouldAcceptPatternCustomFindingWithMatchingCategory() {
        when(snapshotService.getSnapshotResponse(TASK_ID)).thenReturn(
                snapshotResponse(payloadItem(RuleSeverity.HIGH.name(), 3,
                        RuleCategory.SECURITY.name(),
                        RuleDetectionType.PATTERN.name())));

        assertDoesNotThrow(() -> validator.validate(TASK_ID,
                List.of(finding("CUSTOM", 3, RuleSeverity.HIGH.name(),
                        "PROJ-AUTH-001"))));
    }

    @Test
    void shouldRejectPatternCustomFindingWithMismatchedCategory() {
        when(snapshotService.getSnapshotResponse(TASK_ID)).thenReturn(
                snapshotResponse(payloadItem(RuleSeverity.HIGH.name(), 3,
                        RuleCategory.BUG.name(),
                        RuleDetectionType.PATTERN.name())));

        ReviewResultRejectedException error = assertThrows(
                ReviewResultRejectedException.class,
                () -> validator.validate(TASK_ID,
                        List.of(finding("CUSTOM", 3,
                                RuleSeverity.HIGH.name(),
                                "PROJ-AUTH-001"))));
        assertEquals(422, error.getStatus());
    }

    @Test
    void shouldKeepPromptCategoryCompatibility() {
        // Phase 12 never overrode or checked PROMPT category; a historical
        // payload with a different category must still be accepted.
        when(snapshotService.getSnapshotResponse(TASK_ID)).thenReturn(
                snapshotResponse(payloadItem(RuleSeverity.HIGH.name(), 3,
                        RuleCategory.BUG.name(),
                        RuleDetectionType.PROMPT.name())));

        assertDoesNotThrow(() -> validator.validate(TASK_ID,
                List.of(finding("CUSTOM", 3, RuleSeverity.HIGH.name(),
                        "PROJ-AUTH-001"))));
    }

    @Test
    void shouldRejectPatternCustomFindingVersionMismatch() {
        when(snapshotService.getSnapshotResponse(TASK_ID)).thenReturn(
                snapshotResponse(payloadItem(RuleSeverity.HIGH.name(), 3,
                        RuleCategory.SECURITY.name(),
                        RuleDetectionType.PATTERN.name())));

        assertThrows(ReviewResultRejectedException.class,
                () -> validator.validate(TASK_ID,
                        List.of(finding("CUSTOM", 2,
                                RuleSeverity.HIGH.name(),
                                "PROJ-AUTH-001"))));
    }

    @Test
    void shouldRejectPatternCustomFindingSeverityMismatch() {
        when(snapshotService.getSnapshotResponse(TASK_ID)).thenReturn(
                snapshotResponse(payloadItem(RuleSeverity.HIGH.name(), 3,
                        RuleCategory.SECURITY.name(),
                        RuleDetectionType.PATTERN.name())));

        assertThrows(ReviewResultRejectedException.class,
                () -> validator.validate(TASK_ID,
                        List.of(finding("CUSTOM", 3,
                                RuleSeverity.LOW.name(),
                                "PROJ-AUTH-001"))));
    }

    @Test
    void shouldRejectCustomFindingMissingFromSnapshot() {
        when(snapshotService.getSnapshotResponse(TASK_ID)).thenReturn(
                snapshotResponse());

        assertThrows(ReviewResultRejectedException.class,
                () -> validator.validate(TASK_ID,
                        List.of(finding("CUSTOM", 3, "HIGH",
                                "PROJ-AUTH-001"))));
    }

    @Test
    void shouldRejectCustomFindingVersionMismatch() {
        when(snapshotService.getSnapshotResponse(TASK_ID)).thenReturn(
                snapshotResponse(payloadItem(RuleSeverity.HIGH.name(), 3)));

        assertThrows(ReviewResultRejectedException.class,
                () -> validator.validate(TASK_ID,
                        List.of(finding("CUSTOM", 2, "HIGH",
                                "PROJ-AUTH-001"))));
    }

    @Test
    void shouldRejectCustomFindingSeverityMismatch() {
        when(snapshotService.getSnapshotResponse(TASK_ID)).thenReturn(
                snapshotResponse(payloadItem(RuleSeverity.HIGH.name(), 3)));

        assertThrows(ReviewResultRejectedException.class,
                () -> validator.validate(TASK_ID,
                        List.of(finding("CUSTOM", 3, "LOW",
                                "PROJ-AUTH-001"))));
    }

    @Test
    void shouldRejectCustomInvalidRuleKeyAndVersion() {
        assertThrows(ReviewResultRejectedException.class,
                () -> validator.validate(TASK_ID,
                        List.of(finding("CUSTOM", 1, "HIGH", "bad key"))));
        assertThrows(ReviewResultRejectedException.class,
                () -> validator.validate(TASK_ID,
                        List.of(finding("CUSTOM", 0, "HIGH",
                                "PROJ-AUTH-001"))));
    }

    @Test
    void shouldRejectLegacyFindingOnExcludedSnapshotKey() {
        when(snapshotService.getSnapshotResponse(TASK_ID)).thenReturn(
                new cn.codesentinel.rule.dto.RuleSnapshotResponse(TASK_ID,
                        42L, 7L, 1, 1, "", "READY", 0, 1, null, List.of(),
                        List.of(new RulePayloadExclusion("G-001", 1, 10L,
                                "SHADOWED"))));

        assertThrows(ReviewResultRejectedException.class,
                () -> validator.validate(TASK_ID,
                        List.of(finding(null, null, "BUG", "G-001"))));
    }

    @Test
    void shouldRejectStaticFindingOnExcludedSnapshotKey() {
        when(snapshotService.getSnapshotResponse(TASK_ID)).thenReturn(
                new cn.codesentinel.rule.dto.RuleSnapshotResponse(TASK_ID,
                        42L, 7L, 1, 1, "", "READY", 0, 1, null, List.of(),
                        List.of(new RulePayloadExclusion("G-001", 1, 10L,
                                "INVALID_RULE"))));

        assertThrows(ReviewResultRejectedException.class,
                () -> validator.validate(TASK_ID,
                        List.of(finding("STATIC", null, "SECURITY",
                                "G-001"))));
    }

    private static ReviewResultFinding finding(String source, Integer version,
                                               String severity,
                                               String ruleId) {
        return new ReviewResultFinding("SECURITY", severity, 0.9, ruleId,
                "title", "src/App.java", 10, 10, "description", "reason",
                "suggestion", List.of(), source, version);
    }

    @Test
    void shouldUseValidatedPayloadNotProjectionAsTheRuleSource() {
        when(snapshotService.findItem(TASK_ID, "PROJ-AUTH-001"))
                .thenReturn(new RuleSnapshotItem(42L, 0, "PROJ-AUTH-001", 3,
                        RuleCategory.SECURITY, RuleSeverity.HIGH, "JAVA",
                        "[]", RuleDetectionType.PROMPT, "title",
                        "description", null, null, "[]", 10L, 1L));
        when(snapshotService.getSnapshotResponse(TASK_ID)).thenReturn(
                snapshotResponse());

        assertThrows(ReviewResultRejectedException.class,
                () -> validator.validate(TASK_ID,
                        List.of(finding("CUSTOM", 3, "HIGH",
                                "PROJ-AUTH-001"))));
    }

    private static RulePayloadItem payloadItem(String severity, int version) {
        return payloadItem(severity, version, "SECURITY", "PROMPT");
    }

    private static RulePayloadItem payloadItem(String severity, int version,
                                               String category,
                                               String detectionType) {
        return new RulePayloadItem("PROJ-AUTH-001", version, category,
                severity, List.of("JAVA"), List.of(), detectionType, "title",
                "description", "instruction", null, List.of());
    }

    private static cn.codesentinel.rule.dto.RuleSnapshotResponse
            snapshotResponse(RulePayloadItem... items) {
        return new cn.codesentinel.rule.dto.RuleSnapshotResponse(TASK_ID,
                42L, 7L, 1, 1, "hash", "READY", items.length, 0, null,
                List.of(items), List.of());
    }
}
