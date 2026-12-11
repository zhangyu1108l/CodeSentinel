# Phase 12.3 实现报告（Java Rule Engine）

> 项目：CodeSentinel（代码哨兵）<br>
> 阶段：Phase 12.3 — Java Rule Engine（规则定义版本、规则集与绑定、确定性解析、快照准备）<br>
> 设计依据：`docs/reports/Phase12_1_B_Custom_Rules_Architecture_Design.md`（ACCEPTED REV 3）<br>
> 代码基线：`main` @ `8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2` + Phase 12.2/12.3 未提交工作区<br>
> 完成日期：2026-11-18<br>
> 报告状态：**FINAL**<br>
> 最终判定：**PASS WITH WARNINGS**（无阻塞缺陷；验收时存在 1 项已接受设计内部矛盾，W-01 已修复；其余为后续阶段契约事项）<br>
> 后续修订：**W-01 已于 2026-11-18 修复（`DEPRECATED` 仍参与解析）**，详见 `docs/reports/Phase12_3_W01_Deprecated_Resolution_Fix_Report.md`；本报告其余内容保留 12.3 验收时记录。

---

## 0. 结论速览

| 项目 | 结果 |
|---|---|
| Phase 12.3 功能范围 | 已完成 |
| 数据库变更 | **无新增迁移**；复用 Phase 12.2 已执行的 `custom_rules.sql` / `custom_rules_alter.sql` |
| Java 单元测试 | **652 passed / 0 failed / 0 errors / 0 skipped** |
| Java MySQL IT | **86 run / 0 failed / 0 errors / 12 skipped（既有 opt-in 验收用例）** |
| 本轮新增测试 | **9 个单元测试 + 3 个 MySQL IT** |
| 本轮修复缺陷 | **6 类语义/可观测性缺陷 + 1 类快照读取缺陷** |
| 编译与构建 | `mvn -o -Pmysql-it verify` **BUILD SUCCESS**（3 分 07 秒） |
| Python 回归 | 未运行（本阶段未改 Python 代码，12.5/12.6 才消费规则载荷） |
| Git 写操作 | **0 次**（未 add / commit / push / merge） |
| 核心闭环影响 | 默认 `review.rules.enabled=false`；关闭时保持旧行为，不改变现有审查链路 |
| 最终判定 | **PASS WITH WARNINGS（验收时；W-01 已修复）** |

### 0.1 一句话结论

> Phase 12.3 的规则定义版本、规则集、仓库绑定、确定性解析、预算裁决与冻结快照准备均已实现并通过单元测试与真实 MySQL 测试；本轮重点修复了 `INVALID_RULE` 未降级、`TEAM` 可写、绑定优先级越界、存量非法规则校验不足、SHADOWED 快照被误判损坏以及 SHADOWED 来源集合记录错误等问题。剩余警告集中在 REV 3 §5.3 与 §6.2 关于 `DEPRECATED` 是否参与解析的既有矛盾，以及 12.4/12.5 消费快照时必须遵守的状态与排除原因契约。

---

## 1. 范围与边界

### 1.1 本阶段完成

- 规则定义的不可变版本模型：首版创建、追加版本、版本号防并发、生命周期状态切换；内容不存在原地更新入口。
- 规则集：创建、列表、详情、成员全量替换、`revision` 乐观并发、成员唯一性与数量上限。
- 仓库绑定：GLOBAL / PROJECT 作用域、默认优先级、显式优先级、启用/停用、解绑、绑定列表、只读有效规则预览。
- 确定性解析：绑定/成员排序、同 `rule_key` 首次出现获胜、`SHADOWED` 记录、严重度覆盖、单规则上限、数量预算、总文本预算、`READY` / `DEGRADED` 状态。
- 快照准备：任务事务内解析并冻结 `payload_json` + 可查询投影、规范化 SHA-256、PrContext 读取校验、任务快照查询 API。
- 防御性校验：存量规则的结构合法性、JSON 列可解析性、PROMPT 必填字段、语言枚举；非法内容整条排除，不进入执行载荷。
- 单元测试与真实 MySQL Testcontainers 测试，覆盖 SHADOWED、预算整条排除、非法规则降级、同优先级集合 tie-break。

### 1.2 明确未做（不属于 Phase 12.3）

