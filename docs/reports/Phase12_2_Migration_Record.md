# Phase 12.2 数据库迁移执行记录

> 项目：CodeSentinel（代码哨兵）
> 阶段：Phase 12.2 — Custom Rules 数据库与 Java 基础设施
> 执行时间：**2026-11-18 13:06–13:08 +08:00**
> 执行对象：本机 Docker Compose 开发库 `codesentinel-mysql`（MySQL 8.0.46，宿主机端口 3307）
> 代码基线：`main` @ `8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2` + 本轮未提交的 Phase 12.2 工作区
> 执行性质：**仅新增结构（additive DDL）**；未执行任何业务 DML，未删除、覆盖或重写既有数据
> 记录状态：**FINAL — 迁移成功**
> 安全说明：本记录不包含数据库密码、Token、私钥或连接串；备份文件不进入 Git

---

## 0. 结论速览

| 项目 | 结果 |
|---|---|
| 迁移前检查 | 通过（2 条非阻塞数据质量警告） |
| 迁移前备份 | 成功，SHA-256 已记录 |
| `custom_rules.sql` | 成功，9 张新表 |
| `custom_rules_alter.sql` | 成功，1 个唯一键、1 个普通索引、8 个新列 |
| MySQL 警告 | 2 条 `1681`（`TINYINT(1)` 显示宽度弃用），无错误 |
| 既有数据行数 | 迁移前后完全一致 |
| 迁移后结构核验 | 通过 |
| 最终判定 | **PASS** |

---

## 1. 执行边界

| 项 | 事实 |
|---|---|
| 目标数据库 | `.env` 指向的本地开发库 `codesentinel` |
| 目标实例 | `codesentinel-mysql` 容器，MySQL **8.0.46** |
| 目标端口 | 宿主机 `3307` → 容器 `3306` |
| 数据库排序规则 | `utf8mb4_0900_ai_ci` |
| `sql_mode` | `ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION` |
| 应用服务状态 | 迁移期间未启动 Spring Boot / Python Worker，无业务连接写入 |
| 执行的 DDL | 仅 `CREATE TABLE IF NOT EXISTS`、`ALTER TABLE ... ADD ...` |
| 执行的 DML | **0 条** |
| 删除的数据 | **0 行** |
| Git 写操作 | **0 次** |
| 生产库 | 未连接、未修改 |

> 本阶段只迁移本机开发库。生产/共享环境必须另行审批、备份并按同一脚本顺序执行。

---

## 2. 迁移前检查

执行脚本：`<TEMP>/opencode/p122/precheck.sql`（只读）
原始输出：`<TEMP>/opencode/p122/precheck_rerun.txt`

| 检查项 | 实测结果 | 判定 |
|---|---|---|
| `review_task` 总行数 | 8 | 记录 |
| 身份重复 `(owner, repo, pr_number, commit_sha)` | 0 组 | 通过 |
| 大小写/空白归一化后重复 | 0 组 | 通过 |
| 身份列 NULL / 空白 / 非法 PR 号 | 0 行 | 通过 |
| 身份列去重数 | 8（与总行数一致） | 通过 |
| `review_task` 状态分布 | `COMPLETED` × 8 | 记录 |
| `review_task` 现有索引 | 仅 `PRIMARY(id)` | 可新增唯一键 |
| 既有 `rule*` / `repository` / `review_task_outbox` 表 | 0 张 | 通过 |
| `review_report` 行数 | 0 | 记录 |
| `review_finding` 行数 | 0 | 记录 |
| `review_comment` 行数 | 0 | 记录 |
| `review_result_delivery` 行数 | 3 | 记录 |
| 孤儿报告 / Finding / Delivery | 0 / 0 / 0 | 通过 |
| `commit_sha` 长度异常 | 2 行（`manualverify001`，15 字符；`phase52verify`，13 字符） | **警告，不阻塞** |

### 2.1 关于 2 条短 SHA

两行均为历史人工验证数据，`commit_sha` 非空且互不重复；目标列仍是 `VARCHAR(40)`，唯一键可正常建立。该问题不影响迁移，但说明历史数据中存在非标准 SHA，后续统计/展示不得假设 SHA 一定为 40 字符。

### 2.2 迁移前判定

> **PASS WITH NON-BLOCKING WARNINGS** — 无重复身份、无 NULL 身份列、无既有规则表冲突，可安全执行迁移。

---

## 3. 迁移前备份

第一次 `mysqldump` 因开发账号缺少 `PROCESS` 权限，在导出 tablespaces 时失败；未产生可用备份。随后使用 `--no-tablespaces` 重试成功。失败产物已删除，只保留成功备份。

