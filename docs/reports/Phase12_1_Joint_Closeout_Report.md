# Phase 12.1 联合收尾报告（12.1-A / 12.1-B REV 3 / 12.1-C）

> 项目：CodeSentinel（代码哨兵）
> 阶段：Phase 12.1 — Custom Rules 调查、架构设计与真实数据库基线
> 报告日期：**2026-11-17**
> 代码基线：`main` @ `8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2`（PR #9 merge commit）
> 数据库基线：MySQL **8.0.46**，开发库 `codesentinel`（只读采集，详见 `Phase12_2_DB_Baseline.md`）
> 文档状态：**FINAL（2026-11-17 二次修订：Q8/Q10 决策落地 + 用户验收 REV 3）；最终判定 PASS；Phase 12.2 具备准入**
> 本轮性质：**只读审计 + 文档交付**。未修改业务代码、测试、SQL、配置、前端或数据库；未执行 DDL/DML；未执行 `git add` / `commit` / `push` / `merge` / `rebase`；未创建、切换或删除分支；未开始 Phase 12.2。
> 修订说明：Q8 关闭为 `IMMEDIATE_ACTIVATION`，Q10 关闭为 `OUT_OF_SCOPE`；Q1–Q12 全部 CLOSED。用户已于 2026-11-17 验收 REV 3 整份设计，E10 转为 PASS。

---

## 0. 结论速览

### 0.1 最终判定

> **PASS — Phase 12.1 已关闭，Phase 12.2 具备准入。**

P0 的六项修订（B1–B6）在文档层面均已完成，真实数据库基线也已取得；**Phase 12.1-B 已定稿为 `ACCEPTED REV 3`，Q8、Q10 已按用户决策关闭，Q1–Q12 全部 CLOSED，整份设计已于 2026-11-17 获用户验收**。按本轮事先约定的 10 项准入条件，**E1–E10 全部通过**，Phase 12.1 判定为 PASS。Phase 12.2 开工前仍须执行 `review_task` 重复身份检查。

### 0.2 一句话说明

> **Q8/Q10 已经拍板，整份设计也已由用户验收。真实 DB 结构、快照/Outbox 语义、PrContext fail-closed 均有可评审方案；Phase 12.2 可以进入实施，但迁移前必须先完成 `review_task` 重复身份检查。**

### 0.3 关键结果

| 项目 | 结果 |
|---|---|
| Phase 12.1-A 交付物 | **存在**，但为 **RECONSTRUCTED**（原始正文从会话逐字恢复，非原始落盘文件） |
| Phase 12.1-B 交付物 | **存在**，`ACCEPTED REV 3`，B1–B6 + Q8/Q10 决策已落地，用户已验收 |
| Phase 12.1-C 数据库基线 | **完成**：MySQL 8.0.46，5 张表，真实 DDL/索引/约束/行数/差异全部取得 |
| P0 B1–B6 | **6/6 文档层面完成**（E4–E9 通过） |
| Q1–Q12 | **12 CLOSED / 0 OPEN** |
| 本轮代码 / 数据库变更 | **0** |
| 本轮 Git 写操作 | **0** |
| Phase 12.2 准入条件 | **10 通过 / 0 不通过（E10 已验收）** |
| 最终判定 | **PASS** |

---

## 1. 本轮范围与边界

### 1.1 本轮回答的问题

1. `review_task` 及审查结果相关表在**真实开发库**中的结构到底是什么？
2. Phase 12.1-B 是否完成了 B1–B6 六项 P0 修订？
3. Q1–Q12 是否逐项闭环？哪些仍未关闭？
4. 当前是否具备进入 Phase 12.2 的条件？

本轮**不**回答：

- Phase 12.2 的具体代码实现；
- 是否批准 PATTERN / `regex` 依赖（用户已明确本轮不引入）；
- 是否删除 `phase11/dashboard` 分支；
- 是否修复 Phase 11 的既有 P3；
- 生产库结构（本轮只覆盖本机 Docker Compose 开发库）。

### 1.2 允许与禁止

| 类别 | 本轮执行情况 |
|---|---|
| 阅读代码、SQL、配置、Git 元数据 | 已执行 |
| 只读数据库查询（`SELECT` / `SHOW` / `information_schema`） | 已执行 |
| 编写/修订 Markdown 报告 | 已执行 |
| 修改 Java / Python / SQL / 配置 / 测试 / 前端 | **0** |
| 执行 DDL / DML | **0** |
| 安装依赖 / 修改依赖文件 | **0** |
| `git add` / `commit` / `push` / `merge` / `rebase` | **0** |
| 创建 / 切换 / 删除分支 | **0** |
| 启动 Phase 12.2 实现 | **0** |

为访问真实开发库，启动了本机已有的 Docker Desktop 与已有容器 `codesentinel-mysql`；容器与数据卷均为项目原有资产，未新建数据库、未写入数据。详见 `Phase12_2_DB_Baseline.md` §1.2。

### 1.3 证据等级

本报告严格区分三类证据：

| 等级 | 含义 | 使用方式 |
|---|---|---|
| **A（本轮实测）** | 本轮直接读取的代码、Git 元数据、数据库输出 | 可作为当前事实 |
| **B（本轮文档推导）** | 基于 A 级证据做出的设计决策 | 标注为“设计决策”，不等于已实现 |
| **C（历史记录/恢复）** | 12.1-A 恢复正文、旧报告、历史状态描述 | 只作追溯，不冒充当前事实 |

---

## 2. 交付物

| # | 文件 | 状态 | 作用 |
|---|---|---|---|
| 1 | `docs/reports/Phase12_1_A_Investigation_Report.md` | **RECONSTRUCTED** | 12.1-A 原始正文逐字恢复 + 来源/hash/复核表/局限 |
| 2 | `docs/reports/Phase12_1_B_Custom_Rules_Architecture_Design.md` | **ACCEPTED REV 3** | Custom Rules 架构设计；B1–B6 修订载体；Q1–Q12 六列矩阵；Q8/Q10 已关闭；用户已验收 |
| 3 | `docs/reports/Phase12_2_DB_Baseline.md` | **FINAL（只读实测）** | 真实开发库基线；`review_task` 迁移依据 |
| 4 | `docs/reports/Phase12_1_Joint_Closeout_Report.md` | **FINAL（本轮结论）** | 本文件；联合收尾与最终判定 |
| 5 | `docs/reports/Phase12_1_Closeout_Report.md` | **SUPERSEDED** | 2026-11-16 旧结论；已加废弃横幅，仅作历史追溯 |

