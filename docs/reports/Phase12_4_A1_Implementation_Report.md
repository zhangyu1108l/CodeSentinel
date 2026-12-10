# Phase 12.4-A1 实施报告（Python 规则快照只读接入与状态门控）

> 项目：CodeSentinel（代码哨兵）<br>
> 阶段：Phase 12.4-A1 — Python 规则快照只读接入与状态门控<br>
> 设计依据：`docs/reports/Phase12_1_B_Custom_Rules_Architecture_Design.md`（ACCEPTED REV 3.1）<br>
> 代码基线：`main` @ `8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2` + Phase 12.2/12.3 未提交工作区<br>
> 实施分支：`feature/phase12-4-python-snapshot-ingestion`<br>
> 完成日期：2026-11-18<br>
> 报告状态：**FINAL**<br>
> 最终判定：**PASS**

---

## 0. 结论速览

| 项目 | 结果 |
|---|---|
| 分支创建 | 成功，基于当前完整未提交工作区 |
| A1 功能范围 | 已完成 |
| 新增 Python 文件 | 5 个（3 个源码 + 2 个测试） |
| 修改 Python 文件 | 4 个（2 个源码 + 2 个测试） |
| 新增测试 | **32 个**，全部通过 |
| 定向测试 | **80 passed / 0 failed** |
| 相关回归 | **199 passed / 0 failed** |
| Python 全量回归 | **2753 passed / 8 skipped / 1 warning / 0 failed**（25.40s） |
| Java / 数据库 / SQL / 前端修改 | **无** |
| Prompt / LLM / 结果回传修改 | **无** |
| 原有 29 个已修改文件 | 全部保留，无删除、无重命名 |
| 原有 38 个未跟踪条目 | 全部保留，无删除、无重命名 |
| Git 写操作 | 仅 `git switch -c`；未 add / commit / push / merge |
| 最终判定 | **PASS，可进入 A2** |

### 0.1 一句话结论

> Phase 12.4-A1 已让 Python 正确接收、解析并识别 Java 返回的规则快照；`READY` / `DEGRADED` / `UNAVAILABLE` 三态在门控层被明确区分，`UNAVAILABLE` 绝不暴露可执行规则，`SHADOWED` 与 winner 共享 `rule_key` 的合法快照不会被误判。本阶段不执行规则、不注入 Prompt、不回传执行结果。

---

## 1. 分支名称及创建结果

### 1.1 创建前检查

| 检查项 | 实际结果 |
|---|---|
| 当前分支 | `main` |
| 当前 HEAD | `8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2` |
| 工作区 | 29 个已跟踪修改 + 38 个未跟踪条目，共 67 条 |
| 目标分支是否存在 | **不存在**（`git branch --list` 为空，`git rev-parse --verify --quiet` 退出码 1） |
| 基线一致性 | 与开工前调查报告一致，未发现新增变化 |
| AGENTS.md 分支要求 | GitHub Flow：不直接在 `main` 开发，使用 `feature/<描述>` 临时分支 |

### 1.2 创建命令与结果

```text
git switch -c feature/phase12-4-python-snapshot-ingestion
```

结果：

```text
Switched to a new branch 'feature/phase12-4-python-snapshot-ingestion'
```

创建后立即检查：

```text
branch: feature/phase12-4-python-snapshot-ingestion
HEAD:   8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2
status: 29 modified / 38 untracked
```

### 1.3 安全约束遵守情况

- 未使用 `git stash`；
- 未使用 `git reset`；
- 未使用 `git clean`；
- 未使用 `git checkout` 覆盖任何文件；
- 未删除、覆盖或重命名任何已有文件；
- 未执行 `git add` / `commit` / `push` / `merge`；
- 分支切换后原有修改和未跟踪文件数量完全不变。

---

## 2. 创建前后 Git 状态对比

