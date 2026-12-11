# Phase 12 Custom Rules 阶段索引

> 项目：CodeSentinel（代码哨兵）
> 阶段：Phase 12 — Custom Rules
> 文档性质：阶段索引 / 证据入口，不是新的验收报告
> 整理日期：2026-12-10
> 当前状态：12.1–12.6 已完成；12.7 文档收尾进行中；Phase 12 尚未创建 PR、尚未合并 `main`
> 设计权威：`docs/reports/Phase12_1_B_Custom_Rules_Architecture_Design.md`（ACCEPTED REV 3.2，2026-12-09）

---

## 1. 这个索引解决什么问题

Phase 12 跨度较长，设计、迁移、Java 规则引擎、Python 执行链、共享向量和评测语料分散在不同目录。本索引只做三件事：

1. 说明 Phase 12 的总体目标与端到端架构；
2. 按 12.1–12.7 列出真实任务、状态和可访问的证据入口；
3. 明确区分**当前契约**、**历史记录**和**尚未落盘的报告**，避免把历史草稿或阶段快照误当成当前事实。

本索引不替代设计文档，也不新增验收结论。所有完成性判断以当前代码、测试、共享向量、迁移记录和 REV 3.2 为准。

---

## 2. 总体目标与架构

Phase 12 的目标是：在既有 PR 审查闭环上增加**项目级自定义规则**，让规则以不可变快照的形式随任务冻结，并由 Python 服务安全地注入审查 Prompt，最终把规则执行结果和 Finding 归属回传到 Java 服务。

端到端链路：

```text
规则定义 / 规则集 / 仓库绑定
        ↓
任务创建事务
        ↓
确定性解析 + 预算裁剪 + canonical hash
        ↓
rule_snapshot（一任务一快照，payload_json 为权威）
        ↓
PrContext（rulesEnabled + frozen rules）
        ↓
Python gate → applicability → renderer → LLM
        ↓
attribution（来源/版本/严重度由快照决定）
        ↓
rule_execution result
        ↓
Java 重校验冻结快照 + 执行记录 + Finding 归属
        ↓
review_report / review_rule_execution / review_finding
```

关键边界：

- **Java** 负责规则目录、规则集、绑定、解析、快照、PrContext、结果接收与最终校验；不负责 Prompt 编排。
- **Python** 负责 gate、适用性判断、安全渲染、模型调用、Finding 归属与结果构建；不直接读写规则数据库。
- **只支持 `PROMPT`**。`PATTERN` / Regex 明确留待 Phase 13.0，不属于 Phase 12。
- 规则文本永远不会作为代码执行；它只会成为带边界标记的 Prompt 数据块。

---

## 3. 阶段状态总表

| 阶段 | 任务 | 状态 | 主要证据 |
|---|---|---|---|
| **12.0** | 基线、PR #9 合并、Phase 11 回归、文档校正 | ✅ 已完成 | `Phase12_0_A_Pre_Merge_Audit_Report.md`、`Phase12_0_B_Test_Verification_Report.md`、`Phase12_0_C_Merge_Report.md` |
| **12.1** | 调查、REV 3 / 3.2 设计、Q1–Q12 关闭 | ✅ 已完成 | `Phase12_1_A_Investigation_Report.md`、`Phase12_1_B_Custom_Rules_Architecture_Design.md`、`Phase12_1_Closeout_Report.md`、`Phase12_1_Joint_Closeout_Report.md` |
| **12.2** | 数据库基础、任务原子性、outbox、PrContext 鉴权 | ✅ 已完成 | `Phase12_2_DB_Baseline.md`、`Phase12_2_Implementation_Report.md`、`Phase12_2_Migration_Record.md` |
| **12.3** | 规则目录、规则集、绑定、确定性解析 | ✅ 已完成 | `Phase12_3_Implementation_Report.md`、`Phase12_3_W01_Deprecated_Resolution_Fix_Report.md` |
| **12.4** | 快照、跨语言契约、任务开关冻结、共享 fixture | ✅ 已完成 | `Phase12_4_A1_Implementation_Report.md`、`Phase12_4_A2_Implementation_Report.md`、`Phase12_4_A2_Preflight_Report.md`、`Phase12_4_BC_Preflight_Report.md`、`Phase12_4_BC_Contract_Amendment.md`（历史 DRAFT，见 §5） |
| **12.5** | Python 真实执行链：gate / applicability / renderer / attribution / result builder | ✅ 已完成；独立阶段报告未落盘 | 代码与测试入口见 §6、§7 |
| **12.6** | E2E、评测语料、安全审计、回归 | ✅ 已完成；独立阶段报告未落盘 | 代码、测试、38 例评测语料与指标见 §7、§8 |
| **12.7** | 文档收尾、SQL 头注释校正、分支/PR/合并收尾 | 🟡 文档部分完成；分支/PR/合并待授权 | 本索引、`../CUSTOM_RULES.md`、`../DEVELOPMENT_STATUS.md`、四个 rules-flag SQL 文件 |

