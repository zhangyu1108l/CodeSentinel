-- ============================================================
-- CodeSentinel Phase 12.4-C3 - rules flag migration
-- 00 PREFLIGHT (READ-ONLY)
-- REV 3.2 D4 / design §12.3.2 / §12.9 步骤 5.1–5.4
--
-- Four separate plain-SQL execution units:
--   00 db/review_task_rules_flag.sql           read-only PREFLIGHT
--   10 db/review_task_rules_flag_alter.sql     single ALTER
--   20 db/review_task_rules_flag_backfill.sql  single UPDATE + ROW_COUNT
--   30 db/review_task_rules_flag_verify.sql    read-only PASS/FAIL
--
-- Do NOT append these files to the already executed
-- db/custom_rules.sql or db/custom_rules_alter.sql.
-- This file contains no DDL and no DML.
--
-- BEFORE 00:
--   1. stop Spring Boot and disable the webhook/task-creation entry;
--   2. wait for in-flight transactions to finish;
--   3. back up the whole database, record SHA-256, and restore the
--      dump into an isolated schema to verify it;
--   4. confirm the target database with SELECT DATABASE().
--
-- STATE BRANCH:
--   column absent  -> first migration: 00 -> 10 -> 20 -> 30
--   column present with tinyint(1) / NOT NULL / DEFAULT 0
--                  -> already migrated: 00 -> 30 only
--   column present with any other definition -> STOP
--
-- GATE: review_task and rule_snapshot must exist; orphan and duplicate
-- snapshots must be 0; the task_id unique index must be a real
-- single-column unique index. If any check fails, STOP.
--
-- Migration status (2026-12-09): the 00 -> 10 -> 20 -> 30 sequence was
-- executed against the 'codesentinel' database; 30 VERIFY returned
-- migration_status = PASS. This read-only PREFLIGHT may be re-run on any
-- environment before deciding the state branch above.
-- ============================================================

-- [PREFLIGHT 0] Target database identity and server version.
SELECT DATABASE() AS current_database,
       VERSION()  AS mysql_version;

-- [PREFLIGHT 1] Both tables must exist as BASE TABLE.
-- Expected: review_task_exists = 1, rule_snapshot_exists = 1.
SELECT
    (SELECT COUNT(*)
       FROM information_schema.TABLES
      WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'review_task'
        AND TABLE_TYPE = 'BASE TABLE') AS review_task_exists,
    (SELECT COUNT(*)
       FROM information_schema.TABLES
      WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'rule_snapshot'
        AND TABLE_TYPE = 'BASE TABLE') AS rule_snapshot_exists;

-- [PREFLIGHT 2] Target column existence and definition.
-- column_exists = 0 => column absent => first migration path.
-- column_exists = 1 => definition must be tinyint(1) / NO / 0.
--                      Any other definition => STOP.
SELECT COUNT(*) AS column_exists
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'review_task'
  AND COLUMN_NAME = 'rules_enabled_at_creation';

-- Definition only when the column exists; 0 rows => column absent.
SELECT COLUMN_TYPE,
       IS_NULLABLE,
       COLUMN_DEFAULT
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'review_task'
  AND COLUMN_NAME = 'rules_enabled_at_creation';

-- [PREFLIGHT 3] Real single-column unique index on rule_snapshot.task_id.
-- Do not trust the index name alone: this checks the actual column set.
-- Expected: exactly one row (normally INDEX_NAME = uk_rule_snapshot_task).
SELECT INDEX_NAME,
       COUNT(*) AS indexed_column_count,
       MAX(NON_UNIQUE) AS non_unique,
       MAX(CASE WHEN COLUMN_NAME = 'task_id' THEN 1 ELSE 0 END)
           AS covers_task_id
FROM information_schema.STATISTICS
WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'rule_snapshot'
GROUP BY INDEX_NAME
HAVING MAX(NON_UNIQUE) = 0
   AND COUNT(*) = 1
   AND MAX(CASE WHEN COLUMN_NAME = 'task_id' THEN 1 ELSE 0 END) = 1;

-- [PREFLIGHT 4] Orphan snapshots: a snapshot whose task does not exist.
-- Expected: 0 rows. Any row => STOP.
SELECT s.id AS orphan_snapshot_id,
       s.task_id
FROM rule_snapshot s
LEFT JOIN review_task t ON t.id = s.task_id
WHERE t.id IS NULL;

-- [PREFLIGHT 5] Duplicate snapshots per task.
-- Expected: 0 rows. Any row => STOP.
SELECT task_id,
       COUNT(*) AS snapshot_count
FROM rule_snapshot
GROUP BY task_id
HAVING COUNT(*) > 1;

-- [PREFLIGHT 6] Baseline counts, recorded in the migration log.
-- tasks_with_snapshot is the expected backfill_count on a first migration.
SELECT
    (SELECT COUNT(*) FROM review_task) AS task_count,
    (SELECT COUNT(*) FROM rule_snapshot) AS snapshot_count,
    (SELECT COUNT(DISTINCT s.task_id)
       FROM rule_snapshot s
      INNER JOIN review_task t ON t.id = s.task_id) AS tasks_with_snapshot,
    (SELECT COUNT(*)
       FROM rule_snapshot s
       LEFT JOIN review_task t ON t.id = s.task_id
      WHERE t.id IS NULL) AS orphan_snapshot_count,
    (SELECT COUNT(*)
       FROM (SELECT task_id
               FROM rule_snapshot
              GROUP BY task_id
             HAVING COUNT(*) > 1) d) AS duplicate_snapshot_task_count;