| 时点 | 分支 | HEAD | 已跟踪修改 | 未跟踪 | 合计 | 删除/重命名 |
|---|---|---|---:|---:|---:|---:|
| 开工前 | `main` | `8d984fb9` | 29 | 38 | 67 | 0 |
| 分支创建后 | `feature/phase12-4-python-snapshot-ingestion` | `8d984fb9` | 29 | 38 | 67 | 0 |
| A1 实施完成 | 同上 | `8d984fb9` | 31 | 41 | 72 | 0 |
| 本报告生成后 | 同上 | `8d984fb9` | 31 | 42 | 73 | 0 |

说明：

- **+2 个已跟踪修改**：`agent/app/schemas/pr_context.py`、`agent/tests/test_pr_context_schemas.py` 在开工前是干净文件，本任务首次修改。
- 另外 2 个被修改的已跟踪文件 `agent/app/context/pr_context_client.py`、`agent/tests/test_pr_context_client.py` 在开工前已属于那 29 个修改文件（Phase 12.3 的 `X-Internal-Token` 改动），本任务是在其基础上追加规则日志与测试。
- **+3 个未跟踪条目**：`agent/app/rules/`（3 个源码文件计为 1 个目录条目）、`agent/tests/test_rule_models.py`、`agent/tests/test_rule_gate.py`。
- **报告文件自身**是第 42 个未跟踪条目；因此报告生成后的最终状态为 31 modified / 42 untracked。
- 全程没有 `D`（删除）或 `R`（重命名）状态。

---

## 3. 原有 29 个已修改文件和 38 个未跟踪条目的保留情况

### 3.1 已跟踪修改

- 开工前 29 个 `M` 条目全部保留；
- 没有删除、回退或覆盖任何原有修改；
- 本任务只对其中 2 个原有修改文件做**追加式**修改，另外新增 2 个文件的修改；
- `git status` 中不存在 `D` / `R` 状态。

### 3.2 未跟踪条目

- 开工前 38 个 `??` 条目全部保留；
- Phase 12.2/12.3 的 Java 规则代码、SQL、报告、`test-vectors/` 均未被触碰；
- 新增的 3 个未跟踪条目全部属于本任务；
- 没有删除、覆盖或重命名任何原有未跟踪文件。

### 3.3 结论

**原有工作区内容 100% 保留。** 当前工作区仍以 Phase 12.2/12.3 未提交成果为实际开发基线，未做任何提交。

---

## 4. 新增和修改文件清单

### 4.1 新增文件

| 文件 | 行数 | 用途 |
|---|---:|---|
| `agent/app/rules/__init__.py` | 1 | 规则包声明；不 re-export，避免潜在循环导入 |
| `agent/app/rules/models.py` | 69 | 规则快照只读 DTO：`RuleSpec`、`RuleExclusion`、`RulePayload`、`RuleSnapshotStatus`、`RuleDetectionType` |
| `agent/app/rules/gate.py` | 82 | 纯函数状态门控：`gate_rules()` 与 `RuleGateResult` |
| `agent/tests/test_rule_models.py` | 143 | 规则 DTO 解析、枚举、未知字段、非法结构测试（13 个） |
| `agent/tests/test_rule_gate.py` | 136 | 三态门控、UNAVAILABLE、DEGRADED、SHADOWED 重叠测试（8 个） |

### 4.2 修改文件

| 文件 | 本任务改动 |
|---|---|
| `agent/app/schemas/pr_context.py` | 增加 `rulesEnabled: bool = False`、`rules: RulePayload | None = None`；导入 `RulePayload` |
| `agent/app/context/pr_context_client.py` | 导入 `RuleSnapshotStatus`；解析后记录规则状态摘要；`UNAVAILABLE` 时输出 warning |
| `agent/tests/test_pr_context_schemas.py` | 增加 Java camelCase 规则快照、`rules=null`、旧响应兼容、非法状态/结构、未知字段测试（6 个） |
| `agent/tests/test_pr_context_client.py` | 增加客户端规则解析、旧响应兼容、非法结构、日志不泄漏规则正文测试（5 个） |