> `12.5` 和 `12.6` 没有独立的阶段验收报告。这里的“已完成”依据是实际代码、测试、共享向量、评测语料和 2026-12-09 / 2026-12-10 的执行结果，不是一份新的验收报告。

---

## 4. 当前契约（以 REV 3.2 为准）

REV 3.2 于 **2026-12-09** 验收为 **ACCEPTED**，D1–D8 全部 **IMPLEMENTED**。当前契约以设计文档正文和 §23.4 / §23.5 为准：

- D1：`SHADOWED` 是唯一允许与 winner 共享 `rule_key` 的排除项；excluded 唯一键为 `(rule_key, rule_version, reason)`。
- D2：`COMPLETE` / `PARTIAL` / `UNAVAILABLE` / `NOT_APPLICABLE` 的状态语义固定；`SKIPPED` 不会单独导致 `PARTIAL`。
- D3：READY / DEGRADED 的 excluded 按三元组语义比较，顺序无关、重复拒绝；UNAVAILABLE 一律清空 records / excluded / totals。
- D4：任务级不可变 `rules_enabled_at_creation`；有快照始终下发；全局开关只影响新任务。
- D5：结果接收重读同一冻结快照，校验存在性、status、`snapshot_id`、hash、items / excluded 与 task 绑定。
- D6：CUSTOM Finding 必须命中 included item，且版本与严重度一致；AI / STATIC / null 来源不得占用任何快照 key。
- D7：Java 与 Python 读取同一 `test-vectors/rule-execution-vectors.json`，当前 34 类。
- D8：B1/B2 只做 Python 契约与构建器；C1–C4 只做 Java 校验；真实执行留在 12.5。

设计文档：

- [Phase12_1_B_Custom_Rules_Architecture_Design.md](Phase12_1_B_Custom_Rules_Architecture_Design.md) — **当前权威契约（REV 3.2 ACCEPTED）**
- [Phase12_1_A_Investigation_Report.md](Phase12_1_A_Investigation_Report.md) — 调查与问题清单
- [Phase12_1_Closeout_Report.md](Phase12_1_Closeout_Report.md) — 12.1 收尾
- [Phase12_1_Joint_Closeout_Report.md](Phase12_1_Joint_Closeout_Report.md) — 12.1 联合收尾

---

## 5. 历史记录与当前契约的区别

以下文件是**历史记录**，不能单独作为当前契约：

| 文件 | 性质 | 阅读方式 |
|---|---|---|
| [Phase12_4_BC_Contract_Amendment.md](Phase12_4_BC_Contract_Amendment.md) | 12.4-B/C 的 **历史 DRAFT** 修订记录 | 若与 REV 3.2 正文冲突，以 REV 3.2 为准（设计文档 §23.4 已明确） |
| [Phase12_0_A_Pre_Merge_Audit_Report.md](Phase12_0_A_Pre_Merge_Audit_Report.md) | 合并前审计快照 | 只代表 PR #9 合并前状态 |
| [Phase12_2_DB_Baseline.md](Phase12_2_DB_Baseline.md) | 12.2 数据库基线 | 只代表 12.2 时点 |
| [Phase12_2_Migration_Record.md](Phase12_2_Migration_Record.md) | `custom_rules.sql` / `custom_rules_alter.sql` 执行记录 | 只代表该次迁移 |
| [Phase12_3_Implementation_Report.md](Phase12_3_Implementation_Report.md) | 12.3 验收时点记录 | W-01 已由后续修复报告更新，其他内容保持 12.3 口径 |

**尚未落盘、不得伪造链接的报告：**

- Phase 12.5 独立阶段验收报告；
- Phase 12.6 独立阶段验收报告；
- Phase 12.7 独立阶段验收报告。

本索引只在 §3 / §7 / §8 引用真实存在的代码、测试、向量和语料作为证据。

---

## 6. 代码入口

### 6.1 Java（Spring Boot）

规则核心：

