# Phase 12.4-B/C 联合预检报告（Python 结果契约 + Java 契约加固）

> 项目：CodeSentinel（代码哨兵）
>
> 阶段：Phase 12.4-B/C 联合预检（只读调查）
>
> 设计依据：`docs/reports/Phase12_1_B_Custom_Rules_Architecture_Design.md`（ACCEPTED REV 3.1）
>
> 前置实现：`docs/reports/Phase12_4_A1_Implementation_Report.md`、`docs/reports/Phase12_4_A2_Implementation_Report.md`
>
> 实施分支：`feature/phase12-4-python-snapshot-ingestion`
>
> 报告状态：**FINAL / READ-ONLY**
>
> 结论：**B/C 必须先统一 SHADOWED 与 UNAVAILABLE 语义，再由 Java 服务端强制校验；Python 当前尚未实现任何结果契约。**

---

## 0. 结论速览

### 0.1 标记说明

本报告对每条结论标注来源：

| 标记 | 含义 |
|---|---|
| `[已实现]` | 当前代码已经存在并生效 |
| `[已测试]` | 当前测试已经覆盖并通过（仅指已有测试，不代表本轮运行） |
| `[设计要求]` | REV 3.1 或项目规范的要求，未必已实现 |
| `[缺失]` | 当前代码/测试没有实现，或实现与要求冲突 |
| `[建议]` | 本报告推荐方案，尚未实现 |

### 0.2 五个核心结论

| # | 结论 | 性质 |
|---|---|---|
| 1 | Java 结果接收契约已经实现得比较完整，但 **SHADOWED 与 winner 共享 `rule_key` 时结果永远无法通过校验** | `[已实现]` + `[缺失]` |
| 2 | Python 当前只有快照读取与状态闸门，**没有 `rule_execution` DTO、没有 Finding 归属字段、没有结果构建器、没有提交 `rule_execution`** | `[缺失]` |
| 3 | Java 结果路径**没有重新校验快照完整性**，因此带 UNAVAILABLE 快照的任务仍可能被接受为 COMPLETE；Java 也不强制 review 状态为 DEGRADED | `[已实现]` + `[缺失]` |
| 4 | `excluded[]` 当前要求按 `(rule_key, rule_version, reason)` **集合完全一致**；顺序无关，`source_rule_set_id` 只要求非空、不参与比较；重复项会被拒绝 | `[已实现]` |
| 5 | 任务、快照、Outbox 在同一事务内写入；Python 读取的是冻结快照；但 **PrContext 使用当前 `review.rules.enabled` 决定是否返回已有快照**，存在开关切换导致冻结规则被隐藏的风险 | `[已实现]` + `[缺失]` |

### 0.3 推荐方向

```text
B：Python 结果契约（纯模型 + 构建器 + 序列化 + 测试）
    不实现 Prompt 注入、不实现 LLM 规则执行、不改变现有审查输出

C：Java 契约加固
    C1 修复 SHADOWED 结果校验
    C2 结果路径重新校验快照 + 状态一致性
    C3 Finding 归属与 review 状态加固
    C4 PrContext 以快照存在性为准
    C5 端到端契约测试 + 共享 fixture

12.5：真正的规则执行、Prompt 注入、归因与结果提交
```

---

## 1. 本次检查的 Git 状态

### 1.1 开工状态

```text
branch: feature/phase12-4-python-snapshot-ingestion
HEAD:   8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2
```

`git status --short` 汇总：

| 类型 | 数量 |
|---|---:|
| 已跟踪修改（` M`） | 31 |
| 未跟踪（`??`） | 45 |
| 合计 | 76 |
| 删除（`D`） | 0 |
| 重命名（`R`） | 0 |

说明：

- 与 A2 报告完成后的预期一致：31 个已跟踪修改、45 个未跟踪文件、0 个删除/重命名。
- 45 个未跟踪文件包含 A1/A2 新增的 `agent/app/rules/`、`agent/tests/`、`test-vectors/custom-rules/`、Phase 12.2/12.3 的 Java 文件以及 A2 报告。
- `docs/DEVELOPMENT_STATUS.md` 处于已修改状态，但本轮**没有修改**它。
- 本轮只新增 `docs/reports/Phase12_4_BC_Preflight_Report.md`，不修改任何业务代码、测试、SQL、配置或共享向量。

### 1.2 本轮禁止操作确认

本轮未执行：

```text
git stash
git reset
git clean
git checkout / git switch
git add
git commit
git push
git merge
自动格式化 / 代码生成
```

本轮只执行只读调查命令：

```text
git rev-parse
git status --short
Get-ChildItem
Select-String
Get-Content
Read
```

### 1.3 与历史记录的差异

无。分支、HEAD、已跟踪修改数、未跟踪数均与 A2 完成后的记录一致。

---

## 2. 检查文件范围

### 2.1 规范与设计

| 文件 | 检查重点 |
|---|---|
| `AGENTS.md` | 架构边界、MVP 范围、Finding 规范、Validator、数据库、Git 约束 |
| `docs/PROJECT_DESIGN.md` | Finding 统一结构、严重度/置信度、MySQL 历史模型 |
| `docs/DEVELOPMENT_WORKFLOW.md` | 小任务流程、Phase 越界约束、测试与验收原则 |
| `docs/reports/Phase12_1_B_Custom_Rules_Architecture_Design.md` | REV 3.1 §6.2、§6.4、§8.4–8.6、§10.2–10.7、§11.3–11.5、§16、§17 |
| `docs/reports/Phase12_4_A1_Implementation_Report.md` | A1 已实现边界、已知风险 R1/R3/R4/R5/R7 |
| `docs/reports/Phase12_4_A2_Implementation_Report.md` | canonical hash 一致性、runtime 未接线、已知限制 |

### 2.2 Java 生产代码

| 文件 | 检查重点 |
|---|---|
| `controller/ReviewResultController.java` | 结果接收入口、内部令牌、HTTP 状态码 |
| `task/ReviewResultRequest.java` | 顶层结果字段 |
| `task/ReviewResultFinding.java` | Finding 字段与可空性 |
| `task/ReviewResultService.java` | 结果校验、Finding 校验、幂等、重复提交 |
| `task/RuleResultPersistenceService.java` | rule-aware 结果事务 |
| `task/ReviewHistoryService.java` | Finding 持久化、rule_source/version 写入 |
| `task/ReviewTaskService.java` | 任务/快照/Outbox 事务 |
| `task/ReviewTaskOutboxRelay.java` | Redis 发布失败重试 |
| `task/ReviewTaskOutbox.java` | Outbox 幂等键与不可变 payload |
| `task/ReviewResultDelivery.java` | 结果幂等键与 `rule_execution_json` |
| `task/ReviewReport.java` | 规则执行汇总列 |
| `task/ReviewFinding.java` | `rule_source`/`rule_version` 列 |
| `rule/RuleExecutionService.java` | 结果校验、执行记录持久化、覆盖率 |
| `rule/RuleFindingValidator.java` | CUSTOM/AI/STATIC 归属校验 |
| `rule/RuleSnapshotService.java` | 快照创建、PrContext 读取、结果读取、排除一致性 |
| `rule/RuleResolutionService.java` | winner/SHADOWED/预算排除生成 |
| `rule/RulePayload.java` | 快照 payload 结构 |
| `rule/RulePayloadItem.java` | 快照 item 结构 |
| `rule/RulePayloadExclusion.java` | 排除项结构 |
| `rule/dto/RuleExecutionPayload.java` | Python 结果执行 payload |
| `rule/dto/RuleExecutionResponse.java` | 查询响应 |
| `rule/ReviewRuleExecution.java` | 执行记录实体与唯一键 |
| `rule/RuleExecutionStatus.java` | 单规则执行状态 |
| `rule/RuleExecutionTaskStatus.java` | 任务级执行状态 |
| `rule/RuleExclusionReason.java` | 排除原因码 |
| `rule/RuleSource.java` | `AI`/`CUSTOM`/`STATIC` |
| `prcontext/PrContextService.java` | rulesEnabled 与快照读取 |
| `prcontext/PrContextResponse.java` | PrContext 响应结构 |
| `config/ReviewRulesProperties.java` | 规则开关与预算 |
| `resources/db/custom_rules.sql` | 快照/执行表/唯一键 |
| `resources/db/custom_rules_alter.sql` | `review_finding`/`review_report`/`review_result_delivery` 扩展列 |

### 2.3 Java 测试

| 文件 | 检查重点 |
|---|---|
| `rule/RuleExecutionServiceTest.java` | 结果校验、SHADOWED、UNAVAILABLE、PARTIAL |
| `rule/RuleFindingValidatorTest.java` | Finding 归属 |
| `rule/RuleSnapshotServiceTest.java` | 快照读取、SHADOWED、hash 失败 |
| `rule/RuleResolutionServiceTest.java` | winner/SHADOWED 生成 |
| `rule/RuleMySqlIT.java` | 执行记录幂等、统计、快照持久化 |
| `task/ReviewResultServiceTest.java` | 结果接收、幂等、冲突 |
| `task/ReviewResultControllerTest.java` | 入口鉴权与状态码 |
| `task/ReviewHistoryServiceTest.java` | Finding/规则字段持久化 |

### 2.4 Python 生产代码

| 文件 | 检查重点 |
|---|---|
| `agent/app/rules/models.py` | 快照 DTO、枚举、`extra="allow"` |
| `agent/app/rules/gate.py` | READY/DEGRADED/UNAVAILABLE 状态闸门 |
| `agent/app/rules/canonical.py` | A2 canonical hash；`verify_payload_hash` |
| `agent/app/schemas/pr_context.py` | `rulesEnabled` / `rules` 反序列化 |
| `agent/app/context/pr_context_client.py` | PrContext 获取与校验 |
| `agent/app/schemas/review.py` | `ReviewTaskResult` / `ReviewFinding` |
| `agent/app/services/review_service.py` | 审查编排、上下文加载、状态聚合 |
| `agent/app/worker/java_client.py` | 结果提交 payload |
| `agent/app/worker/handler.py` | 提交结果与标记完成 |
| `agent/app/worker/consumer.py` | 失败重试与重新入队 |
| `agent/app/worker/models.py` | Redis 任务消息 |

### 2.5 Python 测试与共享向量

| 文件 | 检查重点 |
|---|---|
| `agent/tests/test_rule_models.py` | 快照 DTO |
| `agent/tests/test_rule_gate.py` | 状态闸门、SHADOWED |
| `agent/tests/test_rule_canonical.py` | A2 跨语言 hash |
| `agent/tests/test_pr_context_schemas.py` | PrContext 反序列化 |
| `agent/tests/test_pr_context_client.py` | PrContext HTTP 客户端 |
| `agent/tests/test_review_service.py` | 审查编排与 DEGRADED |
| `test-vectors/custom-rules/hash-vectors.json` | 现有共享 hash fixture |
| `test-vectors/custom-rules/generate_hash_vectors.py` | 第三份 canonical 实现（A2 已知限制） |

---

## 3. Java 当前结果契约

### 3.1 入口与鉴权

`[已实现]` `POST /api/tasks/{taskId}/result` 由 `ReviewResultController.receiveResult()` 处理：

- 需要 `X-Internal-Token`；
- 服务端 token 为空时拒绝所有请求；
- 无效 token 返回 401；
- 首次接收返回 202，相同重复投递返回 200，冲突返回 409，非法 payload 返回 422，任务不存在返回 404。

证据：

```text
ReviewResultController.java:84-101   receiveResult
ReviewResultController.java:110-117  422/409 映射
ReviewResultController.java:119-126  token 校验
```

### 3.2 顶层结果字段

`[已实现]` `ReviewResultRequest`：

```json
{
  "commit_sha": "...",
  "status": "COMPLETED | DEGRADED",
  "findings": [],
  "rule_execution": { ... }
}
```

约束：

| 字段 | Java 类型 | 必填 | 说明 |
|---|---|---|---|
| `commit_sha` | `String` | 是 | 必须非空白，且必须等于任务 `commitSha` |
| `status` | `String` | 是 | 只允许 `COMPLETED` / `DEGRADED`，大小写敏感 |
| `findings` | `List<ReviewResultFinding>` | 是 | 必须非 null，可为空列表 |
| `rule_execution` | `RuleExecutionPayload` | 否 | 但存在带归属 Finding 时必需 |

