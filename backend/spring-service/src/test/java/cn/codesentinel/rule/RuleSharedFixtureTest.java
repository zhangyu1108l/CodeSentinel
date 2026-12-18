package cn.codesentinel.rule;

import cn.codesentinel.config.ReviewRulesProperties;
import cn.codesentinel.rule.dto.RuleExecutionPayload;
import cn.codesentinel.rule.dto.RuleSnapshotResponse;
import cn.codesentinel.task.ReviewReportRepository;
import cn.codesentinel.task.ReviewResultFinding;
import cn.codesentinel.task.ReviewResultRejectedException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Java side of the shared REV 3.2 result fixture. Both languages read the
 * same JSON file and must reach the same accept/reject and status decisions.
 * No case is duplicated as a Java hard-coded vector.
 */
class RuleSharedFixtureTest {

    private static final Path VECTORS = Paths.get("..", "..", "test-vectors",
            "rule-execution-vectors.json");
    private final ObjectMapper mapper = new ObjectMapper();

    @TestFactory
    Stream<DynamicTest> sharedCases() throws IOException {
        assertTrue(Files.isRegularFile(VECTORS),
                "shared fixture missing: " + VECTORS.toAbsolutePath());
        JsonNode root = mapper.readTree(VECTORS.toFile());
        assertEquals(1, root.get("schema_version").asInt());
        List<DynamicTest> tests = new ArrayList<>();
        for (JsonNode caseNode : root.get("cases")) {
            String name = caseNode.get("name").asText();
            tests.add(DynamicTest.dynamicTest(name,
                    () -> verifyCase(caseNode)));
        }
        assertTrue(tests.size() >= 25, "fixture must have at least 25 cases");
        return tests.stream();
    }

    private void verifyCase(JsonNode caseNode) throws Exception {
        String name = caseNode.get("name").asText();
        JsonNode gate = caseNode.get("gate");
        long taskId = gate.get("task_id").asLong();
        String[] repository = gate.get("repository").asText().split("/", 2);
        String owner = repository[0];
        String repo = repository[1];
        boolean frozen = gate.get("rules_enabled_at_creation").asBoolean();
        JsonNode rules = gate.get("rules");
        JsonNode expected = caseNode.get("expected");

        RuleSnapshotRepository snapshotRepository =
                mock(RuleSnapshotRepository.class);
        if (rules.isNull()) {
            when(snapshotRepository.findByTaskId(taskId))
                    .thenReturn(Optional.empty());
        } else {
            String status = rules.path("status").asText("READY");
            RuleSnapshot entity = new RuleSnapshot(taskId, 7L,
                    rules.path("schema_version").asInt(1), 1,
                    rules.path("hash").asText(""), arraySize(rules, "items"),
                    arraySize(rules, "excluded"),
                    RuleSnapshotStatus.valueOf(status), "[]",
                    rules.toString());
            ReflectionTestUtils.setField(entity, "id",
                    rules.path("snapshot_id").asLong(42L));
            when(snapshotRepository.findByTaskId(taskId))
                    .thenReturn(Optional.of(entity));
        }
        RuleSnapshotService snapshotService = new RuleSnapshotService(
                snapshotRepository, mock(RuleSnapshotItemRepository.class),
                mock(RuleResolutionService.class), properties(), mapper);

        if (!rules.isNull()) {
            RulePayload validated = snapshotService.loadForPrContext(taskId,
                    owner, repo);
            assertEquals(expected.get("gate_status").asText(),
                    validated.status(), name);
            String expectedReason = expected.get("gate_reason").isNull()
                    ? null : expected.get("gate_reason").asText();
            assertEquals(expectedReason, validated.reason(), name);
        }

        ObjectNode executionJson = mapper.createObjectNode();
        executionJson.put("schema_version", 1);
        if (rules.isNull() || !rules.has("snapshot_id")) {
            executionJson.putNull("snapshot_id");
        } else {
            executionJson.put("snapshot_id", rules.get("snapshot_id").asLong());
        }
        JsonNode buildStatus = expected.get("build_status");
        executionJson.put("status", buildStatus.isNull()
                ? "COMPLETE" : buildStatus.asText());
        executionJson.set("totals", expected.get("totals"));
        executionJson.set("excluded", expected.get("excluded"));
        // The fixture's expected records are the final submitted result;
        // execution.records is the pre-builder input (UNAVAILABLE cases
        // deliberately carry records that the builder discards).
        executionJson.set("records", expected.get("records"));
        RuleExecutionPayload payload = mapper.treeToValue(executionJson,
                RuleExecutionPayload.class);

        RuleExecutionService executionService = new RuleExecutionService(
                mock(ReviewRuleExecutionRepository.class),
                mock(ReviewReportRepository.class), snapshotService);
        if (caseNode.has("expected_error")) {
            assertThrows(ReviewResultRejectedException.class,
                    () -> executionService.validate(taskId, owner, repo,
                            frozen, payload, List.of()),
                    name + ": " + caseNode.get("expected_error").asText());
            return;
        }

        RuleExecutionService.ValidatedExecution result;
        try {
            result = executionService.validate(taskId, owner, repo, frozen,
                    payload, List.of());
        } catch (ReviewResultRejectedException rejected) {
            throw new AssertionError(name + ": " + rejected.getMessage(),
                    rejected);
        }
        assertEquals(buildStatus.asText(), result.status().name(), name);
        assertEquals(expected.get("review_status").asText(),
                result.expectedReviewStatus(), name);
        assertRecords(name, expected.get("records"), result.records());
        assertExcluded(name, expected.get("excluded"), result.excluded());
        assertTotals(name, expected.get("totals"), result.records());

        JsonNode findings = caseNode.get("findings");
        if (findings != null) {
            assertFindings(name, taskId, findings, snapshotService,
                    expected.get("finding_decisions"));
        }
    }