- 12.4 的完整 Snapshot + PrContext 执行链、Python 侧规则执行编排、静态分析与自定义规则统一调度。
- 12.5 的 Python PROMPT 规则执行与结果回传适配。
- 12.6 的 PATTERN 规则执行。
- Python Agent / Prompt / LangGraph 变更。
- 规则管理前端页面、Dashboard 规则页。
- RAG、Milvus、自动修复、自动提交、`APPROVE` / `REQUEST_CHANGES`、执行 PR 不可信代码、多租户/RBAC。
- 数据库迁移：本阶段未新增表、列或索引。

### 1.3 与既有基线的关系

Phase 12.2 的工作区已经包含规则表、实体、管理 API、解析与快照的主体结构。Phase 12.3 不是从零重写，而是按 REV 3 逐条审计并收口 Java Rule Engine 的语义：

- 保留 Phase 12.2 的数据库契约与 API 路径；
- 保留 `review.rules.enabled` 默认关闭的部署安全策略；
- 保留 `ACTIVE` 规则定义才参与解析的既有选择（与 §6.2 一致，但与 §5.3 存在设计矛盾，见 §8）；
- 本轮只修改解析、校验、绑定、快照读取及其测试，不扩大功能范围。

---

## 2. 审计发现与修复

| 编号 | 问题 | 影响 | 修复 | 验证 |
|---|---|---|---|---|
| R-01 | `INVALID_RULE` 被排除后快照仍为 `READY` | 非法规则静默消失，消费方误以为规则集完整；违反 REV 3 §6.2 步骤 7「解析失败 → `INVALID_RULE`，快照 `DEGRADED`」 | `RuleResolutionService` 将 `INVALID_RULE` 纳入降级原因集合；删除错误的 `assertFalse(degraded)` 断言 | `RuleResolutionServiceTest#shouldExcludeStructurallyInvalidStoredRule`、`RuleMySqlIT#shouldCreateDegradedSnapshotForInvalidStoredRule` |
| R-02 | 创建规则集时接受 `TEAM` 作用域 | 产生当前无身份体系可用的规则集；违反 REV 3 §6.1「TEAM 预留、不开放写入」 | 新增 `writableScope`，创建时仅允许 `PROJECT` / `GLOBAL`，`TEAM` 返回 **422 `invalid_scope`** | `RuleSetServiceTest#shouldRejectTeamScopeWithExplicitErrorCode`、`#shouldAllowGlobalScope` |
| R-03 | 绑定优先级只拒绝负数，未限制上界 | `priority > 999` 可写入，破坏 §6.1「0–999」契约与排序可预期性 | `RuleBindingService` 校验 `0 <= priority <= 999`，越界返回 **409 `binding_conflict`** | `RuleBindingServiceTest#shouldRejectTeamRuleSetAndOutOfRangePriority` |
| R-04 | 存量规则结构校验不足：缺失/空白 `instruction`、`version < 1`、空白标题/描述、非法语言集合可通过解析 | 不可执行的 PROMPT 规则进入快照，12.5 才暴露；或产生无意义载荷 | `invalidReason` 增加版本、非空、`instruction`、语言集合校验；任何失败整条 `INVALID_RULE` 并记录 ERROR 日志 | `RuleResolutionServiceTest#shouldTreatPromptRuleWithoutInstructionAsInvalidAndDegrade` |
| R-05 | `path_globs_json` 损坏时被当作空列表 | 静默移除路径过滤会扩大规则适用范围，属于安全相关的 fail-open | `readStringList` 解析失败抛出内部异常，整条规则 `INVALID_RULE`；不再返回空列表 | `RuleResolutionServiceTest#shouldTreatUnreadableStoredPathGlobsAsInvalidAndDegrade` |
| R-06 | 快照读取把「排除项与规则项 key 相同」一律判为损坏，误伤合法的 `SHADOWED` | 只要快照含被遮蔽规则，PrContext 就返回 `invalid_snapshot`，整次审查降级 | `RuleSnapshotService` 改为 `inconsistentExclusions`：`SHADOWED` 允许与 winner 同 key；非 SHADOWED 排除项不得同时被包含；SHADOWED 必须存在 winner 或同 key 的非 SHADOWED 排除 | `RuleSnapshotServiceTest` 4 个回归测试 |
| R-07 | `SHADOWED` 排除项的 `source_rule_set_id` 记录的是被遮蔽集合，而非 winner 集合 | 与 REV 3 §6.2「记录 winner 来源」及 §6.4 示例 `by_rule_set_id = PROJECT` 不一致，审计会指向错误集合 | 解析时使用 `winner.sourceRuleSetId()`；`rule_version` 仍标识被遮蔽版本 | `RuleResolutionServiceTest#shouldPreferFirstOccurrenceByPriorityAndMarkShadowed`、`RuleMySqlIT#shouldBreakSamePriorityTieByRuleSetIdDeterministically` |