> 注意：`pr_context_client.py` 与 `test_pr_context_client.py` 的 `git diff` 中还包含 Phase 12.3 已存在的未提交 token 改动；本报告只把本任务新增的规则解析/日志/测试计入 A1。

### 4.3 明确未修改

- 未修改 `agent/app/services/review_service.py`；
- 未修改 `agent/app/schemas/review.py`；
- 未修改 `build_messages`、Prompt 模板、LLM 调用；
- 未修改 Java 源码、测试、SQL、数据库；
- 未修改前端；
- 未修改 `docs/DEVELOPMENT_STATUS.md`；
- 未修改 `test-vectors/`。

---

## 5. Python 规则 DTO 结构

新增 `agent/app/rules/models.py`，字段严格对应 Java 实际契约：

```text
RuleSnapshotStatus(str, Enum)
  READY | DEGRADED | UNAVAILABLE

RuleDetectionType(str, Enum)
  PROMPT | PATTERN

RuleExclusion
  rule_key: str
  rule_version: int
  source_rule_set_id: int
  reason: str

RuleSpec
  rule_key: str
  rule_version: int
  category: Category
  severity: Severity
  languages: list[str]
  path_globs: list[str]
  detection_type: RuleDetectionType
  title: str
  description: str
  instruction: str | None
  pattern: str | None
  references: list[str]

RulePayload
  schema_version: int
  snapshot_id: int
  task_id: int
  repository: str
  hash: str
  status: RuleSnapshotStatus
  reason: str | None
  excluded_count: int
  excluded: list[RuleExclusion]
  items: list[RuleSpec]
```

### 5.1 字段来源

- 内层 `RulePayload` / `RulePayloadItem` / `RulePayloadExclusion` 使用 **snake_case**，依据：
  - `backend/spring-service/src/main/java/cn/codesentinel/rule/RulePayload.java`
  - `RulePayloadItem.java`
  - `RulePayloadExclusion.java`
  - `backend/spring-service/src/test/java/cn/codesentinel/controller/PrContextControllerTest.java`
- 外层 PrContext 的 `rulesEnabled` / `rules` 使用 **camelCase**，依据 `PrContextResponse.java` 与 `PrContextControllerTest`。
- `category` / `severity` 复用 `agent/app/schemas/review.py` 中已有的 `Category` / `Severity`，未新增第二套枚举。
- `rule_key` 校验正则与 Java `RuleValidationService.RULE_KEY` 一致：`^[A-Z][A-Z0-9_-]{2,63}$`。

### 5.2 兼容与防御

- 所有规则模型使用 `ConfigDict(extra="allow", hide_input_in_errors=True)`：
  - 未知字段被保留，不会被静默丢弃；
  - 校验错误不嵌入规则正文。
- 内层 `RulePayload` 字段均为 Java 实际存在字段，未自行增加业务字段。
- `status` 使用枚举：未知状态在 DTO 校验阶段即失败，做到 fail-closed。
- `rulesEnabled` / `rules` 有默认值，旧版 Java 响应（无这两个字段）仍可解析。
- `RulePayload` 没有把 `UNAVAILABLE` 伪装成空规则集；`reason` 原样保留。

---

## 6. 三态门控实现说明

新增 `agent/app/rules/gate.py`，提供无副作用的纯函数：

```python
gate_rules(rules_enabled: bool, rules: RulePayload | None) -> RuleGateResult
```

`RuleGateResult` 字段：

```text
enabled: bool
status: RuleSnapshotStatus | None
unavailable_reason: str | None
executable_items: tuple[RuleSpec, ...]
excluded: tuple[RuleExclusion, ...]
```

### 6.1 状态规则