证据：

```text
ReviewResultRequest.java:18-22
ReviewResultService.java:79-87
ReviewResultService.java:341-363
ReviewResultService.java:133-155
```

### 3.3 `rule_execution` 结构

`[已实现]` `RuleExecutionPayload`：

```json
{
  "schema_version": 1,
  "snapshot_id": 42,
  "status": "COMPLETE | PARTIAL | UNAVAILABLE | NOT_APPLICABLE",
  "totals": {
    "checked_count": 0,
    "skipped_count": 0,
    "failed_count": 0,
    "budget_excluded_count": 0
  },
  "excluded": [
    {
      "rule_key": "PROJ-AUTH-001",
      "rule_version": 3,
      "source_rule_set_id": 10,
      "reason": "SHADOWED"
    }
  ],
  "records": [
    {
      "rule_key": "PROJ-AUTH-001",
      "rule_version": 3,
      "status": "CHECKED | SKIPPED | FAILED | BUDGET_EXCLUDED",
      "reason": null,
      "finding_count": 1,
      "duration_ms": 12
    }
  ]
}
```

证据：

```text
RuleExecutionPayload.java:14-51
RuleExecutionTaskStatus.java:8-23
RuleExecutionStatus.java:7-12
RuleExclusionReason.java:7-13
```

### 3.4 两个不同层级的状态

`[已实现]` 必须区分：

| 层级 | 字段 | 允许值 | 作用 |
|---|---|---|---|
| 审查结果状态 | `status` | `COMPLETED` / `DEGRADED` | AI 审查整体是否降级 |
| 规则执行状态 | `rule_execution.status` | `COMPLETE` / `PARTIAL` / `UNAVAILABLE` / `NOT_APPLICABLE` | 规则执行是否完整 |

两者没有 Java 强制的一致性约束。当前 Java 不要求：

```text
rule_execution.status == PARTIAL / UNAVAILABLE
    => review status == DEGRADED
```

`[缺失]` 这是 C 阶段应补的服务端约束。

### 3.5 `rule_execution` 校验规则

`[已实现]` `RuleExecutionService.validate()` 的实际规则：

| 检查 | 规则 | 证据 |
|---|---|---|
| payload 非空 | 必须存在 | `RuleExecutionService.java:66-68` |
| `schema_version` | 必须等于 1 | `:69-72` |
| 任务级状态 | 必须是四个枚举之一，大小写不敏感 | `:73-77` |
| `snapshot_id` | 快照存在且 payload 非 null 时必须匹配；快照不存在时不检查 | `:78-83` |
| COMPLETE/PARTIAL | 必须有任务快照 | `:84-88` |
| records | 不能含 null；`rule_key` 非空；同一 `rule_key` 不得重复 | `:90-104` |
| record 版本 | `rule_version >= 1` | `:235-237` |
| record finding_count | 必须非负，且等于 CUSTOM Finding 按 `rule_id#rule_version` 的计数 | `:106-112`, `:388-399` |
| record 状态 | 必须是四个枚举之一 | `:230-234` |
| CHECKED | 不得带 reason | `:243-246` |
| SKIPPED | reason 必须是 `LANGUAGE_MISMATCH` / `PATH_MISMATCH` / `DISABLED` | `:31-32`, `:248-252` |
| FAILED | reason 必须是 `PROMPT_RENDER_ERROR` / `INTERNAL_ERROR` | `:33-34`, `:253-257` |
| BUDGET_EXCLUDED | reason 必须是三个预算码之一 | `:35-38`, `:258-262` |
| excluded 字段 | `rule_key` 非空、`rule_version >= 1`、`source_rule_set_id` 非 null | `:271-279` |
| excluded reason | 必须是 `SHADOWED` / `INVALID_RULE` / 三个预算码之一 | `:39-44`, `:280-282` |
| excluded 重复 | `(rule_key, rule_version)` 不得重复 | `:283-286` |
| 非预算排除 | 不得存在同 `rule_key` 的 execution record | `:287-292` |
| 预算排除 | 必须存在同 `rule_key` 的 `BUDGET_EXCLUDED` record | `:293-300` |
| excluded 与快照 | 快照存在时，`(rule_key, rule_version, reason)` 集合必须完全一致 | `:302-317` |
| 覆盖率 | COMPLETE/PARTIAL 时，每个快照 item 必须有一条同版本 record | `:333-345` |
| 未知 record | 只允许 `BUDGET_EXCLUDED` | `:346-353` |
| totals | 四项必填，且必须等于 records 的计数 | `:356-375` |
| COMPLETE | 不得有 FAILED 或 BUDGET_EXCLUDED | `:376-380` |
| PARTIAL | 必须至少有一个 FAILED 或 BUDGET_EXCLUDED | `:381-385` |
| UNAVAILABLE/NOT_APPLICABLE | 不得包含 records | `:325-331` |

### 3.6 Finding 归属校验

`[已实现]` `RuleFindingValidator.validate()`：

| `rule_source` | 规则 |
|---|---|
| null / 空白 | 允许；但 `rule_version` 必须为 null；**不检查 `rule_id` 是否命中快照** |
| `CUSTOM` | `rule_id` 必须匹配 `^[A-Z][A-Z0-9_-]{2,63}$`；`rule_version >= 1`；必须存在于任务快照；版本必须一致；`severity` 必须等于快照 severity |
| `AI` / `STATIC` | `rule_version` 必须为 null；`rule_id` 不得命中任务快照 |
| 其他 | 422 |

证据：

```text
RuleFindingValidator.java:33-62
RuleFindingValidator.java:64-87
```

`[缺失]` 关键绕过：`rule_source` 为 null 时直接返回，不检查 `rule_id` 是否命中快照。因此自定义 Finding 可以被伪装成“历史 Finding”，同时绕过 `rule_execution` 必需性（见 §3.8）。

### 3.7 Finding 字段校验

`[已实现]` `ReviewResultService.validateFinding()`：

- `category`：`BUG` / `SECURITY` / `PERFORMANCE` / `QUALITY`
- `severity`：`CRITICAL` / `HIGH` / `MEDIUM` / `LOW` / `INFO`
- `confidence`：0.0–1.0
- `rule_id` / `title` / `file_path` / `description` / `reason` / `suggestion`：非空白
- `start_line >= 1`
- `end_line >= start_line`
- `references`：非 null，可为空列表

证据：

```text
ReviewResultService.java:365-404
ReviewResultFinding.java:20-34
```

### 3.8 `rule_execution` 的必需性

`[已实现]`：

```java
requiresRuleExecution(findings) =
    findings.anyMatch(f -> f.ruleSource() != null && !f.ruleSource().isBlank())
```

- 只要有一个 Finding 带非空 `rule_source`，就必须提交 `rule_execution`；
- 否则 `422 "rule_execution is required for attributed findings"`。

证据：

```text
ReviewResultService.java:152-155
ReviewResultService.java:215-220
```

`[缺失]`：

- 如果任务有快照，但 Python 提交的 Finding 都不带 `rule_source`（包括把 CUSTOM 伪装成 null），则 `rule_execution` 不是必需的；
- Java 没有“任务有快照就必须提交 rule_execution”的规则；
- 因此 Python 可以完全跳过规则执行上报，仍然得到 202/200。

### 3.9 持久化与幂等

`[已实现]`：

```text
review_result_delivery  唯一键 (task_id, commit_sha)
review_report           唯一键 task_id
review_rule_execution   唯一键 (task_id, rule_key, rule_version)
```

首次接收：

```text
BEGIN
  INSERT review_result_delivery (... rule_execution_json ...)
  ensureHistory -> review_report + review_finding
  persist rule_execution rows + applyRuleSummary
COMMIT
```

失败语义：

- 任一执行记录写入失败 → 整个结果接收事务回滚 → 5xx → Python 重试；
- 相同 delivery 重复投递：
  - `status` + `findings_json` + `rule_execution_json` 完全相同 → 200 duplicate；
  - `rule_execution_json` 缺失而请求有值 → `fillMissingExecution` 补写；
  - 已有 `rule_execution_json` 而请求没有 → 409；
  - 内容不同 → 409。
- 执行记录：
  - 已存在且 status/reason/finding_count/duration_ms 完全相同 → 跳过；
  - 不同 → 409。

证据：

```text
ReviewResultService.java:157-212
ReviewResultService.java:294-339
RuleResultPersistenceService.java:41-98
RuleExecutionService.java:128-173
ReviewResultDelivery.java:29-34, 116-128
ReviewRuleExecution.java:20-25
```

### 3.10 快照读取路径与结果校验路径的差异

`[已实现]` 有两条不同的快照读取路径：

| 路径 | 方法 | 是否重新校验 hash/任务/仓库/schema/规则类型 | 返回状态来源 |
|---|---|---|---|
| PrContext | `RuleSnapshotService.loadForPrContext()` | 是 | 校验失败时 `withUnavailable(...)` |
| 结果校验 | `RuleSnapshotService.getSnapshotResponse()` | **否** | 数据库 `rule_snapshot.status` + `payload_json` |

证据：

```text
RuleSnapshotService.java:132-180   loadForPrContext
RuleSnapshotService.java:203-224   getSnapshotResponse
RuleSnapshotService.java:226-232   parse（失败返回 null）
RulePayload.java:32-36             withUnavailable 保留 items/excluded/hash
```

后果：

- `loadForPrContext()` 发现 hash 不匹配时，只在内存中返回 `UNAVAILABLE`，**不回写数据库**；
- 结果路径 `getSnapshotResponse()` 读到的仍是原始 `READY/DEGRADED` 和原始 items；
- 因此 Python 在 PrContext 看到 UNAVAILABLE 后，Java 结果路径仍可能接受 COMPLETE；
- `getSnapshotResponse()` 解析失败时返回空 items/excluded，但状态仍取数据库行，COMPLETE 仍可能通过（零 item + 零 record）。

### 3.11 对“Java 当前要求哪些字段/如何处理”的直接回答

| 问题 | 实际答案 |
|---|---|
| Java 要求 Python 提交哪些字段？ | 顶层 `commit_sha`、`status`、`findings`；有归属 Finding 时 `rule_execution`。`rule_execution` 内需要 `schema_version=1`、`status`、`totals`；`records`/`excluded` 可省略但会按空列表处理 |
| COMPLETE / DEGRADED 如何校验？ | `status` 只有 `COMPLETED`/`DEGRADED`；`rule_execution.status` 另有 `COMPLETE/PARTIAL/UNAVAILABLE/NOT_APPLICABLE`。两者独立，Java 不强制一致性 |
| items 与 excluded 的 `rule_key` 是否允许重叠？ | 快照读取允许 SHADOWED 与 winner 重叠；结果校验当前不允许任何非预算排除与 record 同 key，因此 SHADOWED 实际不可提交 |
| SHADOWED 如何参与结果校验？ | 必须原样出现在 `excluded[]`；但同 key 的 winner 又必须有一条 record；`validateExclusions()` 会拒绝该 record，形成死锁 |
| UNAVAILABLE 快照如何处理？ | PrContext 返回 `status=UNAVAILABLE`，items 仍保留但 Python gate 不暴露；结果路径不检查快照状态，COMPLETE 仍可能被接受 |
| `withUnavailable` 是否允许 COMPLETE？ | Java 当前允许（因为没有检查快照状态）；设计不允许 |
| `excluded` 是否必须与快照完全一致？ | 快照存在时，`(rule_key, rule_version, reason)` 集合必须完全一致；顺序无关；`source_rule_set_id` 只要求非空、不比较 |
| Finding 的 `rule_source`/`rule_version`/`severity` 是否由服务端控制？ | 服务端**校验**，不覆盖：CUSTOM 的 version/severity 必须等于快照；AI/STATIC 不得命中快照；null source 绕过快照检查 |
| 重复提交时如何处理 `rule_execution`？ | delivery 唯一键 + JSON 字符串比较；执行记录唯一键 + 字段比较；相同则幂等，不同则 409；缺失可补写 |