> 说明：R-06 是真实 MySQL IT 引入后暴露的读取缺陷，单元测试原先只覆盖了「重复 key 一律非法」的简单假设，属于本轮的重要回归修复。

---

## 3. 实现说明

### 3.1 不可变规则定义与版本

实现位置：`cn.codesentinel.rule.RuleDefinitionService`、`RuleDefinition`、`RuleDefinitionRepository`、`RuleValidationService`。

- 创建规则生成 `version = 1`，`(rule_key, version)` 数据库唯一。
- 追加版本必须携带 `expectedLatestVersion`；不匹配返回 **409 `version_conflict`**，防止并发产生重复版本。
- 规则内容字段没有 setter；唯一可变字段是 `status`（`ACTIVE` / `DEPRECATED`），状态切换对同一 `rule_key` 的所有版本生效。
- 不存在 `PUT /api/rules/{ruleKey}`；修改内容只能追加新版本。
- 写入校验包含：`rule_key` 正则 `^[A-Z][A-Z0-9_-]{2,63}$`、标题 ≤200、描述 ≤2000、instruction ≤500、`path_globs` ≤10、引用 ≤20、语言仅 `JAVA` / `PYTHON` / `ANY`、`detection_type` 仅 `PROMPT`、`pattern` 必须为空。
- 唯一键冲突统一转换为 409，不向上泄漏数据库异常。

### 3.2 规则集与乐观并发

实现位置：`RuleSetService`、`RuleSet`、`RuleSetItem`、`RuleSetRepository`。

- `POST /api/rule-sets` 创建即 `ACTIVE`；名称唯一；作用域仅 `PROJECT` / `GLOBAL`，`TEAM` 被拒绝。
- `PUT /api/rule-sets/{id}/items` 使用 `findByIdForUpdate` 悲观锁读取集合，再校验 `expectedRevision`，同一事务内删除旧成员、写入新成员、`revision + 1`。
- `expectedRevision` 缺失或不匹配返回 **409 `revision_conflict`**；旧客户端不能覆盖新成员。
- 同一集合内 `rule_key` 唯一；`position` 唯一；成员数上限 100；引用不存在的规则定义返回 404。
- 保存成员即生效，没有草稿/发布审批端点；已创建任务继续使用旧快照，不受后续成员变更影响。

### 3.3 仓库绑定与有效规则预览

实现位置：`RuleBindingService`、`RuleRepositoryBinding`、`RuleRepositoryBindingRepository`。

- 绑定写入按需解析/创建 `repository` 行；`(repository_id, rule_set_id)` 唯一。
- 默认优先级：`PROJECT = 100`、`GLOBAL = 300`；显式优先级允许 **0–999**。
- 仅允许绑定 `ACTIVE` 规则集；绑定 `TEAM` 规则集返回 **422 `invalid_scope`**（防御性校验，即使数据库存在历史 TEAM 行）。
- 解绑在仓库不存在时幂等返回 204；绑定列表只读取已注册仓库。
- `GET /effective-rules` 为只读预览，不创建仓库行，返回规则项、排除项、计数、hash 与 `READY` / `DEGRADED` 状态。

### 3.4 确定性解析

实现位置：`RuleResolutionService`。

解析输入为 `repository_id`，输出 `Resolution { items, exclusions, hash, status }`。算法严格按以下顺序执行：

1. 读取该仓库所有 `enabled = true` 的绑定。
2. 绑定按 `priority ASC, rule_set_id ASC` 读取；数据库查询已显式排序。
3. 逐个绑定展开规则集；跳过非 `ACTIVE` 规则集。
4. 规则集成员按 `position ASC, id ASC` 读取；跳过 `enabled = false` 成员。
5. 读取规则定义；跳过不存在的定义；`ACTIVE` 与 `DEPRECATED` 均参与解析（REV 3.1 §5.3 / §6.2）。
6. 以 `LinkedHashMap` 按首次出现保留 winner；后续同 `rule_key` 候选记录为 `SHADOWED`，其 `source_rule_set_id` 记录 **winner 的来源集合**，`rule_version` 记录被遮蔽版本。
7. 有效严重度 = `item.severity_override ?? definition.severity`；覆盖仅作用于 winner。
8. 转换为 `ResolvedRule` 时执行存量内容防御性校验：
   - `rule_key` 长度与正则；
   - `rule_version >= 1`；
   - `title` / `description` 非空白，`category` / `severity` 存在；
   - `detection_type = PROMPT` 且 `pattern` 为空；
   - `instruction` 非空白；
   - 语言集合非空且仅含 `JAVA` / `PYTHON` / `ANY`，`ANY` 不得与其他语言并存；
   - `path_globs_json` / `references_json` 必须可解析；损坏即整条非法。
   任何失败 → `INVALID_RULE`，整条规则排除，记录 ERROR 日志（含 rule key、version、原因码）。