| 项 | 值 |
|---|---|
| 备份文件 | `<TEMP>/opencode/p122/p122_backup_20261118_130658.sql` |
| 文件大小 | 9,421 字节 |
| SHA-256 | `940d8e3c6ca0f52d28f6be03b6b6aa95a17a28a83b7797e0c6e0218ea63b6911` |
| 导出方式 | `mysqldump --no-tablespaces --single-transaction --routines --triggers --events --databases codesentinel` |
| 包含表 | 5 张既有表（`review_task`、`review_report`、`review_finding`、`review_comment`、`review_result_delivery`） |
| 关键数据 | 包含 `review_task` 的 8 行 INSERT |
| 完整性 | dump 尾部含 `-- Dump completed`，命令退出码 0 |

备份记录：`<TEMP>/opencode/p122/backup_record.txt`

> 备份文件含开发库数据，只保存在本机临时目录，**不得提交到 Git**。

---

## 4. 迁移脚本与执行

### 4.1 脚本清单

| 脚本 | 作用 | 本次是否执行 |
|---|---|---|
| `backend/spring-service/src/main/resources/db/review_task.sql` | `review_task` 基线 DDL（供 Testcontainers 从零建表） | **否**（开发库已存在该表） |
| `backend/spring-service/src/main/resources/db/custom_rules.sql` | 9 张 Phase 12.2 新表，全部 `CREATE TABLE IF NOT EXISTS` | **是** |
| `backend/spring-service/src/main/resources/db/custom_rules_alter.sql` | 既有表扩展：任务身份唯一键、Finding 归因列、Report 统计列、Delivery 原始执行载荷列 | **是** |

### 4.2 `custom_rules.sql`

新建 9 张表：

```text
repository
rule_definition
rule_set
rule_set_item
rule_repository_binding
rule_snapshot
rule_snapshot_item
review_rule_execution
review_task_outbox
```

执行方式（不记录凭据）：

```text
docker cp db/custom_rules.sql codesentinel-mysql:/tmp/custom_rules.sql
docker exec ... sh -c "mysql -u <user> -D codesentinel --show-warnings < /tmp/custom_rules.sql"
```

结果：**退出码 0**。

### 4.3 `custom_rules_alter.sql`

执行的变更：

| 表 | 变更 |
|---|---|
| `review_task` | 新增 `uk_review_task_identity(owner, repo, pr_number, commit_sha)` |
| `review_finding` | 新增 `rule_source VARCHAR(20) NULL`、`rule_version INT NULL`、`idx_review_finding_rule(rule_id)` |
| `review_report` | 新增 `rule_snapshot_id BIGINT NULL`、`rule_execution_status VARCHAR(20) NULL`、`rules_checked_count INT NOT NULL DEFAULT 0`、`rules_failed_count INT NOT NULL DEFAULT 0`、`rules_excluded_count INT NOT NULL DEFAULT 0` |
| `review_result_delivery` | 新增 `rule_execution_json LONGTEXT NULL` |

结果：**退出码 0**。

### 4.4 MySQL 警告

```text
Warning (Code 1681): Integer display width is deprecated and will be removed in a future release.
Warning (Code 1681): Integer display width is deprecated and will be removed in a future release.
```

来源为 `rule_set_item.enabled` 与 `rule_repository_binding.enabled` 的 `TINYINT(1)` 写法。MySQL 8.0.46 仅提示未来弃用，不影响建表、读写或唯一键；当前 MySQL 8 全系列可用。后续大版本升级前可改为 `TINYINT` 或 `BOOLEAN`。

执行日志：`<TEMP>/opencode/p122/migration_apply.log`

---

## 5. 迁移后核验

原始输出：`<TEMP>/opencode/p122/postcheck.txt`

### 5.1 新表

9 张新表全部存在：`repository`、`review_rule_execution`、`review_task_outbox`、`rule_definition`、`rule_repository_binding`、`rule_set`、`rule_set_item`、`rule_snapshot`、`rule_snapshot_item`。

### 5.2 唯一键

| 表 | 唯一键 / 列 |
|---|---|
| `repository` | `uk_repository_owner_repo(owner, repo)` |
| `rule_definition` | `uk_rule_definition_key_version(rule_key, version)` |
| `rule_set` | `uk_rule_set_name(name)` |
| `rule_set_item` | `uk_rule_set_item_key(rule_set_id, rule_key)`、`uk_rule_set_item_position(rule_set_id, position)` |
| `rule_repository_binding` | `uk_rule_binding(repository_id, rule_set_id)` |
| `rule_snapshot` | `uk_rule_snapshot_task(task_id)` |
| `rule_snapshot_item` | `uk_rule_snapshot_item(snapshot_id, rule_key)` |
| `review_rule_execution` | `uk_rule_execution(task_id, rule_key, rule_version)` |
| `review_task_outbox` | `uk_review_task_outbox_task(task_id)` |
| `review_task` | `uk_review_task_identity(owner, repo, pr_number, commit_sha)` |

### 5.3 新增列

