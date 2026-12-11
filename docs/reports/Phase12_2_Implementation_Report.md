# Phase 12.2 实现报告（Custom Rules 数据库与 Java 基础设施）

> 项目：CodeSentinel（代码哨兵）
> 阶段：Phase 12.2 — 数据库基础 + 任务原子性 + 规则解析/快照 + PrContext 鉴权 + Finding 归因校验
> 设计依据：`docs/reports/Phase12_1_B_Custom_Rules_Architecture_Design.md`（ACCEPTED REV 3）
> 代码基线：`main` @ `8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2` + 本轮未提交工作区
> 完成日期：2026-11-18
> 报告状态：**FINAL**
> 最终判定：**PASS WITH WARNINGS（无阻塞缺陷；存在部署/阶段边界警告）**

---

## 0. 结论速览

| 项目 | 结果 |
|---|---|
| Phase 12.2 功能范围 | 已完成 |
| 数据库迁移 | 已成功执行，见 `Phase12_2_Migration_Record.md` |
| Java 单元测试 | **643 passed / 0 failed / 0 skipped** |
| Java MySQL IT | **83 run / 0 failed / 12 skipped（既有 opt-in 验收用例）** |
| 新增 Phase 12.2 测试 | **100 个单元测试 + 6 个 MySQL IT** |
| Python 回归 | **2721 passed / 8 skipped** |
| 编译检查 | `mvn -q -o -DskipTests test-compile` 通过 |
| Git 写操作 | **0 次**（未 add/commit/push/merge） |
| 核心闭环影响 | 规则默认关闭；关闭时保持旧行为。开启前必须先迁移并配置令牌 |
| 最终判定 | **PASS WITH WARNINGS** |

### 0.1 一句话结论

> Phase 12.2 的数据库、规则管理、确定性解析与冻结快照、任务 + 快照 + Outbox 原子创建、Outbox 崩溃恢复、PrContext fail-closed 鉴权以及 Finding 归因校验均已实现并通过单元/真实 MySQL 测试；没有发现阻塞性问题。剩余事项集中在部署配置、默认开关和 Phase 12.3–12.6 的后续范围。

---

## 1. 范围与边界

### 1.1 本阶段完成

- Phase 12.2 全部新增表、既有表扩展与迁移记录。
- 规则定义、规则集、仓库绑定、有效规则预览的管理 API。
- 确定性规则解析、预算/排除、快照持久化与规范化哈希。
- 任务创建时 `task + snapshot + outbox` 同事务写入；并发重复 Webhook 的唯一键恢复。
- 事务性 Outbox relay、条件领取、失败重试、超时认领恢复。
- PrContext 强制内部令牌；`rulesEnabled` 与冻结规则载荷。
- Python Worker 发送 `X-Internal-Token` 的最小兼容改造。
- 结果回传中的 `rule_execution` 校验、逐规则覆盖检查、Finding 归因校验、幂等落库。
- Java 侧规则统计查询与任务规则快照/执行查询。

### 1.2 明确未做（不属于 Phase 12.2）

- 规则管理前端页面、Dashboard 集成。
- Python 侧自定义规则执行器 / Prompt 注入（Phase 12.3）。
- 静态分析规则与自定义规则的统一调度（Phase 12.4）。
- 端到端 GitHub + DeepSeek + 规则执行验收、评测集与指标报告（Phase 12.5/12.6）。
- RAG、Milvus、自动修复、自动提交、`APPROVE` / `REQUEST_CHANGES`。
- 未引入 regex 依赖、未执行 PR 代码、未新增多租户/权限系统。

### 1.3 与已接受架构的一致性

已按 REV 3 实现，未改变已接受的核心决策。实现期补充/偏差均在报告中记录：