9. 单规则上限复核：标题、描述、instruction、`path_globs` 超限 → `LIMIT_EXCEEDED`（写入时已拒绝，此处只防御存量数据）。
10. 数量预算：最多 50 条；第 51 条起 → `RULE_COUNT_EXCEEDED`。
11. 文本预算：`budgetLength = len(rule_key) + len(title) + len(description) + len(instruction or "") + 8`，按 winner 顺序累加，总数 ≤8000；某条加入后超限 → 该条整条 `TOTAL_TEXT_EXCEEDED`，继续尝试后续规则，不做背包优化。
12. included 按 `rule_key` 升序排序，生成 canonical v1 文本并计算 SHA-256 小写十六进制。
13. 只要存在任一非 `SHADOWED` 排除项，状态为 `DEGRADED`；否则 `READY`。`SHADOWED` 是正常优先级结果，不降级。

**预算语义：**

- 排除单位始终是**整条规则**；不截断 `title` / `description` / `instruction`，不丢弃规则字段。
- `RULE_COUNT_EXCEEDED` 按 winner 顺序裁决，而不是按最终 payload 的字母序；已由 `shouldApplyCountBudgetInWinnerOrderNotPayloadOrder` 锁定。
- 排除项只记录 `rule_key` / `rule_version` / `source_rule_set_id` / `reason`，不记录正文。
- 预算排除不得写成执行 `FAILED`；状态是快照 `DEGRADED`，执行层仍应继续。

**排除原因语义：**

| reason | 触发条件 | 是否降级 |
|---|---|---|
| `SHADOWED` | 同 `rule_key` 已被更高优先级候选占用 | 否 |
| `LIMIT_EXCEEDED` | 存量规则单字段/路径 glob 超限 | 是 |
| `RULE_COUNT_EXCEEDED` | 有效规则超过 50 条 | 是 |
| `TOTAL_TEXT_EXCEEDED` | 规则文本总长超过 8000 | 是 |
| `INVALID_RULE` | 存量内容结构非法或 JSON 列不可解析 | 是 |

### 3.5 快照写入、读取与 12.4 交接

实现位置：`RuleSnapshotService`、`RuleSnapshot`、`RuleSnapshotItem`、`RuleSnapshotQueryController`。

写入：

- `createSnapshot(task, repository)` 必须在任务创建事务内调用；失败时任务、快照、Outbox 一起回滚。
- 先插入占位快照取得自增 id，再在同一事务内写入完整 `payload_json` 与 `rule_snapshot_item` 投影。
- `payload_json` 是权威内容；`rule_snapshot_item` 是查询投影。
- 快照记录 `schema_version`、`resolution_policy_version`、`snapshot_hash`、`rule_count`、`excluded_count`、`status`、`exclusions_json`。
- 写入后日志包含 snapshot id、task id、规则数、排除数、状态、hash，便于定位。

读取：

- `loadForPrContext(taskId, owner, repo)` **绝不重新解析当前规则**；缺失或损坏返回 `UNAVAILABLE` + 有限原因码：
  `snapshot_missing`、`invalid_snapshot`、`task_mismatch`、`repository_mismatch`、`schema_unsupported`、`rule_type_unsupported`、`snapshot_hash_mismatch`。
- 校验顺序：payload 可解析 → task 匹配 → repository 匹配 → schema 版本 → 仅 PROMPT/pattern 为空 → 排除项一致性 → 重算 hash。
- 排除项一致性规则：included key 不得重复；非 `SHADOWED` 排除 key 不得同时 included；`SHADOWED` 必须对应一个 included winner 或同 key 的非 `SHADOWED` 排除（例如 winner 本身被 `INVALID_RULE` / 预算排除）。
- 读取路径不修改数据库，不回退到“当前规则”。

供 12.4 使用的现有接口：