---

## 4. Python 当前结果契约

### 4.1 `ReviewTaskResult` / `ReviewFinding`

`[已实现]` `agent/app/schemas/review.py`：

```python
class ReviewFinding(BaseModel):
    category: Category
    severity: Severity
    confidence: float
    rule_id: str
    title: str
    file_path: str
    start_line: int
    end_line: int
    description: str
    reason: str
    suggestion: str
    references: list[str]

class ReviewTaskResult(BaseModel):
    task_id: int
    status: str
    report: dict
    findings: list[ReviewFinding]
```

证据：

```text
agent/app/schemas/review.py:29-41
agent/app/schemas/review.py:44-50
```

`[缺失]`：

- `ReviewFinding` 没有 `rule_source` / `rule_version`；
- `ReviewTaskResult` 没有 `rule_execution`；
- `status` 是自由字符串，不是枚举；
- 没有规则执行状态、totals、records、excluded 的 Python DTO。

### 4.2 A1 快照 DTO 与状态闸门

`[已实现]` `agent/app/rules/models.py`：

```text
RuleSnapshotStatus: READY / DEGRADED / UNAVAILABLE
RuleDetectionType:  PROMPT / PATTERN
RuleExclusion:      rule_key / rule_version / source_rule_set_id / reason
RuleSpec:           rule_key / rule_version / category / severity / languages /
                    path_globs / detection_type / title / description /
                    instruction / pattern / references
RulePayload:        schema_version / snapshot_id / task_id / repository / hash /
                    status / reason / excluded_count / excluded / items
```

证据：

```text
agent/app/rules/models.py:23-96
```

`[已实现]` `gate_rules(rules_enabled, rules)`：

| 输入 | executable_items | status | unavailable_reason |
|---|---|---|---|
| `rules_enabled=False` | 空 | `None` | `None` |
| `rules_enabled=True`, `rules=None` | 空 | `None` | `None` |
| `READY` | 全部 items | `READY` | `None` |
| `DEGRADED` | 全部 items | `DEGRADED` | `None` |
| `UNAVAILABLE` | **空** | `UNAVAILABLE` | `rules.reason` |
| 未知状态 | 空 | 原值 | `rules.reason` |

证据：

```text
agent/app/rules/gate.py:42-98
```

`[缺失]`：

- `rules_enabled=True` 且 `rules=None` 时，gate 不返回 `UNAVAILABLE` / `snapshot_missing`；设计 §11.5 要求按 UNAVAILABLE + DEGRADED 处理；
- gate 不校验 `detection_type == PROMPT`、`pattern is None`、`languages` 枚举、`instruction` 非空；
- gate 不调用 A2 的 `verify_payload_hash()`。

### 4.3 规则在 `ReviewService` 中被丢弃

`[已实现]` `ReviewService._load_context()`：

```python
pr_context = await self.pr_context_client.fetch(request.task_id)
context = self.context_builder.build(pr_context)
context = self._apply_context_budget(context)
return context, summary
```

证据：

```text
agent/app/services/review_service.py:276-321
```

`CodeContextBuilder.build(pr_context)` 只消费文件/内容，不消费 `pr_context.rules`；`_load_context()` 的返回类型是 `tuple[CodeContext | None, dict]`，没有把 `PrContext.rules` 传出去。

`[缺失]`：

- `gate_rules()` 在生产代码中没有任何调用点；
- `ReviewService` 不根据规则状态降级；
- `ReviewService` 不产生任何规则执行记录；
- `ReviewService` 的 `DEGRADED` 只来自 context / static analysis。

### 4.4 审查状态聚合

`[已实现]` `ReviewService.review()`：

```python
context_degraded = context_report["degraded"]
static_degraded = ...
degraded = context_degraded or static_degraded
result = ReviewTaskResult(
    task_id=request.task_id,
    status=STATUS_DEGRADED if degraded else STATUS_COMPLETED,
    report=report,
    findings=findings,
)
```

证据：

```text
agent/app/services/review_service.py:187-229
```

`[缺失]`：

- 没有 `rule_degraded`；
- UNAVAILABLE / PARTIAL / DEGRADED 快照不会让 review 变成 DEGRADED；
- 因此“规则不可用但上下文正常”的任务当前会报告 `COMPLETED`。

### 4.5 结果提交

`[已实现]` `JavaServiceClient.submit_result()` 发送：

```json
{
  "commit_sha": "...",
  "status": "COMPLETED | DEGRADED",
  "findings": [ ... ]
}
```

证据：

```text
agent/app/worker/java_client.py:55-76
```

`[缺失]`：

- 不发送 `rule_execution`；
- 不发送 `report`（这是既有设计，report 只在 Python 本地）；
- `findings` 没有 `rule_source` / `rule_version`。

### 4.6 Worker 失败与重试

`[已实现]`：

```text
TaskHandler.handle()
  -> mark_running
  -> ai_client.review()
  -> java_client.submit_result()
  -> mark_completed

submit_result 失败 -> 异常向上抛
  -> RedisTaskConsumer._handle_task_failure()
  -> java_client.report_failure()
  -> 如果 retry=true: redis.rpush(同一队列, 同一 TaskMessage)
```

证据：

```text
agent/app/worker/handler.py:30-49
agent/app/worker/consumer.py:65-101
agent/app/worker/java_client.py:136-145
```

重试复用同一个 `taskId`、同一个 `commitSha`；PrContext 读取同一份冻结快照，不会重新解析规则。

`[缺失]`：

- `submit_result` 返回 409 时，`JavaServiceClient` 返回 `{"status_code": 409, "conflict": true}`，`TaskHandler` 仍会继续 `mark_completed`；这是既有 Phase 9/10 行为，但与“规则结果冲突”结合时会把任务标记为 COMPLETED 而结果并未更新；
- 重试使用同一 `TaskMessage`，不会重新生成快照（正确），但也没有显式的“快照版本”日志字段。

### 4.7 对“Python 当前结果契约”的直接回答

| 问题 | 实际答案 |
|---|---|
| A1 的 `RulePayload` 如何传递到执行阶段？ | **没有传递**。`PrContext` 解析了 `rules`，但 `ReviewService._load_context()` 只返回 `CodeContext`，rules 被丢弃 |
| READY / DEGRADED / UNAVAILABLE 分别如何处理？ | `gate_rules()` 已实现三种语义；但生产代码未调用。UNAVAILABLE 不暴露 items；DEGRADED 暴露 items + excluded；READY 暴露 items |
| 当前 Python 是否已有 `rule_execution` 结果结构？ | **没有** |
| Finding 是否能携带规则来源和版本？ | **不能**；`ReviewFinding` 没有 `rule_source` / `rule_version` |
| 规则执行状态如何表示？ | **没有**；只有 review 的 `COMPLETED` / `DEGRADED` |
| 结果如何提交给 Java？ | `POST /api/tasks/{taskId}/result`，只发 `commit_sha` / `status` / `findings` |
| 失败重试是否复用相同快照？ | 是；同一 taskId + PrContext 冻结快照 |
| 是否可能出现规则未执行但报告 COMPLETE？ | **可能**：Python 完全不提交 `rule_execution`，Java 仍接受；或者 Python 提交全 CHECKED 但没有真实执行，Java 无法证明 |

---

## 5. 跨语言字段对照表

### 5.1 快照 payload（Java -> Python）

| 概念 | Java | Python | 一致性 |
|---|---|---|---|
| 外层容器 | `RulePayload` record | `RulePayload` BaseModel | `[已实现]` snake_case 一致 |
| `schema_version` | `int` | `int` | 一致；Python 未限制必须为 1 |
| `snapshot_id` | `long` | `int` | 一致 |
| `task_id` | `long` | `int` | 一致 |
| `repository` | `String` | `str` | 一致 |
| `hash` | `String` | `str` | 一致 |
| `status` | `String`（无读取校验） | `RuleSnapshotStatus` 枚举 | 未知值：Java 放行，Python 拒绝整个 PrContext |
| `reason` | `String` 可空 | `str \| None` | 一致 |
| `excluded_count` | `int` | `int >= 0` | 一致 |
| `excluded` | `List<RulePayloadExclusion>` | `list[RuleExclusion]` | 字段一致 |
| `items` | `List<RulePayloadItem>` | `list[RuleSpec]` | 字段一致 |
| 未知字段 | `@JsonIgnoreProperties(ignoreUnknown=true)` 丢弃 | `extra="allow"` 保留 | 行为不同，但均不报错 |
| 列表 null | 构造器转空列表 | 默认空列表 | 一致 |
| `instruction` | `String` 可空 | `str \| None` | 一致 |
| `pattern` | `String` 可空 | `str \| None` | 一致 |
| `languages` | `List<String>` | `list[str]` | 类型一致；Python 不校验枚举 |
| `detection_type` | `String` | `RuleDetectionType` | 未知值 Java 可能放行，Python 拒绝 |
| `category` | `String` | `Category` | 值一致 |
| `severity` | `String` | `Severity` | 值一致 |

### 5.2 结果信封（Python -> Java）

| 概念 | Java | Python | 一致性 |
|---|---|---|---|
| 任务 ID | path variable | `task_id` 字段（不发送） | 提交时使用 path |
| `commit_sha` | `String` | `ReviewTaskResult` 无此字段；`submit_result` 参数传入 | 一致 |
| `status` | `String`，`COMPLETED`/`DEGRADED` | `status: str` | 值一致；Python 无枚举 |
| `findings` | `List<ReviewResultFinding>` | `list[ReviewFinding]` | 基本一致 |
| `rule_execution` | `RuleExecutionPayload` 可空 | **不存在** | `[缺失]` |
| `report` | 不接受顶层 `report` | `ReviewTaskResult.report` | Python 不发送；既有设计 |

### 5.3 Finding 对照

| 字段 | Java `ReviewResultFinding` | Python `ReviewFinding` | 一致性 |
|---|---|---|---|
| `category` | `String` | `Category` | 一致 |
| `severity` | `String` | `Severity` | 一致 |
| `confidence` | `Double` | `float` | 一致 |
| `rule_id` | `String` | `str` | 一致 |
| `title` | `String` | `str` | 一致 |
| `file_path` | `String` | `str` | 一致 |
| `start_line` | `Integer` | `int` | 一致 |
| `end_line` | `Integer` | `int` | 一致 |
| `description` | `String` | `str` | 一致 |
| `reason` | `String` | `str` | 一致 |
| `suggestion` | `String` | `str` | 一致 |
| `references` | `List<String>` | `list[str]` | 一致 |
| `rule_source` | `String` 可空 | **不存在** | `[缺失]` |
| `rule_version` | `Integer` 可空 | **不存在** | `[缺失]` |

### 5.4 规则执行对照

| 概念 | Java | Python | 一致性 |
|---|---|---|---|
| `rule_execution.schema_version` | `Integer`，必须 1 | **不存在** | `[缺失]` |
| `rule_execution.snapshot_id` | `Long`，可空 | **不存在** | `[缺失]` |
| `rule_execution.status` | `String`，四个枚举 | **不存在** | `[缺失]` |
| `totals` | 四个 `Integer` | **不存在** | `[缺失]` |
| `records` | `List<Record>` | **不存在** | `[缺失]` |
| `excluded` | `List<Exclusion>` | **不存在** | `[缺失]` |
| 单规则状态 | `CHECKED/SKIPPED/FAILED/BUDGET_EXCLUDED` | **不存在** | `[缺失]` |
| 任务级状态 | `COMPLETE/PARTIAL/UNAVAILABLE/NOT_APPLICABLE` | **不存在** | `[缺失]` |

### 5.5 枚举与大小写