1. `review_task_outbox` 增加 `claimed_at`，用于 relay 崩溃后的超时认领恢复（REV 3 DDL 未列该列）。
2. Python `PrContextClient` 增加 `X-Internal-Token`，并新增必填配置 `JAVA_SERVICE_INTERNAL_TOKEN`，避免 Java fail-closed 后打断现有链路。
3. 跨语言规范化哈希向量从设计稿的 `test-cases/custom-rules/` 移至 `test-vectors/custom-rules/`：`test-cases/` 会被 Python 评测加载器按“评测用例 Schema”扫描，放入哈希向量会导致 3 个既有评测测试失败。
4. `ReviewContextProperties` 的规范构造器保留 `@ConstructorBinding`，`PrContextService` 的 8 参构造器使用 `@Autowired`，以兼容新增构造器与旧测试。
5. `ReviewStatisticsMySqlIT` 的原始 INSERT 补入新 Report 统计列，因为新列 `NOT NULL DEFAULT 0` 在 raw SQL 插入时必须显式赋值。

---

## 2. 数据库实现

### 2.1 新增表（9）

| 表 | 作用 |
|---|---|
| `repository` | 已跟踪仓库注册表，`(owner, repo)` 唯一 |
| `rule_definition` | 规则定义及版本，`(rule_key, version)` 唯一 |
| `rule_set` | 规则集，名称唯一 |
| `rule_set_item` | 规则集成员，规则键与位置分别唯一 |
| `rule_repository_binding` | 仓库与规则集绑定，含优先级/启用状态，`(repository_id, rule_set_id)` 唯一 |
| `rule_snapshot` | 每个任务一份冻结快照，`task_id` 唯一 |
| `rule_snapshot_item` | 快照内规则明细，`(snapshot_id, rule_key)` 唯一 |
| `review_rule_execution` | 每任务每规则执行结果，`(task_id, rule_key, rule_version)` 唯一 |
| `review_task_outbox` | 事务性待发布消息，`task_id` 唯一 |

### 2.2 既有表扩展

- `review_task`：`uk_review_task_identity(owner, repo, pr_number, commit_sha)`。
- `review_finding`：`rule_source`、`rule_version`、`idx_review_finding_rule(rule_id)`。
- `review_report`：`rule_snapshot_id`、`rule_execution_status`、`rules_checked_count`、`rules_failed_count`、`rules_excluded_count`。
- `review_result_delivery`：`rule_execution_json`。

### 2.3 迁移结果

- 开发库迁移成功，0 错误，2 条 `TINYINT(1)` 弃用警告。
- 迁移前后既有数据行数完全一致（`review_task` 8、`review_result_delivery` 3，其余结果表 0）。
- 备份 SHA-256、脚本退出码、迁移前后核验见 `docs/reports/Phase12_2_Migration_Record.md`。

---

## 3. Java 实现

### 3.1 配置、枚举与领域模型

新增：

- `ReviewRulesProperties`：`review.rules.*`，含 `SCHEMA_VERSION=1`、规则数量/单规则/总文本/路径 glob/规则集成员上限、解析策略版本。
- `ReviewOutboxProperties`：`review.outbox.*`，含 relay 间隔、批量、告警阈值、认领超时。
- 规则相关枚举：分类、严重度、状态、作用域、规则集状态、检测类型、快照状态、排除原因、来源、执行状态、任务执行状态、Outbox 状态。
- 实体与仓库：`TrackedRepository`、`RuleDefinition`、`RuleSet`、`RuleSetItem`、`RuleRepositoryBinding`、`RuleSnapshot`、`RuleSnapshotItem`、`ReviewRuleExecution`、`ReviewTaskOutbox`。
- 扩展实体：`ReviewFinding`、`ReviewReport`、`ReviewResultDelivery`。

关键约束在数据库层与应用层双重保障；规则集查询 `findByIdForUpdate` 使用悲观锁保证成员替换期间的一致性。

### 3.2 规则管理 API