| 输入 | `executable_items` | `status` | `unavailable_reason` | `excluded` |
|---|---|---|---|---|
| `rulesEnabled=false` | 空 | `None` | `None` | 空 |
| `rules=null` | 空 | `None` | `None` | 空 |
| `READY` | 快照 `items` | `READY` | `None` | 快照 `excluded` |
| `DEGRADED` | 快照 `items` | `DEGRADED` | `None` | 快照 `excluded`（完整保留） |
| `UNAVAILABLE` | **空**（即使 Java 保留了 `items`） | `UNAVAILABLE` | 原样保留原因码 | 快照 `excluded` |
| 未知状态（构造对象） | 空 | 原值 | 原值 | 快照 `excluded` |

### 6.2 关键语义

1. **`UNAVAILABLE` 绝不返回可执行规则**<br>
   即使 `RulePayload.withUnavailable()` 保留了原 `items`，门控层也不会暴露它们。

2. **`UNAVAILABLE` 不被转换成普通空规则集**<br>
   `status` 和 `unavailable_reason` 均保留，调用方可区分“规则关闭”“无规则”“规则不可用”。

3. **`DEGRADED` 继续可用但保留排除信息**<br>
   `excluded` 完整保留，`SHADOWED`、`INVALID_RULE`、预算排除等原因不被丢弃。

4. **排除项不会变成执行 `FAILED`**<br>
   本阶段只读；`reason` 原样保存，没有映射为执行状态，也没有生成任何执行记录。

5. **`SHADOWED` 与 winner 共享 `rule_key` 不被拒绝**<br>
   门控不做“`items` 与 `excluded` 的 `rule_key` 不得重叠”的简单校验；这与 Java `inconsistentExclusions` 的实际语义一致。

6. **fail-closed**<br>
   未知状态不暴露任何 item；`rulesEnabled=false` 时即使携带 payload 也不提供可执行规则。

---

## 7. PrContextClient 接入说明

修改 `agent/app/context/pr_context_client.py`：

- 保留原有 `X-Internal-Token` 认证、请求地址、超时和网络行为；
- `PrContext.model_validate(resp.json())` 自动解析新增的 `rulesEnabled` / `rules`；
- 成功日志增加：

```text
files=<n>, rulesEnabled=<bool>, ruleStatus=<READY|DEGRADED|UNAVAILABLE|None>,
ruleItems=<n>, ruleExcluded=<n>, ruleReason=<reason|None>
```

- `rulesEnabled=true` 且 `status=UNAVAILABLE` 时额外输出 warning：

```text
Rule snapshot unavailable for task <id>: reason=<reason>
```

- 日志只记录计数、状态和原因码，**不记录**：
  - `title`
  - `description`
  - `instruction`
  - `pattern`
  - 规则正文或用户指令正文
- 未改变现有异常处理与 `ValidationError` 摘要逻辑。

---

## 8. 新增测试及结果

### 8.1 测试文件与数量

| 测试文件 | 新增/相关数量 | 覆盖重点 |
|---|---:|---|
| `agent/tests/test_rule_models.py` | 13 | DTO 解析、枚举、未知字段、非法 key/category/detection_type、UNAVAILABLE reason、SHADOWED 共享 key |
| `agent/tests/test_rule_gate.py` | 8 | 关闭、null、READY、DEGRADED、UNAVAILABLE、排除保留、未知状态 fail-closed |
| `agent/tests/test_pr_context_schemas.py` | 6 个新增（文件共 35） | 旧响应兼容、camelCase、`rules=null`、非法状态/结构、未知 payload 字段 |
| `agent/tests/test_pr_context_client.py` | 5 个新增（文件共 24） | 客户端解析、旧响应、非法结构、日志摘要、日志不泄漏正文 |

新增测试合计 **32 个**。

### 8.2 与任务要求的对应关系

