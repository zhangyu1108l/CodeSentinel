# Phase 12.2 数据库基线报告（真实开发库实测）

> 项目：CodeSentinel（代码哨兵）
> 阶段：Phase 12.1-C / Phase 12.2 前置数据库基线
> 报告状态：**FINAL（只读采集结果）**
> 采集时间：**2026-11-17 19:42:33 +08:00**（环境探测）；数据库查询在 19:37–19:42 之间完成
> 代码基线：`main` @ `8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2`（PR #9 merge commit）
> 采集对象：本机 Docker Compose 开发库 `codesentinel-mysql`，不是生产库、不是 CI 临时库
> 本阶段性质：**只读采集**。未执行任何 DDL / DML，未修改业务代码、配置、数据或 Git 状态

---

## 1. 采集目标与安全声明

### 1.1 目标

本报告只回答一个问题：

> **Phase 12.2 开始前，`review_task` 及与审查结果相关的真实数据库结构到底是什么？**

具体包括：

- MySQL 版本、字符集、排序规则、`sql_mode`；
- 真实存在的表清单；
- `review_task` / `review_report` / `review_finding` / `review_comment` / `review_result_delivery` 的列、类型、可空性、默认值；
- 主键、唯一键、普通索引、外键；
- 行数与自增状态；
- Java Entity、仓库 SQL 文件、真实数据库三方是否一致；
- Phase 12 设计中的 `repository`、规则表、快照表、执行表是否已存在；
- 迁移前必须注意的真实约束。

### 1.2 安全声明

| 项 | 事实 |
|---|---|
| 连接目标 | 仅连接 `.env` 指向的本地开发库；解析出的端口为 `3307`，不是本机无关的 `3306` 实例 |
| 执行语句 | 仅 `SELECT` / `SHOW` / `information_schema` 查询 |
| DDL | **0 条** |
| DML | **0 条** |
| 事务写入 | **0 次** |
| 表结构修改 | **0 次** |
| 数据修改 | **0 次** |
| Git 写操作 | **0 次** |
| 凭据记录 | 本报告不记录用户名、密码、连接串、Token |
| 日志内容 | 未导出业务行内容；只读取聚合行数 |

> 说明：为访问真实开发库，启动了本机已有的 Docker Desktop，并执行了 `docker compose up -d mysql` 启动已有容器 `codesentinel-mysql`。容器与数据卷均为项目原有资产，没有新建数据库、没有初始化脚本、没有写入数据。

### 1.3 采集方式

使用本机 MySQL 客户端，通过批处理文件从项目 `.env` 读取连接参数，执行只读 SQL 脚本，输出到临时文件：

```text
SQL 脚本：<TEMP>/opencode/p12db/baseline.sql
原始输出：<TEMP>/opencode/p12db/baseline_raw.txt
执行结果：EXITCODE=0
```

命令形态（**不包含凭据**）：

```text
mysql --protocol=TCP --host=<host> --port=3307 --user=<user> \
      --database=codesentinel --batch --raw --default-character-set=utf8mb4 \
      < baseline.sql > baseline_raw.txt
```

---

## 2. 环境基线

| 项 | 实测值 | 证据 |
|---|---|---|
| MySQL Server 版本 | **8.0.46** | `SELECT VERSION()` |
| 版本注释 | `MySQL Community Server - GPL` | `@@version_comment` |
| 容器主机名 | `7ffa38c329f2` | `@@hostname` |
| 容器内端口 | `3306` | `@@port` |
| 宿主机端口 | `3307` | `.env` + `docker ps` |
| 数据库名 | `codesentinel` | `DATABASE()` |
| 容器镜像 | `mysql:8.0` | `docker inspect` |
| 容器状态 | `Up (healthy)` | `docker ps` |
| 容器启动时间（UTC） | `2026-11-17T11:37:31Z` | `docker inspect` |
| 服务端字符集 | `utf8mb4` | `@@character_set_server` |
| 服务端排序规则 | `utf8mb4_0900_ai_ci` | `@@collation_server` |
| 数据库字符集 | `utf8mb4` | `@@character_set_database` |
| 数据库排序规则 | `utf8mb4_0900_ai_ci` | `@@collation_database` |
| 连接字符集 | `utf8mb4` | `character_set_connection` |
| 连接排序规则 | `utf8mb4_0900_ai_ci` | `collation_connection` |
| 存储引擎 | `InnoDB` | `information_schema.TABLES` |
| 行格式 | `Dynamic` | `SHOW TABLE STATUS` |