| 方法 | 路径 | 作用 |
|---|---|---|
| POST | `/api/rules` | 创建规则（首版） |
| GET | `/api/rules` | 规则列表/筛选 |
| GET | `/api/rules/statistics` | 规则执行统计 |
| GET | `/api/rules/{ruleKey}` | 规则详情 |
| GET | `/api/rules/{ruleKey}/versions/{version}` | 指定版本 |
| POST | `/api/rules/{ruleKey}/versions` | 创建新版本 |
| POST | `/api/rules/{ruleKey}/status` | 启用/弃用 |
| POST | `/api/rule-sets` | 创建规则集 |
| GET | `/api/rule-sets` | 规则集列表 |
| GET | `/api/rule-sets/{id}` | 规则集详情 |
| PUT | `/api/rule-sets/{id}/items` | 全量替换成员（`expectedRevision` 乐观校验） |
| PUT | `/api/repositories/{owner}/{repo}/rule-sets/{ruleSetId}` | 绑定/更新优先级与启用状态 |
| DELETE | `/api/repositories/{owner}/{repo}/rule-sets/{ruleSetId}` | 解绑 |
| GET | `/api/repositories/{owner}/{repo}/rule-sets` | 仓库绑定列表 |
| GET | `/api/repositories/{owner}/{repo}/effective-rules` | 有效规则只读预览 |

鉴权与开关：

- 统一读取 `X-Internal-Token`，与 `review.rules.internal-token` 比较。
- 未认证 → **401**；已认证但 `review.rules.enabled=false` → **503 `rules_disabled`**（鉴权先于功能开关）。
- 只读预览不创建仓库行；绑定写入路径可按需解析/创建仓库行。

### 3.3 规则解析与快照

`RuleResolutionService`：

- 只读取启用绑定、`ACTIVE` 规则集、启用成员、`ACTIVE` 规则定义。
- 排序：绑定优先级升序 → 规则集 id 升序 → 成员位置升序。
- 同一 `rule_key` 首次出现者获胜，后续记录为 `SHADOWED` 排除。
- 校验规则文本/路径 glob/严重度覆盖；非法规则排除。
- 预算：单规则数量、单规则文本、路径 glob、总文本。预算排除为**整条规则**，绝不截断文本。
- 输出按 `rule_key` 排序；`SHADOWED` 不属于预算降级，`LIMIT_EXCEEDED` / `RULE_COUNT_EXCEEDED` / `TOTAL_TEXT_EXCEEDED` 使快照为 `DEGRADED`，否则 `READY`。
- 规范化文本使用 NFC、固定字段顺序、数组稳定排序；SHA-256 由 Java/Python 共享黄金向量验证。

`RuleSnapshotService`：

- 先插入占位快照取得自增 id，再在同一事务内写入最终 `payload_json`，避免需要额外查询/生成序列。
- 快照载荷为 snake_case，包含 schema/policy 版本、task/repository、hash、status、规则项、排除项。
- PrContext 读取时重新解析并校验：任务匹配、仓库匹配、schema 版本、仅允许 `PROMPT` 检测、键不重叠、重算 hash 一致。
- 任一不一致返回 `UNAVAILABLE` + 有限原因码（`snapshot_missing`、`invalid_snapshot`、`task_mismatch`、`repository_mismatch`、`schema_unsupported`、`rule_type_unsupported`、`snapshot_hash_mismatch`），绝不回退到“当前规则”。

### 3.4 任务创建与 Outbox

`ReviewTaskService.createTask`：

- 使用 `TransactionTemplate` 显式事务。
- 先查 `(owner, repo, pr_number, commit_sha)`；已存在则复用任务，仅确保 outbox 存在，不重新解析规则。
- 新任务在同一事务内：保存任务 → 解析并写快照（规则开启时）→ 写 outbox。
- 并发重复插入触发唯一键冲突后，重新读取已存在任务并恢复，不向上抛 500。
- `review.rules.enabled=false` 时完全不访问仓库注册表和快照，保持 Phase 12.2 之前的行为。
- Webhook 线程内不调用 Redis；提交后由 relay 在下一 tick 发布。