| 任务要求 | 覆盖测试 |
|---|---|
| 旧版 PrContext 响应兼容 | `test_old_response_defaults_rules_disabled`（schema + client） |
| Java camelCase 字段正确解析 | `test_parses_java_rules_snapshot`、`test_parses_rules_snapshot` |
| `rulesEnabled=false` | `test_disabled_feature_has_no_executable_rules`、schema/client 旧响应测试 |
| `rules=null` | `test_null_payload_has_no_executable_rules`、`test_rules_null_is_kept` |
| `READY` 返回 items | `test_ready_returns_items` |
| `DEGRADED` 返回 items 并保留 excluded | `test_degraded_returns_items_and_preserves_exclusions` |
| `UNAVAILABLE` 不返回 items | `test_unavailable_never_returns_executable_items` |
| 原因码不丢失 | `test_unavailable_reason_is_preserved`、`test_unavailable_exclusions_are_kept_for_reporting` |
| `SHADOWED` 与 winner 共享 `rule_key` 不误判 | `test_shadowed_and_winner_may_share_a_rule_key`、`test_shadowed_exclusion_may_share_key_with_winner` |
| 非法状态/结构 | `test_unknown_status_is_rejected`、`test_missing_identity_is_rejected`、`test_invalid_collection_type_is_rejected`、`test_invalid_rules_status_is_rejected`、`test_invalid_rules_structure_is_rejected`、`test_malformed_rules_raise_schema_error` |
| PrContextClient 正确解析规则字段 | `test_parses_rules_snapshot` |
| 日志不泄漏规则正文 | `test_logs_rule_summary_without_rule_text`、`test_logs_unavailable_reason_without_rule_text` |

### 8.3 定向测试结果

```text
python -m pytest -q tests/test_rule_models.py tests/test_rule_gate.py \
  tests/test_pr_context_schemas.py tests/test_pr_context_client.py

80 passed in 0.63s
```

### 8.4 相关回归结果

```text
python -m pytest -q tests/test_rule_models.py tests/test_rule_gate.py \
  tests/test_pr_context_schemas.py tests/test_pr_context_client.py \
  tests/test_review_service.py tests/test_review_service_budget.py \
  tests/test_review_service_static_analysis.py tests/test_review_workflow.py \
  tests/test_review_api.py tests/test_settings.py

199 passed, 1 warning in 3.54s
```

warning 为既有 FastAPI/Starlette `TestClient` 弃用提示，与本次改动无关。

---

## 9. Python 全量测试结果

```text
python -m pytest -q

2753 passed, 8 skipped, 1 warning in 25.40s
```

对比 Phase 12.2 记录的基线：

| 指标 | 基线（Phase 12.2 报告） | 本次 | 变化 |
|---|---:|---:|---:|
| passed | 2721 | 2753 | **+32** |
| skipped | 8 | 8 | 0 |
| failed | 0 | 0 | 0 |

- 新增 32 个测试与 +32 passed 完全对应；
- 8 个 skipped 为既有跳过项，本任务未新增 skip；
- 未通过删除测试、跳过测试或放宽断言制造通过结果；
- 未运行 Java 测试（本阶段未修改 Java）。

---

## 10. 越界修改检查

### 10.1 未修改

| 范围 | 结论 |
|---|---|
| Java 源码 / 测试 | 未修改 |
| 数据库 / SQL / 迁移 | 未修改 |
| 前端 | 未修改 |
| `build_messages` | 未修改 |
| Prompt 模板 / Prompt 注入 | 未修改 |
| LLM 调用 / 自定义规则执行 | 未新增 |
| `rule_execution` 结果回传 | 未新增 |
| Finding 归因 / `rule_source` / `rule_version` | 未新增 |
| PATTERN 规则 | 未实现 |
| `docs/DEVELOPMENT_STATUS.md` | 未修改 |
| `test-vectors/` | 未修改 |
| SHADOWED Java 结果契约修复 | 未处理（属于 C） |
| Canonicalizer | 未实现（属于 A2） |

### 10.2 Git 操作