> 旧收尾报告中“12.1-A 缺失”“无真实 DB 基线”“PrContext 鉴权未决策”等结论均已被本轮工作取代。**不得引用旧报告作为当前验收依据。**

文件行数/字节数/SHA-256 的实测值见 §9.2。

---

## 3. Phase 12.1-C：真实数据库基线结果

> 完整内容见 `Phase12_2_DB_Baseline.md`。本节只摘录与 Phase 12.2 直接相关的结论。

### 3.1 环境

| 项 | 实测值 |
|---|---|
| MySQL Server | **8.0.46**（MySQL Community Server - GPL） |
| 容器 | `codesentinel-mysql`，镜像 `mysql:8.0`，状态 `Up (healthy)` |
| 宿主机端口 | `3307`（不是本机无关的 `3306` 实例） |
| 数据库 | `codesentinel` |
| 字符集 / 排序规则 | `utf8mb4` / `utf8mb4_0900_ai_ci`（大小写不敏感） |
| 存储引擎 / 行格式 | InnoDB / Dynamic |
| `sql_mode` | 含 `STRICT_TRANS_TABLES`、`NO_ZERO_DATE`、`ONLY_FULL_GROUP_BY` |
| 采集时间 | 2026-11-17 19:37–19:42（+08:00） |
| 采集方式 | 仅 `SELECT` / `SHOW` / `information_schema`；DDL 0、DML 0 |

### 3.2 表清单

实际存在 **5 张表**：

| 表 | 精确行数 | 说明 |
|---|---:|---|
| `review_task` | 8 | 任务主表；无身份唯一键 |
| `review_report` | 0 | 一任务一报告（`task_id` 唯一） |
| `review_finding` | 0 | Finding 明细 |
| `review_comment` | 0 | GitHub Inline Comment 记录 |
| `review_result_delivery` | 3 | 结果接收/发布幂等记录 |

**不存在**的表（对 Phase 12 关键）：

```text
rule_definition / rule_set / rule_set_item / rule_repository_binding
rule_snapshot / rule_snapshot_item / review_rule_execution
github_installation / repository / pull_request
```

`information_schema.TABLES WHERE TABLE_NAME LIKE 'rule%'` 返回空集。**Phase 12 的全部规则对象都是新增，不是改现有对象。**

### 3.3 五张表的关键结构

| 表 | 列数 | 主键/唯一键 | 与 Phase 12 相关的关键点 |
|---|---:|---|---|
| `review_task` | 10 | PK `id`；**无唯一身份键** | `commit_sha varchar(40)`；`status varchar(20)` 无 CHECK；无 `repository_id`；无规则列 |
| `review_report` | 11 | PK `id`；UNIQUE `task_id` | `commit_sha char(40)`；无 `rule_snapshot_id` / `rule_execution_status` / 规则计数列 |
| `review_finding` | 16 | PK `id`；UNIQUE `(report_id, ordinal)` | `rule_id varchar(255)` 自由文本；**无 `rule_source` / `rule_version`** |
| `review_comment` | 8 | PK `id`；UNIQUE `(report_id, finding_ordinal)`、`(github_comment_id)` | 无规则列 |
| `review_result_delivery` | 9 | PK `id`；UNIQUE `(task_id, commit_sha)` | `findings_json longtext`；`received_at/published_at` 为 `datetime`（0 位小数）；**无 `rule_execution_json`** |

### 3.4 索引、约束与外键

全部索引 **10 个**（5 个主键 + 5 个唯一键），全部约束 **10 个**（5 PRIMARY + 5 UNIQUE）。

`information_schema.REFERENTIAL_CONSTRAINTS` 返回**空集**：整个数据库**没有任何物理外键**。现有约定是“逻辑关联 + 应用层校验 + 唯一键防重”；Phase 12 新增表继续遵守，不单独引入外键。

### 3.5 Entity / 仓库 SQL / 真实 DB 三方对比

| 对象 | 结论 |
|---|---|
| `review_task` | Entity 与 DB 列/类型一致；**仓库缺 DDL 文件** |
| `review_report` | 列与约束一致；`commit_sha` Entity 未声明 `CHAR(40)`（低风险） |
| `review_finding` | 一致 |
| `review_comment` | 一致 |
| `review_result_delivery` | 列一致；时间精度 Entity 默认 `datetime(6)` vs DB `datetime`（低风险） |

差异清单（D1–D10）：

| # | 差异 | 严重度 | 处理 |
|---|---|---|---|
| D1 | `review_report.commit_sha`：DB `char(40)`，Entity 仅 `length=40` | 低 | 不改 DB；非 12.2 必需 |
| D2 | `review_result_delivery.commit_sha` 同上 | 低 | 同上 |
| D3 | delivery 时间列 DB `datetime`，Entity 默认 `datetime(6)` | 低 | 不改 DB；文档标注 |
| D4 | `review_task` 无 DDL 文件 | 中 | 12.2 补只读基线 `db/review_task.sql` |
| D5 | `review_task` 无身份唯一键 | **高** | 12.2 增加 `uk_review_task_identity` |
| D6 | `review_finding` 无 `rule_source/rule_version` | 中 | 12.2/12.4 增加可空列 |
| D7 | `review_result_delivery` 无 `rule_execution_json` | 中 | 12.4 增加可空列 |
| D8 | 全库无物理外键 | 设计约定 | 保持 |
| D9 | `review_task.status` 无 DB 约束 | 低 | 保持；状态由 Java 枚举保证 |
| D10 | 无 `repository` 表 | 设计前置 | 12.2 新增最小表 |

> D1–D3 是“类型声明层面的不完全一致”，不是列缺失或错位。当前未启用 Hibernate 自动 DDL/校验，不影响运行；**不应在 Phase 12 顺手修改既有列类型**。

### 3.6 迁移建议（本轮只设计，未执行）