`ReviewTaskOutboxRelay`：

- `@ConditionalOnProperty("review.outbox.enabled")`，默认启用，固定延迟 1s。
- 每次运行先恢复超时 `PUBLISHING` 认领（`claimed_at < now - claim-timeout`），再按 id 升序批量读取 `PENDING`。
- 条件更新领取；发布成功标记 `PUBLISHED` 并清空认领；失败 `attempts+1`、记录 `last_error`、回到 `PENDING`。
- 达到告警阈值仅记录 WARN，不删除、不自动禁用，保留人工处置。
- 语义为 at-least-once：Redis 已接收但状态更新丢失时可能重复发布；消费者按 task id 幂等。

### 3.5 PrContext 鉴权与规则载荷

- `PrContextTokenConfigurationValidator` 在启动时校验 `review.context.internal-token`，空白直接启动失败。
- `PrContextController` 对每个请求验证 `X-Internal-Token`，缺失/错误返回 401。
- `PrContextResponse` 新增 `rulesEnabled` 与 `rules`。
- 规则关闭时 `rules=null`，响应其余字段保持不变。
- 规则开启时返回冻结快照载荷；快照缺失/损坏/哈希不一致返回 `UNAVAILABLE` + 原因码，由 Python 决定降级行为。

### 3.6 结果回传与归因校验

`ReviewResultRequest` 增加可选 `rule_execution`；`ReviewResultFinding` 增加可选 `rule_source` / `rule_version`。

- 无 `rule_execution` 且无任何归因字段时，走**原有**结果接收路径，行为不变。
- 存在规则载荷/归因时走新的规则感知事务路径：
  - `RuleExecutionService` 校验 schema 版本、快照 id、任务匹配、逐规则覆盖（`COMPLETE`/`PARTIAL` 必须覆盖快照全部规则或给出预算排除）、状态/原因合法、总计一致、排除项与快照一致。
  - `RuleFindingValidator` 校验归因：
    - `rule_source` 为空时不得携带 `rule_version`；
    - `CUSTOM` 必须有合法 `rule_id`、正整数版本，且版本与快照一致、严重度与快照一致；
    - `STATIC`/`LLM` 不得携带版本，且不得冒用快照中的自定义规则键。
  - `RuleResultPersistenceService` 在单事务内写 Report 统计、Finding 归因、执行记录与 Delivery 原始载荷。
  - 相同回执重试幂等；冲突回执返回 **409**。
- `ReviewHistoryService` 持久化 `rule_source` / `rule_version`，历史查询兼容空值。

### 3.7 任务规则查询 API

| 方法 | 路径 | 作用 |
|---|---|---|
| GET | `/api/tasks/{taskId}/rules` | 任务冻结快照（规则项 + 排除项） |
| GET | `/api/tasks/{taskId}/rule-execution` | 逐规则执行结果 + 任务汇总 + 排除项 |

两者使用 `review.history.internal-token`，与 REV 3 §13.1/§13.6 的内部只读边界一致。

---

## 4. Python 兼容改造

Phase 12.2 只做维持现有链路所需的最小改动：

- `Settings.JAVA_SERVICE_INTERNAL_TOKEN` 为必填（空白启动失败）。
- `PrContextClient` 发送 `X-Internal-Token`；显式传入空白令牌时在发请求前失败。
- `agent/tests/conftest.py` 注入合成测试令牌，避免测试依赖真实 Secret。
- `agent/.env.example` 与根 `.env.example` 增加令牌/开关示例。
- 未新增 Python 规则执行逻辑，未改动 Prompt/Agent 主流程。

---

## 5. 配置项