| 枚举 | Java 处理 | Python 处理 | 风险 |
|---|---|---|---|
| `RuleExecutionTaskStatus` | `parse()` trim + uppercase；未知 -> null -> 422 | 未实现 | B 需要对齐 |
| `RuleExecutionStatus` | `parseStatus()` trim + uppercase；未知 -> null -> 422 | 未实现 | B 需要对齐 |
| `RuleSource` | `parse()` trim + uppercase；未知 -> null -> 422 | 未实现 | B 需要对齐 |
| `RuleSnapshotStatus` | 数据库/JSON 为 String；读取路径不校验 | 严格枚举；未知 -> ValidationError | 未知状态会让整个 PrContext 失败 |
| `RuleCategory` / `RuleSeverity` | 枚举；Jackson 名称匹配 | 枚举；Pydantic 值匹配 | 一致 |
| `RuleDetectionType` | 枚举；解析时拒绝 PATTERN | 枚举含 PATTERN；gate 不拒绝 | Python 防御不足 |

### 5.6 null / 空数组 / 缺失字段

| 场景 | Java | Python | 结论 |
|---|---|---|---|
| 快照 `excluded=null` | 构造器转空列表 | 默认空列表 | 一致 |
| 快照 `items=null` | 构造器转空列表 | 默认空列表 | 一致 |
| 结果 `findings=null` | 422 | Pydantic 拒绝 | 一致 |
| 结果 `findings=[]` | 允许 | 允许 | 一致 |
| `rule_execution=null` | 可选 | 不存在 | `[缺失]` |
| `rule_execution.records=null` | 转空列表 | 不存在 | `[缺失]` |
| `rule_execution.excluded=null` | 转空列表 | 不存在 | `[缺失]` |
| `rule_execution.totals=null` | 422 | 不存在 | `[缺失]` |
| `rule_execution.snapshot_id=null` | 允许（快照存在时也不校验） | 不存在 | Java 过宽 |
| `rule_source` 缺失 | 视为 null（历史 Finding） | 不存在 | `[缺失]` |
| `rule_version` 缺失 | null | 不存在 | `[缺失]` |

### 5.7 快照 hash 与 excluded

| 项目 | Java | Python | 结论 |
|---|---|---|---|
| hash 算法 | `RuleCanonicalizer` v1 | `app.rules.canonical` v1 | A2 已对齐 |
| PrContext 读取时重算 | 是 | 否 | Java 单独校验 |
| 结果接收时重算 | **否** | 否 | `[缺失]` |
| `verify_payload_hash` | 无对应 | 已实现但未接线 | `[缺失]` |
| excluded 回显 | `(key, version, reason)` 集合完全一致 | 无结果实现 | B 需要实现 |
| excluded 顺序 | 不影响 | 无 | 一致设计 |
| excluded 重复 | 拒绝 | 无 | Python 需要去重 |
| `source_rule_set_id` | 只要求非 null，不比较 | 无 | 契约需明确 |

---

## 6. Q1–Q5 逐项分析

### Q1：SHADOWED 规则的结果契约

#### Q1.1 Java 实际校验条件

`[已实现]`：

1. 快照读取 `RuleSnapshotService.inconsistentExclusions()` **允许** SHADOWED 与 included winner 共享 `rule_key`：

```java
if (SHADOWED.equals(exclusion.reason())) {
    if (!included && !excludedNonShadowKeys.contains(exclusion.ruleKey())) {
        return true; // invalid
    }
} else if (included) {
    return true; // invalid
}
```

证据：

```text
RuleSnapshotService.java:234-267
```

2. 结果校验 `RuleExecutionService.validateCoverage()` **要求** 每个 `snapshot.items()` 都有一条同版本 record：

```java
for (RulePayloadItem item : snapshot.items()) {
    RuleExecutionPayload.Record record = byKey.get(item.ruleKey());
    if (record == null) reject("missing execution record ...");
    if (record.ruleVersion() != item.ruleVersion()) reject("version mismatch ...");
}
```

证据：

```text
RuleExecutionService.java:333-345
```

3. 结果校验 `RuleExecutionService.validateExclusions()` **禁止** 任何非预算排除与 record 共享 `rule_key`：

```java
if (!BUDGET_REASONS.contains(exclusion.reason())
        && payload.records().stream().anyMatch(record ->
        record.ruleKey().equals(exclusion.ruleKey()))) {
    reject("excluded rule must not have an execution record: "
            + exclusion.ruleKey());
}
```

证据：

```text
RuleExecutionService.java:287-292
```

4. 结果校验还要求 `excluded[]` 与快照集合完全一致：

```text
RuleExecutionService.java:302-317
```

#### Q1.2 实际后果

`[已实现]` + `[缺失]`：

```text
快照：
  items   = [A-001 v1]          (winner)
  excluded= [A-001 v1 SHADOWED] (loser)

Python 必须：
  - 为 A-001 提交一条 record（否则 coverage 失败）
  - 原样回显 A-001 SHADOWED（否则 excluded 集合不匹配）

Java 结果校验：
  - 看到 A-001 SHADOWED + A-001 record
  - 命中 “excluded rule must not have an execution record”
  - 422
```

结论：**只要快照中存在“winner 被 included 且同 key 有 SHADOWED”的情况，当前结果契约就不可能提交成功。**

这不是理论问题：`RuleResolutionService` 在多个绑定集合包含同一 `rule_key` 时必然生成这种快照。

证据：

```text
RuleResolutionService.java:103-112
RuleSnapshotServiceTest.java:136-151  接受 winner + SHADOWED
RuleExecutionServiceTest.java:254-267 拒绝 SHADOWED + record（当前 bug 被测试锁定）
```

#### Q1.3 Python 当前如何保留 SHADOWED

`[已实现]`：

- `RulePayload.excluded` 原样保留；
- `gate_rules()` 的 `excluded` 原样返回；
- A1 测试明确允许 SHADOWED 与 winner 共享 key；
- Python 没有结果构建器，所以尚未把 SHADOWED 写入 `rule_execution.excluded[]`。

证据：

```text
agent/app/rules/gate.py:71-89
agent/tests/test_rule_gate.py:103-117
```

#### Q1.4 应由哪一端负责转换

`[建议]` **不需要转换，应由 Java 结果校验适配快照语义。**

理由：

- SHADOWED 是解析阶段的事实，不是执行失败；
- Python 应原样回显 `excluded[]`，只为 `items` 生成 records；
- 若让 Python 删除 SHADOWED，会违反“excluded 与快照一致”的契约，也会丢失审计信息；
- 若让 Python 为 SHADOWED 生成 record，会违反“SHADOWED 不执行”的语义。

#### Q1.5 最小兼容方案

`[建议]`：

1. 在 `RuleExecutionService.validateExclusions()` 中，将 `SHADOWED` 从“非预算排除不得有 record”的检查中豁免；
2. 保留 `INVALID_RULE` 和预算排除的严格检查；
3. 保留 `excluded[]` 与快照集合完全一致的要求；
4. 允许 SHADOWED 与 winner 同 key、不同 version；
5. 对重复 SHADOWED 做明确处理（见 Q2.5）；
6. 增加测试：
   - winner item + SHADOWED + winner record -> COMPLETE 通过；
   - SHADOWED 没有 record -> 通过；
   - SHADOWED 同 key 的 record 存在但 winner 缺失 -> 仍因 coverage 失败；
   - INVALID_RULE + record -> 仍拒绝。

#### Q1.6 是否需要调整 Design REV 3.1

`[设计要求]` 需要。§10.2 当前写“items 与 excluded 的 rule_key 不得重叠”，与 §6.4 的 SHADOWED 语义冲突。修订建议见 §10。

---

### Q2：items 与 excluded 的 `rule_key` 重叠

#### Q2.1 当前设计原文要求

`[设计要求]` REV 3.1 §10.2：

```text
- items 与 excluded 的 rule_key 不得重叠；
```

证据：

```text
Phase12_1_B_Custom_Rules_Architecture_Design.md:1095-1104
```

同时 §6.4 又写：

```text
GLOBAL 的 SEC-001 → SHADOWED，by_rule_set_id = PROJECT
```

证据：

```text
Phase12_1_B_Custom_Rules_Architecture_Design.md:560-569
```

#### Q2.2 当前 Java 代码实际要求

`[已实现]`：

| 位置 | 实际规则 |
|---|---|
| `RuleSnapshotService.inconsistentExclusions()` | 允许 SHADOWED 与 included winner 重叠；拒绝其他排除与 included item 重叠 |
| `RuleExecutionService.validateExclusions()` | 当前拒绝所有非预算排除与 record 同 key（包括 SHADOWED） |
| `RuleExecutionService.validateCoverage()` | 要求每个 item 有 record |

#### Q2.3 是否存在真实契约矛盾

`[已实现]` 是，存在两层矛盾：

```text
设计 §10.2
  “items 与 excluded 的 rule_key 不得重叠”
        vs
设计 §6.4 + Java RuleResolutionService
  “SHADOWED 与 winner 共享 rule_key”
```

```text
Java RuleSnapshotService
  “SHADOWED 可以与 winner 重叠”
        vs
Java RuleExecutionService
  “SHADOWED 不能与 record 同 key”
```

#### Q2.4 建议的统一语义

`[建议]`：

```text
items：
  - 每个 rule_key 至多一条；
  - 只包含 winner。

excluded：
  - SHADOWED 可以与 items 中的 winner 共享 rule_key；
  - 其他原因（INVALID_RULE、LIMIT_EXCEEDED、
    RULE_COUNT_EXCEEDED、TOTAL_TEXT_EXCEEDED）
    不得与 items 中的 rule_key 重叠；
  - SHADOWED 不产生 execution record；
  - winner 产生且只产生一条 execution record（COMPLETE/PARTIAL 时）。
```

#### Q2.5 重复 SHADOWED 的特殊情况

`[已实现]` 可能产生重复 SHADOWED：

- `rule_set_item` 唯一键是 `(rule_set_id, rule_key)`，不同集合可以包含同一 `rule_key`；
- 同一 `rule_key` 出现在 3 个集合时，会产生 2 条 SHADOWED；
- 如果这些集合引用同一 rule definition 版本，两条 SHADOWED 的 `(rule_key, rule_version, reason, source_rule_set_id)` 完全相同。

证据：

```text
custom_rules.sql:70-82
RuleResolutionService.java:103-112
RuleExecutionService.java:283-286
```

当前结果校验的 `seen` 会拒绝重复 `(rule_key, rule_version)`，因此即使 Python 原样回显，也会 422。

`[建议]` 二选一：

| 方案 | 做法 | 评价 |
|---|---|---|
| A | Java 允许完全相同的重复 SHADOWED 条目；`seen` 只对非 SHADOWED 生效 | 最忠实于快照；推荐 |
| B | Python 按 `(rule_key, rule_version, reason)` 去重后再提交 | 简单；但“原样回显”不再是字面意义 |
| C | Java 解析阶段去重 SHADOWED | 改变快照内容/审计信息；不推荐 |

推荐 A + Python 稳定排序；如果 Java 选择 A，Python 仍可去重，但契约必须明确“重复 SHADOWED 允许”。

---

### Q3：UNAVAILABLE 与 COMPLETE

#### Q3.1 Java 是否允许带 UNAVAILABLE 快照的任务提交 COMPLETE

`[已实现]` **允许。**

原因：

1. `RuleExecutionService.validate()` 只检查“快照是否存在”，不检查快照状态：

```java
if (snapshot == null
        && (status == COMPLETE || status == PARTIAL)) {
    reject("rule_execution requires an existing task snapshot");
}
```

证据：

```text
RuleExecutionService.java:84-88
```

2. `getSnapshotResponse()` 直接从数据库读取 `rule_snapshot.status` 和 `payload_json`，不重新校验 hash/schema/rule type：

```text
RuleSnapshotService.java:203-224
```

3. `loadForPrContext()` 的 `withUnavailable()` 只修改内存对象，不回写数据库：

```text
RuleSnapshotService.java:132-180
RulePayload.java:32-36
```

因此：

```text
PrContext 请求时发现 hash mismatch
  -> 返回 UNAVAILABLE
  -> 数据库仍是 READY/DEGRADED
  -> 结果校验看到 READY/DEGRADED
  -> COMPLETE 可以通过
```

#### Q3.2 Python gate 当前行为

`[已实现]`：

