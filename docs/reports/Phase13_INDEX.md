# Phase 13.0 PATTERN / Regex 阶段索引

> 项目：CodeSentinel（代码哨兵）
> 阶段：Phase 13.0 — PATTERN / Regex
> 文档性质：阶段索引 / 证据入口，不是新的验收报告
> 整理日期：2026-12-18
> 当前状态：13.0-A–J 已完成并合并 `main`（PR #11 / merge `3e51d4c`）；生产默认关闭
> 设计权威：`docs/reports/Phase13_0_A_Design.md`（D1–D14 FROZEN）

---

## 1. 这个索引解决什么问题

Phase 13.0 的实现、共享向量、评测语料和测试分散在 Java、Python、`test-vectors/` 与 `test-cases/`。本索引只做三件事：

1. 说明阶段目标与端到端链路；
2. 按 13.0-A–J 列出真实交付物与证据入口；
3. 明确区分**已实测**、**Fake LLM 实测**和**未测量**，避免把设计或本地 canary 当成真实线上效果。

本索引不替代设计文档，也不新增验收结论。完成性判断以当前代码、测试、共享向量和本文链接的文件为准。

---

## 2. 阶段目标与链路

目标：在既有 Custom Rules 快照体系上增加 `PATTERN` 检测类型，用**确定性 Regex 候选 + LLM 确认**降低误报，同时保持默认关闭、可回滚、不执行 PR 代码。

```text
Java 写入 / 解析（pattern 子开关）
        ↓
冻结快照（pattern 字段，schema_version=1）
        ↓
PrContext
        ↓
Python gate（共享方言 + 快照校验）
        ↓
Pattern Scanner（regex + timeout + budgets）
        ↓
<pattern_candidates> 独立数据块
        ↓
LLM 确认
        ↓
executed_keys + 候选行重叠
        ↓
CUSTOM Finding（category/severity/version 由快照覆盖）
        ↓
Java RuleFindingValidator 重校验
```

候选不是 Finding；没有候选时 Prompt 与 Phase 12 字节级一致。

---

## 3. 批次与状态

| 批次 | 范围 | 状态 |
|---|---|---|
| 13.0-A | 设计冻结、D1–D14、风险与测试计划 | ✅ 完成 |
| 13.0-B | Java 准入、持久化、快照、原因码、方言校验 | ✅ 完成 |
| 13.0-C | Python gate、扫描器、预算、并发、`regex==2026.5.9` | ✅ 完成 |
| 13.0-D | ReviewService 接入、候选块、归属、双端 category 复核 | ✅ 完成 |
| 13.0-E | 共享向量、评测、安全审计、受控 canary、文档 | ✅ 完成 |
| 13.0-F–J | 最终独立复核与硬化（P2-1/P2-2/P3-1；关闭不编译） | ✅ 完成 |

---

## 4. 证据入口

### 4.1 设计与使用说明

- `docs/reports/Phase13_0_A_Design.md` — D1–D14、状态矩阵、批次、风险（FROZEN，末尾有 13.0-E 实施注记）
- `docs/CUSTOM_RULES.md` §10.7 / §17 — 已实现行为、配置、Regex 方言、预算、候选确认
- `docs/DEVELOPMENT_STATUS.md` — 当前阶段与开发记录

### 4.2 Java 实现

- `backend/spring-service/src/main/java/cn/codesentinel/rule/RulePatternValidator.java`
- `backend/spring-service/src/main/java/cn/codesentinel/rule/RulePathValidator.java` — 共享 POSIX/Unicode 仓库路径规则（13.0-J）
- `backend/spring-service/src/main/java/cn/codesentinel/rule/RuleValidationService.java`
- `backend/spring-service/src/main/java/cn/codesentinel/rule/RuleDefinitionService.java`
- `backend/spring-service/src/main/java/cn/codesentinel/rule/RuleResolutionService.java`
- `backend/spring-service/src/main/java/cn/codesentinel/rule/RuleSnapshotService.java`
- `backend/spring-service/src/main/java/cn/codesentinel/rule/RuleFindingValidator.java`
- `backend/spring-service/src/main/java/cn/codesentinel/rule/RuleExecutionService.java`

### 4.3 Python 实现

- `agent/app/rules/pattern.py` — 方言、扫描器、预算、进程并发门
- `agent/app/rules/pattern_renderer.py` — 候选块渲染与截断披露
- `agent/app/rules/executor.py` — PATTERN/PROMPT 执行记录
- `agent/app/rules/attribution.py` — `executed_keys` 与候选重叠
- `agent/app/services/review_service.py` — 扫描、Prompt、归属接线
- `agent/app/prompts/review.py` — 独立候选块
- `agent/app/config/settings.py` — 默认关闭与预算

### 4.4 共享向量与评测语料

