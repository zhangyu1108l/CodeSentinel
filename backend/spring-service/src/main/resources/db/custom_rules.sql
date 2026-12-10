-- ============================================================
-- CodeSentinel Phase 12.2 - Custom Rules
-- New tables only. Manual DDL (the project has no migration tool).
--
-- Execution order:
--   1. db/review_task.sql          (baseline, already applied in dev)
--   2. db/review_history.sql       (baseline, already applied in dev)
--   3. db/review_result_delivery.sql (baseline, already applied in dev)
--   4. db/custom_rules.sql         (this file)
--   5. db/custom_rules_alter.sql   (existing table extensions)
--
-- Design: docs/reports/Phase12_1_B_Custom_Rules_Architecture_Design.md
--         (ACCEPTED REV 3) §12.2.
-- Conventions: InnoDB, utf8mb4 / utf8mb4_0900_ai_ci, no physical
-- foreign keys (logical references only, matching the existing schema).
-- All statements are CREATE TABLE IF NOT EXISTS.
-- ============================================================

-- Minimal repository registry (Q1). The existing ReviewTask keeps its
-- owner/repo strings; this table only provides a stable id for rule
-- bindings.
CREATE TABLE IF NOT EXISTS repository (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    owner       VARCHAR(255) NOT NULL,
    repo        VARCHAR(255) NOT NULL,
    created_at  DATETIME(6)  NOT NULL,
    updated_at  DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_repository_owner_repo (owner, repo)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Immutable rule definition versions. A rule_key has one row per
-- version; content is never updated in place.
CREATE TABLE IF NOT EXISTS rule_definition (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    rule_key          VARCHAR(64)  NOT NULL,
    version           INT          NOT NULL,
    category          VARCHAR(20)  NOT NULL,
    severity          VARCHAR(20)  NOT NULL,
    languages         VARCHAR(40)  NOT NULL,
    path_globs_json   TEXT         NULL,
    detection_type    VARCHAR(20)  NOT NULL,
    title             VARCHAR(200) NOT NULL,
    description       TEXT         NOT NULL,
    instruction       TEXT         NULL,
    pattern           VARCHAR(200) NULL,
    references_json   TEXT         NULL,
    status            VARCHAR(20)  NOT NULL,
    created_at        DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_rule_definition_key_version (rule_key, version),
    KEY idx_rule_definition_status (status, category)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Mutable rule set. revision is a membership-change counter, not a
-- publication version (Q8 = IMMEDIATE_ACTIVATION).
CREATE TABLE IF NOT EXISTS rule_set (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    name              VARCHAR(100) NOT NULL,
    scope             VARCHAR(20)  NOT NULL,
    description       VARCHAR(500) NULL,
    revision          INT          NOT NULL DEFAULT 0,
    status            VARCHAR(20)  NOT NULL,
    created_at        DATETIME(6)  NOT NULL,
    updated_at        DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_rule_set_name (name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS rule_set_item (
    id                    BIGINT      NOT NULL AUTO_INCREMENT,
    rule_set_id           BIGINT      NOT NULL,
    rule_definition_id    BIGINT      NOT NULL,
    rule_key              VARCHAR(64) NOT NULL,
    position              INT         NOT NULL,
    severity_override     VARCHAR(20) NULL,
    enabled               TINYINT(1)  NOT NULL DEFAULT 1,
    created_at            DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_rule_set_item_key (rule_set_id, rule_key),
    UNIQUE KEY uk_rule_set_item_position (rule_set_id, position)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS rule_repository_binding (
    id             BIGINT      NOT NULL AUTO_INCREMENT,
    repository_id  BIGINT      NOT NULL,
    rule_set_id    BIGINT      NOT NULL,
    priority       INT         NOT NULL,
    enabled        TINYINT(1)  NOT NULL DEFAULT 1,
    created_at     DATETIME(6) NOT NULL,
    updated_at     DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_rule_binding (repository_id, rule_set_id),
    KEY idx_rule_binding_repo (repository_id, enabled, priority)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Task-level immutable snapshot. Exactly one row per task when the
-- rules feature is enabled.
CREATE TABLE IF NOT EXISTS rule_snapshot (
    id                        BIGINT      NOT NULL AUTO_INCREMENT,
    task_id                   BIGINT      NOT NULL,
    repository_id             BIGINT      NOT NULL,
    schema_version            INT         NOT NULL,
    resolution_policy_version INT         NOT NULL,
    snapshot_hash             CHAR(64)    NOT NULL,
    rule_count                INT         NOT NULL,
    excluded_count            INT         NOT NULL DEFAULT 0,
    status                    VARCHAR(20) NOT NULL,
    exclusions_json           LONGTEXT    NULL,
    payload_json              LONGTEXT    NOT NULL,
    created_at                DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_rule_snapshot_task (task_id),
    KEY idx_rule_snapshot_repository (repository_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS rule_snapshot_item (
    id                        BIGINT       NOT NULL AUTO_INCREMENT,
    snapshot_id               BIGINT       NOT NULL,
    position                  INT          NOT NULL,
    rule_key                  VARCHAR(64)  NOT NULL,
    rule_version              INT          NOT NULL,
    category                  VARCHAR(20)  NOT NULL,
    severity                  VARCHAR(20)  NOT NULL,
    languages                 VARCHAR(40)  NOT NULL,
    path_globs_json           TEXT         NULL,
    detection_type            VARCHAR(20)  NOT NULL,
    title                     VARCHAR(200) NOT NULL,
    description               TEXT         NOT NULL,
    instruction               TEXT         NULL,
    pattern                   VARCHAR(200) NULL,
    references_json           TEXT         NULL,
    source_rule_set_id        BIGINT       NOT NULL,
    source_rule_definition_id BIGINT       NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_rule_snapshot_item (snapshot_id, rule_key),
    KEY idx_rule_snapshot_item_key (rule_key, rule_version)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Per-rule execution status. Written when a review result carries
-- rule_execution data (Phase 12.4/12.5 wiring); reserved now so the
-- schema is complete.
CREATE TABLE IF NOT EXISTS review_rule_execution (
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    task_id         BIGINT      NOT NULL,
    report_id       BIGINT      NULL,
    snapshot_id     BIGINT      NOT NULL,
    rule_key        VARCHAR(64) NOT NULL,
    rule_version    INT         NOT NULL,
    status          VARCHAR(20) NOT NULL,
    reason          VARCHAR(64) NULL,
    finding_count   INT         NOT NULL DEFAULT 0,
    duration_ms     INT         NULL,
    created_at      DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_rule_execution (task_id, rule_key, rule_version),
    KEY idx_rule_execution_key (rule_key, rule_version, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Transactional outbox for review task messages (B5 / ADR-12-13).
-- claimed_at is a Phase 12.2 addition required for crash recovery:
-- a relay that dies after claiming a row leaves it in PUBLISHING; a
-- later relay returns stale claims to PENDING after a configurable
-- timeout. The published message payload is immutable.
CREATE TABLE IF NOT EXISTS review_task_outbox (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    task_id      BIGINT       NOT NULL,
    payload_json LONGTEXT     NOT NULL,
    status       VARCHAR(20)  NOT NULL,
    attempts     INT          NOT NULL DEFAULT 0,
    last_error   VARCHAR(500) NULL,
    claimed_at   DATETIME(6)  NULL,
    created_at   DATETIME(6)  NOT NULL,
    published_at DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_review_task_outbox_task (task_id),
    KEY idx_review_task_outbox_status (status, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