1. **`review_task` 身份唯一键**（12.2 前置）

   ```sql
   ALTER TABLE review_task
       ADD UNIQUE KEY uk_review_task_identity (owner, repo, pr_number, commit_sha);
   ```

   - 执行前必须先跑重复检查：`GROUP BY owner, repo, pr_number, commit_sha HAVING COUNT(*) > 1`；
   - **本轮未执行该检查**，因此不能断言当前 8 行数据无重复；
   - 加键后 `createTask` 必须捕获 `DuplicateKeyException` 并重读已有任务。

2. **事务性 Outbox**（12.2 实现）

   ```text
   同一事务：INSERT review_task
            + rule_snapshot (+ items)（规则启用时）
            + review_task_outbox (status = PENDING)
   COMMIT → relay 领取 → Redis publish → PUBLISHED
   ```

   - 回滚 → 无 outbox 行 → 不会产生有效 Redis 消息；
   - Redis 故障 → task/snapshot/outbox 保留，`attempts+1`、`last_error` 记录，可重试；
   - **明确拒绝 `afterCommit`-only**：提交后崩溃/Redis 不可用仍会丢消息。

3. **规则表与快照表**（12.3/12.4）

   ```text
   repository / rule_definition / rule_set / rule_set_item
   rule_repository_binding / rule_snapshot / rule_snapshot_item
   review_rule_execution / review_task_outbox
   ```

   全部 `ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci`；不建物理外键；快照按 `task_id` 唯一且只插入。

