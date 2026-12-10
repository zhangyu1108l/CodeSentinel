-- ============================================================
-- CodeSentinel Phase 12.2 - existing table extensions
-- Manual DDL (the project has no migration tool).
--
-- Execute exactly once after db/custom_rules.sql.
-- These ALTER statements are intentionally plain (no stored
-- procedures / DELIMITER blocks) so Testcontainers and the mysql
-- client execute the same file. Re-running them fails with
-- "duplicate key/column"; the execution record documents that the
-- file is single-run.
--
-- Design: docs/reports/Phase12_1_B_Custom_Rules_Architecture_Design.md
--         (ACCEPTED REV 3) §12.3.
-- ============================================================

-- 12.3.0 Task identity unique key (concurrent webhook idempotency).
-- Precondition checked on 2026-11-17: 8 rows, 8 distinct identities,
-- no NULL/blank identity columns (docs/reports/Phase12_2_Migration_Record.md).
ALTER TABLE review_task
    ADD UNIQUE KEY uk_review_task_identity (owner, repo, pr_number, commit_sha);

-- 12.3.1 Finding source attribution. Historical rows stay NULL.
ALTER TABLE review_finding
    ADD COLUMN rule_source  VARCHAR(20) NULL,
    ADD COLUMN rule_version INT         NULL,
    ADD KEY idx_review_finding_rule (rule_id);

-- 12.3.2 Report-level rule execution summary. All new counters have
-- defaults so historical rows remain readable. They are descriptive
-- statistics and are not part of the Phase 10 409 integrity contract.
ALTER TABLE review_report
    ADD COLUMN rule_snapshot_id      BIGINT      NULL,
    ADD COLUMN rule_execution_status VARCHAR(20) NULL,
    ADD COLUMN rules_checked_count   INT         NOT NULL DEFAULT 0,
    ADD COLUMN rules_failed_count    INT         NOT NULL DEFAULT 0,
    ADD COLUMN rules_excluded_count  INT         NOT NULL DEFAULT 0;

-- 12.3.3 Raw rule execution payload of one result receipt (replay source).
ALTER TABLE review_result_delivery
    ADD COLUMN rule_execution_json LONGTEXT NULL;
