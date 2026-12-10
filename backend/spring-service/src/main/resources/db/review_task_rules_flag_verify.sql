-- ============================================================
-- CodeSentinel Phase 12.4-C3 - rules flag migration
-- 30 VERIFY (READ-ONLY, PASS/FAIL)
-- REV 3.2 D4 / design §12.3.2 / §12.9 步骤 5.1–5.4
--
-- Run after 20 on a first migration, or directly after 00 on an
-- already migrated database. Never skip this file.
--
-- A single migration_status = PASS is the only release gate.
-- This file contains no DDL and no DML; it never repairs data.
-- If migration_status = FAIL, STOP: do not deploy code that depends on
-- rules_enabled_at_creation and do not enable the rules feature.
--
-- backfill_count from 20 is recorded separately; enabled_tasks below is
-- the count recomputed from the actual rows and is the final authority
-- when a client loses the session between UPDATE and ROW_COUNT().
--
-- Migration status (2026-12-09): executed against the 'codesentinel'
-- database; 30 VERIFY returned migration_status = PASS
-- (task_count = 8, enabled_tasks = 0, disabled_tasks = 8). This read-only
-- file may be re-run.
-- ============================================================

SELECT
    CASE
        WHEN c.column_definition_ok = 1
         AND c.snapshot_task_unique_index_count = 1
         AND c.non_boolean_count = 0
         AND c.orphan_snapshot_count = 0
         AND c.duplicate_snapshot_task_count = 0
         AND c.invalid_enabled_count = 0
         AND c.invalid_disabled_count = 0
         AND c.snapshot_count = c.tasks_with_snapshot
         AND c.enabled_tasks = c.tasks_with_snapshot
         AND c.disabled_tasks = c.task_count - c.tasks_with_snapshot
        THEN 'PASS'
        ELSE 'FAIL'
    END AS migration_status,
    c.*
FROM (
    SELECT
        -- Expected: tinyint(1) / NOT NULL / DEFAULT 0.
        (SELECT COUNT(*)
           FROM information_schema.COLUMNS
          WHERE TABLE_SCHEMA = DATABASE()
            AND TABLE_NAME = 'review_task'
            AND COLUMN_NAME = 'rules_enabled_at_creation'
            AND COLUMN_TYPE = 'tinyint(1)'
            AND IS_NULLABLE = 'NO'
            AND COLUMN_DEFAULT = '0') AS column_definition_ok,

        -- Real single-column unique index on rule_snapshot.task_id.
        (SELECT COUNT(*)
           FROM (SELECT INDEX_NAME
                   FROM information_schema.STATISTICS
                  WHERE TABLE_SCHEMA = DATABASE()
                    AND TABLE_NAME = 'rule_snapshot'
                  GROUP BY INDEX_NAME
                 HAVING MAX(NON_UNIQUE) = 0
                    AND COUNT(*) = 1
                    AND MAX(CASE WHEN COLUMN_NAME = 'task_id'
                                 THEN 1 ELSE 0 END) = 1) u)
            AS snapshot_task_unique_index_count,

        (SELECT COUNT(*) FROM review_task) AS task_count,
        (SELECT COUNT(*) FROM rule_snapshot) AS snapshot_count,
        (SELECT COUNT(DISTINCT s.task_id)
           FROM rule_snapshot s
          INNER JOIN review_task t ON t.id = s.task_id) AS tasks_with_snapshot,
        (SELECT COUNT(*)
           FROM review_task
          WHERE rules_enabled_at_creation = 1) AS enabled_tasks,
        (SELECT COUNT(*)
           FROM review_task
          WHERE rules_enabled_at_creation = 0) AS disabled_tasks,

        -- Any NULL or value outside 0/1 is a failure.
        (SELECT COUNT(*)
           FROM review_task
          WHERE rules_enabled_at_creation IS NULL
             OR rules_enabled_at_creation NOT IN (0, 1))
            AS non_boolean_count,

        -- Every task WITH a snapshot must be 1.
        (SELECT COUNT(*)
           FROM review_task t
          WHERE EXISTS (
                    SELECT 1
                      FROM rule_snapshot s
                     WHERE s.task_id = t.id)
            AND (t.rules_enabled_at_creation IS NULL
                 OR t.rules_enabled_at_creation <> 1))
            AS invalid_enabled_count,

        -- Every task WITHOUT a snapshot must remain 0.
        (SELECT COUNT(*)
           FROM review_task t
          WHERE NOT EXISTS (
                    SELECT 1
                      FROM rule_snapshot s
                     WHERE s.task_id = t.id)
            AND (t.rules_enabled_at_creation IS NULL
                 OR t.rules_enabled_at_creation <> 0))
            AS invalid_disabled_count,

        (SELECT COUNT(*)
           FROM rule_snapshot s
           LEFT JOIN review_task t ON t.id = s.task_id
          WHERE t.id IS NULL) AS orphan_snapshot_count,

        (SELECT COUNT(*)
           FROM (SELECT task_id
                   FROM rule_snapshot
                  GROUP BY task_id
                 HAVING COUNT(*) > 1) d)
            AS duplicate_snapshot_task_count
) c;