| 配置 | 默认值 | 说明 |
|---|---|---|
| `REVIEW_CONTEXT_INTERNAL_TOKEN` / `review.context.internal-token` | 空 | **必填**；为空 Java 启动失败 |
| `JAVA_SERVICE_INTERNAL_TOKEN`（Python） | 必填 | 必须与上一项一致 |
| `REVIEW_RULES_ENABLED` / `review.rules.enabled` | `false` | 规则功能总开关；关闭时任务创建不访问规则表 |
| `REVIEW_RULES_INTERNAL_TOKEN` | 空 | 规则管理 API 令牌 |
| `REVIEW_HISTORY_INTERNAL_TOKEN` | 空 | 任务规则/执行查询令牌 |
| `REVIEW_TASK_OUTBOX_ENABLED` | `true` | 仅控制 relay 调度；outbox 行始终事务写入 |
| `REVIEW_TASK_OUTBOX_RELAY_INTERVAL_MS` | `1000` | relay 固定延迟 |
| `REVIEW_TASK_OUTBOX_BATCH_SIZE` | `20` | 单次批量 |
| `REVIEW_TASK_OUTBOX_MAX_ATTEMPTS_ALERT` | `10` | 告警阈值，不自动丢弃 |
| `REVIEW_TASK_OUTBOX_CLAIM_TIMEOUT_MS` | `60000` | 崩溃认领恢复窗口 |

规则文本/数量上限均由 `ReviewRulesProperties` 集中管理，写入与解析两侧共同执行。

---

## 6. 文件清单

### 6.1 修改的既有文件（28）

```text
.env.example

agent/.env.example
agent/app/config/settings.py
agent/app/context/pr_context_client.py
agent/tests/conftest.py
agent/tests/test_pr_context_client.py
agent/tests/test_settings.py

backend/spring-service/src/main/java/cn/codesentinel/CodeSentinelApplication.java
backend/spring-service/src/main/java/cn/codesentinel/config/ReviewContextProperties.java
backend/spring-service/src/main/java/cn/codesentinel/controller/PrContextController.java
backend/spring-service/src/main/java/cn/codesentinel/prcontext/PrContextResponse.java
backend/spring-service/src/main/java/cn/codesentinel/prcontext/PrContextService.java
backend/spring-service/src/main/java/cn/codesentinel/task/ReviewFinding.java
backend/spring-service/src/main/java/cn/codesentinel/task/ReviewHistoryService.java
backend/spring-service/src/main/java/cn/codesentinel/task/ReviewReport.java
backend/spring-service/src/main/java/cn/codesentinel/task/ReviewResultDelivery.java
backend/spring-service/src/main/java/cn/codesentinel/task/ReviewResultFinding.java
backend/spring-service/src/main/java/cn/codesentinel/task/ReviewResultRequest.java
backend/spring-service/src/main/java/cn/codesentinel/task/ReviewResultService.java
backend/spring-service/src/main/java/cn/codesentinel/task/ReviewTaskProducer.java
backend/spring-service/src/main/java/cn/codesentinel/task/ReviewTaskService.java
backend/spring-service/src/main/resources/application.yml

backend/spring-service/src/test/java/cn/codesentinel/CodeSentinelApplicationTests.java
backend/spring-service/src/test/java/cn/codesentinel/controller/PrContextControllerTest.java
backend/spring-service/src/test/java/cn/codesentinel/prcontext/PrContextServiceTest.java
backend/spring-service/src/test/java/cn/codesentinel/review/ReviewHistoryMySqlTestBase.java
backend/spring-service/src/test/java/cn/codesentinel/statistics/ReviewStatisticsMySqlIT.java
backend/spring-service/src/test/java/cn/codesentinel/task/ReviewTaskServiceTest.java
```

> `docs/DEVELOPMENT_STATUS.md` 在本次任务开始前已有未提交修改（Phase 11 合并状态同步），本阶段未修改、未覆盖。

### 6.2 新增生产代码