- 仅执行 `git switch -c feature/phase12-4-python-snapshot-ingestion`；
- 未执行 `git add`、`git commit`、`git push`、`git merge`；
- 未执行 `git reset`、`git clean`、`git checkout`、`git stash`；
- 未删除或重命名任何文件。

---

## 11. 未解决问题与风险

| 编号 | 级别 | 问题 | 对 A1 的影响 | 后续处理 |
|---|---|---|---|---|
| R1 | P1 | `SHADOWED` 执行契约死锁：Java 结果校验要求 winner 有 record，又禁止同 `rule_key` 非预算排除项有 record | A1 只读，不触发 | 12.4-C 修复 |
| R3 | P1 | REV 3.1 §10.2 写“items/excluded rule_key 不得重叠”，与 Java 实际允许 SHADOWED 共享 key 矛盾 | A1 按 Java 实际语义，不误判 | 12.4-C 澄清设计 |
| R4 | P2 | `UNAVAILABLE` 只在客户端门控；Java 结果侧对 `withUnavailable` 仍可能接受 COMPLETE | A1 不提交结果，不触发 | 12.4-C 增加服务端校验或契约约束 |
| R5 | P2 | `UNAVAILABLE` 结果仍被要求回显快照 `excluded[]` | A1 不提交结果 | 12.4-B/C 明确 |
| — | P2 | 跨语言 canonical hash 尚未实现，Python 未消费 `hash-vectors.json` | A1 不校验 hash | 12.4-A2 |
| — | P2 | Python 结果 Schema 无 `rule_execution` / `rule_source` / `rule_version` | A1 不回传结果 | 12.4-B |
| R7 | P2 | 规则开关在任务创建与 PrContext 读取两个时点分别判断 | A1 只忠实反映读取时值 | 12.4-C/文档明确 |
| — | P3 | 测试 fixture 为按 Java DTO/Controller 测试手工构造，未与 Java 生成物自动比对 | 存在未来漂移风险 | A2/C 引入共享 JSON fixture |
| — | P3 | `languages` 未校验 JAVA/PYTHON 枚举；`instruction` 在 Python 侧可选而 Java 必填 | 不会误拒合法快照；可能延迟暴露上游异常 | 执行阶段前收紧 |
| — | P3 | `extra="allow"` 保留未知字段但不校验其结构 | 前向兼容的有意设计 | 保持 |

**结论：** 上述问题均不阻塞 A2；R1/R3 必须在 12.5 的 Prompt 执行与结果回传前解决。

---

## 12. Phase 12.4-A1 最终判定

### 12.1 验收结论

| 验收项 | 结果 |
|---|---|
| A1 是否完成 | **是** |
| 测试是否全部通过 | **是**：2753 passed / 8 skipped / 0 failed |
| 是否保留全部原有工作区内容 | **是**：29 个修改 + 38 个未跟踪条目全部保留，无 D/R |
| 当前分支 | `feature/phase12-4-python-snapshot-ingestion` |
| 当前 HEAD | `8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2` |
| 是否具备进入 A2 的条件 | **是** |

### 12.2 判定理由

1. Python 已能正确接收并解析 Java 的 `rulesEnabled` / `rules` 快照；
2. `READY` / `DEGRADED` / `UNAVAILABLE` 三态被明确区分；
3. `UNAVAILABLE` 绝不暴露可执行规则，且原因码完整保留；
4. `DEGRADED` 保留 items 与 excluded，不把排除项转成执行失败；
5. `SHADOWED` 与 winner 共享 `rule_key` 的合法快照不会被误判；
6. PrContextClient 日志只记录摘要，不泄漏规则正文；
7. 旧 PrContext 响应完全兼容，规则关闭时行为不变；
8. 未触碰 Prompt、LLM、结果回传、Java、数据库和前端；
9. 全量 Python 测试通过，新增测试与通过数一致。

### 12.3 后续

**停止实施，等待人工验收。**<br>
人工验收通过后，再启动 Phase 12.4-A2（跨语言 canonical hash），不要自动开始。
