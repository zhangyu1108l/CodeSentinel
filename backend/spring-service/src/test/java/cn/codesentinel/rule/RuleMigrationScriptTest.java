package cn.codesentinel.rule;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Static review of the Phase 12.4-C3 migration execution units. This test
 * only reads SQL text; it never connects to a database and never executes
 * DDL or DML.
 */
class RuleMigrationScriptTest {

    private static final String PREFLIGHT = "/db/review_task_rules_flag.sql";
    private static final String ALTER = "/db/review_task_rules_flag_alter.sql";
    private static final String BACKFILL = "/db/review_task_rules_flag_backfill.sql";
    private static final String VERIFY = "/db/review_task_rules_flag_verify.sql";

    private String read(String resource) throws IOException {
        try (InputStream stream = getClass().getResourceAsStream(resource)) {
            assertTrue(stream != null, "migration script missing: " + resource);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String withoutComments(String sql) {
        return sql.replaceAll("(?m)--.*$", "")
                .replaceAll("(?s)/\\*.*?\\*/", "");
    }

    private static String normalized(String sql) {
        return withoutComments(sql)
                .replaceAll("\\s+", " ")
                .trim()
                .toLowerCase(Locale.ROOT);
    }

    private static void assertNoDdlOrDml(String sql) {
        assertFalse(sql.matches(
                        "(?s).*\\b(alter|create|drop|truncate|update|insert|delete|replace)\\b.*"),
                "read-only script must not contain DDL/DML: " + sql);
    }

    private static int count(String haystack, String needle) {
        int count = 0;
        int index = haystack.indexOf(needle);
        while (index >= 0) {
            count++;
            index = haystack.indexOf(needle, index + needle.length());
        }
        return count;
    }

    @Test
    void shouldProvideFourSeparateExecutionUnits() throws IOException {
        assertFalse(read(PREFLIGHT).isBlank());
        assertFalse(read(ALTER).isBlank());
        assertFalse(read(BACKFILL).isBlank());
        assertFalse(read(VERIFY).isBlank());
    }

    @Test
    void shouldKeepPreflightReadOnlyAndCheckTheMigrationState() throws IOException {
        String sql = normalized(read(PREFLIGHT));
        assertNoDdlOrDml(sql);

        assertTrue(sql.contains("database()"));
        assertTrue(sql.contains("version()"));
        assertTrue(sql.contains("information_schema.tables"));
        assertTrue(sql.contains("information_schema.columns"));
        assertTrue(sql.contains("information_schema.statistics"));
        assertTrue(sql.contains("review_task"));
        assertTrue(sql.contains("rule_snapshot"));
        assertTrue(sql.contains("rules_enabled_at_creation"));
        assertTrue(sql.contains("column_exists"));
        assertTrue(sql.contains("non_unique"));
        assertTrue(sql.contains("task_id"));
        assertTrue(sql.contains("left join review_task"));
        assertTrue(sql.contains("having count(*) > 1"));
        assertTrue(sql.contains("task_count"));
        assertTrue(sql.contains("snapshot_count"));
        assertTrue(sql.contains("tasks_with_snapshot"));
        assertTrue(sql.contains("orphan_snapshot_count"));
        assertTrue(sql.contains("duplicate_snapshot_task_count"));
    }

    @Test
    void shouldOnlyAddTheFrozenFlagInTheAlterUnit() throws IOException {
        String sql = normalized(read(ALTER));
        assertTrue(sql.contains(
                "alter table review_task add column rules_enabled_at_creation "
                        + "tinyint(1) not null default 0;"));
        assertEquals(1, count(sql, "alter table"));
        assertFalse(sql.contains("if not exists"));
        assertFalse(sql.contains("modify"));
        assertFalse(sql.contains("change column"));
        assertFalse(sql.contains("drop "));
        assertFalse(sql.contains("update "));
        assertFalse(sql.contains("insert "));
        assertFalse(sql.contains("delete "));
        assertTrue(sql.endsWith(";"));
    }

    @Test
    void shouldBackfillFromSnapshotExistenceAndCaptureRowCount() throws IOException {
        String sql = normalized(read(BACKFILL));
        assertTrue(sql.contains("update review_task"));
        assertTrue(sql.contains("set t.rules_enabled_at_creation = 1"));
        assertTrue(sql.contains("where exists"));
        assertTrue(sql.contains("from rule_snapshot s"));
        assertTrue(sql.contains("select row_count() as backfill_count"));
        assertEquals(1, count(sql, "update "));
        assertEquals(1, count(sql, "row_count()"));

        int update = sql.indexOf("update review_task");
        int rowCount = sql.indexOf("select row_count()");
        assertTrue(update >= 0 && rowCount > update,
                "ROW_COUNT() must follow the UPDATE");
        String between = sql.substring(sql.indexOf(';', update) + 1, rowCount).trim();
        assertTrue(between.isEmpty(),
                "ROW_COUNT() must immediately follow the UPDATE in the same session");

        assertFalse(sql.contains("alter "));
        assertFalse(sql.contains("create "));
        assertFalse(sql.contains("drop "));
        assertFalse(sql.contains("truncate "));
        assertFalse(sql.contains("insert "));
        assertFalse(sql.contains("delete "));
    }

    @Test
    void shouldVerifyEveryInvariantAndEmitOnePassFailStatus() throws IOException {
        String sql = normalized(read(VERIFY));
        assertNoDdlOrDml(sql);

        assertTrue(sql.contains("migration_status"));
        assertTrue(sql.contains("'pass'"));
        assertTrue(sql.contains("'fail'"));
        assertTrue(sql.contains("column_definition_ok = 1"));
        assertTrue(sql.contains("snapshot_task_unique_index_count = 1"));
        assertTrue(sql.contains("non_boolean_count = 0"));
        assertTrue(sql.contains("orphan_snapshot_count = 0"));
        assertTrue(sql.contains("duplicate_snapshot_task_count = 0"));
        assertTrue(sql.contains("invalid_enabled_count = 0"));
        assertTrue(sql.contains("invalid_disabled_count = 0"));
        assertTrue(sql.contains("snapshot_count = c.tasks_with_snapshot"));
        assertTrue(sql.contains("enabled_tasks = c.tasks_with_snapshot"));
        assertTrue(sql.contains("disabled_tasks = c.task_count - c.tasks_with_snapshot"));

        assertTrue(sql.contains("information_schema.columns"));
        assertTrue(sql.contains("not in (0, 1)"));
        assertTrue(sql.contains("is null"));
        assertTrue(sql.contains("left join review_task"));
        assertTrue(sql.contains("having count(*) > 1"));
        assertTrue(sql.contains("tasks_with_snapshot"));
        assertTrue(sql.contains("enabled_tasks"));
        assertTrue(sql.contains("disabled_tasks"));
    }

    @Test
    void shouldNotInferHistoricalStateFromGlobalConfiguration() throws IOException {
        assertFalse(normalized(read(BACKFILL)).contains("review.rules.enabled"));
        assertFalse(normalized(read(VERIFY)).contains("review.rules.enabled"));
    }
}