| 表 | 列 | 类型 | 可空 | 默认值 |
|---|---|---|---|---|
| `review_finding` | `rule_source` | `varchar(20)` | YES | NULL |
| `review_finding` | `rule_version` | `int` | YES | NULL |
| `review_report` | `rule_snapshot_id` | `bigint` | YES | NULL |
| `review_report` | `rule_execution_status` | `varchar(20)` | YES | NULL |
| `review_report` | `rules_checked_count` | `int` | NO | 0 |
| `review_report` | `rules_failed_count` | `int` | NO | 0 |
| `review_report` | `rules_excluded_count` | `int` | NO | 0 |
| `review_result_delivery` | `rule_execution_json` | `longtext` | YES | NULL |
| `review_task_outbox` | `claimed_at` | `datetime(6)` | YES | NULL |

`review_task_outbox` 的 `claimed_at` 是 REV 3 DDL 之外经实现评审补充的崩溃恢复字段，用于识别超时未完成的 `PUBLISHING` 认领。

### 5.4 数据完整性

| 表 | 迁移前 | 迁移后 | 判定 |
|---|---:|---:|---|
| `review_task` | 8 | 8 | 不变 |
| `review_report` | 0 | 0 | 不变 |
| `review_finding` | 0 | 0 | 不变 |
| `review_comment` | 0 | 0 | 不变 |
| `review_result_delivery` | 3 | 3 | 不变 |
| 9 张新表 | — | 0 | 仅建结构 |

迁移后身份重复检查：**0 组**。未发现任何数据丢失、改写或迁移失败迹象。

---

## 6. 兼容性与回滚方案（未执行）

### 6.1 兼容性

- 所有变更为 **additive**：旧版 Spring Boot 不读取新表/新列，仍可正常运行。
- 新列对历史行给出 NULL 或默认值 0，历史 Report/Finding 保持可读。
- `review_task_outbox` 写入与任务创建在同一事务内；旧代码不会写入，因此不会破坏旧流程。
- 新代码依赖新结构；部署顺序必须是 **先迁移、后启用 `REVIEW_RULES_ENABLED=true`**。
- `review_task` 唯一键会拒绝同一 `(owner, repo, PR, commit)` 的并发重复插入；应用已实现重复键后的重读恢复。

### 6.2 回滚步骤（本阶段未执行）

1. 停止 Spring Boot 与 Python Worker，停止 Webhook 流量。
2. 优先按顺序反向删除结构（会丢失迁移后写入的新表数据）：

   ```sql
   ALTER TABLE review_result_delivery DROP COLUMN rule_execution_json;
   ALTER TABLE review_report
       DROP COLUMN rules_excluded_count,
       DROP COLUMN rules_failed_count,
       DROP COLUMN rules_checked_count,
       DROP COLUMN rule_execution_status,
       DROP COLUMN rule_snapshot_id;
   ALTER TABLE review_finding
       DROP INDEX idx_review_finding_rule,
       DROP COLUMN rule_version,
       DROP COLUMN rule_source;
   ALTER TABLE review_task DROP INDEX uk_review_task_identity;
   DROP TABLE review_task_outbox, review_rule_execution,
              rule_snapshot_item, rule_snapshot,
              rule_repository_binding, rule_set_item,
              rule_set, rule_definition, repository;
   ```

3. 如需恢复到迁移前时点，使用备份文件整体恢复（备份只包含迁移前 5 张既有表，恢复会丢弃迁移后产生的规则配置/快照/执行数据）。
4. 回滚后必须同时把 `REVIEW_RULES_ENABLED` 设为 `false`，并移除/替换新代码。

> `custom_rules_alter.sql` 是**单次执行**脚本；重复执行会因重复键/重复列失败，这是刻意设计，避免静默漂移。

---

## 7. 证据文件

| 内容 | 路径 |
|---|---|
| 迁移前只读检查 SQL | `<TEMP>/opencode/p122/precheck.sql` |
| 迁移前检查输出 | `<TEMP>/opencode/p122/precheck_rerun.txt` |
| 备份文件 | `<TEMP>/opencode/p122/p122_backup_20261118_130658.sql` |
| 备份 SHA / 大小记录 | `<TEMP>/opencode/p122/backup_record.txt` |
| 迁移执行日志 | `<TEMP>/opencode/p122/migration_apply.log` |
| 迁移后核验输出 | `<TEMP>/opencode/p122/postcheck.txt` |
| Java 单元测试日志 | `<TEMP>/opencode/p122/mvn_unit2.log` |
| Java MySQL IT 日志 | `<TEMP>/opencode/p122/mvn_mysql_it2.log` |
| Python 测试日志 | `<TEMP>/opencode/p122/pytest2.log` |

---

## 8. 最终结论

> **PASS** — Phase 12.2 迁移已在开发库成功执行；9 张新表、任务身份唯一键、Finding/Report/Delivery 扩展列及全部唯一键均已核验；既有数据行数未变化；唯一警告是 MySQL 对 `TINYINT(1)` 的弃用提示，不构成阻塞。