4. **既有表扩展**（12.2/12.4）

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
       ADD COLUMN rules_excluded_count   INT         NOT NULL DEFAULT 0;

   ALTER TABLE review_result_delivery
       ADD COLUMN rule_execution_json LONGTEXT NULL;
   ```

   全部可空或带默认值；`rules_failed_count` 与 `rules_excluded_count` 必须分开，预算排除不得计入执行失败。

### 3.7 数据库基线的限制

| # | 限制 |
|---|---|
| U1 | 只覆盖本机 Docker Compose 开发库，**不能外推到生产/预发** |
| U2 | `review_task` 建表来源未知（仓库无 DDL，创建时间 2026-10-06） |
| U3 | 无 Flyway/Liquibase/schema history，无法判断历史列是否被删改 |
| U4 | `SHOW INDEX` 的 `Cardinality` 是估算值，报告只用索引定义 |
| U5 | 只统计行数，未读取业务行；**未执行重复身份检查** |
| U6 | 权限/账号/复制/备份未检查 |
| U7 | 未验证数据卷的备份/恢复策略 |
| U8 | 服务端 8.0.46 与客户端 8.0.44 存在版本差；不影响结构结论 |
| U9 | 未执行 `EXPLAIN`，不评估查询计划 |
| U10 | 未检查触发器/存储过程/事件，标记为 UNKNOWN |

---

## 4. Phase 12.1-B 修订摘要（REV 2 → REV 3）

### 4.1 基线更新

| 项 | 旧稿 | REV 2 / REV 3 |
|---|---|---|
| 代码基线 | `phase11/dashboard @ 57289fa` | **`main @ 8d984fb`**（PR #9 已合并） |
| 12.1-A 输入 | 无（或不可追溯） | `Phase12_1_A_Investigation_Report.md`（**RECONSTRUCTED**） |
| 数据库结构 | 无真实基线 | `Phase12_2_DB_Baseline.md`（MySQL 8.0.46 实测） |
| 文档状态 | DRAFT | **ACCEPTED REV 3（Q8/Q10 已关闭；用户已验收整份设计）** |

“Phase 11 尚未合并、12.2 不得开始”的旧结论已失效；**12.2 已具备准入**，Q8/Q10 已关闭且整份设计已验收；开工前仍须执行 `review_task` 重复身份检查。

### 4.2 B1–B6 修订内容

| 编号 | 修订 | 设计位置 |
|---|---|---|
| B1 | 12.1-A 从会话逐字恢复，标记 RECONSTRUCTED，附来源/hash/29 条复核 | 报告 §1–§4；设计 §0.2 |
| B2 | Q1–Q12 六列决策矩阵 + 逐项实施阶段/验收标准；Q8/Q10 已关闭 | 设计 §23 |
| B3 | `review_task` 迁移完全基于真实 DB 基线；唯一键前置检查 SQL | 设计 §12.3/§12.3.1 |
| B4 | PrContext **fail-closed**：Java 控制器 + 启动校验；Python 强制令牌；固定部署顺序 | 设计 §11.4 |
| B5 | task + snapshot + Outbox **同事务**；提交后 relay；对比并拒绝 afterCommit-only | 设计 §8.7/§9.3/§12.2 |
| B6 | 一任务一快照；重试/重复消息/Redis 重投复用；缺失不重解析、显式 DEGRADED | 设计 §8.1/§8.6/§8.8 |

### 4.3 预算语义（整条规则粒度）

| 规则 | 内容 |
|---|---|
| 单位 | **整条规则**：要么完整进入执行集合，要么整体排除 |
| 禁止 | 截断 `instruction` / `description` / `title` 的任何字符 |
| 顺序 | 完全确定：`priority ASC, rule_set_id ASC, item.position ASC, item.id ASC` |
| 记录 | 每个排除项记录 `rule_key` / `rule_version` / `source_rule_set_id` / `reason` |
| 状态 | 预算排除 = `BUDGET_EXCLUDED`；**不得**写成执行 `FAILED` |
| 计数 | `rules_failed_count` 与 `rules_excluded_count` 分开；报告分别展示 |
| 降级 | 存在预算排除 → 快照 DEGRADED / review DEGRADED，但任务不置 FAILED |

四类状态严格区分：解析失败 `INVALID_RULE`、优先级遮蔽 `SHADOWED`、预算排除 `BUDGET_EXCLUDED`、执行失败 `FAILED`。

### 4.4 PATTERN / 正则

| 项 | 决策 |
|---|---|
| Phase 12.5 规则类型 | **只实现 PROMPT** |
| PATTERN | **本轮不实现**，推迟到后续阶段 |
| `regex` 依赖 | **不引入**，不修改 `requirements.txt` |
| 用户可配置正则 | **不执行** |
| 未来条件 | 单独批准 + 超时/资源保护 + ReDoS 评估 + 关闭开关 |

`matcher.py` 不存在于 Phase 12.5；`pattern` 列保留但永远为 `NULL`；快照中若出现 PATTERN 或非空 `pattern`，整份快照按 `INVALID_SNAPSHOT` 处理。设计中同时评估了字面量匹配作为未来低风险替代，但**本轮同样不实现**。

### 4.5 快照与 Outbox

**快照：**

- 规则功能启用时，`createTask` 在同一事务内写 task + snapshot；
- 一个 `taskId` **恰好一份**快照（`uk_rule_snapshot_task`）；
- 快照 append-only，内容不可 UPDATE；
- 重试、重复消息、Redis 重投、PrContext 多次请求都复用同一份；
- 缺失/损坏 → `snapshot_missing` / `INVALID_SNAPSHOT` + DEGRADED，**绝不重新解析**；
- `payload_json` 为权威内容，`rule_snapshot_item` 为可查询投影。

**投递：**

| 方案 | 回滚不产生消息 | 提交后不丢消息 | 进程崩溃恢复 | 结论 |
|---|---|---|---|---|
| 事务内 publish（现状） | ❌ | ❌ | ❌ | 不可接受 |
| `afterCommit` 回调 | ✅ | ❌ | ❌ | 不满足可靠性 |
| **Outbox + relay** | ✅ | ✅ | ✅ | **采用** |

`review_task_outbox` 状态 `PENDING / PUBLISHING / PUBLISHED`；relay 通过条件更新领取；失败保留行并记录 `attempts` / `last_error`；不删除 outbox 行。

### 4.6 PrContext 鉴权（fail-closed，固定要求）

| 场景 | 行为 |
|---|---|
| 令牌缺失 / 空白 / 错误 | **401**；响应不含源码、规则、任务详情 |
| 服务端令牌未配置 | **拒绝启动**（`IllegalStateException`，不输出令牌值） |
| 鉴权失败 | 不得降级为“无规则继续” |
| Python 客户端 | 每次请求必须发送 `X-Internal-Token`；无令牌即启动失败 |
| 401 后 | 不得重试无令牌请求，也不得当作“无规则” |

**部署顺序：** 配置两侧令牌 → 先部署 Python（开始发送令牌）→ 再部署 Java（强制校验）→ 验证 401/200 → 最后才开启 `REVIEW_RULES_ENABLED=true`。**不支持 Java 先升级、Python 后升级。**

### 4.7 执行状态与 Finding 来源

- Python 从可信快照归因 `rule_source` / `rule_version` / `severity`，不读取模型自述；
- Java 收到结果后按 `(taskId, rule_key, rule_version)` 回查快照，复核 CUSTOM Finding 的严重度；
- `AI` / `STATIC` 的 `rule_id` 若命中快照键，拒绝（防止伪装成 AI 绕过统计）；
- 执行状态**不是 best-effort**：`review_report` 与 `review_rule_execution` 写入失败 → 整个结果事务回滚 → 5xx → Python 重试；
- `review_result_delivery.rule_execution_json` 先于发布写入，作为重放依据。

### 4.8 保留与未改变

- TEAM 级规则关闭，只支持 GLOBAL / PROJECT；
- Java 是唯一规则解析权威；Python 只消费 `EffectiveRuleSet` / 快照；
- 不读取仓库内规则文件、Semgrep 配置、脚本或插件；
- 无规则时 Prompt 字节不变，静态分析 `rule_id` 不变；
- 不新增结果状态（仍只有 `COMPLETED` / `DEGRADED`）；
- 不引入 Spring Security / RBAC / 多租户 / Milvus / RAG；
- 不重构无关模块。

### 4.9 Q8/Q10 决策落地（REV 3）

| Q | 决策 | 落地要点 |
|---|---|---|
| Q8 | **`IMMEDIATE_ACTIVATION`** | 规则集保存成功后立即生效；新任务下一次解析使用最新成员；已创建任务继续使用原快照；重试/重复消息/Redis 重投复用原快照；不提供草稿、发布审批、发布版本管理、`/publish` 或 `effective_revision`；保留规则版本、`rule_set.revision` 与快照审计 |
| Q10 | **`OUT_OF_SCOPE`** | Phase 12.7 不开发只读规则页面；不增加相关前端 API 与测试；后续确有需要再单独规划 |

Q8/Q10 的关闭本身**不等于**整份设计已验收；用户已于 2026-11-17 单独验收整份 REV 3 设计，两项条件均已满足。

---

## 5. P0 闭环（B1–B6）

### 5.1 总表

| 编号 | 要求 | 交付证据 | 结果 | 残留 |
|---|---|---|---|---|
| B1 | 12.1-A 可追溯，或明确 RECONSTRUCTED | `Phase12_1_A_Investigation_Report.md` | **PASS** | 不是原始落盘文件 |
| B2 | Q1–Q12 逐项闭环 | 设计 §23 六列矩阵 + §23.2 阶段/验收 | **PASS（12 CLOSED / 0 OPEN）** | 整份设计已验收 |
| B3 | `review_task` 迁移基于真实 DB 基线 | `Phase12_2_DB_Baseline.md`；设计 §12.3 | **PASS** | 唯一键前置检查未执行 |
| B4 | PrContext fail-closed | 设计 §11.4（Java/Python/部署顺序/兼容性） | **PASS** | 实现属 12.2 |
| B5 | task+snapshot 同事务；提交后发布；Outbox | 设计 §8.7/§9.3/§12.2 | **PASS** | relay 实现属 12.2 |
| B6 | 一任务一快照；重试复用；缺失不重解析 | 设计 §8.1/§8.6/§8.8；不变量 I8/I11/I12 | **PASS** | 快照表未建 |

### 5.2 B1 — 12.1-A 恢复

**要求：** 从可靠证据恢复 12.1-A；若只能重建，必须明确 `RECONSTRUCTED`，说明来源与局限；不得伪造。

**执行：**

- 全分支检索未找到 12.1-A 文件；
- 从 OpenCode 会话 `ses_e20a65f72ffe0Vb1Vsk2z1RLU9` / 消息 `msg_1df5cc2240017PAkNJ20J2iiN2` 逐字恢复；
- 原始正文 **16,597 字符**（UTF-8 25,630 字节），SHA-256 `19684ef85e06684907479dbeaf41b7ede264291a4794a0a1e88b1071f7c9ef07`；
- 报告包含恢复来源、完整性说明、29 条原始结论复核表、原始 10 个待决事项到 Q1–Q12 的映射。

**结果：** PASS（以 RECONSTRUCTED 形式交付）。
**残留：** 原始落盘文件仍不存在；引用时必须带 `RECONSTRUCTED` 标记。W-1 状态为 MITIGATED，不是“已找到原件”。

### 5.3 B2 — Q1–Q12 闭环

**要求：** 逐项给出原问题、证据、决策、理由、实施阶段、验收标准；未确认项保持 OPEN。

**执行：**

- 设计 §23.1 为六列矩阵：`Q编号 | 原问题 | 证据 | 决策 | 理由 | 状态`；
- §23.2 为实施阶段与验收标准；
- Q8 已按用户决策关闭为 `IMMEDIATE_ACTIVATION`；Q10 已关闭为 `OUT_OF_SCOPE`；
- Q1–Q12 全部 **CLOSED**；用户随后于 2026-11-17 验收整份 REV 3 设计，未把“Q8/Q10 已决策”单独等同于整份验收。

**结果：** PASS（12 CLOSED / 0 OPEN）。

### 5.4 B3 — 基于真实 DB 基线的迁移设计

**要求：** `review_task` 迁移设计必须基于真实数据库，不得凭 Entity 推断。

**执行：**

- 真实 DDL 已取得：10 列、仅 PK、无身份唯一键、`commit_sha varchar(40)`、`AUTO_INCREMENT=9`；
- 设计 §12.3 的唯一键迁移与 §12.3.1 的前置检查 SQL 与 DB 基线一致；
- 明确不修改既有列类型（D1–D3 保持现状）；
- 明确 `review_task` 不加 `repository_id`，只加身份唯一键。

**结果：** PASS。
**残留：** 重复身份检查未执行；生产库结构未知；`db/review_task.sql` 尚未创建（属 12.2）。

### 5.5 B4 — PrContext fail-closed

**要求：** 令牌缺失/空白/错误一律拒绝；服务端未配置拒绝启动/请求；鉴权失败绝不返回规则；给出 Java + Python 实现、部署顺序、兼容性。

**执行：** 见设计 §11.4。关键点：

1. Java 控制器用 `InternalTokenMatcher` 校验，失败 401；
2. 新增 `PrContextTokenConfigurationValidator`，blank 即启动失败；
3. Python `Settings` 校验 `JAVA_SERVICE_INTERNAL_TOKEN` 非空；`PrContextClient` 始终发送；
4. 固定部署顺序：配置 → Python → Java → 验证 → 开启规则；
5. 明确这是有意的破坏性安全修复，不保留“未配置就开放”开关；
6. 明确不支持“Java 先升级、Python 后升级”。

**结果：** PASS（设计层面）。实现与测试属 12.2。

### 5.6 B5 — 任务原子性与可靠投递

**要求：** task + snapshot 同事务；提交后才发布；回滚不产生有效消息；Redis 失败保留 task/snapshot；重投复用快照；对比 afterCommit 与 Outbox 并选定一个。

**执行：**

- 现状确认：`ReviewTaskService.createTask` 第 40 行 `producer.publish(saved)` 仍在 `@Transactional` 内；
- 设计 §8.7 给出对比表，明确拒绝 `afterCommit`-only，选定 **事务性 Outbox + relay**；
- 事务语义：任一步失败 → 全部回滚；relay 未运行 → PENDING 可补发；Redis 故障 → 保留并记录；发布成功但标记失败 → 消费端按 `(task_id, commit_sha)` 幂等；
- 重复 Webhook → 身份唯一键阻止第二行，重复路径复用已有 task/snapshot/outbox；
- 测试项 21–23 覆盖回滚、Redis 失败、并发 Webhook。

**结果：** PASS（设计层面）。实现属 12.2。

### 5.7 B6 — 快照不可变与重试复用

**要求：** 一个 `taskId` 一份不可变快照；重试复用；缺失不得静默重解析；必须记录显式错误并进入可观察失败/降级；重试不得改变规则集合；并发/重复消息/Redis 重投幂等。

**执行：**

- `uk_rule_snapshot_task(task_id)` 保证一任务一快照；
- 快照 append-only；`payload_json` 全量内容；`snapshot_hash` 可重算；
- 缺失路径矩阵：功能关闭 → 合法无快照；功能开启但任务早于功能 → `snapshot_missing` + DEGRADED；快照行丢失 → 同上并写 ERROR；hash 不符/解析失败 → `INVALID_SNAPSHOT` + DEGRADED；
- 明确禁止 Python 回查规则解析接口、禁止 Java 重试时重建快照；
- `review_rule_execution` 以 `(task_id, rule_key, rule_version)` 唯一键幂等；
- 测试项 18–20、23 覆盖唯一性、重试复用、缺失、并发。

**结果：** PASS（设计层面）。实现属 12.4。

---

## 6. Q1–Q12 状态

> 完整六列矩阵（原问题 / 证据 / 决策 / 理由 / 状态）见 `Phase12_1_B_Custom_Rules_Architecture_Design.md` §23.1；实施阶段与验收标准见 §23.2。下表为状态汇总。

| Q | 原问题（摘要） | 状态 | 决策摘要 | 实施阶段 |
|---|---|---|---|---|
| Q1 | 是否引入最小 `repository` 表？ | **CLOSED** | 引入；不改 `review_task` 列；不建外键 | 12.2 |
| Q2 | 规则是否经 PrContext 下发？ | **CLOSED** | 是；Redis 消息保持 5 字段 | 12.2/12.4 |
| Q3 | PrContext 是否 fail-closed 鉴权？ | **CLOSED** | 是；缺失/空白/错误 401；未配置拒绝启动 | 12.2 |
| Q4 | 是否引入 `regex` 实现 PATTERN？ | **CLOSED** | 不引入；12.5 只做 PROMPT；PATTERN 延后 | 12.5 |
| Q5 | CUSTOM severity 是否以规则为准？ | **CLOSED** | 是；Python 归因 + Java 按快照复核 | 12.4/12.5 |
| Q6 | 规则失败是否映射 DEGRADED？ | **CLOSED** | 是；失败与预算排除分开计数；不新增 FAILED 映射 | 12.4/12.5 |
| Q7 | 是否创建 0 规则任务快照？ | **CLOSED** | 规则开启时创建（`rule_count=0`）；关闭时不创建 | 12.4 |
| Q8 | 规则集编辑是否立即生效？ | **CLOSED** | **IMMEDIATE_ACTIVATION**：保存后新任务立即使用最新规则；已创建任务用原快照；重试复用原快照；不做草稿/发布审批/发布版本管理 | 12.3 |
| Q9 | 是否补交 12.1-A 报告？ | **CLOSED** | 已交付 RECONSTRUCTED 版本 | 12.1（已完成） |
| Q10 | 是否做只读规则页？ | **CLOSED** | **OUT_OF_SCOPE**：Phase 12.7 不做；不增加相关前端 API 与测试；后续另行规划 | Phase 12 不做 / 12.7 文档 |
| Q11 | 是否接受服务级共享令牌？ | **CLOSED** | 接受内部令牌；明确不是 RBAC/用户授权 | 12.2/12.3 |
| Q12 | 是否补 `review_task` DDL 基线？ | **CLOSED** | 已交付真实 DB 基线；12.2 补 `db/review_task.sql` | 12.1/12.2 |

**统计：12 CLOSED / 0 OPEN。**

**决策关闭后的验收规则：**

1. Q8：12.3 按 `IMMEDIATE_ACTIVATION` 实现；不得引入草稿、发布审批、发布版本管理或 `effective_revision`；
2. Q10：Phase 12.7 不开发规则页面；不得因缺少该页面判定 Phase 12 不完整；
3. Q1–Q12 全部 CLOSED，但 Phase 12.1 最终判定仍需用户验收整份设计；
4. 不得把“Q8/Q10 已决策”写成“整份设计已验收”。

---

## 7. 未关闭问题与风险

### 7.1 剩余阻塞项

| # | 问题 | 影响 | 解除条件 |
|---|---|---|---|
| — | **无** | — | — |

**已解决（不再阻塞）：**

- O1：用户已于 2026-11-17 验收 12.1-B REV 3 整份设计；
- Q8 已关闭为 `IMMEDIATE_ACTIVATION`；
- Q10 已关闭为 `OUT_OF_SCOPE`。

### 7.2 已披露但非阻塞

| # | 问题 | 现状 | 影响 |
|---|---|---|---|
| N1 | `review_task` 身份唯一键前置检查未执行 | 只定义了 SQL，未运行 | 迁移前必须执行；当前不能断言无重复 |
| N2 | `db/review_task.sql` 不存在 | 真实 DDL 只存在于报告 | 12.2 补只读基线 |
| N3 | 规则表 DDL 未在测试库执行 | 仅设计 | 12.2/12.3 用 Testcontainers 验证 |
| N4 | 生产库结构未知 | 只测开发库 | 生产迁移需单独评估 |
| N5 | 无 CI，回归靠人工 | 记录基线 | 后续单独立项 |
| N6 | `phase11/dashboard` 分支未删除 | 本地/远程仍为 `57289fa` | 按流程应合并后清理；需用户决定 |
| N7 | `docs/DEVELOPMENT_STATUS.md` 有未提交修改 | 用户工作区改动 | 本轮未触碰、未提交 |
| N8 | Entity/DB 类型漂移 D1–D3 | 低风险，既有行为 | 不在 Phase 12 顺手修改 |
| N9 | Outbox relay 运维监控未实现 | 设计有 `attempts`/`last_error`/告警阈值 | 12.2 需补运维手册 |
| N10 | PrContext 鉴权是破坏性变更 | 本地联调必须配置令牌 | 部署顺序已固定；需演练 |
| N11 | PATTERN 能力缺失 | 本轮只做 PROMPT | 未来单独提案 |
| N12 | 12.1-A 为 RECONSTRUCTED | 非原始落盘文件 | 引用时标注；不影响设计事实 |

### 7.3 风险登记（摘要）

| # | 风险 | 缓解 |
|---|---|---|
| R1 | Prompt Injection 导致漏检 | user 通道 + 边界 + 清洗 + 行为测试 |
| R2 | 接入错误的图 | 设计锁定 `ReviewWorkflow`；E2E 断言生产路由 |
| R3 | 规则误报直接进 PR | LLM 产出 Finding + Guard；PATTERN 延后 |
| R4 | 无规则时行为回归 | 字节级 Prompt 测试；字段可空 |
| R5 | Token 成本上升 | 8000 字符 + 15% 预算 + 整条规则排除 |
| R6 | 手工 DDL 环境漂移 | 独立 SQL + 部署顺序 + Testcontainers |
| R7 | 快照缺失被静默重解析 | 禁止回查；`snapshot_missing` + DEGRADED |
| R8 | Outbox relay 长期停滞 | attempts/last_error + 告警 + 运维手册 |
| R9 | 部署顺序错误导致 401 | 固定顺序 + 上线检查表 |
| R10 | 预算排除被误读为执行失败 | 独立状态 + 分离计数 + 报告文案 |
| R11 | 并发 Webhook 重复任务 | 身份唯一键 + 捕获重复键重读 + IT |
| R12 | 执行记录丢失 | 结果事务内写入；失败回滚；delivery JSON 可重放 |

完整风险表见设计 §21（R1–R23）。

---

## 8. Phase 12.2 准入 / 退出条件

### 8.1 准入条件（10 项，本轮判定依据）

| 编号 | 条件 | 判定 | 证据 |
|---|---|---|---|
| **E1** | 12.1-A 存在可追溯交付物，且明确 RECONSTRUCTED，含来源/hash/局限 | **PASS** | `Phase12_1_A_Investigation_Report.md` |
| **E2** | 12.1-B 为 REV 3，基线 `main @ 8d984fb`，含 B1–B6 修订与 Q8/Q10 决策 | **PASS** | 设计文件头 + §0 + §5.5/§5.6 + §23 + 附录 E |
| **E3** | 真实 DB 基线报告存在，覆盖 5 表 + 索引/约束 + 三方对比 + 迁移建议 + 未知 | **PASS** | `Phase12_2_DB_Baseline.md` §2–§9 |
| **E4** | B1 关闭：12.1-A 恢复或 RECONSTRUCTED | **PASS** | 本报告 §5.2 |
| **E5** | B2 关闭：Q1–Q12 六列矩阵 + 逐项阶段/验收 | **PASS** | 设计 §23 |
| **E6** | B3 关闭：`review_task` 迁移基于真实 DB；前置检查 SQL 已定义 | **PASS** | 设计 §12.3.1；DB 报告 §7.1 |
| **E7** | B4 关闭：PrContext fail-closed，Java+Python+部署顺序+兼容性 | **PASS** | 设计 §11.4 |
| **E8** | B5 关闭：task+snapshot 同事务；Outbox 选定；失败语义完整 | **PASS** | 设计 §8.7/§9.3/§12.2 |
| **E9** | B6 关闭：一任务一快照；重试复用；缺失不重解析；幂等 | **PASS** | 设计 §8.1/§8.6/§8.8 |
| **E10** | 用户验收 12.1-B REV 3，且 Q1–Q12 无 OPEN | **PASS** | 用户已于 2026-11-17 明确接受 REV 3；Q8/Q10 已关闭，Q1–Q12 无 OPEN |

**结果：10 PASS / 0 FAIL → 满足全部准入条件。**

### 8.2 Phase 12.2 自身完成标准（未来验收）

| # | 标准 |
|---|---|
| 1 | `review_task` 身份唯一键创建成功；并发 Webhook 只产生一行 task |
| 2 | 同身份重复请求复用已有 task/snapshot/outbox，不重复建任务 |
| 3 | 事务回滚后不存在有效 Redis 消息 |
| 4 | Redis 不可用时 task/snapshot/outbox 保留，`attempts+1`，可重试 |
| 5 | `review_task_outbox` relay 可领取、发布、标记 `PUBLISHED` |
| 6 | `repository` 表与 resolver 并发冲突重读测试通过 |
| 7 | PrContext 无令牌/空白/错误 → 401；启动令牌缺失 → 启动失败 |
| 8 | 401 响应不包含源码、规则、任务详情 |
| 9 | `db/review_task.sql` 与真实结构一致；`db/custom_rules.sql` / `alter` 在测试库执行成功 |
| 10 | 旧功能回归：现有测试通过；无规则行为不变 |

---

## 9. 必做检查与实测结果

### 9.1 检查方法

| 检查 | 方法 |
|---|---|
| 文档完整性 | 文件存在性 + 必需章节关键词 |
| Q1–Q12 覆盖 | 在设计中统计 `| Qn |` 出现次数 |
| P0 覆盖 | 统计 B1–B6 标记与对应章节 |
| DB 报告/设计一致性 | 交叉检查关键表名、索引名、状态值、排序规则、预算状态 |
| Git 工作区 | `git status --porcelain=v1`、`git status -sb`、`git rev-parse HEAD/origin/main`、`git diff --cached` |
| 敏感信息 | 正则扫描密码/连接串/Token/私钥/常见密钥前缀 |

### 9.2 实测结果（REV 2 时点，历史）

> 校验时点：**2026-11-17 20:05:30 +08:00**（最终校验脚本输出，见 §11 证据索引）。
> 以下结果来自 REV 2 时点的实际命令输出，不是推断。
> REV 3 仅修订 Q8/Q10 相关文档；C1–C15 的完整校验未重新运行，B 文件的字节数/SHA-256 已变化，作为非阻断元数据待补算（行数已复核为 2,974）。

| # | 检查 | 结果 | 证据 |
|---|---|---|---|
| C1 | 4 份交付物全部存在 | **PASS** | A/B/DB/Joint 均存在 |
| C2 | 12.1-A 含 RECONSTRUCTED / 来源 / SHA-256 / 复核表 | **PASS** | 关键词与章节存在 |
| C3 | 12.1-B 含 B1–B6 标记 | **PASS** | B1=3、B2=2、B3=2、B4=5、B5=4、B6=4 |
| C4 | Q1–Q12 每项至少出现 2 次 | **PASS** | Q1–Q12 均为 2 |
| C5 | DB 报告覆盖 5 表 DDL、索引、约束、三方对比、迁移建议、未知 | **PASS** | §4–§9 |
| C6 | DB/设计一致性：`uk_review_task_identity` | **PASS** | 两份文件均存在 |
| C7 | DB/设计一致性：`review_task_outbox` | **PASS** | 两份文件均存在 |
| C8 | DB/设计一致性：`PENDING / PUBLISHING / PUBLISHED` | **PASS** | 两份文件均存在 |
| C9 | DB/设计一致性：`rules_excluded_count` | **PASS** | 两份文件均存在 |
| C10 | DB/设计一致性：`utf8mb4_0900_ai_ci` | **PASS** | 两份文件均存在 |
| C11 | DB/设计一致性：`BUDGET_EXCLUDED` | **PASS** | 两份文件均存在 |
| C12 | Git：`main` 与 `origin/main` 同步 | **PASS** | 均为 `8d984fb…` |
| C13 | Git：无暂存变更 | **PASS** | `git diff --cached` 为空 |
| C14 | Git：无本轮业务代码改动 | **PASS** | 工作区只有 `M docs/DEVELOPMENT_STATUS.md`（用户改动）+ 未跟踪报告 |
| C15 | 敏感信息扫描 | **PASS** | 5 份报告（含旧收尾报告）均 CLEAN |

**文件元数据（校验时点）：**

| 文件 | 行数 | 字节数 | SHA-256 |
|---|---:|---:|---|
| `Phase12_1_A_Investigation_Report.md` | 708 | 39,065 | `DB8654F4D9970B5F4450E1AD8857F4B9EBB072B89815ED9FAB414809206B41C7` |
| `Phase12_1_B_Custom_Rules_Architecture_Design.md` | 2,974 | — | 已修改；字节数/SHA-256 作为非阻断元数据待补算（REV 2 时为 2,944 行 / 142,065 bytes / `C8EF8695…`） |
| `Phase12_2_DB_Baseline.md` | 605 | 26,867 | `568C288EED251604EDFD50F4E3CA76AD6A3B4BCBE91F1C04FD9286DA669355EB` |
| `Phase12_1_Joint_Closeout_Report.md` | 本文件 | — | 不记录自身 hash（自引用会随文字更新变化） |

> 上述 hash 为 REV 2 时点值；`Phase12_1_B_Custom_Rules_Architecture_Design.md` 已在 REV 3 修改，行数已复核为 2,974，字节数与 SHA-256 作为非阻断元数据待补算。`Phase12_1_Closeout_Report.md`（SUPERSEDED）未纳入交付物 hash 表。

### 9.3 未通过/需说明项

| 项 | 说明 |
|---|---|
| E10 | **PASS**（用户已于 2026-11-17 验收 REV 3；Q8/Q10 已关闭，Q1–Q12 无 OPEN）。原唯一阻塞项已解除。 |
| C14 备注 | `M docs/DEVELOPMENT_STATUS.md` 是本轮开始前已存在的用户改动，本轮未修改、未暂存、未提交。 |
| 未跟踪报告 | Phase 10/12 报告均为未跟踪文件；本轮未 `git add`，符合“只读 + 只写文档”约束。 |
| `phase11/dashboard` | 本地/远程仍存在且指向 `57289fa`；按流程应在合并后删除，但本轮禁止删除分支。 |
| 前置检查 | `review_task` 重复身份检查未执行；不能把“8 行”当成“无重复”。 |
| 生产库 | 未连接、未验证；不能把开发库结构外推到生产。 |

### 9.4 最终校验输出（REV 2 时点，历史）

> 校验时点：**2026-11-17 20:05:30 +08:00**
> 完整输出：`<TEMP>/opencode/p12db/joint_final_checks.txt`
> 注意：以下输出记录的是 REV 2 时点的状态；其中 `Q8 / Q10 : 均存在且标记 OPEN` 已被 REV 3 的 Q8/Q10 决策取代。

```text
==== GIT ====
branch      : ## main...origin/main
HEAD        : 8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2
origin/main : 8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2
staged      : （空）
worktree    : M docs/DEVELOPMENT_STATUS.md（用户既有改动）
              ?? 13 个未跟踪报告（含本报告）