`sql_mode`：

```text
ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,
ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION
```

**影响：**

1. `STRICT_TRANS_TABLES` 生效：超长字符串、非法日期会报错而不是静默截断；
2. `NO_ZERO_DATE` / `NO_ZERO_IN_DATE` 生效：不能写入 `0000-00-00`；
3. `ONLY_FULL_GROUP_BY` 生效：统计 SQL 必须严格分组；
4. 所有表排序规则为 `utf8mb4_0900_ai_ci`，即**大小写不敏感**。仓库身份 `owner/repo` 的判等依赖该排序规则时，`Owner/Repo` 与 `owner/repo` 会被视为同一值。

---

## 3. 数据库对象总览

### 3.1 实际存在的表（5 张）

| 表名 | 引擎 | 排序规则 | 精确行数 | 自增当前值 | 创建时间 |
|---|---|---:|---:|---:|---|
| `review_task` | InnoDB | `utf8mb4_0900_ai_ci` | 8 | 9 | 2026-10-06 05:39:49 |
| `review_report` | InnoDB | `utf8mb4_0900_ai_ci` | 0 | — | 2026-11-03 14:48:52 |
| `review_finding` | InnoDB | `utf8mb4_0900_ai_ci` | 0 | — | 2026-11-03 14:48:52 |
| `review_comment` | InnoDB | `utf8mb4_0900_ai_ci` | 0 | — | 2026-11-03 14:48:52 |
| `review_result_delivery` | InnoDB | `utf8mb4_0900_ai_ci` | 3 | 5 | 2026-10-13 12:49:48 |

> 行数为 `SELECT COUNT(*)` 精确结果；`information_schema.TABLES.TABLE_ROWS` 是估算值，本报告不采用其估算值。

### 3.2 不存在的表（对 Phase 12 关键）

| 表 | 实测结果 | 含义 |
|---|---|---|
| `rule_definition` | 不存在 | 规则目录尚未落地 |
| `rule_set` | 不存在 | 规则集尚未落地 |
| `rule_set_item` | 不存在 | 规则集成员尚未落地 |
| `rule_repository_binding` | 不存在 | 仓库绑定尚未落地 |
| `rule_snapshot` | 不存在 | 任务级规则快照尚未落地 |
| `rule_snapshot_item` | 不存在 | 快照明细尚未落地 |
| `review_rule_execution` | 不存在 | 规则执行记录尚未落地 |
| `github_installation` | 不存在 | 安装模型尚未落地 |
| `repository` | 不存在 | 仓库注册表尚未落地 |
| `pull_request` | 不存在 | PR 模型尚未落地 |

`SHOW CREATE TABLE github_installation / repository / pull_request` 均返回：

```text
ERROR 1146 (42S02): Table 'codesentinel.<table>' doesn't exist
```

`information_schema.TABLES WHERE TABLE_NAME LIKE 'rule%'` 返回空集。

**结论：Phase 12 设计中的全部规则表、快照表、执行表、`repository` 表都是新增对象，不是对现有对象的修改。**

---

## 4. 表级基线

### 4.1 `review_task`

> **历史基线说明：** 本节记录 Phase 12.2 开始前的原始数据库基线，字段清单保持原样。
> 后续新增的 `rules_enabled_at_creation` 等字段不属于本基线，见 REV 3.2
> §12.3.2 与 §12.9。