- [RuleDefinitionService.java](../../backend/spring-service/src/main/java/cn/codesentinel/rule/RuleDefinitionService.java) — 不可变规则目录与版本追加
- [RuleValidationService.java](../../backend/spring-service/src/main/java/cn/codesentinel/rule/RuleValidationService.java) — 写入校验、Prompt 文本边界检查
- [RuleSetService.java](../../backend/spring-service/src/main/java/cn/codesentinel/rule/RuleSetService.java) — 规则集与全量成员替换
- [RuleBindingService.java](../../backend/spring-service/src/main/java/cn/codesentinel/rule/RuleBindingService.java) — 仓库绑定与 effective-rules 预览
- [RuleResolutionService.java](../../backend/spring-service/src/main/java/cn/codesentinel/rule/RuleResolutionService.java) — 优先级、SHADOWED、预算与 canonical hash
- [RuleSnapshotService.java](../../backend/spring-service/src/main/java/cn/codesentinel/rule/RuleSnapshotService.java) — 快照创建、读取、重校验
- [RuleExecutionService.java](../../backend/spring-service/src/main/java/cn/codesentinel/rule/RuleExecutionService.java) — 执行结果校验、持久化、统计
- [RuleFindingValidator.java](../../backend/spring-service/src/main/java/cn/codesentinel/rule/RuleFindingValidator.java) — Finding 来源/版本/严重度归属校验
- [RuleCanonicalizer.java](../../backend/spring-service/src/main/java/cn/codesentinel/rule/RuleCanonicalizer.java) — 跨语言 canonical hash

接入点：

- [ReviewTaskService.java](../../backend/spring-service/src/main/java/cn/codesentinel/task/ReviewTaskService.java) — 任务创建事务、冻结开关、快照、outbox
- [PrContextService.java](../../backend/spring-service/src/main/java/cn/codesentinel/prcontext/PrContextService.java) — 下发冻结快照
- [ReviewResultService.java](../../backend/spring-service/src/main/java/cn/codesentinel/task/ReviewResultService.java) — 结果接收与规则结果接线

API Controller：

- [RuleController.java](../../backend/spring-service/src/main/java/cn/codesentinel/controller/RuleController.java)
- [RuleSetController.java](../../backend/spring-service/src/main/java/cn/codesentinel/controller/RuleSetController.java)
- [RuleBindingController.java](../../backend/spring-service/src/main/java/cn/codesentinel/controller/RuleBindingController.java)
- [RuleSnapshotQueryController.java](../../backend/spring-service/src/main/java/cn/codesentinel/controller/RuleSnapshotQueryController.java)

### 6.2 Python（FastAPI / AI Service）

- [models.py](../../agent/app/rules/models.py) — 快照摄入 DTO
- [gate.py](../../agent/app/rules/gate.py) — 快照状态 gate 与硬化校验
- [applicability.py](../../agent/app/rules/applicability.py) — 语言与路径 glob 适用性
- [renderer.py](../../agent/app/rules/renderer.py) — 有界 Prompt 数据块
- [executor.py](../../agent/app/rules/executor.py) — 逐规则执行编排
- [attribution.py](../../agent/app/rules/attribution.py) — 服务端 Finding 归属
- [result_models.py](../../agent/app/rules/result_models.py) — Python → Java 结果 DTO
- [result_builder.py](../../agent/app/rules/result_builder.py) — COMPLETE / PARTIAL / UNAVAILABLE / NOT_APPLICABLE 构建
- [canonical.py](../../agent/app/rules/canonical.py) — 跨语言 canonical hash
- [review_service.py](../../agent/app/services/review_service.py) — 审查主流程接线

---

## 7. 数据库迁移与测试资产

### 7.1 迁移脚本

Phase 12.2（已执行）：

- [custom_rules.sql](../../backend/spring-service/src/main/resources/db/custom_rules.sql) — 新表
- [custom_rules_alter.sql](../../backend/spring-service/src/main/resources/db/custom_rules_alter.sql) — 既有表扩展

Phase 12.4-D4（已执行，2026-12-09）：

- [review_task_rules_flag.sql](../../backend/spring-service/src/main/resources/db/review_task_rules_flag.sql) — 00 PREFLIGHT（只读）
- [review_task_rules_flag_alter.sql](../../backend/spring-service/src/main/resources/db/review_task_rules_flag_alter.sql) — 10 ALTER
- [review_task_rules_flag_backfill.sql](../../backend/spring-service/src/main/resources/db/review_task_rules_flag_backfill.sql) — 20 BACKFILL
- [review_task_rules_flag_verify.sql](../../backend/spring-service/src/main/resources/db/review_task_rules_flag_verify.sql) — 30 VERIFY（只读 PASS/FAIL）

基线：

- [review_task.sql](../../backend/spring-service/src/main/resources/db/review_task.sql)

D4 迁移事实：`rules_enabled_at_creation tinyint(1) NOT NULL DEFAULT 0`；`backfill_count=0`；30 VERIFY → `migration_status=PASS`；8 条历史任务全部为 0。详见 `Phase12_1_B_Custom_Rules_Architecture_Design.md` §23.5.1。

### 7.2 共享向量与评测语料