```text
backend/spring-service/src/main/java/cn/codesentinel/config/
  ReviewOutboxProperties.java
  ReviewRulesProperties.java

backend/spring-service/src/main/java/cn/codesentinel/controller/
  RuleBindingController.java
  RuleController.java
  RuleSetController.java
  RuleSnapshotQueryController.java

backend/spring-service/src/main/java/cn/codesentinel/gitrepo/
  RepositoryResolver.java
  TrackedRepository.java
  TrackedRepositoryRepository.java

backend/spring-service/src/main/java/cn/codesentinel/prcontext/
  PrContextTokenConfigurationValidator.java

backend/spring-service/src/main/java/cn/codesentinel/task/
  OutboxStatus.java
  ReviewTaskOutbox.java
  ReviewTaskOutboxRelay.java
  ReviewTaskOutboxRepository.java
  RuleResultPersistenceService.java

backend/spring-service/src/main/java/cn/codesentinel/rule/
  ReviewRuleExecution.java
  ReviewRuleExecutionRepository.java
  RuleApiException.java
  RuleApiExceptionHandler.java
  RuleApiGuard.java
  RuleBindingService.java
  RuleCanonicalizer.java
  RuleCategory.java
  RuleDefinition.java
  RuleDefinitionRepository.java
  RuleDefinitionService.java
  RuleDetectionType.java
  RuleError.java
  RuleExclusionReason.java
  RuleExecutionService.java
  RuleExecutionStatus.java
  RuleExecutionTaskStatus.java
  RuleFindingValidator.java
  RulePayload.java
  RulePayloadExclusion.java
  RulePayloadItem.java
  RuleRepositoryBinding.java
  RuleRepositoryBindingRepository.java
  RuleResolutionService.java
  RuleScope.java
  RuleSet.java
  RuleSetItem.java
  RuleSetItemRepository.java
  RuleSetRepository.java
  RuleSetService.java
  RuleSetStatus.java
  RuleSeverity.java
  RuleSnapshot.java
  RuleSnapshotItem.java
  RuleSnapshotItemRepository.java
  RuleSnapshotRepository.java
  RuleSnapshotService.java
  RuleSnapshotStatus.java
  RuleSource.java
  RuleStatus.java
  RuleValidationService.java

backend/spring-service/src/main/java/cn/codesentinel/rule/dto/
  EffectiveRuleExclusion.java
  EffectiveRuleItem.java
  EffectiveRulesResponse.java
  RuleBindingRequest.java
  RuleBindingResponse.java
  RuleDefinitionDetailResponse.java
  RuleDefinitionRequest.java
  RuleDefinitionResponse.java
  RuleExecutionPayload.java
  RuleExecutionResponse.java
  RuleSetDetailResponse.java
  RuleSetItemResponse.java
  RuleSetItemsRequest.java
  RuleSetRequest.java
  RuleSetResponse.java
  RuleSnapshotResponse.java
  RuleStatisticsResponse.java
  RuleStatusRequest.java

backend/spring-service/src/main/resources/db/
  review_task.sql
  custom_rules.sql
  custom_rules_alter.sql
```

### 6.3 新增测试与测试向量

```text
backend/spring-service/src/test/java/cn/codesentinel/controller/
  RuleControllerTest.java

backend/spring-service/src/test/java/cn/codesentinel/task/
  ReviewTaskOutboxRelayTest.java

backend/spring-service/src/test/java/cn/codesentinel/rule/
  RuleApiGuardTest.java
  RuleBindingServiceTest.java
  RuleCanonicalizerTest.java
  RuleDefinitionServiceTest.java
  RuleExecutionServiceTest.java
  RuleFindingValidatorTest.java
  RuleMySqlIT.java
  RuleResolutionServiceTest.java
  RuleSetServiceTest.java
  RuleSnapshotServiceTest.java
  RuleValidationServiceTest.java

test-vectors/custom-rules/
  generate_hash_vectors.py
  hash-vectors.json
```

### 6.4 新增文档

```text
docs/reports/Phase12_2_Migration_Record.md
docs/reports/Phase12_2_Implementation_Report.md
```

---

## 7. 测试与证据

### 7.1 执行命令