**真实 DDL：**

```sql
CREATE TABLE `review_task` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `owner` varchar(255) NOT NULL,
  `repo` varchar(255) NOT NULL,
  `pr_number` int NOT NULL,
  `commit_sha` varchar(40) NOT NULL,
  `status` varchar(20) NOT NULL,
  `retry_count` int NOT NULL,
  `error_message` text,
  `created_at` datetime(6) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=9 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
```

| 项 | 实测 |
|---|---|
| 列数 | 10 |
| 主键 | `PRIMARY KEY (id)` |
| 唯一键 | **无** |
| 普通索引 | **无** |
| 外键 | **无** |
| `commit_sha` 类型 | `varchar(40)`（不是 `char(40)`） |
| `status` 类型 | `varchar(20)`，无数据库枚举/检查约束 |
| `retry_count` | `int NOT NULL`，无默认值 |
| 时间精度 | `datetime(6)` |
| 行数 | 8 |
| `AUTO_INCREMENT` | 9 |

**关键风险：**

1. **没有 `(owner, repo, pr_number, commit_sha)` 唯一键**。当前幂等完全依赖 `ReviewTaskService.createTask()` 的“先查询、后插入”应用逻辑；两个并发 Webhook 可能同时查不到记录，然后各自插入一行。
2. `commit_sha` 是 `varchar(40)`，而 `review_report` / `review_result_delivery` 是 `char(40)`。功能上不影响 SHA-1 长度，但跨表类型不一致，比较与索引行为存在细微差异。
3. `status` 没有数据库层约束，状态合法性完全由 Java 枚举与写入路径保证。
4. 没有 `repository_id`、没有 `rule_snapshot_id`、没有规则相关列。

### 4.2 `review_report`

**真实 DDL：**