- `UNAVAILABLE` -> `executable_items=()`，保留 `excluded` 与 `reason`；
- `DEGRADED` -> 返回 items + excluded；
- `READY` -> 返回 items；
- `rules=None` -> 不返回 items，也不返回 UNAVAILABLE 原因。

证据：

```text
agent/app/rules/gate.py:71-98
```

`[缺失]`：

- `ReviewService` 不调用 gate；
- 因此 gate 的 UNAVAILABLE 语义目前不会影响 review 状态；
- `rules_enabled=True` + `rules=None` 没有被当成 `snapshot_missing`。

#### Q3.3 建议语义

`[建议]`：

| 场景 | 是否执行规则 | `rule_execution.status` | review status |
|---|---|---|---|
| `rules_enabled=false`，无快照 | 否 | `NOT_APPLICABLE` | 可 `COMPLETED` |
| `rules_enabled=true`，无快照 | 否 | `UNAVAILABLE` + `snapshot_missing` | `DEGRADED` |
| 快照 `UNAVAILABLE` | 否 | `UNAVAILABLE` | `DEGRADED` |
| 快照 `READY`，全部 CHECKED/SKIPPED | 是 | `COMPLETE` | `COMPLETED` |
| 快照 `DEGRADED`，全部 included item CHECKED/SKIPPED | 是 | `COMPLETE` | `DEGRADED`（因为解析降级） |
| 有 FAILED 或预算排除 | 部分 | `PARTIAL` | `DEGRADED` |

关键结论：

- **UNAVAILABLE 不允许执行规则**；
- **UNAVAILABLE 不允许返回 COMPLETE/PARTIAL**；
- **UNAVAILABLE 必须返回 `rule_execution.status=UNAVAILABLE`，review `DEGRADED`**；
- **应由 Java 服务端强制校验**，不能只依赖 Python gate。

#### Q3.4 建议的 Java 强制校验

`[建议]`：

1. 结果路径使用“已校验快照”，而不是 `getSnapshotResponse()` 的原始行：
   - 新增 `RuleSnapshotService.loadValidatedForResult(taskId, owner, repo)`，复用 `loadForPrContext()` 的校验逻辑；
   - 返回 `RulePayload`（含 `withUnavailable`）或明确的 `null`。
2. `RuleExecutionService.validate()` 接收“已校验快照”：
   - 已校验状态 `UNAVAILABLE` -> 只允许 `rule_execution.status=UNAVAILABLE`，records 为空；
   - `COMPLETE/PARTIAL` -> 已校验状态必须是 `READY` 或 `DEGRADED`；
   - 快照缺失 -> 只允许 `UNAVAILABLE` 或 `NOT_APPLICABLE`；
   - `COMPLETE/PARTIAL` 时 `snapshot_id` 必须非 null 且匹配。
3. 强制 review 状态：
   - `rule_execution.status` 为 `PARTIAL` 或 `UNAVAILABLE` -> review `status` 必须是 `DEGRADED`；
   - 已校验快照状态为 `DEGRADED` -> review `status` 必须是 `DEGRADED`；
   - 快照缺失且 `rule_execution.status=UNAVAILABLE` -> review `DEGRADED`。
4. 强制 `rule_execution` 存在：
   - 任务有快照 -> 必须提交 `rule_execution`；
   - 但这条规则会与当前 Python（尚未实现）冲突，建议在 Phase 12.5 打开，或加一个默认关闭的配置开关；
   - C 阶段至少对“已提交的 rule_execution”执行上述一致性校验。

#### Q3.5 `withUnavailable` 的 items 保留

`[已实现]` `withUnavailable()` 保留 items/excluded/hash：

```java
return new RulePayload(schemaVersion, snapshotId, taskId, repository,
        hash, UNAVAILABLE.name(), unavailableReason,
        excludedCount, excluded, items);
```

证据：

```text
RulePayload.java:32-36
```

这是合理的审计行为，但意味着 Python 会收到 `status=UNAVAILABLE` + 非空 items。`gate_rules()` 必须继续隐藏 items；B/C 测试应锁定这一点。

---

### Q4：UNAVAILABLE 的 excluded 回显

#### Q4.1 Java 是否要求原样回显

`[已实现]` **快照存在时，要求集合完全一致。**

```java
Set<String> expected = snapshot.excluded().stream()
    .map(e -> e.ruleKey() + "#" + e.ruleVersion() + "#" + e.reason())
    ...
Set<String> actual = payload.excluded().stream()
    .map(e -> e.ruleKey() + "#" + e.ruleVersion() + "#" + e.reason())
    ...
if (!expected.equals(actual)) {
    reject("rule_execution.excluded does not match the task snapshot");
}
```

证据：

```text
RuleExecutionService.java:302-317
```

#### Q4.2 是否要求完全一致

| 维度 | 是否要求 | 说明 |
|---|---|---|
| `rule_key` | 是 | 必须一致 |
| `rule_version` | 是 | 必须一致 |
| `reason` | 是 | 必须一致 |
| `source_rule_set_id` | 否 | 只要求非 null；不参与集合比较 |
| 顺序 | 否 | `HashSet` 比较 |
| 重复 | 是（拒绝） | `seen` 拒绝重复 `(key, version)` |
| 额外条目 | 是（拒绝） | 集合必须完全相等 |
| 缺失条目 | 是（拒绝） | 集合必须完全相等 |

#### Q4.3 UNAVAILABLE 时的 special case

- 快照存在（包括 `withUnavailable` 保留的 excluded）：必须回显；
- 快照缺失（`snapshot == null`）：`validateExclusions()` 不做集合比较；
- 但每个 exclusion 仍必须字段合法、reason 合法、无重复；
- 设计建议快照缺失时 `excluded=[]`，当前 Java 不强制。

结论：

```text
UNAVAILABLE 且快照存在：
  Python 必须回显快照 excluded[]；
  不能因为“规则不可用”就清空 excluded。

UNAVAILABLE 且快照缺失：
  Java 当前接受任意合法 excluded[]；
  建议 C 阶段要求空列表。
```

#### Q4.4 最小稳定契约建议

`[建议]`：

```text
excluded[] 契约：
  - 元素字段：rule_key, rule_version, source_rule_set_id, reason
  - 与快照比较的键：(rule_key, rule_version, reason)
  - 顺序无关
  - 不允许额外条目或缺失条目
  - source_rule_set_id 必须非 null，但不参与比较
  - 重复条目：
      * 非 SHADOWED：拒绝
      * SHADOWED：允许完全相同的重复，或由 Python 去重
  - 快照缺失时：建议必须为空
```

Python 侧：

- 直接遍历 `gate_result.excluded`；
- 按 `(rule_key, rule_version, reason)` 稳定排序；
- 对完全相同的 SHADOWED 去重（如果 Java 选择“允许重复”，去重仍安全）；
- 不翻译 reason；
- 不把 `INVALID_RULE`/预算排除改写成 `FAILED`。

---

### Q5：任务创建与 PrContext 获取之间的规则开关变化

#### Q5.1 快照在什么时候生成

`[已实现]`：

```text
ReviewTaskService.createTask()
  -> transactionTemplate.execute(createInTransaction)
       -> INSERT review_task
       -> if (rulesProperties.enabled())
            RuleSnapshotService.createSnapshot(task, repository)
       -> INSERT review_task_outbox
  -> COMMIT
```

证据：

```text
ReviewTaskService.java:65-109
RuleSnapshotService.java:65-125
```

#### Q5.2 任务与快照是否在同一事务内保存

`[已实现]` **是。**

- `createInTransaction()` 运行在 `TransactionTemplate` 中；
- `createSnapshot()` 标注 `@Transactional`，默认 REQUIRED，加入同一事务；
- task、snapshot、snapshot_item、outbox 一起提交或一起回滚；
- 证据：

```text
ReviewTaskService.java:68-69
ReviewTaskService.java:94-103
RuleSnapshotService.java:65-78
```

#### Q5.3 Redis 发布失败后的重试

`[已实现]`：

- Redis 发布不在任务创建事务内；
- `ReviewTaskOutboxRelay` 定时读取 PENDING；
- 条件更新 claim 防止多实例重复领取；
- 发布失败：`markFailed` 保持 PENDING、attempts+1、记录 last_error；
- 超过告警阈值仍保留 PENDING，等待人工处理；
- 任务/快照已提交，不受影响。

证据：

```text
ReviewTaskOutboxRelay.java:46-100
ReviewTaskOutbox.java:20-26
```

Python 消费失败：

- `RedisTaskConsumer._handle_task_failure()` 调用 Java `report_failure()`；
- 如果 `retry=true`，直接 `rpush` 同一队列、同一 `TaskMessage`；
- 下一次重试仍用同一 `taskId`。

证据：

```text
agent/app/worker/consumer.py:65-101
```

#### Q5.4 Python 获取 PrContext 时读取什么

`[已实现]` 读取**任务快照**，不重新解析当前规则：

```java
public RulePayload loadForPrContext(long taskId, String owner, String repo) {
    RuleSnapshot snapshot = snapshotRepository.findByTaskId(taskId)...
    ...
    return payload; // 或 withUnavailable(...)
}
```

证据：

```text
RuleSnapshotService.java:132-180
```

#### Q5.5 是否可能出现创建时与执行时规则状态不一致

`[已实现]` 有三种情况：

| 场景 | 行为 | 风险 |
|---|---|---|
| 创建时启用，执行时规则集/绑定修改 | 快照冻结，不受影响 | 无 |
| 创建时启用，执行时 `review.rules.enabled=false` | `PrContextService` 返回 `rules=null`、`rulesEnabled=false`；Python 不执行冻结规则 | **有：静默跳过规则** |
| 创建时禁用（无快照），执行时启用 | `loadForPrContext()` 返回 `UNAVAILABLE snapshot_missing`；Python 应 DEGRADED | 安全但降级 |
| 创建时启用，重复 Webhook 在启用后到达 | `ensureOutbox()` 复用已有 task，不重新生成快照 | 安全；冻结不变 |

关键代码：

```java
boolean rulesEnabled = rulesProperties != null
        && rulesProperties.enabled();
RulePayload rules = rulesEnabled && ruleSnapshotService != null
        ? ruleSnapshotService.loadForPrContext(taskId, owner, repo)
        : null;
```

证据：

```text
PrContextService.java:99-103
```

#### Q5.6 最小修复建议

`[建议]` **以“快照是否存在”为 PrContext 的事实来源，而不是当前开关。**

```java
boolean hasSnapshot = ruleSnapshotService != null
        && ruleSnapshotService.hasSnapshot(taskId);
boolean rulesEnabled = hasSnapshot
        || (rulesProperties != null && rulesProperties.enabled());
RulePayload rules = rulesEnabled && ruleSnapshotService != null
        ? ruleSnapshotService.loadForPrContext(taskId, owner, repo)
        : null;
```

效果：

- 任务创建时有快照 -> 即使全局开关后来关闭，PrContext 仍返回冻结快照；
- 任务创建时无快照、后来开关打开 -> 仍走 `snapshot_missing` UNAVAILABLE；
- 保持“不重新解析”的设计原则；
- 代价：关闭 `review.rules.enabled` 不再是 in-flight 任务的紧急停止开关。如果需要紧急停止，应另设 `review.rules.execute-frozen` 或 drain 流程，而不是复用启用开关。

`hasSnapshot()` 已存在：

```text
RuleSnapshotService.java:193-196
```

如果要求更严格的审计（区分“创建时关闭”与“快照丢失”），则需要把 `rules_enabled` 持久化到 `review_task` 或快照元数据；这是更大的 schema 变更，不建议在 B/C 最小方案中做。

---

## 7. 额外风险检查

### 7.1 `RuleSpec.languages` 枚举校验不完整

`[已实现]` Python：

```python
languages: list[str] = Field(default_factory=list)
```

- 接受任意字符串；
- 接受空列表；
- 接受 `["any"]`、`["JAVA", "PYTHON"]` 等 Java 解析阶段会拒绝的值。

Java 解析阶段：

- 只允许 `JAVA` / `PYTHON` / `ANY`；
- `ANY` 不能与其他值混用；
- 空列表拒绝。

证据：