| 方法 | 用途 |
|---|---|
| `createSnapshot(ReviewTask, TrackedRepository)` | 任务事务内冻结快照 |
| `loadForPrContext(taskId, owner, repo)` | PrContext 读取并校验冻结载荷 |
| `findItem(taskId, ruleKey)` | 按任务 + 规则键查投影 |
| `hasSnapshot(taskId)` | 判断任务是否有快照 |
| `getSnapshot(taskId)` | 读取快照实体 |
| `getSnapshotResponse(taskId)` | 内部审计 API 响应 |

### 3.6 管理 API 与服务状态

鉴权：

- 规则管理 API 使用 `review.rules.internal-token`，请求头 `X-Internal-Token`；未认证 401。
- 通过鉴权后若 `review.rules.enabled=false`，返回 **503 `rules_disabled`**（鉴权先于功能开关）。
- 任务快照/执行查询使用 `review.history.internal-token`，属于内部只读审计边界。

| 方法 | 路径 | 状态 | 说明 |
|---|---|---|---|
| POST | `/api/rules` | 已实现 | 创建规则 v1，201 |
| GET | `/api/rules` | 已实现 | 分页/关键词/分类/语言/状态筛选 |
| GET | `/api/rules/statistics` | 已实现 | 规则执行统计（12.2 结果侧） |
| GET | `/api/rules/{ruleKey}` | 已实现 | 详情含版本列表 |
| GET | `/api/rules/{ruleKey}/versions/{version}` | 已实现 | 指定版本 |
| POST | `/api/rules/{ruleKey}/versions` | 已实现 | 追加版本，`expected_latest_version` 防并发，201 |
| POST | `/api/rules/{ruleKey}/status` | 已实现 | 启用/弃用，同值幂等 |
| POST | `/api/rule-sets` | 已实现 | 创建集合；TEAM → 422 `invalid_scope` |
| GET | `/api/rule-sets` | 已实现 | 分页；scope/status 筛选 |
| GET | `/api/rule-sets/{id}` | 已实现 | 详情含成员与 revision |
| PUT | `/api/rule-sets/{id}/items` | 已实现 | 全量替换，`expected_revision` 冲突 409 |
| PUT | `/api/repositories/{owner}/{repo}/rule-sets/{ruleSetId}` | 已实现 | 绑定/更新；priority 0–999 |
| DELETE | `/api/repositories/{owner}/{repo}/rule-sets/{ruleSetId}` | 已实现 | 解绑，204 幂等 |
| GET | `/api/repositories/{owner}/{repo}/rule-sets` | 已实现 | 绑定列表 |
| GET | `/api/repositories/{owner}/{repo}/effective-rules` | 已实现 | 只读有效规则预览 |
| GET | `/api/tasks/{taskId}/rules` | 已实现 | 冻结快照审计（12.4 可直接复用） |
| GET | `/api/tasks/{taskId}/rule-execution` | 已实现 | 逐规则执行记录（12.2 结果侧） |

---

## 4. 数据库

本阶段**没有新增 DDL**。实际使用的表来自 Phase 12.2 的 `db/custom_rules.sql` 与 `db/custom_rules_alter.sql`，迁移记录见 `Phase12_2_Migration_Record.md`。

与本阶段直接相关的约束：

| 表 | 关键约束/索引 | 作用 |
|---|---|---|
| `rule_definition` | `uk_rule_definition_key_version(rule_key, version)`；`idx_rule_definition_status(status, category)` | 版本唯一、状态筛选 |
| `rule_set` | `uk_rule_set_name(name)` | 集合名称唯一 |
| `rule_set_item` | `uk_rule_set_item_key(rule_set_id, rule_key)`；`uk_rule_set_item_position(rule_set_id, position)` | 同集合键唯一、位置唯一 |
| `rule_repository_binding` | `uk_rule_binding(repository_id, rule_set_id)`；`idx_rule_binding_repo(repository_id, enabled, priority)` | 绑定唯一、解析排序 |
| `rule_snapshot` | `uk_rule_snapshot_task(task_id)` | 每任务一份冻结快照 |
| `rule_snapshot_item` | `uk_rule_snapshot_item(snapshot_id, rule_key)`；`idx_rule_snapshot_item_key(rule_key, rule_version)` | 投影唯一、按规则审计 |

说明：

- 解析的确定性不依赖数据库默认返回顺序：绑定查询使用 `ORDER BY priority ASC, rule_set_id ASC`，成员查询使用 `ORDER BY position ASC, id ASC`。
- 数据库唯一约束与应用层校验双重保障；并发插入唯一键冲突会由持久化分类器转换为业务错误或幂等恢复。
- 已存在快照保持不可变；本轮语义修复只影响新快照，不回写历史 payload。