- [rule-execution-vectors.json](../../test-vectors/rule-execution-vectors.json) — Java / Python 共用的 34 类执行契约向量
- [test-cases/custom-rules/java](../../test-cases/custom-rules/java) — 19 个 Java 评测用例
- [test-cases/custom-rules/python](../../test-cases/custom-rules/python) — 19 个 Python 评测用例

### 7.3 关键测试

Java：

- [RuleExecutionServiceTest.java](../../backend/spring-service/src/test/java/cn/codesentinel/rule/RuleExecutionServiceTest.java) — 33
- [RuleFindingValidatorTest.java](../../backend/spring-service/src/test/java/cn/codesentinel/rule/RuleFindingValidatorTest.java) — 13
- [RuleMigrationScriptTest.java](../../backend/spring-service/src/test/java/cn/codesentinel/rule/RuleMigrationScriptTest.java) — 6
- [RuleSharedFixtureTest.java](../../backend/spring-service/src/test/java/cn/codesentinel/rule/RuleSharedFixtureTest.java) — 34
- [ReviewResultServiceRuleC2Test.java](../../backend/spring-service/src/test/java/cn/codesentinel/task/ReviewResultServiceRuleC2Test.java) — 10
- [ReviewTaskServiceTest.java](../../backend/spring-service/src/test/java/cn/codesentinel/task/ReviewTaskServiceTest.java) — 18
- [PrContextServiceTest.java](../../backend/spring-service/src/test/java/cn/codesentinel/prcontext/PrContextServiceTest.java) — 19

Python：

- [test_rule_gate_hardening.py](../../agent/tests/test_rule_gate_hardening.py)
- [test_rule_result_builder.py](../../agent/tests/test_rule_result_builder.py)
- [test_rule_attribution.py](../../agent/tests/test_rule_attribution.py)
- [test_rule_execution_vectors.py](../../agent/tests/test_rule_execution_vectors.py)
- [test_custom_rules_flow.py](../../agent/tests/e2e/test_custom_rules_flow.py) — 12 个 E2E 场景
- [test_custom_rule_evaluation.py](../../agent/tests/test_custom_rule_evaluation.py) — 27 个评测测试
- [test_rule_prompt_injection.py](../../agent/tests/test_rule_prompt_injection.py) — 6 个注入防护测试

---

## 8. 验证证据摘要

以下数字来自 2026-12-09 的 REV 3.2 验收核对和 2026-12-10 的文档收尾复跑：

| 项目 | 结果 |
|---|---|
| Python 定向契约测试 | **174 passed** |
| Phase 12.6 Python E2E / 评测 / 注入复跑 | **45 passed**（12 + 27 + 6） |
| Java B/C 契约测试 | **96 tests / 0 failures**（33 + 13 + 6 + 34 + 10） |
| Java D4 冻结与迁移脚本测试 | **37 tests / 0 failures**（18 + 19） |
| 共享执行向量 | **34 类**，Java / Python 同源读取 |
| 评测语料 | **38 例**（26 正 / 12 负），Java 19 / Python 19 |
| 评测指标 | Precision 0.8276；Recall 0.8571；FPR 0.0833；Line Localization 0.9167；Rule Match 0.9167；Duplicate Rate 0.0000；**RESULT: PASS** |
| D4 数据库复核 | 30 VERIFY → `migration_status=PASS`；8 条历史任务均为 0 |

评测阈值（Phase 12.6-D）：

```text
precision            >= 0.80
recall               >= 0.70
false_positive_rate  <= 0.20
line_localization    >= 0.80
rule_match_rate      >= 0.80
duplicate_rate       <= 0.00
```

> 评测使用固定、内存内的 fake LLM；它测量的是完整规则链路（gate → applicability → renderer → attribution → result builder），不是真实 DeepSeek 的在线效果。

---

## 9. 当前限制与后续

- `PATTERN` / Regex 未实现，明确留待 **Phase 13.0**；当前创建 API 只接受 `PROMPT`。
- 规则管理 / 查看页面为 **OUT_OF_SCOPE**；Phase 12.7 不新增前端页面或相关 API。
- 规则管理 API 使用服务级内部令牌（`X-Internal-Token`），不是用户级 RBAC。
- 仓库尚无 CI；跨语言契约依赖手工命令复验。
- 12.5 / 12.6 / 12.7 没有独立阶段验收报告；本索引不伪造这些链接。
- Phase 12 仍在 `feature/phase12-4-python-snapshot-ingestion` 分支，尚未创建 PR、尚未合并 `main`。

相关文档：

- [CUSTOM_RULES.md](../CUSTOM_RULES.md) — 使用与实现说明
- [DEVELOPMENT_STATUS.md](../DEVELOPMENT_STATUS.md) — 当前实际进度