```sql
CREATE TABLE `review_report` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `task_id` bigint NOT NULL,
  `commit_sha` char(40) NOT NULL,
  `ai_status` varchar(20) NOT NULL,
  `publish_status` varchar(20) NOT NULL,
  `finding_count` int NOT NULL,
  `published_comment_count` int NOT NULL,
  `summary_comment_id` bigint DEFAULT NULL,
  `published_at` datetime(6) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_review_report_task` (`task_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
```

| 项 | 实测 |
|---|---|
| 列数 | 11 |
| 主键 | `PRIMARY KEY (id)` |
| 唯一键 | `uk_review_report_task (task_id)` |
| 普通索引 | 无（唯一键本身可作索引） |
| 外键 | **无**（`task_id` 只是逻辑关联） |
| `commit_sha` 类型 | `char(40)` |
| 行数 | 0 |
| 规则相关列 | **无** |

**说明：** `task_id` 唯一键保证了“一任务一报告”，但数据库层没有 `FOREIGN KEY` 指向 `review_task.id`。删除 `review_task` 不会级联，也不会阻止孤儿报告。

### 4.3 `review_finding`

**真实 DDL：**

```sql
CREATE TABLE `review_finding` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `report_id` bigint NOT NULL,
  `ordinal` int NOT NULL,
  `category` varchar(20) NOT NULL,
  `severity` varchar(20) NOT NULL,
  `confidence` double NOT NULL,
  `rule_id` varchar(255) NOT NULL,
  `title` varchar(1000) NOT NULL,
  `file_path` varchar(1024) NOT NULL,
  `start_line` int NOT NULL,
  `end_line` int NOT NULL,
  `description` text NOT NULL,
  `reason` text NOT NULL,
  `suggestion` text NOT NULL,
  `references_json` text,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_review_finding_report_ordinal` (`report_id`,`ordinal`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
```

| 项 | 实测 |
|---|---|
| 列数 | 16 |
| 主键 | `PRIMARY KEY (id)` |
| 唯一键 | `uk_review_finding_report_ordinal (report_id, ordinal)` |
| 普通索引 | 无 |
| 外键 | **无** |
| `rule_id` | `varchar(255) NOT NULL`，自由文本，无格式约束 |
| `rule_source` | **不存在** |
| `rule_version` | **不存在** |
| `confidence` | `double NOT NULL`，无 0–1 数据库约束 |
| 行数 | 0 |

**结论：** 设计中的 `rule_source` / `rule_version` 必须通过 `ALTER TABLE` 新增；`rule_id` 的现有语义不能被改成外键或枚举，否则会破坏历史数据与 Phase 7/8 的静态工具 ID。

### 4.4 `review_comment`

**真实 DDL：**

```sql
CREATE TABLE `review_comment` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `report_id` bigint NOT NULL,
  `finding_ordinal` int NOT NULL,
  `github_comment_id` bigint DEFAULT NULL,
  `file_path` varchar(1024) NOT NULL,
  `start_line` int NOT NULL,
  `end_line` int NOT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_review_comment_report_finding` (`report_id`,`finding_ordinal`),
  UNIQUE KEY `uk_review_comment_github_id` (`github_comment_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
```

| 项 | 实测 |
|---|---|
| 列数 | 8 |
| 主键 | `PRIMARY KEY (id)` |
| 唯一键 | `(report_id, finding_ordinal)`、`(github_comment_id)` |
| 外键 | **无** |
| `github_comment_id` | 可空；MySQL 唯一索引允许多个 `NULL` |
| 行数 | 0 |

### 4.5 `review_result_delivery`

**真实 DDL：**

```sql
CREATE TABLE `review_result_delivery` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `task_id` bigint NOT NULL,
  `commit_sha` char(40) NOT NULL,
  `ai_status` varchar(20) NOT NULL,
  `findings_json` longtext NOT NULL,
  `publish_status` varchar(20) NOT NULL,
  `publish_outcome_json` text,
  `received_at` datetime NOT NULL,
  `published_at` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_review_result_delivery_task_commit` (`task_id`,`commit_sha`)
) ENGINE=InnoDB AUTO_INCREMENT=5 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
```

| 项 | 实测 |
|---|---|
| 列数 | 9 |
| 主键 | `PRIMARY KEY (id)` |
| 唯一键 | `uk_review_result_delivery_task_commit (task_id, commit_sha)` |
| 外键 | **无** |
| `findings_json` | `longtext NOT NULL`，接收/重放快照 |
| `publish_outcome_json` | `text NULL` |
| `received_at` / `published_at` | **`datetime`（0 位小数）**，与其余表的 `datetime(6)` 不同 |
| 规则相关列 | **无** |
| 行数 | 3 |
| `AUTO_INCREMENT` | 5 |

**关键点：**

1. `(task_id, commit_sha)` 是幂等键，独立于 `review_task.status`；worker 失败重置状态不会影响去重。
2. `received_at` / `published_at` 没有微秒精度；Java `LocalDateTime` 写入时会被截断/舍入到秒。这是既有行为，不是 Phase 12 引入的问题。
3. 没有 `rule_execution_json`，规则的执行结果无处持久化。Phase 12 必须新增该列或独立表。
4. 没有 `report_id`，与 `review_report` 通过 `task_id + commit_sha` 逻辑关联。

---

## 5. 索引与约束汇总

### 5.1 全部索引

| 表 | 索引名 | 唯一 | 列（按顺序） |
|---|---|---|---|
| `review_task` | `PRIMARY` | 是 | `id` |
| `review_report` | `PRIMARY` | 是 | `id` |
| `review_report` | `uk_review_report_task` | 是 | `task_id` |
| `review_finding` | `PRIMARY` | 是 | `id` |
| `review_finding` | `uk_review_finding_report_ordinal` | 是 | `report_id`, `ordinal` |
| `review_comment` | `PRIMARY` | 是 | `id` |
| `review_comment` | `uk_review_comment_report_finding` | 是 | `report_id`, `finding_ordinal` |
| `review_comment` | `uk_review_comment_github_id` | 是 | `github_comment_id` |
| `review_result_delivery` | `PRIMARY` | 是 | `id` |
| `review_result_delivery` | `uk_review_result_delivery_task_commit` | 是 | `task_id`, `commit_sha` |

### 5.2 全部约束

| 表 | 约束名 | 类型 |
|---|---|---|
| `review_task` | `PRIMARY` | PRIMARY KEY |
| `review_report` | `PRIMARY` | PRIMARY KEY |
| `review_report` | `uk_review_report_task` | UNIQUE |
| `review_finding` | `PRIMARY` | PRIMARY KEY |
| `review_finding` | `uk_review_finding_report_ordinal` | UNIQUE |
| `review_comment` | `PRIMARY` | PRIMARY KEY |
| `review_comment` | `uk_review_comment_report_finding` | UNIQUE |
| `review_comment` | `uk_review_comment_github_id` | UNIQUE |
| `review_result_delivery` | `PRIMARY` | PRIMARY KEY |
| `review_result_delivery` | `uk_review_result_delivery_task_commit` | UNIQUE |

`information_schema.REFERENTIAL_CONSTRAINTS` 返回空集。

**结论：整个数据库没有任何物理外键。** 现有约定是“逻辑关联 + 应用层校验 + 唯一键防重”，Phase 12 新增表应继续遵守，不应单独引入外键造成风格分裂。

---

## 6. Entity / 仓库 SQL / 真实数据库三方对比

### 6.1 对比结论总表

| 对象 | Java Entity | 仓库 SQL | 真实 DB | 结论 |
|---|---|---|---|---|
| `review_task` | `ReviewTask.java` 10 列，类型/长度与 DB 一致 | **无 DDL 文件** | 10 列，仅 PK | **Entity 与 DB 一致；仓库缺 DDL 基线（已由本报告补足）** |
| `review_report` | `ReviewReport.java` 11 列 | `review_history.sql` 11 列 | 11 列，unique `task_id` | 列与约束一致；`commit_sha` Entity 未声明 `CHAR(40)` |
| `review_finding` | `ReviewFinding.java` 16 列 | `review_history.sql` 16 列 | 16 列，unique `(report_id, ordinal)` | 一致 |
| `review_comment` | `ReviewComment.java` 8 列 | `review_history.sql` 8 列 | 8 列，两个唯一键 | 一致 |
| `review_result_delivery` | `ReviewResultDelivery.java` 9 列 | `review_result_delivery.sql` 9 列 | 9 列，unique `(task_id, commit_sha)` | 列一致；时间精度 Entity 默认 `datetime(6)` vs DB `datetime` |

### 6.2 详细差异

| # | 差异 | 严重度 | 说明 | 建议 |
|---|---|---|---|---|
| D1 | `review_report.commit_sha`：DB `char(40)`，Entity 仅 `length=40` | 低 | Hibernate 默认映射 `varchar(40)`；当前 `ddl-auto` 未启用，不会启动失败；CHAR 与 VARCHAR 对 40 位 SHA 的内容一致 | 不改 DB；如追求严格一致，可在 Entity 增加 `columnDefinition="CHAR(40)"`，但非 Phase 12 必需 |
| D2 | `review_result_delivery.commit_sha` 同上 | 低 | 同上 | 同上 |
| D3 | `review_result_delivery.received_at/published_at`：DB `datetime`，Entity `LocalDateTime` 默认 `datetime(6)` | 低 | 写入会丢失微秒；读取正常；既有行为 | 不改 DB，避免无收益迁移；在文档中标注 |
| D4 | `review_task` 无 DDL 文件 | 中 | 仓库只有 `review_history.sql` 与 `review_result_delivery.sql`；`review_task` 是手工建表 | 本报告已固化真实 DDL；Phase 12.2 补 `db/review_task.sql`（只读基线，不重建表） |
| D5 | `review_task` 无身份唯一键 | **高** | 并发 Webhook 可能产生重复任务 | Phase 12.2 增加唯一键（见 §7.1） |
| D6 | `review_finding` 无 `rule_source/rule_version` | 中 | 无法追溯自定义规则来源 | Phase 12.2/12.4 增加可空列 |
| D7 | `review_result_delivery` 无 `rule_execution_json` | 中 | 规则执行结果无持久化入口 | Phase 12.4 增加可空列 |
| D8 | 全库无物理外键 | 设计约定 | 与现有 Entity/DDL 风格一致 | 保持；不新增物理外键 |
| D9 | `review_task.status` 无数据库约束 | 低 | 状态合法性由 Java 枚举保证 | 保持；不新增 CHECK（MySQL 8 支持但项目未使用） |
| D10 | 无 `repository` 表 | 设计前置 | 规则绑定没有稳定仓库标识 | Phase 12.2 新增最小表 |

> **重要：** D1–D3 是“类型声明层面的不完全一致”，不是 Entity 与 DB 的列缺失或错位。当前项目未启用 Hibernate 自动 DDL/校验，因此不影响运行；不应在 Phase 12 顺手改既有列类型。

---

## 7. 对 Phase 12.2 的迁移建议

> 以下只是设计建议，**本轮未执行**。所有 DDL 必须在测试库验证后再人工执行。

### 7.1 必须先补：`review_task` 身份唯一键

**原因：** 当前 8 行数据，但**尚未执行重复身份检查**（见下方只读 SQL），不能断言无重复；应用层“先查后插”在并发下不是原子操作。GitHub 可能重复投递，两个请求可能同时插入同一 `(owner, repo, pr, sha)`。

**执行前检查（只读，本轮未执行）：**

```sql
SELECT owner, repo, pr_number, commit_sha, COUNT(*) AS cnt
FROM review_task
GROUP BY owner, repo, pr_number, commit_sha
HAVING cnt > 1;
```

**建议 DDL：**

```sql
ALTER TABLE review_task
    ADD UNIQUE KEY uk_review_task_identity (owner, repo, pr_number, commit_sha);
```

**注意：**

1. 必须先确认没有重复行；如果有，必须先人工合并/归档，不能直接加唯一键；
2. 加唯一键后，`createTask` 的并发插入应捕获 `DuplicateKeyException` 并重读已有任务，不能把 500 返回给 GitHub；
3. 该唯一键是 Phase 12.2 的**前置条件**，也是 B5/B6 幂等语义的数据库基础。

### 7.2 任务创建与消息投递：事务性 Outbox

当前实现（`ReviewTaskService.createTask`，`@Transactional`）：

```text
INSERT review_task
  → producer.publish()  ← 仍在事务内
  → 事务提交
```

风险：

- Redis 发布成功、数据库回滚 → 消费者收到一个不存在的 task；
- 数据库提交成功、Redis 发布失败 → 任务永远不被消费；
- 重试/重投时可能重复发布。

**建议（Phase 12.2 实现，本轮只设计）：**

```text
同一数据库事务：
  INSERT review_task
  INSERT rule_snapshot (+ items)        （规则启用时）
  INSERT review_task_outbox (task_id, payload_json, status=PENDING)
COMMIT
  → Outbox relay（独立线程/调度）读取 PENDING
  → Redis publish
  → 标记 PUBLISHED
```

新增表建议：

```sql
CREATE TABLE review_task_outbox (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    task_id      BIGINT       NOT NULL,
    payload_json LONGTEXT     NOT NULL,
    status       VARCHAR(20)  NOT NULL,  -- PENDING / PUBLISHING / PUBLISHED
    attempts     INT          NOT NULL DEFAULT 0,
    last_error   VARCHAR(500) NULL,
    created_at   DATETIME(6)  NOT NULL,
    published_at DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_review_task_outbox_task (task_id),
    KEY idx_review_task_outbox_status (status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
```

语义：

- 事务回滚 → outbox 行不存在 → 不会产生有效 Redis 消息；
- Redis 失败 → task/snapshot/outbox 仍在，`status` 保持 `PENDING`，`attempts+1` 且 `last_error` 记录原因，relay 可重试；
- relay 领取 → 条件更新 `PENDING → PUBLISHING`，多实例下只有一个 relay 能领取同一行；
- 发布成功 → `PUBLISHED`；发布结果不明 → 保持 `PUBLISHING` 或回退 `PENDING` 并依赖消费端幂等，不删除 outbox 行；
- 重复投递 → 唯一键 `task_id` 阻止第二条 outbox；
- 消费端重复消息 → `review_result_delivery(task_id, commit_sha)` 幂等。

> 选择 Outbox 而非单纯 `afterCommit` 发布：`afterCommit` 在“提交成功但进程崩溃/Redis 不可用”时仍会丢消息；Outbox 把“要发布”变成数据库事实，是唯一能同时满足“回滚不产生消息”和“提交后不丢消息”的方案。代价是新增一张表与一个 relay，属于 Phase 12.2 的明确范围。

### 7.3 规则表与快照表

按 12.1-B 设计新增：

```text
repository
rule_definition
rule_set
rule_set_item
rule_repository_binding
rule_snapshot
rule_snapshot_item
review_rule_execution
```

约束：

- 全部 `ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci`；
- 不建物理外键；
- `rule_snapshot` 对 `task_id` 唯一；
- `rule_snapshot` 只插入，不更新；
- `review_rule_execution` 用 `(task_id, rule_key, rule_version)` 唯一键幂等。

### 7.4 既有表扩展

```sql
ALTER TABLE review_finding
    ADD COLUMN rule_source  VARCHAR(20) NULL,
    ADD COLUMN rule_version INT         NULL,
    ADD KEY idx_review_finding_rule (rule_id);

ALTER TABLE review_report
    ADD COLUMN rule_snapshot_id       BIGINT      NULL,
    ADD COLUMN rule_execution_status  VARCHAR(20) NULL,
    ADD COLUMN rules_checked_count    INT         NOT NULL DEFAULT 0,
    ADD COLUMN rules_failed_count     INT         NOT NULL DEFAULT 0,
    ADD COLUMN rules_excluded_count   INT         NOT NULL DEFAULT 0;  -- 预算排除 BUDGET_EXCLUDED，不等于执行 FAILED

ALTER TABLE review_result_delivery
    ADD COLUMN rule_execution_json LONGTEXT NULL;
```

全部可空或带默认值，旧数据可读；不改 `rule_id` 语义与长度。

### 7.5 不建议在本阶段做的事

| 项 | 原因 |
|---|---|
| 改 `review_task.commit_sha` 为 `char(40)` | 无业务收益，可能触发表重建/锁表 |
| 给现有表加物理外键 | 与全库约定冲突，增加写入顺序与迁移负担 |
| 给 `review_task.status` 加 CHECK | 状态由 Java 枚举保证，DB 约束会增加演进成本 |
| 把 `review_task` 重建为“最终模型” | 超出最小迁移范围，风险高 |
| 回填历史任务的规则快照 | 历史任务没有规则输入，回填只能靠猜，违反“不猜测”原则 |

---

## 8. 未知与限制

| # | 未知/限制 | 说明 |
|---|---|---|
| U1 | 生产库结构未知 | 本报告只覆盖本机 Docker Compose 开发库；生产/预发可能不同，不能外推 |
| U2 | `review_task` 建表来源未知 | 仓库无 DDL，创建时间 2026-10-06；只能确认当前结构，不能确认最初设计意图 |
| U3 | 历史迁移是否执行过未知 | 无 Flyway/Liquibase/schema history 表，无法判断是否曾有列被删除或改名 |
| U4 | 索引统计信息可能过期 | `SHOW INDEX` 的 `Cardinality` 是估算值；本报告只用索引定义，不用基数做结论 |
| U5 | 数据内容未审计 | 只统计行数，未读取业务行；无法判断现有 8 条 task 是否包含重复身份 |
| U6 | 权限/账号/复制/备份未检查 | 不属于本次结构基线范围 |
| U7 | 容器重启后的数据卷一致性 | 启动已有容器；未验证 volume 的备份/恢复策略 |
| U8 | MySQL 8.0.46 与客户端 8.0.44 | 客户端目录版本较旧，但连接与查询成功；不影响结构结论 |
| U9 | 没有执行 `EXPLAIN` | 本报告不评估查询计划与性能 |
| U10 | 没有检查触发器/存储过程/事件 | `information_schema` 查询未覆盖；从现有 DDL 风格看概率极低，但标记为 UNKNOWN |

---

## 9. 证据索引

| 证据 | 位置/内容 |
|---|---|
| 只读 SQL 脚本 | `<TEMP>/opencode/p12db/baseline.sql` |
| 原始输出 | `<TEMP>/opencode/p12db/baseline_raw.txt`（281 行，`EXITCODE=0`） |
| 环境探测 | `<TEMP>/opencode/p12db/envprobe.txt` |
| `SHOW CREATE TABLE review_task` | `baseline_raw.txt` 第 122–136 行 |
| `SHOW CREATE TABLE review_report` | 第 142–158 行 |
| `SHOW CREATE TABLE review_finding` | 第 165–186 行 |
| `SHOW CREATE TABLE review_comment` | 第 194–208 行 |
| `SHOW CREATE TABLE review_result_delivery` | 第 217–231 行 |
| 全部索引 | 第 75–89 行 |
| 全部约束 | 第 91–102 行 |
| 外键 | 第 120–121 行（空集） |
| 缺失表 | 第 239–246 行（1146） |
| 精确行数 | 第 248–254 行 |
| 字符集/排序规则 | 第 264–279 行 |

### 9.1 与历史报告的关系

- Phase 12.1-B 的原基线是 `phase11/dashboard @ 57289fa`，当时没有真实 DB 信息；
- 本报告以 `main @ 8d984fb` 为代码基线，数据库为当前开发库；
- 历史 12.1-A 曾写“`review_task` 等四张表仍未落地”，该说法**不准确**：`review_task` 与 `review_result_delivery` 已存在，`review_report/finding/comment` 也已存在；缺的是 `github_installation`、`repository`、`pull_request` 以及全部规则表；
- 本报告是 Phase 12.2 迁移设计的**唯一数据库事实来源**；历史观察只能作为佐证，不能覆盖本报告。

---

## 10. 结论

1. **真实开发库可访问，结构已完整采集。** MySQL 8.0.46，`utf8mb4/utf8mb4_0900_ai_ci`，InnoDB，5 张表。
2. **`review_task` 的真实结构已确认：** 10 列，仅主键，无身份唯一键，无索引，`commit_sha varchar(40)`，`status varchar(20)`。
3. **Entity、仓库 SQL、真实 DB 在列层面一致；** 存在 3 处低风险类型声明差异（CHAR vs VARCHAR、datetime 精度），不阻塞 Phase 12。
4. **最大的结构风险是 `review_task` 缺少 `(owner, repo, pr_number, commit_sha)` 唯一键**，必须在 Phase 12.2 迁移中处理。
5. **规则相关表、`repository` 表、规则快照/执行表全部不存在**，Phase 12 的设计是“新增 + 少量既有表扩展”，不是重写现有模型。
6. **全库无物理外键**，Phase 12 应延续该约定。
7. 本报告不包含生产库结论；生产环境必须另行只读采集后才能上线迁移。