---

## 5. 测试与证据

### 5.1 执行命令

```powershell
cd backend/spring-service
mvn -o -Pmysql-it verify
```

该命令同时执行：

- 默认单元测试（Surefire）；
- `mysql-it` profile 下的 `**/*IT.java`（Failsafe，MySQL 8 Testcontainers）。

### 5.2 最终结果

| 指标 | 结果 |
|---|---|
| 单元测试 | **652 run / 0 failures / 0 errors / 0 skipped** |
| MySQL IT | **86 run / 0 failures / 0 errors / 12 skipped** |
| 构建 | **BUILD SUCCESS** |
| 总耗时 | **3 分 07 秒** |
| 证据日志 | `D:\opencode\phase12_3_final_verify.log`（第 960、18458、18463 行） |

基线对照：Phase 12.3 开始时单元测试为 **643 / 0 / 0**（`D:\opencode\phase12_3_baseline_unit.log`）；本轮新增 9 个单元测试后为 652。

12 个 skipped 为既有 opt-in 验收用例，不是本轮失败；`mysql-it` profile 下其余 86 个真实 MySQL 用例全部通过。

### 5.3 规则相关单测分布

| 测试类 | 数量 | 覆盖重点 |
|---|---:|---|
| `RuleApiGuardTest` | 4 | 令牌与功能开关顺序 |
| `RuleBindingServiceTest` | 9 | 绑定、默认优先级、TEAM/越界拒绝、只读预览 |
| `RuleCanonicalizerTest` | 5 | canonical v1、NFC、hash 黄金向量 |
| `RuleDefinitionServiceTest` | 8 | 创建/追加版本/冲突/状态 |
| `RuleExecutionServiceTest` | 17 | 结果回传、覆盖校验、幂等 |
| `RuleFindingValidatorTest` | 10 | Finding 归因校验 |
| `RuleResolutionServiceTest` | 11 | 排序、SHADOWED、预算、非法规则、hash |
| `RuleSetServiceTest` | 10 | 创建、TEAM 拒绝、revision、成员限制 |
| `RuleSnapshotServiceTest` | 13 | 冻结载荷、hash、缺失/损坏、排除一致性 |
| `RuleValidationServiceTest` | 11 | 写入校验与上限 |
| **合计** | **98** | 规则相关单元测试 |

### 5.4 本轮新增/修正的测试

单元测试（+9）：

- `RuleResolutionServiceTest`
  - `shouldApplyCountBudgetInWinnerOrderNotPayloadOrder`
  - `shouldTreatPromptRuleWithoutInstructionAsInvalidAndDegrade`
  - `shouldTreatUnreadableStoredPathGlobsAsInvalidAndDegrade`
  - 修正 `shouldExcludeStructurallyInvalidStoredRule`：`INVALID_RULE` 必须 `DEGRADED`
  - 修正 `shouldPreferFirstOccurrenceByPriorityAndMarkShadowed`：`SHADOWED` 来源为 winner 集合
- `RuleSetServiceTest`
  - `shouldRejectTeamScopeWithExplicitErrorCode`
  - `shouldAllowGlobalScope`
- `RuleBindingServiceTest`
  - `shouldRejectTeamRuleSetAndOutOfRangePriority`
- `RuleSnapshotServiceTest`
  - `shouldAcceptShadowedExclusionForIncludedWinner`
  - `shouldRejectIncludedRuleThatIsAlsoBudgetExcluded`
  - `shouldRejectShadowedExclusionWithoutWinnerOrOtherExclusion`
  - `shouldAcceptShadowedExclusionWhenWinnerWasAlsoExcluded`

MySQL IT（+3，`RuleMySqlIT` 共 9 个）：

- `shouldBreakSamePriorityTieByRuleSetIdDeterministically`
  - 两个同优先级集合，较小 `rule_set_id` 获胜；严重度覆盖生效；失败者 `SHADOWED`。
- `shouldFreezeShadowedAndBudgetExcludedRulesWithFullText`
  - PROJECT 覆盖 GLOBAL；`SHADOWED` 来源为 winner；总文本预算整条排除；included 描述逐字完整，无截断；无 `LIMIT_EXCEEDED`。
- `shouldCreateDegradedSnapshotForInvalidStoredRule`
  - 存量规则缺少 instruction；快照 `DEGRADED`、规则数 0、排除数 1、原因 `INVALID_RULE`。

### 5.5 构建警告