```text
agent/app/rules/models.py:66
RuleResolutionService.java:206-210
RuleValidationService.java:77-98
```

`[建议]`：B 阶段或 12.5 执行前，在 Python 增加与 Java 一致的 `languages` 校验；至少拒绝未知值和空列表。

### 7.2 `instruction` 与必填文本

`[已实现]` Python：

```python
title: str
description: str
instruction: str | None = None
```

- `instruction` 可为 None；
- `title` / `description` 只要求是字符串，允许空串；
- Java 解析阶段要求 `instruction` 非空白、title/description 非空白。

证据：

```text
agent/app/rules/models.py:69-71
RuleResolutionService.java:194-205
```

`[建议]`：Python gate 或执行前增加非空白校验；正常 Java 快照不会产生这些值，但这是防御性一致性。

### 7.3 `extra="allow"` 是否绕过必要验证

`[已实现]`：

- `RuleSpec`、`RuleExclusion`、`RulePayload` 均为 `extra="allow"`；
- 未知字段会被保留，但不会参与任何业务逻辑；
- 已知字段仍会经过 Pydantic 校验；
- 未知字段不会被 canonical hash 覆盖（Java/Python canonicalizer 都只读已知字段）。

结论：

- 不会绕过已知字段的必填/类型校验；
- 但未知字段不在 hash 完整性保护范围内；
- 如果未来 Java 增加语义字段但不提升 `schema_version`，旧 Python 会忽略它，仍然认为 hash 一致。

证据：

```text
agent/app/rules/models.py:49, 60, 85
agent/app/rules/canonical.py:64-79
RuleCanonicalizer.java
```

`[建议]`：

- 保持 `extra="allow"` 的向前兼容意图；
- 在 Python 强制 `schema_version == 1`（当前 `RulePayload.schema_version` 只要求 int）；
- 任何语义字段新增必须提升 `schema_version`，并在 gate 中 fail closed；
- 结果 payload（Python -> Java）建议 `extra="forbid"`，因为生产/消费双方同版本，拼写错误应尽早失败。

### 7.4 未知 Enum 处理不一致

| 场景 | Java | Python | 结论 |
|---|---|---|---|
| `rule_execution.status` | trim + uppercase；未知 -> 422 | 未实现 | B 对齐 |
| record status | trim + uppercase；未知 -> 422 | 未实现 | B 对齐 |
| `rule_source` | trim + uppercase；未知 -> 422 | 未实现 | B 对齐 |
| 快照 `status` | String；读取路径不校验 | 严格枚举；未知 -> ValidationError | 不一致 |
| `detection_type` | 枚举；解析阶段拒绝 PATTERN | 枚举含 PATTERN；gate 不拒绝 | Python 防御不足 |
| `category` / `severity` | 枚举/字符串集合 | 枚举 | 一致 |

`[建议]`：

- Java `loadForPrContext()` 增加 `RuleSnapshotStatus` 校验；未知状态 -> `UNAVAILABLE invalid_snapshot`；
- Python 的 `RulePayload.status` 保持严格枚举（fail closed）；
- Python 结果枚举使用大写规范值，Java 保持大小写不敏感解析；
- Python gate 增加 `detection_type == PROMPT` 与 `pattern is None` 检查。

### 7.5 快照 hash 验证不一致

`[已实现]`：

- Java `loadForPrContext()` 重算 hash，不匹配 -> UNAVAILABLE；
- Python `verify_payload_hash()` 已实现，但没有任何生产调用；
- Java 结果路径不重算 hash；
- 因此“双方都验证”目前不成立。

证据：

```text
RuleSnapshotService.java:172-178
agent/app/rules/canonical.py:114-134
grep：verify_payload_hash 仅出现在测试
```

`[建议]`：

- B 阶段在 Python gate/加载快照时调用 `verify_payload_hash()`；`False` -> 视为 `INVALID_SNAPSHOT`/UNAVAILABLE；
- C 阶段结果路径复用 `loadForPrContext()` 的 hash 校验；
- 保持 A2 的 `UNAVAILABLE -> None` 语义。

### 7.6 现有测试是否覆盖完整提交链路

`[已测试]` 与 `[缺失]`：

| 场景 | 现有覆盖 | 缺口 |
|---|---|---|
| SHADOWED 快照读取 | `RuleSnapshotServiceTest.shouldAcceptShadowedExclusionForIncludedWinner` | 没有“winner + SHADOWED + record -> 结果接收成功” |
| SHADOWED 结果校验 | `RuleExecutionServiceTest.shouldRejectShadowedExclusionThatAlsoHasARecord` | 该测试锁定的是当前错误行为 |
| UNAVAILABLE 无快照 | `RuleExecutionServiceTest.shouldRejectRecordsOnUnavailableExecution`、`shouldAcceptNotApplicableExecutionWithoutSnapshot` | 没有“有快照 + UNAVAILABLE + excluded 回显” |
| UNAVAILABLE + COMPLETE | 无 | 没有拒绝测试（因为代码未实现） |
| DEGRADED 快照 | `RuleSnapshotServiceTest`、`RuleResolutionServiceTest` | 没有完整结果接收链路 |
| 带 `rule_execution` 的结果接收 | 无 | `ReviewResultServiceTest` 没有任何 `rule_execution` 用例 |
| `RuleResultPersistenceService` | 无 | 没有事务/回滚/并发测试 |
| `fillMissingExecution` | 无 | 没有补写/冲突测试 |
| MySQL 端到端 | `RuleMySqlIT.shouldPersistExecutionIdempotentlyAndExposeStatistics` 直接调用 `executionService.persist` | 没有走 `ReviewResultService.receiveResult` |

结论：**完整提交链路没有测试覆盖。** B/C 必须补端到端契约测试。

### 7.7 是否已有跨语言共享 JSON fixture

`[已实现]` 只有：

```text
test-vectors/custom-rules/hash-vectors.json
```

`[缺失]` 没有 `rule_execution` 结果 fixture。Java 测试用 Java 构造 `RuleExecutionPayload`，Python 测试用 Pydantic/dict 构造；双方没有共享的 JSON 结果样例。

`[建议]` 新增：

```text
test-vectors/custom-rules/rule-execution-vectors.json
```

覆盖：

- COMPLETE + 全 CHECKED；
- PARTIAL + FAILED；
- PARTIAL + BUDGET_EXCLUDED；
- UNAVAILABLE + excluded 回显；
- SHADOWED + winner；
- NOT_APPLICABLE；
- 重复 SHADOWED；
- 空 items / 空 excluded。

### 7.8 重试时重复写入 `rule_execution` 的风险

`[已实现]`：

- `review_result_delivery` 唯一键 `(task_id, commit_sha)` 阻止重复 delivery；
- `review_rule_execution` 唯一键 `(task_id, rule_key, rule_version)` 阻止重复行；
- `persist()` 对已存在行做字段比较：相同 -> 跳过，不同 -> 409；
- `RuleResultPersistenceService` 在事务中先写 delivery，再写 history，再写执行记录；
- `fillMissingExecution()` 只补写 `rule_execution_json` 为 null 的旧 delivery。

结论：

- **不会产生重复执行行**；
- 但存在“假冲突”风险：如果 Python 两次重试的 `excluded[]` / `records[]` 顺序不同，`rule_execution_json` 字符串不同，`duplicateOrConflict()` 会返回 409，尽管语义相同；
- `findings_json` 也有同样的顺序敏感问题（既有 Phase 9/10 行为）。

`[建议]`：

- Python 生成结果时对 `records` 和 `excluded` 做稳定排序（`rule_key`, `rule_version`）；
- 或在 Java `duplicateOrConflict()` 中比较解析后的结构，而不是原始 JSON 字符串；
- 至少增加“相同语义、不同顺序”的重试测试。

### 7.9 额外风险：null `rule_source` 绕过

`[已实现]`：

- `RuleFindingValidator` 对 null/空白 `rule_source` 直接返回；
- 不检查 `rule_id` 是否命中快照；
- `requiresRuleExecution()` 也不会触发；
- 因此自定义规则 Finding 可以不带 `rule_source` 提交，Java 会当作历史 AI Finding 接受。

证据：

```text
RuleFindingValidator.java:39-44
ReviewResultService.java:215-220
```

`[建议]`：

- C 阶段：如果任务有快照，且 `rule_id` 命中快照，则 null source 也应拒绝（或至少要求 `rule_source` 非空）；
- 更严格：任务有快照时，所有 Finding 必须显式带 `rule_source`（`AI`/`CUSTOM`/`STATIC`），null 仅用于无快照的历史任务；
- 增加测试：null source + snapshot rule_id -> 422。

### 7.10 额外风险：结果路径不校验快照 `snapshot_id` 必填

`[已实现]`：

```java
if (snapshot != null && payload.snapshotId() != null
        && payload.snapshotId() != snapshot.snapshotId()) reject;
```

- 如果 payload `snapshot_id=null`，即使快照存在也接受；
- COMPLETE/PARTIAL 没有要求 `snapshot_id` 非 null。

`[建议]`：COMPLETE/PARTIAL 时要求 `snapshot_id` 非 null 且匹配；UNAVAILABLE/NOT_APPLICABLE 可空。

### 7.11 额外风险：`RuleFindingValidator` 使用 projection 而非 payload items

`[已实现]`：

- `findItem()` 查询 `rule_snapshot_item` 投影表；
- `getSnapshotResponse()` 读取 `payload_json`；
- 两者正常由同一事务写入，但理论上可能不一致（手工修库、迁移、损坏）。

`[建议]`：结果路径以 `payload_json.items` 为唯一真相；C 阶段可让 `RuleFindingValidator` 接收已校验 payload 的 item 集合，而不是只查 projection。

### 7.12 额外风险：规则 schema 错误会让整个 PrContext 失败

`[已实现]`：

- `PrContext.model_validate()` 会同时验证 `files` 和 `rules`；
- 如果 `rules` 中某个枚举/字段非法，整个 PrContext 抛 ValidationError；
- `ReviewService._load_context()` 捕获后把整个 context 标记为不可用；
- 结果是“规则 payload 错误”导致文件上下文也丢失，review 只能基于无上下文进行。

`[建议]`：B/C 可以保持 fail-closed，但在报告中明确这是有意的安全取舍；或者把 `rules` 解析隔离为独立步骤，规则错误只降级规则，不影响文件上下文。后者是更大的行为变更，建议 12.5 再评估。

---

## 8. 需要修改的文件清单（只列出，不修改）

> 以下为 B/C 实施建议范围，本轮不修改任何文件。最终以 ChatGPT 审核后的实现 Prompt 为准。

### 8.1 Python（B）

| 文件 | 变更类型 | 目的 |
|---|---|---|
| `agent/app/rules/execution.py` | 新增 | `RuleExecution*` Pydantic DTO、状态聚合、totals、excluded echo |
| `agent/app/rules/attribution.py` | 新增（可选） | Finding 归属规则；也可放在 `execution.py` |
| `agent/app/rules/models.py` | 修改 | 如需复用枚举/校验；保持快照 DTO 兼容 |
| `agent/app/rules/gate.py` | 修改 | `rules_enabled=True + rules=None` 语义；PROMPT/pattern/languages/instruction 防御性校验 |
| `agent/app/rules/canonical.py` | 可能修改 | 将 `verify_payload_hash()` 接入 gate/加载 |
| `agent/app/schemas/review.py` | 修改 | `ReviewFinding.rule_source/rule_version`；`ReviewTaskResult.rule_execution` |
| `agent/app/worker/java_client.py` | 修改 | 提交 `rule_execution` |
| `agent/app/services/review_service.py` | 修改（12.5 为主） | 保留 `PrContext.rules`、调用 gate、规则降级、附加结果 |
| `agent/tests/test_rule_execution_models.py` | 新增 | DTO/枚举/序列化 |
| `agent/tests/test_rule_execution_builder.py` | 新增 | 状态聚合、totals、excluded |
| `agent/tests/test_rule_attribution.py` | 新增 | CUSTOM/AI/STATIC/null |
| `agent/tests/test_java_client_rule_execution.py` | 新增 | 提交 payload |
| `agent/tests/test_review_service_rules.py` | 新增（12.5） | gate 接线与 DEGRADED |