```text
cd backend/spring-service
mvn -o test
mvn -o -Pmysql-it verify
mvn -q -o -DskipTests test-compile

cd agent
python -m pytest -q
```

### 7.2 结果

| 套件 | 结果 | 证据 |
|---|---|---|
| Java 单元测试 | **643 passed / 0 failed / 0 skipped**，BUILD SUCCESS | `<TEMP>/opencode/p122/mvn_unit2.log` |
| Java MySQL IT | **643 unit + 83 IT run / 0 failed / 12 skipped**，BUILD SUCCESS | `<TEMP>/opencode/p122/mvn_mysql_it2.log` |
| Phase 12.2 MySQL IT | `RuleMySqlIT` **6/6 passed** | 同上 |
| Python | **2721 passed / 8 skipped / 1 warning** | `<TEMP>/opencode/p122/pytest2.log` |
| 编译 | `test-compile` 退出码 0 | 本轮执行 |

`mvn -Pmysql-it verify` 中 12 个 skipped 是既有的 `ReviewStatisticsAcceptanceDbIT`（需要外部验收数据，按设计跳过），不是 Phase 12.2 新增失败。

### 7.3 新增测试明细（100 单元 + 6 IT）

| 测试类 | 数量 | 覆盖重点 |
|---|---:|---|
| `RuleCanonicalizerTest` | 5 | 共享黄金向量、转义/排序/Unicode NFC、预算长度 |
| `RuleValidationServiceTest` | 11 | 规则键/版本/文本/glob/严重度/状态校验 |
| `RuleResolutionServiceTest` | 8 | 优先级、SHADOWED、预算排除、READY/DEGRADED、hash |
| `RuleFindingValidatorTest` | 10 | 来源/版本/快照一致性/严重度/冒用校验 |
| `RuleExecutionServiceTest` | 17 | 载荷、覆盖、总计、排除、幂等、409、统计 |
| `RuleSnapshotServiceTest` | 10 | 占位/完成写入、载荷校验、hash/仓库/任务不符 |
| `RuleApiGuardTest` | 4 | 401 优先于 503、开关、令牌匹配 |
| `RuleDefinitionServiceTest` | 8 | 创建/版本/状态/重复/查询 |
| `RuleSetServiceTest` | 8 | 创建/成员替换/修订号/锁/状态 |
| `RuleBindingServiceTest` | 8 | 绑定默认值/解绑/列表/有效预览只读 |
| `RuleControllerTest` | 5 | 路由、鉴权、camelCase 响应、错误码 |
| `ReviewTaskOutboxRelayTest` | 6 | 领取/发布/失败/恢复/告警/配置 |
| `RuleMySqlIT` | 6 | 真实 MySQL 唯一键、快照往返、执行幂等/统计、任务身份、Outbox SQL |

此外更新了 `ReviewTaskServiceTest`（15 个用例）、`PrContextServiceTest`、`PrContextControllerTest`、`CodeSentinelApplicationTests` 以及 Python 客户端/配置测试，全部通过。

### 7.4 迁移证据

见 `docs/reports/Phase12_2_Migration_Record.md`：

- 迁移前 14 项只读检查；
- 备份 SHA-256；
- 两个脚本退出码 0；
- 迁移后表/列/唯一键/行数核验；
- 2 条非阻塞 MySQL 1681 警告。

---

## 8. 风险与已知限制

### 8.1 部署配置（需运维执行）

- **令牌未写入本机 `.env`**：`REVIEW_CONTEXT_INTERNAL_TOKEN` 与 Python `JAVA_SERVICE_INTERNAL_TOKEN` 必须配置为同一非空值，否则 Java/Python 均按 fail-closed 启动失败。示例文件已更新，但本阶段未修改用户本地 `.env`。
- **启用顺序**：必须先执行 `custom_rules.sql` + `custom_rules_alter.sql`，再设置 `REVIEW_RULES_ENABLED=true`；否则规则 API 返回 503，任务创建也不会使用快照。
- **规则管理/历史查询令牌**：`REVIEW_RULES_INTERNAL_TOKEN`、`REVIEW_HISTORY_INTERNAL_TOKEN` 同样需要配置；为空时对应端点全部 401。