- Maven 提示 Mockito 需要以 agent 方式挂载（Byte Buddy/JDK 警告），不影响测试结果。
- MySQL 连接池/Hibernate 统计日志属于测试环境正常输出。
- 未发现编译警告升级为错误，未发现 flaky 失败。

---

## 6. 修改文件清单

本轮直接修改的文件（均位于 `backend/spring-service`，工作区未提交）：

| 文件 | 修改内容 |
|---|---|
| `src/main/java/cn/codesentinel/rule/RuleResolutionService.java` | `INVALID_RULE` 降级；存量内容结构校验；损坏 JSON → 非法规则；SHADOWED 记录 winner 来源；内部异常类型 |
| `src/main/java/cn/codesentinel/rule/RuleSetService.java` | 新增 `writableScope`，创建规则集拒绝 `TEAM`（422 `invalid_scope`）；读侧仍保留 `parseScope` |
| `src/main/java/cn/codesentinel/rule/RuleBindingService.java` | 拒绝绑定 `TEAM` 集合；优先级限制为 0–999 |
| `src/main/java/cn/codesentinel/rule/RuleSnapshotService.java` | 排除项一致性校验改为允许合法 `SHADOWED`，拒绝非 SHADOWED 与 included 重叠 |
| `src/test/java/cn/codesentinel/rule/RuleResolutionServiceTest.java` | +3 测试；修正 INVALID_RULE 与 SHADOWED 来源断言 |
| `src/test/java/cn/codesentinel/rule/RuleSetServiceTest.java` | +2 测试（TEAM 拒绝、GLOBAL 允许） |
| `src/test/java/cn/codesentinel/rule/RuleBindingServiceTest.java` | +1 测试（TEAM 绑定、priority 1000） |
| `src/test/java/cn/codesentinel/rule/RuleSnapshotServiceTest.java` | 4 个排除一致性回归测试（替换原先过严的单测） |
| `src/test/java/cn/codesentinel/rule/RuleMySqlIT.java` | +3 个真实 MySQL IT；整理重复 import |

复用且本轮未改动的关键实现：

- `RuleDefinitionService` / `RuleValidationService` / `RuleCanonicalizer`
- `RuleSet` / `RuleSetItem` / `RuleRepositoryBinding` / `RuleSnapshot` / `RuleSnapshotItem` 及仓库接口
- `RuleController` / `RuleSetController` / `RuleBindingController` / `RuleSnapshotQueryController`
- `ReviewRulesProperties`、`db/custom_rules.sql`、`db/custom_rules_alter.sql`
- `ReviewTaskService` 中的任务 + 快照 + Outbox 事务集成（12.2）

文档：

- 新增本报告 `docs/reports/Phase12_3_Implementation_Report.md`。
- `docs/DEVELOPMENT_STATUS.md` 存在用户既有未提交修改，本轮**未覆盖、未改写**。

---

## 7. 风险、限制与开放项

### W-01（已于 2026-11-18 解决）`DEPRECATED` 是否参与解析：REV 3 内部矛盾

- REV 3 §5.3 明确写「`DEPRECATED` 仍可解析（否则历史集合会静默变空）」。
- REV 3 §6.2 第 3 步又写「过滤 `definition.status = ACTIVE`」。
- 修复决定：采用 §5.3 语义；`ACTIVE` 与 `DEPRECATED` 均参与解析，状态只表达推荐程度，不是启用/停用开关。
- 实现：`RuleResolutionService` 使用 `isResolvableStatus` 白名单；不存在定义仍跳过；其他优先级、预算、快照语义不变。
- 设计文档已更新为 REV 3.1；补充 1 个单元测试与 1 个真实 MySQL IT。
- 详见 `docs/reports/Phase12_3_W01_Deprecated_Resolution_Fix_Report.md`。

### W-02（低）`SHADOWED` 排除项的字段语义

- `source_rule_set_id` 现在表示 **winner 的来源集合**（符合 §6.4）。
- `rule_version` 仍表示 **被遮蔽规则版本**，不是 winner 的版本。
- 12.5 Python 消费 `excluded[]` 时不得把 `source_rule_set_id` 当作“被排除规则自己的集合”；winner 的完整版本可在 `items[]` 中按 `rule_key` 查到。
- 建议把该字段语义写入 12.5 的 DTO/文档，避免误用。

### W-03（低）12.4/12.5 必须遵守的状态契约