    private void assertFindings(String name, long taskId, JsonNode findings,
                                RuleSnapshotService realSnapshotService,
                                JsonNode decisions) throws Exception {
        RuleSnapshotResponse response =
                realSnapshotService.getSnapshotResponse(taskId);
        RuleSnapshotService stub = mock(RuleSnapshotService.class);
        when(stub.getSnapshotResponse(taskId)).thenReturn(response);
        if (response != null) {
            for (RulePayloadItem item : response.items()) {
                when(stub.findItem(taskId, item.ruleKey())).thenReturn(
                        new RuleSnapshotItem(42L, 0, item.ruleKey(),
                                item.ruleVersion(),
                                RuleCategory.valueOf(item.category()),
                                RuleSeverity.valueOf(item.severity()),
                                String.join(",", item.languages()), "[]",
                                RuleDetectionType.valueOf(
                                        item.detectionType()),
                                item.title(), item.description(),
                                item.instruction(), item.pattern(), "[]",
                                10L, 1L));
            }
        }
        RuleFindingValidator validator = new RuleFindingValidator(stub);
        for (int index = 0; index < findings.size(); index++) {
            ReviewResultFinding finding = mapper.treeToValue(
                    findings.get(index), ReviewResultFinding.class);
            String expected = decisions.get(index).asText();
            boolean accepted;
            try {
                validator.validate(taskId, List.of(finding));
                accepted = true;
            } catch (ReviewResultRejectedException rejected) {
                accepted = false;
            }
            assertEquals(expected.startsWith("ACCEPT"), accepted,
                    name + " finding[" + index + "] expected " + expected);
        }
    }

    private static void assertRecords(String name, JsonNode expected,
                                      List<RuleExecutionPayload.Record> actual) {
        assertEquals(expected.size(), actual.size(), name + " record count");
        for (int index = 0; index < expected.size(); index++) {
            JsonNode want = expected.get(index);
            RuleExecutionPayload.Record got = actual.get(index);
            assertEquals(want.get("rule_key").asText(), got.ruleKey(), name);
            assertEquals(want.get("rule_version").asInt(),
                    got.ruleVersion(), name);
            assertEquals(want.get("status").asText(), got.status(), name);
            String wantReason = want.get("reason").isNull()
                    ? null : want.get("reason").asText();
            assertEquals(wantReason, got.reason(), name);
            assertEquals(want.get("finding_count").asInt(),
                    got.findingCount(), name);
        }
    }

    private static void assertExcluded(
            String name, JsonNode expected,
            List<RuleExecutionPayload.Exclusion> actual) {
        assertEquals(expected.size(), actual.size(), name + " excluded count");
        for (int index = 0; index < expected.size(); index++) {
            JsonNode want = expected.get(index);
            RuleExecutionPayload.Exclusion got = actual.get(index);
            assertEquals(want.get("rule_key").asText(), got.ruleKey(), name);
            assertEquals(want.get("rule_version").asInt(),
                    got.ruleVersion(), name);
            assertEquals(want.get("reason").asText(), got.reason(), name);
        }
    }

    private static void assertTotals(String name, JsonNode totals,
                                     List<RuleExecutionPayload.Record> records) {
        assertEquals(totals.get("checked_count").asInt(),
                count(records, "CHECKED"), name + " checked");
        assertEquals(totals.get("skipped_count").asInt(),
                count(records, "SKIPPED"), name + " skipped");
        assertEquals(totals.get("failed_count").asInt(),
                count(records, "FAILED"), name + " failed");
        assertEquals(totals.get("budget_excluded_count").asInt(),
                count(records, "BUDGET_EXCLUDED"), name + " budget");
    }

    private static long count(List<RuleExecutionPayload.Record> records,
                              String status) {
        return records.stream()
                .filter(record -> status.equals(record.status())).count();
    }

    private static int arraySize(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value != null && value.isArray() ? value.size() : 0;
    }

    private static ReviewRulesProperties properties() {
        return new ReviewRulesProperties(true, "token", 50, 500, 2_000, 200,
                8_000, 10, 100, 1,
                new ReviewRulesProperties.PatternSettings(false));
    }
}