### 8.2 行为边界

- **规则默认关闭**：`REVIEW_RULES_ENABLED=false` 时规则 API 返回 `rules_disabled`，PrContext 的 `rules=null`。这是刻意的安全默认值，不代表功能失效。
- **历史任务无快照**：迁移前的旧任务没有 `rule_snapshot`；若重复 Webhook 触发旧任务，会按“确保 outbox 存在”的既定设计补发，但不会补建快照。PrContext 对这类任务返回 `UNAVAILABLE(snapshot_missing)`，直到同一 PR 的新 commit 创建新任务。
- **Outbox 为 at-least-once**：发布成功但状态更新丢失时可能重复投递；依赖 Worker 按 task id 幂等。达到告警阈值的行保持 `PENDING`，需要人工介入，没有自动死信队列。
- **无实时端到端验证**：本阶段未启动完整 Spring + Python + GitHub + DeepSeek 链路，也未在真实 PR 上执行自定义规则；这属于 Phase 12.6 验收范围。

### 8.3 数据与兼容性

- **2 条历史短 commit SHA**：`manualverify001`（15 字符）与 `phase52verify`（13 字符）。不影响唯一键，但后续统计/展示不得假设 40 字符。
- **`TINYINT(1)` 弃用警告**：MySQL 8.0.46 提示未来大版本移除显示宽度；当前功能正常，升级 MySQL 前建议改为 `TINYINT`/`BOOLEAN`。
- **设计文档路径漂移**：REV 3 中哈希向量路径仍写作 `test-cases/custom-rules/`；实际实现位于 `test-vectors/custom-rules/`，原因见 §1.3。未修改已接受的设计文档，避免篡改历史决策。
- **Report 新列无默认值的 raw SQL 插入**：生产 JPA 写入正常；任何手写 INSERT 必须显式提供 `rules_*_count` 或依赖默认值。测试夹具已修正。

### 8.4 测试覆盖边界

- RuleSet / RuleBinding 控制器为薄封装，主要逻辑由 Service 测试覆盖，尚无独立 MVC 测试。
- 未对真实 Redis 故障做 Chaos 测试；Outbox 失败/恢复通过单元测试和真实 MySQL 条件更新测试验证。
- Python 仅验证客户端令牌与配置，不包含规则执行逻辑。

---

## 9. Definition of Done

```text
[x] 功能已实现（Phase 12.2 范围内）
[x] 未破坏既有架构；偏差已记录
[x] 未硬编码 Secret
[x] 相关异常已处理，错误码明确
[x] 关键路径日志已加入（任务/快照/Outbox/规则/回执）
[x] 单元测试、MySQL IT、Python 回归均通过
[x] API / Schema / 数据库脚本已同步
[x] 数据库迁移已执行并留存记录
[x] 相关文档已新增
[x] 已运行编译与测试
[x] 未顺便加入无关功能
[x] 未执行 Git add/commit/push/merge
```

---

## 10. 最终判定

> **PASS WITH WARNINGS**

Phase 12.2 的核心交付已完成并通过验证，没有阻塞性缺陷或数据损坏。警告集中在：

1. fail-closed 令牌尚未写入本机运行环境；
2. 规则功能默认关闭，启用需按顺序配置；
3. 未进行 Phase 12.6 级别的真实端到端验收；
4. Outbox 为 at-least-once，需要运维关注告警阈值；
5. 两条历史短 SHA 与 MySQL 弃用提示属于既有/非阻塞数据质量事项。

在完成部署配置后，可进入 Phase 12.3；若要求“规则功能在真实 PR 上端到端可用”，则应先完成 Phase 12.3–12.6 的后续工作。