- `RuleSnapshotService.loadForPrContext` 在快照缺失/损坏时返回 `UNAVAILABLE`，但 payload 中可能仍保留 items。
- 12.4/12.5 必须先检查 `status`：`UNAVAILABLE` 时**不得执行** items；`DEGRADED` 时继续执行但报告需展示排除原因；不得把预算排除写成执行 `FAILED`。
- `INVALID_RULE`、`LIMIT_EXCEEDED`、`RULE_COUNT_EXCEEDED`、`TOTAL_TEXT_EXCEEDED` 都是解析期排除，不是 LLM/系统执行失败。

### W-04（低）历史快照语义不回写

- 本轮修正了 `SHADOWED` 来源与非法规则降级；修正前已写入的快照保持原样（不可变设计）。
- 读取路径不校验 `source_rule_set_id`，因此旧快照不会因此变成 `invalid_snapshot`；但审计时旧快照的 `SHADOWED` 来源可能仍指向被遮蔽集合。
- 如开发库存在旧快照且需要统一审计口径，应重新创建任务/快照，而不是直接改历史行。

### W-05（低）未做真实并发压测

- `replaceItems` 使用悲观锁 + `expectedRevision`，单测覆盖 stale revision；MySQL IT 覆盖唯一约束。
- 未做两个线程同时替换成员的并发压测。当前事务与锁设计可防丢更新，但建议在 12.4 前补一次并发验证（非阻塞）。

### W-06（提示）设计稿 §5.4 与权威 DDL 的差异

- §5.4 提到快照记录来源集合的 `revision`，但 §8.2 的权威 DDL 未包含该列。
- 本阶段按实际 DDL 未新增列；快照通过 `source_rule_set_id` + `source_rule_definition_id` + 规则版本回溯。
- 若后续审计确实需要集合 revision，应作为独立小迁移评估，不能在 12.3 擅自加列。

---

## 8. Definition of Done 核对

- [x] 功能已实现：规则定义版本、规则集、绑定、确定性解析、快照准备。
- [x] 没有破坏已有架构：仅改 Java 规则域；未改 Python、未改前端、未改核心审查链路。
- [x] 没有硬编码 Secret：继续使用环境变量/配置属性与内部令牌。
- [x] 相关异常已处理：422/409/404/401/503 错误契约明确；非法存量规则整条排除并记录日志。
- [x] 相关日志已加入：`INVALID_RULE` ERROR、`LIMIT_EXCEEDED` WARN、快照创建 INFO、快照缺失/损坏 ERROR。
- [x] 相关测试已补充或验证：+9 单元测试、+3 MySQL IT；全量 652 单测 + 86 IT 通过。
- [x] API / Schema 已同步：无 Schema 变更；API 行为与 REV 3 §13.2–§13.5 一致。
- [x] 数据库变更已同步：本阶段无迁移；复用 12.2 已执行脚本。
- [x] 文档需要更新时已更新：本报告；`DEVELOPMENT_STATUS.md` 因用户既有修改未动。
- [x] 已运行必要的构建/测试：`mvn -o -Pmysql-it verify` BUILD SUCCESS。
- [x] 没有顺便加入无关功能：未引入 RAG、Milvus、自动修复、PATTERN 执行、Python 变更。
- [x] 未执行 Git 写操作：未 add / commit / push / merge。

---

## 9. 最终判定

### **PASS WITH WARNINGS**

理由：

- Phase 12.3 的 Java Rule Engine 功能完整，解析结果确定、可复现，预算排除不截断，非法存量规则会显式降级，快照读取不会误伤合法 `SHADOWED`。
- 单元测试与真实 MySQL 集成测试全部通过，未发现阻塞缺陷。
- 12.3 验收时唯一实质性警告是 REV 3 自身对 `DEPRECATED` 解析语义的矛盾（W-01）；该问题已于 2026-11-18 修复，修复后判定见独立报告。
- 其余为 12.4/12.5 的消费契约与历史快照审计提示，不影响本阶段交付。

### 进入下一阶段的前置条件

1. 12.4 消费快照时必须处理 `READY` / `DEGRADED` / `UNAVAILABLE` 三态；`UNAVAILABLE` 不执行 items。
2. 12.5 必须把 `excluded[]` 的 `SHADOWED` / 预算 / `INVALID_RULE` 映射为“未执行原因”，不得写成 `FAILED`。
3. ~~在正式使用规则生命周期前，解决 W-01（`DEPRECATED` 是否可解析）并同步设计文档与测试。~~ 已于 2026-11-18 完成，见 W-01 修复报告。
4. 若修改 payload 结构或 canonical 格式，必须提升 `schema_version` / `resolution_policy_version`，并同步 Java/Python 黄金向量。