### 8.2 Java（C）

| 文件 | 变更类型 | 目的 |
|---|---|---|
| `rule/RuleExecutionService.java` | 修改 | SHADOWED 豁免；快照状态一致性；snapshot_id 必填；重复 SHADOWED；review 状态 |
| `rule/RuleSnapshotService.java` | 修改 | 新增“结果路径已校验快照”读取；避免与 PrContext 校验逻辑分叉 |
| `rule/RuleFindingValidator.java` | 修改 | null source 绕过；以 payload items 为准；可选 category 校验 |
| `task/ReviewResultService.java` | 修改 | 强制 `rule_execution` 的开关；review 状态一致性；重复 JSON 比较 |
| `prcontext/PrContextService.java` | 修改 | 快照存在性优先于当前开关 |
| `task/ReviewTaskService.java` | 可选修改 | 如决定持久化 `rules_enabled`，在此写入 |
| `resources/db/custom_rules_alter.sql` | 可选修改 | 仅在新增 `rules_enabled` 列时 |
| `rule/RuleExecutionServiceTest.java` | 修改 | SHADOWED/UNAVAILABLE/状态一致性 |
| `rule/RuleSnapshotServiceTest.java` | 修改 | 结果路径校验 |
| `rule/RuleFindingValidatorTest.java` | 修改 | null source、payload items |
| `task/ReviewResultServiceTest.java` | 修改 | 带 rule_execution 的接收/幂等/冲突 |
| `task/ReviewResultControllerTest.java` | 修改 | rule_execution JSON |
| `rule/RuleMySqlIT.java` | 修改 | 端到端事务/幂等 |
| `task/RuleResultPersistenceServiceTest.java` | 新增 | 事务、回滚、并发、补写 |
| `rule/RuleExecutionContractTest.java` | 新增 | 共享 fixture 契约 |

### 8.3 文档与共享 fixture

| 文件 | 变更类型 | 目的 |
|---|---|---|
| `docs/reports/Phase12_1_B_Custom_Rules_Architecture_Design.md` | 修改 | 修订 §8.6、§10.2、§10.7、§16、§17 |
| `test-vectors/custom-rules/rule-execution-vectors.json` | 新增 | 跨语言结果契约 fixture |
| `test-vectors/custom-rules/hash-vectors.json` | **不修改** | 保持 A2 契约 |
| `docs/DEVELOPMENT_STATUS.md` | 验收后更新 | 本轮不修改 |

### 8.4 明确不修改

```text
database 历史表结构（除非决定增加 rules_enabled）
Prompt / LLM / Agent 执行逻辑（Phase 12.5）
前端 / Dashboard
GitHub 评论发布
A1/A2 的 DTO 语义（除非 B 需要新增字段）
共享 hash-vectors.json
```

---

## 9. 推荐的 B/C 联合实现方案

### 9.1 先冻结五个语义决策

| # | 决策 | 推荐值 |
|---|---|---|
| D1 | SHADOWED 是否允许与 items 重叠 | 允许，仅 SHADOWED |
| D2 | SHADOWED 是否需要 execution record | 不需要；winner 需要 |
| D3 | UNAVAILABLE 是否允许 COMPLETE/PARTIAL | 不允许 |
| D4 | excluded 比较键 | `(rule_key, rule_version, reason)`；顺序无关 |
| D5 | 开关变化时是否隐藏已有快照 | 不隐藏；以快照存在性为准 |

### 9.2 Phase B：Python 结果契约（不执行规则）

#### B1. 新增结果 DTO

`agent/app/rules/execution.py`：

```python
class RuleExecutionStatus(str, Enum):
    CHECKED = "CHECKED"
    SKIPPED = "SKIPPED"
    FAILED = "FAILED"
    BUDGET_EXCLUDED = "BUDGET_EXCLUDED"

class RuleExecutionTaskStatus(str, Enum):
    COMPLETE = "COMPLETE"
    PARTIAL = "PARTIAL"
    UNAVAILABLE = "UNAVAILABLE"
    NOT_APPLICABLE = "NOT_APPLICABLE"

class RuleExecutionRecord(BaseModel):
    rule_key: str
    rule_version: int
    status: RuleExecutionStatus
    reason: str | None = None
    finding_count: int = 0
    duration_ms: int | None = None

class RuleExecutionTotals(BaseModel):
    checked_count: int
    skipped_count: int
    failed_count: int
    budget_excluded_count: int

class RuleExecutionExclusion(BaseModel):
    rule_key: str
    rule_version: int
    source_rule_set_id: int
    reason: str

class RuleExecutionPayload(BaseModel):
    schema_version: Literal[1] = 1
    snapshot_id: int | None = None
    status: RuleExecutionTaskStatus
    totals: RuleExecutionTotals
    excluded: list[RuleExecutionExclusion] = []
    records: list[RuleExecutionRecord] = []
```

要求：

- snake_case JSON；
- `extra="forbid"`（结果 payload 双方同版本，拼写错误应失败）；
- 枚举值与 Java 完全一致；
- `duration_ms` 非负校验；
- `finding_count >= 0`；
- `rule_key` 使用与快照相同的正则；
- `rule_version >= 1`。

#### B2. 新增纯构建器

```python
def build_rule_execution(
    gate: RuleGateResult,
    records: list[RuleExecutionRecord],
) -> RuleExecutionPayload:
    ...
```

规则：

| gate 状态 | payload.status | records | excluded |
|---|---|---|---|
| `enabled=False` | `NOT_APPLICABLE` | 空 | 空 |
| `enabled=True`, `status=None` | `UNAVAILABLE`（`snapshot_missing`） | 空 | 空 |
| `UNAVAILABLE` | `UNAVAILABLE` | 空 | 原样 |
| `READY`/`DEGRADED` | 根据 records 计算 | 每个 item 一条 | 原样 |
| 未知 | `UNAVAILABLE` | 空 | 原样 |

`READY/DEGRADED` 聚合：

```text
有 FAILED 或 BUDGET_EXCLUDED -> PARTIAL
否则 -> COMPLETE
```

totals 从 records 计算，不信任调用方传入的计数。

excluded：

- 按 `(rule_key, rule_version, reason)` 稳定排序；
- 完全相同的 SHADOWED 去重；
- 不翻译 reason。

#### B3. Finding 归属字段

`ReviewFinding` 增加：

```python
rule_source: RuleSource | None = None
rule_version: int | None = None
```

校验：

- `CUSTOM`：`rule_version >= 1`；`rule_id` 匹配 key 正则；
- `AI`/`STATIC`：`rule_version is None`；
- null：`rule_version is None`；
- 未知 `rule_source`：Pydantic 拒绝。

注意：Python 不负责验证 `rule_id` 是否真的在快照内；这是 Java 的最终真相。Python 只做结构校验。

#### B4. 结果提交

`ReviewTaskResult` 增加：

```python
rule_execution: RuleExecutionPayload | None = None
```

`JavaServiceClient.submit_result()`：

```python
payload = {
    "commit_sha": commit_sha,
    "status": result.status,
    "findings": [...],
}
if result.rule_execution is not None:
    payload["rule_execution"] = result.rule_execution.model_dump(
        mode="json", exclude_none=True
    )
```

要求：

- 不发送 `None` 的可选字段；
- `excluded`/`records` 空列表可以发送 `[]` 或省略；建议发送 `[]`，显式表达“没有”；
- 序列化稳定，重试字节一致。

#### B5. 暂不接入 `ReviewService`

`[建议]` B 阶段只交付 DTO + 构建器 + 测试，不在 `ReviewService` 中产生 `rule_execution`。理由：

- 本轮不实现规则执行；
- 如果强行接入，只能伪造 `CHECKED`，会违反“不能把未执行报告为 COMPLETE”的原则；
- Phase 12.5 再接入真实执行记录。

### 9.3 Phase C：Java 契约加固

#### C1. 修复 SHADOWED

修改 `RuleExecutionService.validateExclusions()`：

```java
boolean shadowed = RuleExclusionReason.SHADOWED.equals(exclusion.reason());
if (!shadowed
        && !BUDGET_REASONS.contains(exclusion.reason())
        && payload.records().stream().anyMatch(...)) {
    reject(...);
}
```

同时：

- `seen` 对完全相同的 SHADOWED 放宽（或要求 Python 去重）；
- 保留 exact set 比较；
- 保留 `INVALID_RULE` / 预算的严格检查。

测试：

```text
winner + SHADOWED + winner record -> COMPLETE 通过
SHADOWED 无 record -> 通过
INVALID_RULE + record -> 拒绝
预算排除无 record -> 拒绝
重复 SHADOWED -> 明确行为
```

#### C2. 结果路径重新校验快照

新增/复用：

```java
RulePayload validated = snapshotService.loadValidatedForResult(
        taskId, task.getOwner(), task.getRepo());
```

规则：

```text
validated == null:
    COMPLETE/PARTIAL -> 422
    NOT_APPLICABLE -> 允许（规则关闭/无快照）
    UNAVAILABLE -> 允许

validated.status == UNAVAILABLE:
    只允许 rule_execution.status=UNAVAILABLE
    records 必须为空
    review status 必须 DEGRADED

validated.status == READY/DEGRADED:
    COMPLETE/PARTIAL -> 允许（并做 coverage）
    UNAVAILABLE -> 允许（少执行）
```

并且：

- `COMPLETE/PARTIAL` 要求 `snapshot_id` 非 null 且匹配；
- `UNAVAILABLE` 允许 `snapshot_id` 为空或匹配。

#### C3. Finding 与 review 状态加固

- `rule_source=null` 且 `rule_id` 命中快照 -> 拒绝；
- CUSTOM Finding 以 `validated.payload.items()` 为准，而不是只查 projection；
- `PARTIAL` / `UNAVAILABLE` -> review `DEGRADED`；
- 快照 `DEGRADED` -> review `DEGRADED`；
- `rule_execution` 存在但 finding_count 不匹配 -> 已实现，保持。

#### C4. PrContext 快照存在性

修改 `PrContextService`：

```java
boolean hasSnapshot = ruleSnapshotService != null
        && ruleSnapshotService.hasSnapshot(taskId);
boolean rulesEnabled = hasSnapshot
        || (rulesProperties != null && rulesProperties.enabled());
```

并加测试：

- 快照存在 + 开关关闭 -> 仍返回 rules；
- 无快照 + 开关开启 -> UNAVAILABLE snapshot_missing；
- 无快照 + 开关关闭 -> rules=null, rulesEnabled=false。

#### C5. 共享契约测试

新增 `test-vectors/custom-rules/rule-execution-vectors.json`，Java 与 Python 各自读取并断言：

```text
status
totals
records
excluded
```

不修改 `hash-vectors.json`。

### 9.4 实施顺序与验收门槛

```text
1. 修订 Design REV 3.1（先冻结语义）
2. B1-B4：Python DTO + 构建器 + Finding 字段 + 提交序列化 + 单元测试
3. C1：SHADOWED 修复 + 单元测试
4. C2：结果路径快照校验 + 状态一致性 + 单元测试
5. C3：Finding/review 状态加固 + 单元测试
6. C4：PrContext 开关修复 + 单元测试
7. C5：共享 fixture + 跨语言契约测试
8. MySQL 端到端：结果接收 + 执行记录 + 事务回滚 + 幂等
9. 文档更新
```

验收门槛：

- Python 全量测试通过；
- Java 全量单元测试通过；
- MySQL 集成测试通过；
- 共享 fixture 双方通过；
- `git diff --check` 无新增尾随空格；
- 不实现 Prompt/LLM 规则执行；
- 不修改 `hash-vectors.json`；
- 不提前实现 Phase 12.5。

### 9.5 明确不在 B/C 中做

```text
Prompt 注入规则文本
按规则调用 LLM
自动修复
RAG / Milvus
GitHub 评论格式变更
Dashboard 规则统计 UI
多租户
```

---

## 10. 需要修订 Design REV 3.1 的具体章节