==== Q COUNTS ====
Q1..Q12    : 全部 = 2

==== P0 MARKERS ====
B1=3  B2=2  B3=2  B4=5  B5=4  B6=4

==== CONSISTENCY (DESIGN vs DB) ====
uk_review_task_identity             PASS
review_task_outbox                  PASS
PENDING / PUBLISHING / PUBLISHED    PASS
rules_excluded_count                PASS
utf8mb4_0900_ai_ci                  PASS
BUDGET_EXCLUDED                     PASS
rule_snapshot                       PASS
review_rule_execution               PASS
（8/8 PASS）

==== JOINT REPORT ====
H2 headings : 12
E gates     : 10
Q8 / Q10    : 均存在且标记 OPEN

==== SECRET SCAN ====
模式扫描（password / 连接串 / Token / 私钥 / 常见密钥前缀）
  A / B / DB / Joint / Old Closeout : CLEAN（5/5）
.env / agent/.env 实际值比对
  载入值数量 : 4
  A / B / DB / Joint / Old Closeout : CLEAN（5/5）

==== FILE HASH ====
A    : 708 lines / 39,065 bytes
B    : 2,944 lines / 142,065 bytes
DB   : 605 lines / 26,867 bytes
Joint: 不记录自身行数/字节/hash（自引用会随文字更新变化）
```

**结论：** C1–C15 在 REV 2 时点全部 PASS；E10 原为用户验收缺失，现已随 2026-11-17 验收 REV 3 转为 PASS。C1–C15 未在 REV 3 后完整重跑，属非阻断的文档元数据补算项。

---

## 10. 最终判定

### 10.1 判定

> **PASS。**

依据：

1. E1–E9 通过，**E10 已转为 PASS**；
2. Q8、Q10 已按用户决策关闭，Q1–Q12 无 OPEN；
3. Phase 12.1-B 已定稿为 `ACCEPTED REV 3`，整份设计已获用户验收；
4. 满足“全部 10 项准入条件”，Phase 12.2 具备准入；开工前仍须执行 `review_task` 重复身份检查。

### 10.2 后续步骤

1. **Phase 12.2 可开始实施**，但迁移前必须执行 `review_task` 重复身份检查；
2. 设计文档字节数 / SHA-256 作为非阻断元数据补算；
3. 实施过程中如发现设计需要变更，按设计文档流程修订，不得静默偏离。

### 10.3 声明

- 本轮**没有**修改任何业务代码、测试、SQL、配置、前端或数据库；
- 本轮**没有**执行 DDL/DML；
- 本轮**没有**执行任何 Git 写操作；
- 本轮**没有**开始 Phase 12.2；
- 本报告的 PASS 仅表示 Phase 12.1 的文档/准入判定通过，不代表 Phase 12.2 已实施；
- Q8/Q10 已按用户明确决策关闭，不得再写成 OPEN；
- 用户已于 2026-11-17 明确接受整份设计，E10 不再阻塞。

---

## 11. 证据索引

| 证据 | 位置 |
|---|---|
| 真实 DB 基线全文 | `docs/reports/Phase12_2_DB_Baseline.md` |
| 只读 SQL 脚本 | `<TEMP>/opencode/p12db/baseline.sql` |
| 原始 DB 输出（281 行） | `<TEMP>/opencode/p12db/baseline_raw.txt` |
| 12.1-A 恢复正文 | `docs/reports/Phase12_1_A_Investigation_Report.md` |
| 12.1-A 原始会话 | OpenCode `ses_e20a65f72ffe0Vb1Vsk2z1RLU9` / `msg_1df5cc2240017PAkNJ20J2iiN2` |
| 设计 Q1–Q12 矩阵 | `Phase12_1_B_Custom_Rules_Architecture_Design.md` §23 |
| 设计 B1–B6 | 同上 §0.2、§8、§11.4、§12、§23、附录 D |
| 现状 publish 位置 | `backend/spring-service/src/main/java/cn/codesentinel/task/ReviewTaskService.java` 第 40 行 |
| PrContext 无鉴权现状 | `backend/spring-service/src/main/java/cn/codesentinel/controller/PrContextController.java` 第 26–30 行 |
| 令牌比较实现 | `backend/spring-service/src/main/java/cn/codesentinel/security/InternalTokenMatcher.java` |
| 结果状态白名单 | `backend/spring-service/src/main/java/cn/codesentinel/task/ReviewResultService.java` 第 76–80 行 |
| 最终校验输出 | `<TEMP>/opencode/p12db/joint_final_checks.txt` |

---

**报告结束**

> 本文件是 Phase 12.1 的联合收尾结论，不是实施许可。
> 下一步：Phase 12.2 具备准入；开工前执行 `review_task` 重复身份检查。Q8/Q10 已关闭，设计已于 2026-11-17 验收。
