-- ============================================================
-- CodeSentinel Phase 12.4-C3 - rules flag migration
-- 10 ALTER (SINGLE-RUN DDL)
-- REV 3.2 D4 / design §12.3.2 / §12.9 步骤 5.1–5.4
--
-- Run ONLY when:
--   - PREFLIGHT 00 shows the target column is absent (0 rows);
--   - review_task and rule_snapshot exist;
--   - the task_id unique index check passed;
--   - orphan snapshots = 0 and duplicate snapshots = 0;
--   - backup and isolated restore verification are complete;
--   - Spring Boot / webhook / task creation are stopped.
--
-- Do NOT run on an already migrated database. MySQL 8 does not support
-- ADD COLUMN IF NOT EXISTS; column existence is decided in PREFLIGHT,
-- never by catching a duplicate-column error.
--
-- Migration status (2026-12-09): this ALTER was executed once against the
-- 'codesentinel' database as part of the first migration; 30 VERIFY
-- returned migration_status = PASS. Do NOT re-run it on that database.
-- For a new environment, run it only when 00 PREFLIGHT shows the column
-- is absent.
-- ============================================================

ALTER TABLE review_task
    ADD COLUMN rules_enabled_at_creation TINYINT(1) NOT NULL DEFAULT 0;
