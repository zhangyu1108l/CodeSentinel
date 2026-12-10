-- ============================================================
-- CodeSentinel Phase 12.4-C3 - rules flag migration
-- 20 BACKFILL (SINGLE-RUN DML)
-- REV 3.2 D4 / design §12.3.2 / §12.9 步骤 5.1–5.4
--
-- Run ONLY immediately after 10 ALTER on a first migration.
-- Never run this file on an already migrated database.
--
-- Backfill ONLY from the frozen rule_snapshot association. Never infer
-- historical state from the current global configuration.
--
-- The UPDATE and SELECT ROW_COUNT() MUST run on the same connection,
-- in the same session, consecutively. Do not insert any statement
-- between them. If the client reconnects per statement, ROW_COUNT()
-- is unreliable: record the execution environment and use the counts
-- recomputed by 30 VERIFY as the authority.
--
-- Expected backfill_count = PREFLIGHT tasks_with_snapshot.
--
-- Migration status (2026-12-09): this BACKFILL was executed once against
-- the 'codesentinel' database; backfill_count = 0 and 30 VERIFY returned
-- migration_status = PASS. Do NOT re-run it on that database.
-- For a new environment, run it only immediately after 10 ALTER.
-- ============================================================

UPDATE review_task t
SET t.rules_enabled_at_creation = 1
WHERE EXISTS (
    SELECT 1
    FROM rule_snapshot s
    WHERE s.task_id = t.id
);

SELECT ROW_COUNT() AS backfill_count;