- `test-vectors/pattern-dialect-vectors.json` — 88 例方言契约
- `test-vectors/repo-path-vectors.json` — 59 例 Java/Python 仓库路径契约
- `test-vectors/rule-execution-vectors.json` — 48 例执行契约（含 13 个 PATTERN 案例）
- `test-vectors/pattern-cross-end-vectors.json` — Python → Java 真实链路 fixture
- `test-cases/custom-rules-pattern/` — 10 例 PATTERN 评测语料（Java 8 / Python 2）

### 4.5 测试入口

Python：

```text
agent/tests/test_pattern_dialect.py
agent/tests/test_repo_path_vectors.py
agent/tests/test_pattern_scan.py
agent/tests/test_pattern_renderer.py
agent/tests/test_pattern_attribution.py
agent/tests/test_pattern_security.py
agent/tests/test_pattern_rule_evaluation.py
agent/tests/test_review_service_pattern.py
agent/tests/test_rules_pattern_feature_flag.py
agent/tests/test_rule_executor_pattern.py
agent/tests/e2e/test_pattern_rules_flow.py
agent/tests/e2e/test_pattern_cross_end_fixture.py
```

Java：

```text
RulePatternValidatorTest
RulePathValidatorTest
RuleValidationServiceTest
RuleDefinitionServiceTest
RuleResolutionServiceTest
RuleSnapshotServiceTest
RuleFindingValidatorTest
RuleExecutionServiceTest
PatternCrossEndContractTest
ReviewRulesPropertiesTest
```

---

## 5. 复现方式

```bash
# Python：PATTERN 定向 + 评测
cd agent
python -m pytest tests/test_pattern_dialect.py tests/test_repo_path_vectors.py tests/test_pattern_scan.py \
  tests/test_pattern_renderer.py tests/test_pattern_attribution.py \
  tests/test_pattern_security.py tests/test_pattern_rule_evaluation.py \
  tests/test_review_service_pattern.py tests/test_rules_pattern_feature_flag.py \
  tests/test_rule_executor_pattern.py tests/e2e/test_pattern_rules_flow.py \
  tests/e2e/test_pattern_cross_end_fixture.py -q
python -m app.evaluation.custom_rules --root ../test-cases/custom-rules-pattern

# Java：PATTERN 定向
cd backend/spring-service
mvn -q -Dtest="RulePatternValidatorTest,RulePathValidatorTest,RuleValidationServiceTest,RuleDefinitionServiceTest,RuleResolutionServiceTest,RuleSnapshotServiceTest,RuleFindingValidatorTest,RuleExecutionServiceTest,PatternCrossEndContractTest,ReviewRulesPropertiesTest" test
```

生产开关保持：

```text
REVIEW_RULES_PATTERN_ENABLED=false
RULES_PATTERN_ENABLED=false
```

---

## 6. 已实测 / 未测量边界

| 项 | 状态 |
|---|---|
| 方言双端一致性（88 例） | 已实测 |
| 仓库路径双端一致性（59 例） | 已实测 |
| 执行契约（48 例） | 已实测 |
| Phase 13.0-J Python 全量 | 3636 passed / 8 skipped |
| Phase 13.0-J Java 全量 | 804 tests / 0 failures / 0 errors / 0 skipped |
| Phase 13.0-J PATTERN 定向（Python / Java） | 506 passed / 142 tests |
| Python → Java 跨端 fixture | 已实测 |
| PATTERN 语料 10 例 | Fake LLM 实测 |
| 受控本地 canary | 已执行（Fake PR Context + Fake LLM） |
| 真实 DeepSeek PATTERN 质量 | **未测量** |
| 真实 GitHub PR canary | **未执行** |
| 真实 MySQL / Redis 联调 | 本轮未执行（无数据库变更） |

---

## 7. 13.0-J 最终复核

- P2-1：Java `RulePathValidator` 与 Python `is_repo_relative_path` 共享 POSIX/Unicode 路径规则；新增 59 例 `repo-path-vectors.json`。
- P2-2：`content_truncated` 从 Java PrContext 传到 Python `FileContent` / `FileContext`，扫描器 fail-closed。
- P3-1：PROMPT 规则文本拒绝 `<pattern_candidates>` / `</pattern_candidates>` 边界，避免跨数据块注入。
- 开关关闭：Python gate 只做结构校验，不调用 `regex.compile`；扫描器跳过，PATTERN 记录 `SKIPPED/DISABLED`。
- 证据：`agent/tests/test_review_service_pattern.py`、`agent/tests/test_rules_pattern_feature_flag.py`、`agent/tests/test_repo_path_vectors.py`、Java `RulePathValidatorTest`。
- 阶段状态：已通过 PR #11 合并 `main`（merge commit `3e51d4c`，2026-12-18）；生产双端开关保持 `false`。
