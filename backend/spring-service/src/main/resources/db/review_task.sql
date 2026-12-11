-- ============================================================
-- CodeSentinel Phase 12.2
-- review_task baseline DDL (read-only baseline, Phase 12.1-C)
--
-- Source of truth: docs/reports/Phase12_2_DB_Baseline.md §4.1
-- Later increment: rules_enabled_at_creation below belongs to REV 3.2
-- §12.3.2, deployed by §12.9 steps 5.1-5.6; it is not part of the
-- original Phase 12.2 baseline captured in §4.1.
-- Testcontainers schemas recreated from this file already include
-- rules_enabled_at_creation. The existing development database is
-- migrated separately by the four db/review_task_rules_flag*.sql
-- execution units and must NOT be recreated from this file.
-- This file does not migrate an existing table.
-- ============================================================

CREATE TABLE IF NOT EXISTS review_task (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    owner         VARCHAR(255) NOT NULL,
    repo          VARCHAR(255) NOT NULL,
    pr_number     INT          NOT NULL,
    commit_sha    VARCHAR(40)  NOT NULL,
    status        VARCHAR(20)  NOT NULL,
    retry_count   INT          NOT NULL,
    error_message TEXT         NULL,
    -- REV 3.2 D4: rules state frozen at task creation. Historical rows
    -- default to 0 (disabled-at-creation); existing databases must run
    -- the separate db/review_task_rules_flag*.sql execution units.
    rules_enabled_at_creation TINYINT(1) NOT NULL DEFAULT 0,
    created_at    DATETIME(6)  NOT NULL,
    updated_at    DATETIME(6)  NOT NULL,
    PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