| 章节 | 当前问题 | 建议修订 |
|---|---|---|
| §8.4 canonical hash | Javadoc/设计写“NFC 归一化”，Java 实际不做 | 明确“NFC 是写入时约束，canonicalizer 不归一化”；与 A2 保持一致 |
| §8.6 缺失快照语义 | 写“生成 INVALID_SNAPSHOT 执行记录”，但 `RuleExecutionTaskStatus` 没有该值 | 改为 `UNAVAILABLE` + `snapshot_missing`；明确 review DEGRADED；明确 excluded 为空 |
| §10.2 Schema 校验点 | “items 与 excluded 的 rule_key 不得重叠”与 SHADOWED 冲突 | 改为“仅 SHADOWED 可与 winner 重叠；其他原因不得重叠” |
| §10.2 Schema 校验点 | 未要求 `schema_version == 1`；未要求 PROMPT/instruction/languages | 增加与 Java 一致的 fail-closed 校验 |
| §10.3 ReviewService 挂载点 | 未说明 B/C 只做契约、12.5 才执行 | 增加阶段边界；明确未执行时不得报告 COMPLETE |
| §10.7 执行状态汇总 | `INVALID_SNAPSHOT` 与 `UNAVAILABLE` 混用；未说明 review 状态强制 | 统一为 `UNAVAILABLE`；增加 review DEGRADED 规则 |
| §11.5 版本与校验 | 只写 PrContext 行为，未写结果路径 | 增加结果路径重新校验快照、状态一致性 |
| §16.3 状态语义 | 未说明 Python 只回传、不二次判定预算 | 明确 `BUDGET_EXCLUDED` 由 Java 解析阶段决定，Python 只回显 |
| §16.4 原因码 | 快照 reason 设计写大写，Java 实际小写 `snapshot_missing` 等 | 统一大小写；区分“快照 reason”和“record reason” |
| §16.5 写入链路 | 未说明无 CUSTOM Finding 时是否必须提交 `rule_execution` | 明确“有快照必须提交”；或加配置开关 |
| §16.6 幂等 | 未说明 JSON 顺序敏感性 | 要求 records/excluded 稳定排序，或 Java 语义比较 |
| §17.4 Java 校验 | 未说明 severity 是“校验”而非“覆盖”；null source 绕过 | 明确服务端不覆盖；任务有快照时 null source 的处理 |
| §19.2 测试映射 | 未覆盖 B/C 新契约 | 增加结果契约、SHADOWED、UNAVAILABLE、DEGRADED、MySQL 端到端 |
| §23 决策记录 | 未记录 SHADOWED 结果语义、UNAVAILABLE 状态、开关切换 | 增加 Q13–Q15 或 ADR |

---

## 11. 预计新增测试清单

### 11.1 Python 单元测试

| 测试文件 | 用例 |
|---|---|
| `test_rule_execution_models.py` | 枚举值；schema_version 必须 1；snake_case 序列化；null/空数组；未知字段拒绝；非法 rule_key/version |
| `test_rule_execution_builder.py` | NOT_APPLICABLE；UNAVAILABLE 无 records；READY 全 CHECKED -> COMPLETE；FAILED -> PARTIAL；BUDGET_EXCLUDED -> PARTIAL；totals 自动计算；excluded 稳定排序；重复 SHADOWED 去重 |
| `test_rule_attribution.py` | CUSTOM 需要 version；AI/STATIC 不允许 version；null 不允许 version；未知 source 拒绝；rule_id 正则 |
| `test_java_client_rule_execution.py` | 无 rule_execution 时不发送；有则发送 snake_case；`exclude_none`；重试字节一致 |
| `test_rule_contract_vectors.py` | 读取共享 `rule-execution-vectors.json`，逐项断言 |
| `test_review_service_rules.py` | UNAVAILABLE -> DEGRADED；PARTIAL -> DEGRADED；无规则时 Prompt 字节不变（12.5） |

### 11.2 Java 单元测试

| 测试文件 | 用例 |
|---|---|
| `RuleExecutionServiceTest` | winner + SHADOWED + record -> 通过；SHADOWED 无 record；INVALID_RULE + record -> 拒绝；重复 SHADOWED；UNAVAILABLE + COMPLETE -> 拒绝；UNAVAILABLE + excluded 回显；COMPLETE 缺 snapshot_id -> 拒绝；PARTIAL + review DEGRADED |
| `RuleSnapshotServiceTest` | 结果路径 hash mismatch -> UNAVAILABLE；schema 不支持；rule type 不支持；payload 解析失败；状态未知；projection/payload 不一致 |
| `RuleFindingValidatorTest` | null source + snapshot rule_id -> 拒绝；CUSTOM 以 payload items 为准；severity 校验；AI/STATIC 伪装 CUSTOM -> 拒绝 |
| `ReviewResultServiceTest` | 带 rule_execution 的首收；相同重试 -> duplicate；不同 -> 409；缺 rule_execution 但带 CUSTOM -> 422；快照存在但无 rule_execution（开关行为） |
| `ReviewResultControllerTest` | rule_execution JSON 反序列化；422 错误体；401 |
| `RuleResultPersistenceServiceTest` | 事务回滚；执行记录失败 -> 5xx；并发首收；`fillMissingExecution`；重复写入 |
| `RuleExecutionContractTest` | 共享 fixture 逐项断言 |

### 11.3 MySQL 集成测试

| 测试文件 | 用例 |
|---|---|
| `RuleMySqlIT` | 通过 `ReviewResultService.receiveResult` 提交 COMPLETE/PARTIAL/UNAVAILABLE；执行记录持久化；report summary；重复投递幂等；冲突 409；事务回滚后无残留 |
| `ReviewResultDeliveryMySqlRaceIT` | 带 rule_execution 的并发首收 |
| `ReviewHistoryMySqlL1IT` | `review_finding.rule_source/rule_version` 持久化 |

### 11.4 共享 fixture

```text
test-vectors/custom-rules/rule-execution-vectors.json
```

至少包含：

```text
complete-all-checked
partial-failed
partial-budget-excluded
unavailable-with-excluded
shadowed-with-winner
not-applicable
duplicate-shadowed
empty-items
```

---

## 12. 尚未解决的问题

1. **是否在 B/C 就强制“有快照必须提交 rule_execution”？**
   - 设计 §16.8 要求不允许静默跳过；
   - 但当前 Python 尚未实现规则执行，立即强制会让所有规则任务失败；
   - 建议 C 先实现校验逻辑，Phase 12.5 打开强制开关。

2. **是否把 `rules_enabled` 持久化到任务？**
   - 当前只能靠快照存在性推断；
   - 严格审计需要任务级标记；
   - 这会增加 schema 变更，B/C 最小方案不建议。

3. **`source_rule_set_id` 是否参与 excluded 比较？**
   - 当前 Java 不比较；
   - 如果参与，需要 Python 原样回显；
   - 建议保持“非空即可”，避免无意义冲突。

4. **重复 SHADOWED 是允许还是去重？**
   - Java 当前拒绝；
   - 解析阶段可能产生完全相同的重复；
   - 建议 Java 允许完全相同重复，Python 去重。

5. **review status 与 rule_execution status 的一致性由谁强制？**
   - 设计要求 PARTIAL/UNAVAILABLE -> DEGRADED；
   - Java 当前不检查；
   - 建议 C 强制。

6. **Python gate 是否在 B 阶段补齐 PROMPT/pattern/languages/instruction 校验？**
   - 设计 §10.2 要求；
   - A1 明确延后；
   - 建议 B 或 12.5 执行前补齐。

7. **规则 schema 错误是否应让整个 PrContext 失败？**
   - 当前会丢失文件上下文；
   - 可以改为“规则单独降级”；
   - 需要确认是否属于 B/C 范围。

8. **结果 JSON 的确定性排序**
   - `findings_json` 和 `rule_execution_json` 都按字符串比较；
   - Python 需要稳定排序；
   - 或在 Java 改为语义比较。

9. **是否新增共享结果 fixture 与 CI**
   - 当前只有 hash-vectors；
   - 仓库没有 CI；
   - 建议至少把 Java/Python 契约测试加入提交前检查清单。

10. **`INVALID_SNAPSHOT` 的命名与大小写**
    - 设计 §8.6/§16.4 与 Java 实际 `snapshot_missing` 不一致；
    - 建议统一为 `UNAVAILABLE` + 小写 reason code，或统一大写；
    - 不要在 Python 中翻译。

11. **`RuleFindingValidator` 以 projection 还是 payload items 为准**
    - 设计说快照是唯一真相；
    - 当前用 projection；
    - 建议 C 改为 payload items。

12. **`rule_execution` 的顶层 reason 字段**
    - Java payload 没有顶层 reason；
    - UNAVAILABLE 的 `snapshot_missing` 只存在于快照 reason；
    - 是否需要把 reason 带入执行结果，需设计确认。

---

## 附录 A：关键证据索引

### A.1 Java

```text
ReviewResultController.java:84-101, 110-126
ReviewResultRequest.java:18-22
ReviewResultFinding.java:20-34
ReviewResultService.java:79-87, 129-164, 215-220, 294-339, 341-404
RuleResultPersistenceService.java:41-98
ReviewTaskService.java:65-109, 111-141
RuleSnapshotService.java:65-125, 132-180, 203-224, 234-267
RuleResolutionService.java:103-112, 165-173, 185-213
RuleExecutionService.java:63-122, 128-173, 230-266, 268-318, 320-386, 388-399
RuleFindingValidator.java:27-87
RuleExecutionPayload.java:14-51
RuleExecutionTaskStatus.java:8-23
RuleExecutionStatus.java:7-12
RuleExclusionReason.java:7-13
RuleSource.java:5-19
RulePayload.java:15-36
RulePayloadItem.java:12-30
RulePayloadExclusion.java:9-14
ReviewResultDelivery.java:29-34, 116-128
ReviewRuleExecution.java:20-25
ReviewReport.java:66-79, 155-172
ReviewFinding.java:48-49, 81-85
PrContextService.java:99-103
ReviewRulesProperties.java:14-35
custom_rules.sql:70-82, 99-138, 143-157
custom_rules_alter.sql:24-40
```

### A.2 Python

```text
agent/app/rules/models.py:23-96
agent/app/rules/gate.py:42-98
agent/app/rules/canonical.py:64-79, 114-134
agent/app/schemas/pr_context.py:47-60
agent/app/context/pr_context_client.py:47-108
agent/app/schemas/review.py:29-50
agent/app/services/review_service.py:139-153, 187-229, 276-321
agent/app/worker/java_client.py:55-76, 136-145
agent/app/worker/handler.py:30-49
agent/app/worker/consumer.py:65-101
```

### A.3 设计

```text
Phase12_1_B_Custom_Rules_Architecture_Design.md:560-569   SHADOWED 示例
Phase12_1_B_Custom_Rules_Architecture_Design.md:775-802   canonical hash / NFC
Phase12_1_B_Custom_Rules_Architecture_Design.md:835-865   缺失快照语义
Phase12_1_B_Custom_Rules_Architecture_Design.md:1055-1104 Python Schema
Phase12_1_B_Custom_Rules_Architecture_Design.md:1106-1212 挂载点/执行状态
Phase12_1_B_Custom_Rules_Architecture_Design.md:1230-1378 PrContext/版本校验
Phase12_1_B_Custom_Rules_Architecture_Design.md:2098-2212 执行记录
Phase12_1_B_Custom_Rules_Architecture_Design.md:2214-2303 Finding 兼容
```

---

## 附录 B：本轮实际执行命令（只读）

```text
git rev-parse --abbrev-ref HEAD
git rev-parse HEAD
git status --short
Get-ChildItem ...
Select-String ...
Get-Content ...
Read ...
```

本轮未运行任何测试、构建、格式化或代码生成命令。

---

**结论：Phase 12.4-B/C 的正确顺序是“先修订语义，再实现 Python 契约，最后加固 Java 校验”。当前最关键的阻塞项是 SHADOWED 结果校验死锁；最关键的缺失是 Python 完全没有结果契约；最关键的服务器风险是 UNAVAILABLE 快照仍可被接受为 COMPLETE。立即停止，等待 ChatGPT 审核。**
