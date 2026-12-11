# Phase 12.1 收尾验收报告（12.1-A / 12.1-B）

> **SUPERSEDED（2026-11-17）**
> 本报告记录的是 2026-11-16 时点的验收结论，其中“12.1-A 缺失”“无真实 DB 基线”“PrContext 鉴权未决策”等项目均已被后续工作取代。
> 最新结论见 `docs/reports/Phase12_1_Joint_Closeout_Report.md`；本文件仅保留作历史追溯，**不得作为当前验收依据**。

> 项目：CodeSentinel（代码哨兵）
> 阶段：Phase 12.1 — Custom Rules 调查与架构设计收尾验收
> 验收日期：2026-11-16
> 代码基线：`main` @ `8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2`（PR #9 merge commit）
> 文档状态：**FINAL（本轮验收结论）；等待用户验收**
> 本轮性质：**只读审计 + 报告**。未修改业务代码、测试、配置、数据库；未执行 DDL；未执行 `git add` / `commit` / `push` / `merge`；未切换或删除分支；未开始 Phase 12.2；未重跑 Phase 12.0 测试。

---

## 0. 结论速览

### 0.1 最终结论

> **BLOCKED — 当前不具备进入 Phase 12.2 的条件。**

Phase 12.1-B 的设计内容覆盖面较完整，也正确识别了多项现状风险；但它仍是 **DRAFT**，基线停留在“PR #9 尚未合并”的旧状态，13 项设计审查要求中有 **2 项不满足、3 项部分满足、1 项待确认**。同时，Phase 12.1-A 的正式报告缺失，`review_task` 的实际数据库 DDL 尚未取得，PrContext 鉴权方案尚未决策。

因此，本轮不能把 Phase 12.1 视为“已完成并验收”，也不能据此启动 Phase 12.2。

### 0.2 关键结果

| 项目 | 结果 |
|---|---|
| Phase 12.1-A 交付物 | **缺失**：`docs/reports/` 下无 `Phase12_1_A_Investigation_Report.md` |
| Phase 12.1-B 交付物 | **存在但未验收**：`Phase12_1_B_Custom_Rules_Architecture_Design.md`，2,419 行，文件头为 `DRAFT` |
| 13 项设计审查要求 | **7 满足 / 3 部分满足 / 2 不满足 / 1 待确认** |
| Phase 12.2 前置条件 | **未满足**：12.1-A、12.1-B 验收、`review_task` DDL、PrContext 鉴权均未闭环 |
| 本轮代码 / 数据库变更 | **0** |
| 本轮 Git 写操作 | **0** |
| 最终判定 | **BLOCKED** |

### 0.3 一句话说明

> **设计“看起来完整”不等于“可以开工”。当前缺的不是更多设计文字，而是可追溯的 12.1-A 报告、真实的数据库基线、明确的鉴权决策，以及对快照/重试/截断语义的最终定稿。**

---

## 1. 验收范围、方法与边界

### 1.1 验收目标

本轮只回答三个问题：

1. Phase 12.1-A 是否完成并形成可引用交付物？
2. Phase 12.1-B 是否完成、是否通过 13 项设计审查、是否可作为 Phase 12.2 的输入？
3. 当前是否具备进入 Phase 12.2 的条件？如果不具备，缺什么、按什么顺序补？

本轮**不**回答：

- Phase 11 的 18 项 P3 是否应修复；
- Phase 12.2 的具体代码实现；
- 实际数据库应该采用什么 DDL；
- 是否批准 `regex` 依赖；
- 是否删除 `phase11/dashboard` 分支。

### 1.2 已阅读与核验的材料

| 类别 | 材料 |
|---|---|
| 项目规则 | `AGENTS.md` |
| 设计与状态 | `docs/PROJECT_DESIGN.md`、`docs/DEVELOPMENT_STATUS.md`、`docs/DEVELOPMENT_WORKFLOW.md` |
| Phase 12 报告 | `Phase12_0_A_Pre_Merge_Audit_Report.md`、`Phase12_0_B_Test_Verification_Report.md`、`Phase12_0_C_Pre_Merge_Report.md`、`Phase12_0_C_Merge_Report.md`、`Phase12_1_B_Custom_Rules_Architecture_Design.md` |
| 后端代码 | `ReviewTaskService.java`、`ReviewResultService.java`、`ReviewResultRequest.java`、`PrContextController.java`、`PrContextResponse.java`、`InternalTokenMatcher.java`、`ReviewTask.java`、`ReviewReport.java` |
| Python 代码 | `agent/app/worker/consumer.py`、`agent/app/worker/java_client.py`、`agent/app/context/pr_context_client.py` |
| 数据库脚本 | `db/review_history.sql`、`db/review_result_delivery.sql` |
| 配置 | `application.yml`、`.env.example`、`agent/.env.example` |
| Git 元数据 | `.git/HEAD`、`.git/refs/heads/main`、`.git/refs/remotes/origin/main`、`.git/refs/heads/phase11/dashboard`、`.git/logs/HEAD` |
| GitHub 只读 API | `GET /repos/zhangyu1108l/CodeSentinel/pulls/9`、`GET /repos/zhangyu1108l/CodeSentinel/compare/57289fa...main` |

### 1.3 证据等级

本报告严格区分四类证据：

| 等级 | 含义 | 本报告用法 |
|---|---|---|
| A | 本轮直接读取的代码、SQL、Git 元数据、GitHub API | 可直接作为事实 |
| B | 本轮读取的项目报告/状态文档中记录的历史实测 | 作为“历史记录”，注明来源；不冒充本轮复测 |
| C | 设计文档中的声明、建议、默认值 | 作为“设计意图”，不等于已实现/已批准 |
| D | 无法验证的未知项 | 明确写 `UNKNOWN`，不从 Entity/设计文档推断 |

### 1.4 本轮限制

1. **无法执行 `git status`**：harness 的 `shell` 工具在启动 `pwsh.exe` 时失败（`OS Error -1073283067`）。因此本轮的精确工作区状态只能依据 `.git` 元数据与上一份 12.0-C 报告，不能声称“当前工作区只有某几个文件变更”。
2. **无法连接数据库**：本轮没有执行任何 MySQL 连接、`SHOW CREATE TABLE`、`information_schema` 查询或 DDL。因此 `review_task` 的真实 DDL、索引、字符集、排序规则、约束仍为 `UNKNOWN`。
3. **未重跑测试**：按用户要求，不重跑 Phase 12.0 测试；本报告不把历史测试结果当作本轮新证据。
4. **仅做只读 GitHub GET**：未创建/修改 PR、评论、标签、Review 或分支。

---

## 2. 基线核验

### 2.1 Git 基线

| 项目 | 值 | 证据 |
|---|---|---|
| 当前分支 | `main` | `.git/HEAD` |
| 本地 `main` | `8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2` | `.git/refs/heads/main` |
| `origin/main` | `8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2` | `.git/refs/remotes/origin/main` |
| `HEAD` | `8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2` | `.git/HEAD` + `main` ref |
| `phase11/dashboard`（本地） | `57289fa341121403af8b322444be81e80d388db8` | `.git/refs/heads/phase11/dashboard` |
| `origin/phase11/dashboard` | `57289fa341121403af8b322444be81e80d388db8` | `.git/refs/remotes/origin/phase11/dashboard` |

`.git/logs/HEAD` 的最后一条记录是：

```text
27e3a41 -> 8d984fb  merge origin/main: Fast-forward
```

这与 Phase 12.0-C 报告的“本地 `main` 已快进至 `8d984fb`”一致；本轮没有发现 `main` 在合并后继续前进的本地记录。

**工作区状态说明：**

- 本轮无法执行 `git status`，因此不能给出当前精确的 `git status --porcelain`。
- 依据 Phase 12.0-C 报告（该报告在合并后实际执行过 `git status`），当时状态为：
  - `M docs/DEVELOPMENT_STATUS.md`；
  - 8 个未跟踪的 Phase 10 / Phase 12 报告；
  - 无暂存变更。
- Phase 12.1-B 设计文件在当时也是未跟踪文件。
- 本报告写入后，`docs/reports/Phase12_1_Closeout_Report.md` 是新增的未跟踪文件。
- 上述状态属于“历史记录 + 本轮只读推断”，不是本轮 `git status` 的实测输出。

### 2.2 PR #9 合并状态

本轮通过 GitHub 只读 API 复核：

| 字段 | 值 | 判定 |
|---|---|---|
| `state` | `closed` | 已关闭 |
| `merged` | `true` | 已合并 |
| `merged_at` | `2026-11-16T12:01:29Z` | 与 12.0-C 一致 |
| `merge_commit_sha` | `8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2` | 与本地 `main` 一致 |
| `base.sha` | `27e3a41161cfa86ee2956ba0b3626a2bcc71eec7` | 旧 `main` |
| `head.sha` | `57289fa341121403af8b322444be81e80d388db8` | PR head |
| `draft` | `false` | 非 Draft |

`compare 57289fa...main` 的结果：

```text
status     = ahead
ahead_by   = 1
behind_by  = 0
total_commits = 1
```

`behind_by=0` 表示 PR #9 的全部提交都已在 `main` 中；`ahead_by=1` 表示 `main` 只多出 merge commit。Merge commit 的两个父提交为 `27e3a41` 与 `57289fa`，符合“Create a merge commit”。

**结论：PR #9 已合并，`main` 基线成立。PASS。**

### 2.3 Phase 12.1-A 状态

| 检查项 | 结果 |
|---|---|
| `docs/reports/Phase12_1_A_Investigation_Report.md` | **不存在** |
| 全仓库匹配 `*Phase12_1_A*` | **无文件** |
| 12.1-B §0.2 的说明 | 12.1-A 内容“只存在于上一轮对话，从未落盘为项目文件” |
| 12.0-A §7.5 的复核 | 同样确认 `Phase12_1_A_Investigation_Report.md` 不存在，内容只在历史对话 |
| 是否有替代交付物 | 12.1-B 的 §1 有“现状核验”，但它不是 12.1-A 的独立调查记录，且包含对 12.1-A 假设的修正（F1–F6） |

**结论：Phase 12.1-A 未完成（交付物缺失）。**

需要区分“调查做过”和“调查可追溯”：

- 从 12.1-B §1.2 的 20 条核验和 §1.3 的 6 条修正看，调查工作很可能确实做过；
- 但项目文档中没有可引用的 12.1-A 报告，无法独立回答“当时调查了哪些问题、用了什么方法、哪些结论被后续推翻”；
- 这直接削弱 12.1-B 的可追溯性，也不符合 Phase 12.0-C 报告列出的“补齐 12.1-A 报告”前置条件。

### 2.4 Phase 12.1-B 状态

| 检查项 | 结果 |
|---|---|
| 文件是否存在 | 是：`docs/reports/Phase12_1_B_Custom_Rules_Architecture_Design.md` |
| 行数 | 2,419 行（本轮完整读取） |
| 文件头状态 | `DRAFT — 待用户与 ChatGPT 审查，未验收` |
| 适用代码基线 | `phase11/dashboard @ 57289fa` |
| 基线时的 PR #9 状态 | `OPEN`、`mergedAt=null`、`main=27e3a41` |
| 当前实际状态 | PR #9 已合并，`main=8d984fb` |
| 待确认问题 | Q1–Q12，共 12 项 |
| 是否已入库 | 依据 12.0-C 报告：未跟踪；本轮无法用 `git status` 复核 |

**结论：Phase 12.1-B 内容存在，但未完成验收。**

需要强调两点：

1. **内容质量不等于验收状态。** 12.1-B 覆盖了领域模型、优先级、快照、PrContext、DDL、API、Prompt 安全、Pattern 安全、执行记录、测试与阶段拆分，且正确识别了 F1–F6 六项现状修正；这是一份有实质内容的设计草案。
2. **文件状态仍是 DRAFT。** 没有 `ACCEPTED` 标记、没有验收日期、没有验收人/审查结论、没有对 Q1–Q12 的最终答复；同时 §0.1 的“PR #9 尚未合并、Phase 12.2 不得开始”已与当前事实不一致。即使外部已经做过审查，仓库内的交付物仍不能作为 12.2 的正式输入。

**补充：代码基线是否仍然有效？**

12.1-B 的代码基线是 `57289fa`，该提交现在是 `main` 的祖先（PR #9 的 head），且合并后没有业务代码变更，因此设计中的代码证据（生产路由、PrContext、结果契约等）仍然适用。**失效的是文档的 PR 状态与“禁止开工”结论，不是全部代码分析。** 12.1-B 需要更新基线说明并重新标记状态，而不是整份重写。

---

## 3. 13 项设计审查要求逐项核查

> 说明：以下 13 项按本轮设计审查清单编排；编号为本报告所加，含义不变。判定标准：
>
> - **满足**：设计要求已被明确回答，且有可执行的落地约束；
> - **部分满足**：方向正确，但存在语义歧义、契约缺口或未闭环的例外；
> - **不满足**：设计要求与现状/设计文本直接冲突，或关键决策缺失；
> - **待确认**：设计已正确标注需要用户批准，但批准尚未发生。

### 3.1 汇总表

| # | 设计审查要求 | 结论 | 主要证据 | 未闭环点 |
|---|---|---|---|---|
| 1 | Java 是唯一规则管理方 | ✅ 满足 | 12.1-B §3.1、§3.3、§9.1–9.2、P2 | Python 仅执行/校验，不得反向管理 |
| 2 | 快照保存完整不可变内容 | ✅ 满足 | 12.1-B §8.2–8.6、§8.3、I7、§12.8 | 需在 12.4 用哈希黄金向量锁定 |
| 3 | 仅 GLOBAL/PROJECT 生效，TEAM 关闭 | ✅ 满足（设计层） | 12.1-B §6.1、§6.6 | API 尚未写出 `scope` 拒绝规则与错误码 |
| 4 | 执行状态与解析/冲突状态分离 | ✅ 满足 | 12.1-B §8.2、§16.1、§16.3、§12.3 | 需避免 API 把 snapshot 状态当执行状态 |
| 5 | `rules_checked` + 逐规则执行状态 | 🟡 部分满足 | 12.1-B §12.3、§16.1、§16.5、§16.8 | 只有计数；逐规则记录是 best-effort；契约字段未定稿 |
| 6 | 幂等重试复用原快照 | 🟡 部分满足 | 12.1-B §8.7、`uk_rule_snapshot_task`、`consumer.py:85-101` | “缺快照补建（自愈）”与“复用原快照”冲突 |
| 7 | 任务/快照先持久化再投递 Redis | ❌ 不满足 | `ReviewTaskService.java:26-41`、12.1-B §8.7 | 在 `@Transactional` 内 publish，提交前即可被消费 |
| 8 | PrContext 内部鉴权，失败拒绝 rules | ❌ 不满足 | `PrContextController.java:26-30`、`application.yml:29-42`、12.1-B §11.4 | 当前无鉴权；空令牌仍 fail-open；Q3 未决策 |
| 9 | 超限整条丢弃 + `LIMIT_EXCEEDED`，不静默截断 | 🟡 部分满足 | 12.1-B §6.2、§6.5、§14.5 | “截断”语义歧义；`BUDGET_EXCLUDED` 与 `LIMIT_EXCEEDED` 未统一 |
| 10 | CUSTOM 的 source/version/severity 由服务端决定 | ✅ 满足 | 12.1-B §10.5、§14.7、§17.3–17.4 | Java 仅格式校验，未按快照二次核验 |
| 11 | 先 PROMPT 后 PATTERN | ✅ 满足 | 12.1-B §20.1、ADR-12-04、§15.1 | 12.6 依赖 12.5，不得提前 |
| 12 | PATTERN 正则超时依赖需明确批准 | ⏳ 待确认 | 12.1-B §15.4、Q4 | 尚未获得用户批准；未加入依赖 |
| 13 | 无规则行为不变 | ✅ 满足（设计层） | 12.1-B §10.4、§19.5、O13、§17.5 | 需在 12.4/12.5 用黄金字符串实测 |

**计数：✅ 7 项；🟡 3 项；❌ 2 项；⏳ 1 项。**

### 3.2 满足项（7 项）

#### #1 Java 是唯一规则管理方

**结论：满足。**

证据：

- §3.1 分层明确“配置面（Java，唯一写入口）”，规则定义、Rule Set、Repository Binding 均由 Java 管理；
- §3.3 组件职责矩阵：规则 CRUD/版本、集合/绑定/优先级、解析/冲突/截断、快照生成、历史查询均为 Java 唯一职责；Python 只负责 Prompt 渲染、正则匹配、Finding 归因；
- §9.1–9.2 给出 Java 包结构与 `RuleValidationService`、`RuleDefinitionService`、`RuleSetService`、`RuleBindingService`、`RuleResolutionService`、`RuleSnapshotService` 的职责边界；
- P2 明确“解析只有一处”，Python 只消费。

说明：

- Python 侧的规则校验、哈希重算、适用性过滤、归因、Guard 属于“执行侧防御”，不是规则管理；这与“Java 唯一管理方”不冲突。
- 需要确保 12.3 不在 Python 增加任何规则 CRUD 或解析入口；Python 只读 PrContext 中的快照。

**残余风险：** 无设计级阻断；12.3 实现时需用测试锁定 Python 不写规则表、不做优先级合并。

#### #2 快照保存完整不可变内容

**结论：满足。**

证据：

- §8.2 `rule_snapshot.payload_json` 定义为 `LONGTEXT NOT NULL`，注释为“权威内容，完整可还原”；
- `rule_snapshot_item` 保存 `rule_key`、`rule_version`、`category`、`severity`、`languages`、`path_globs_json`、`detection_type`、`title`、`description`、`instruction`、`pattern`、`references_json`、来源集合/定义 ID；
- §8.3 明确双重存储：`payload_json` 是权威，`rule_snapshot_item` 是可查询投影；
- I7 规定快照 append-only；§8.6 规定读取时重算 canonical hash；§12.8 给出按 `task_id` 还原完整链路的证明；
- §8.2 的 `uk_rule_snapshot_task` 保证一个任务最多一个快照。

说明：

- 该设计没有只存 `rule_version` 或 hash，满足“完整内容可还原”的要求；
- 50 条规则、单条 500 字、payload ≤ 50 KB 的规模假设合理；
- 需要在 12.4 用 Java/Python 共享的黄金向量锁定 canonical hash；否则“可还原”只是文本承诺。

**残余风险：** 快照表是 append-only 的约定，数据库层面没有禁止 UPDATE 的约束；12.2/12.4 应通过“不提供更新 API + 测试 + 必要权限”保证，而不是假设。

#### #3 仅 GLOBAL/PROJECT 生效，TEAM 关闭

**结论：满足（设计层）。**

证据：

- §6.1 优先级表：PROJECT 100（开放）、TEAM 200（预留，`❌ 不开放写入`）、GLOBAL 300（开放）；
- §6.6 明确“当前没有 Team / User 实体”，`scope` 列与 `TEAM` 枚举值保留，未来加 Team 时只新增绑定来源，不改解析算法；
- §2.2 N4 明确 Team Rule / 用户体系 / RBAC 为非目标。

说明：

- 设计意图是“TEAM 关闭”，但 API 表 §13.3 的 `POST /api/rule-sets` 仍接受 `scope` 参数，且 §13.8 错误码表没有 `invalid_scope`；
- 这属于实现契约的细节缺口，不是设计方向错误；12.3 必须在 `RuleValidationService` 或 Controller 层拒绝 `scope=TEAM`，并返回 422/明确错误码；
- 建议在 12.2 的设计修订中补一行：“`POST/PUT` 规则集合时 `scope` 只允许 `GLOBAL`、`PROJECT`；`TEAM` 返回 422 `invalid_scope`。”

**残余风险：** 若 12.3 只依赖数据库枚举而不做 API 校验，TEAM 可能被写入但解析时被忽略，形成“可配置但不生效”的隐性行为。必须显式拒绝。

#### #4 执行状态与解析/冲突状态分离

**结论：满足。**

证据：

| 状态类别 | 载体 | 取值 | 语义 |
|---|---|---|---|
| 解析结果状态 | `rule_snapshot.status` | `READY` / `DEGRADED` | 解析是否完整 |
| 冲突/排除 | `rule_snapshot.exclusions_json` | `SHADOWED` / `LIMIT_EXCEEDED` / `INVALID_RULE` | 哪些规则被覆盖/排除及原因 |
| 逐规则执行 | `review_rule_execution.status` | `CHECKED` / `SKIPPED` / `FAILED` | 规则是否实际执行 |
| 任务级执行汇总 | `review_report.rule_execution_status` | `COMPLETE` / `PARTIAL` / `UNAVAILABLE` / `NOT_APPLICABLE` | 本次规则执行整体是否完整 |

- §16.1 明确将“加载了哪些规则”“哪些真正执行”“哪些跳过/失败”“整体是否完整”分配到不同位置；
- §16.3 明确 `CHECKED` 对 PROMPT 只表示“已提交给模型”，不表示“模型确认合规”；
- §12.3 的 `review_report` 扩展列是执行汇总，不是解析状态。

说明：

- 设计没有把“冲突/SHADOWED”塞进执行状态，也没有把“FAILED”塞进快照状态，方向正确；
- 需要在 API 文档中明确 `RulePayload.state` 的 `NONE/READY/UNAVAILABLE` 是“快照可用性”，不是执行状态；避免 Dashboard 文案混淆。

**残余风险：** 命名上 `rule_snapshot.status` 与 `review_report.rule_execution_status` 都含 `status`，实现时容易误用；建议在 DTO 字段名上显式区分（如 `snapshotState` / `executionStatus`）。

#### #10 CUSTOM 的 source/version/severity 由服务端决定

**结论：满足。**

证据：

- §10.5 归因算法：模型不输出 `rule_source`；Python 用 `rule_id` 在快照中查找，找到则设 `rule_source=CUSTOM`、`rule_version=rule.rule_version`、`severity=rule.severity`；找不到则归为 `AI`；
- §14.7 明确“模型不输出 `rule_source`；即使模型伪造 `rule_id` 或版本号，Python 只认快照内的 `rule_key`，并自行填版本”；
- §17.3 定义 `AI` / `CUSTOM` / `STATIC` / null 的语义；§17.4 给出 Java 校验：`CUSTOM` 要求 `rule_id` 匹配 `^[A-Z][A-Z0-9_-]{2,63}$`、`rule_version >= 1`；`AI`/`STATIC` 要求 `rule_version == null`；
- §14.6 明确规则不能改变 `category`/`severity`/`confidence` 的枚举与范围，CUSTOM 的 severity 以规则为准。

说明：

- “服务端决定”在本设计中落在 Python AI Service（也是服务端，不是浏览器/模型），符合“不能由 LLM 自述”的核心要求；
- 但 Java 侧只做格式校验，没有用任务快照核对 `rule_id` 是否真实存在、`rule_version` 是否匹配。若 Python 有 bug 或被绕过，Java 会接受一个“格式合法但快照中不存在”的 CUSTOM Finding；
- 这属于 defense-in-depth 缺口，不推翻“服务端决定”的设计，但建议在 12.4/12.5 增加 Java 侧快照成员校验（Java 已有 `task_id` 和快照表，成本低）。

**残余风险：** 若要求“Java 是最终权威”，当前设计只做到“Python 是归因权威 + Java 是格式校验”。需在 12.2 设计修订中明确是否补 Java 二次核验。

#### #11 先 PROMPT 后 PATTERN

**结论：满足。**

证据：

- §20.1 阶段拆分：12.5 为 PROMPT 规则执行，12.6 为 PATTERN 规则执行；
- ADR-12-04 明确“先 PROMPT，后 PATTERN，不做 AST”；
- §15.1 明确 PATTERN 不是独立检测器，只是确定性候选定位器，必须由 LLM 确认后才成为 Finding；
- §2.2 N2 明确 AST 规则不在 Phase 12。

说明：

- 顺序合理：PROMPT 先打通“规则加载 → Prompt 注入 → 归因 → 执行记录 → 报告”的主链路；PATTERN 再增加候选定位与 ReDoS 防护；
- 12.6 依赖 12.5 的归因、Guard、执行记录；不得为了演示 PATTERN 提前跳过 PROMPT 的契约。

**残余风险：** 12.5 的“PROMPT 已提交给模型”不等于“模型确认合规”，Dashboard 文案必须避免过度承诺（§16.3 已提示）。

#### #13 无规则行为不变

**结论：满足（设计层）。**

证据：

- §10.4 明确“无规则时，`build_messages()` 输出必须与当前逐字节一致”；实现方式为 `if rules:` 才追加规则块，`None` 和 `[]` 都不添加；
- §19.5 回归门禁：`build_messages(request, context, static) == 现存黄金字符串`；`ReviewTaskResult` 不新增必填字段；
- O13 将“原有功能零回归”列为核心目标；§17.5 给出旧 Python/新 Java、旧 Java/新 Python 的兼容矩阵；
- §10.4 计划用 `test_review_prompt_compat.py` 锁定。

说明：

- 这是设计层承诺，尚未实现；12.4/12.5 必须实际运行黄金字符串测试，不能只靠代码审查；
- 需要同时验证 JSON 字段增量（`rule_execution`、`rule_source` 等）不会改变旧客户端的解析；旧 Java 忽略未知字段，旧 Python 忽略未知响应字段。

**残余风险：** 若规则块通过修改 `SYSTEM_PROMPT` 常量实现，而不是仅在 user message 追加，可能改变无规则时的字节输出；设计已明确禁止，但实现时需测试锁定。

### 3.3 部分满足项（3 项）

#### #5 `rules_checked` + 逐规则执行状态

**结论：部分满足。**

已做到：

- §12.3 给 `review_report` 增加 `rules_checked_count`、`rules_failed_count`；
- §16.1 用 `review_rule_execution` 保存逐规则状态（`CHECKED`/`SKIPPED`/`FAILED`）、原因码、finding/candidate 计数；
- §16.5 定义回传链路：Python `rule_execution` → Java `ReviewResultService` → `delivery.rule_execution_json` → `review_rule_execution` + `review_report` 汇总；
- §16.6 定义幂等键：`(task_id, rule_key, rule_version)`；
- §16.8 要求“每条快照内规则必须产生且仅产生一条执行记录”，并要求汇总计数等于明细计数。

未闭环：

1. **契约字段名/形态未定稿。** 设计要求是 `rules_checked`，设计给的是 `rules_checked_count`（计数）；没有明确 `rules_checked` 是布尔、计数还是规则 key 列表。若下游需要“哪些规则被检查”，仅靠计数不够，必须查 `review_rule_execution`。
2. **逐规则记录是 best-effort。** §16.5 写 `ReviewHistoryService` 为 “best-effort”；§16.1/§12.3 的 `review_rule_execution` 与 `review_report` 汇总属于历史写入。若历史写入失败，delivery JSON 仍在，但查询 API 可能看不到逐规则记录；R13 也承认“执行记录丢失（best-effort）”为中等风险。
3. **完整性校验只有设计描述。** §16.8 说“Java 侧校验，不一致记 ERROR 并置 PARTIAL”，但没有给出具体校验位置、失败响应、重试/补偿策略；`RuleExecutionCompletenessTest` 只是建议命名。
4. **传输契约未扩展。** 当前 `ReviewResultRequest` 只有 `commit_sha/status/findings`（`ReviewResultRequest.java:19-23`），`report` 被显式丢弃；设计要在 12.4 增加顶层 `rule_execution`，但尚未给出 Java DTO/Python Schema 的精确字段与兼容规则。

**判定理由：** 方向正确，且已有计数 + 明细表 + 幂等键；但“`rules_checked` 的精确语义”“逐规则记录的持久性保证”“完整性校验的失败行为”均未定稿，因此只能算部分满足。

**关闭条件：**

- 明确 `rules_checked` 的契约（建议：`rules_checked_count` + `review_rule_execution` 明细；若需要列表，另加 `rules_checked[]`，不要用模糊字段）；
- 明确历史写入失败时的行为：要么让执行记录与 delivery 同事务/强一致，要么查询 API 以 delivery JSON 为 fallback 并显式标注 `UNAVAILABLE`；
- 给出完整性校验的实现位置与测试断言（每条快照规则恰好一条记录，计数一致）。

#### #6 幂等重试复用原快照

**结论：部分满足。**

已做到：

- §8.1 明确“任务创建时快照”，理由是“重试、延迟、重放都读同一份”；
- §8.2 `uk_rule_snapshot_task` 保证一个任务最多一个快照；
- §8.6 读取时按 `task_id` 查快照并重算 hash；
- 实际重试链路：`consumer.py:85-101` 在失败重试时 `_re_enqueue(message)`，消息中的 `taskId` 不变；`ReviewTaskService.createTask` 对已存在任务直接返回（`ReviewTaskService.java:28-34`），不会重新解析规则。因此“正常重试”确实会复用同一任务、同一快照。

未闭环：

1. **§8.7 的“缺快照补建（自愈）”与“复用原快照”直接冲突。** 原文：“重复 task（幂等分支）若发现缺快照，补建一次（自愈），仍保持 `uk_rule_snapshot_task`。” 如果快照在任务创建后丢失/未写入，补建时使用的是“当前规则”，不是任务创建时的规则；这会产生一个“从未在创建时存在过”的快照，违反“原快照”语义。
2. **没有明确“重试只读、不重新解析”的强制规则。** §8.1 的意图是重试读同一份，但 §8.7 的自愈给了实现者重新解析的入口；需要明确禁止在 retry/PrContext/结果回传路径调用 `RuleResolutionService`。
3. **任务创建本身的幂等有竞态。** `ReviewTaskService.createTask` 是“先查再插”，`review_task` 没有 `(owner, repo, pr_number, commit_sha)` 唯一键（据 `DEVELOPMENT_STATUS.md:2140` 的 Phase 10.1 实际库记录；本轮未复核），并发重复 webhook 可能创建两个 task；每个 task 各自有快照，`uk_rule_snapshot_task` 不能防止跨 task 重复。
4. **没有测试场景。** 设计提到“审查中规则修改，旧任务快照不变”（§19.2 #6），但没有明确“重试时规则已修改，快照不得变化”的测试；也没有“快照缺失时不得补建”的负向测试。

**判定理由：** 正常路径的复用是成立的，但自愈例外和并发幂等缺口使“幂等重试复用原快照”不能无条件成立。

**关闭条件：**

- 删除 §8.7 的“缺快照补建”或将其改为“显式 backfill 作业，且不参与 retry”；
- 明确 retry/PrContext/结果路径只读快照；缺失时返回 `UNAVAILABLE` + DEGRADED，并记录原因；
- 决定是否给 `review_task` 增加唯一键（需要 DDL 基线 + 用户批准；若不增加，至少用数据库锁/幂等表/Redis 去重解决并发）；
- 增加“规则变更后重试仍用旧快照”“快照缺失不补建”的测试。

#### #9 超限整条丢弃 + `LIMIT_EXCEEDED`，不静默截断

**结论：部分满足。**

已做到：

- §6.2 解析算法第 7 步：规则条数 ≤ 50；超限项记 `LIMIT_EXCEEDED`；
- §6.5 明确“每仓库有效规则数 50：按 winner 顺序保留前 50，其余 `LIMIT_EXCEEDED`”；
- §6.5 对单条 instruction/pattern 超限：写入拒绝；解析时若存量超限则“排除”（即整条规则排除，方向正确）；
- §6.5 要求将截断记录在 `exclusions_json`、报告 `rules.truncated=true`、review 置 `DEGRADED`；
- §14.5 对 Prompt 预算要求“按 priority 从低到高丢弃”，并记录 `rules.truncated=true`。

未闭环：

1. **“截断”一词在关键位置含义不一致。** §6.5 的“总注入文本 8000 字符”写“解析期截断，`truncated=true`”；§14.5 写“总规则块 8000 字符：截断”“规则条数 50（解析）/30（注入）：截断 + `truncated`”。读者无法判断是“丢弃整条规则”还是“把某条 instruction 截掉一半”。后者正是要求禁止的“静默截断”。
2. **原因码不统一。** §6.2/§6.5 用 `LIMIT_EXCEEDED`；§14.5 对被丢弃规则用 `BUDGET_EXCLUDED`；§16.4 把两者都列为跳过原因。需要明确：`BUDGET_EXCLUDED` 是否只是 `LIMIT_EXCEEDED` 的子类？如果是，为什么需要两个码？如果不是，二者的边界是什么？
3. **没有“绝不发送部分规则文本”的不变量。** 设计没有明确写“`instruction`/`pattern` 要么完整进入 Prompt，要么整条规则不进入”，也没有测试断言“超长规则不会以半截文本出现”。
4. **注入上限 30 与解析上限 50 的关系未解释。** §14.5 写“规则条数 50（解析）/30（注入）”，但 §6.2 只写 50；需要说明 30 是 Prompt 预算裁剪，还是另一条硬上限；被裁的 20 条记 `LIMIT_EXCEEDED` 还是 `BUDGET_EXCLUDED`。

**判定理由：** “整条丢弃”的方向在条数上限上是明确的，但在总文本/注入预算上是模糊的；不满足“不得静默截断”的严格表述。

**关闭条件：**

- 定义唯一不变量：**任何规则要么完整进入 Prompt，要么完全不进入；禁止对 `instruction`/`pattern` 做字符级截断**；
- 所有超限（条数、总文本、注入预算）统一记 `LIMIT_EXCEEDED`；如保留 `BUDGET_EXCLUDED`，明确它是 `LIMIT_EXCEEDED` 的子原因并写入文档/测试；
- 明确 30 条注入上限的来源、与 50 条解析上限的关系、被裁规则的记录方式；
- 增加测试：超长规则/超量规则被整条丢弃，Prompt 中无半截文本，`exclusions_json` 有对应 key + reason，review 为 `DEGRADED`。

### 3.4 不满足项（2 项）

#### #7 任务/快照先持久化再投递 Redis

**结论：不满足。**

现状证据：

```java
// ReviewTaskService.java:26-41
@Transactional
public ReviewTask createTask(String owner, String repo, int prNumber, String commitSha) {
    ReviewTask existing = repository.findByOwnerAndRepoAndPrNumberAndCommitSha(...);
    if (existing != null) {
        return existing;
    }

    ReviewTask task = new ReviewTask(owner, repo, prNumber, commitSha);
    ReviewTask saved = repository.save(task);
    log.info("Created review task: id={}, ...", saved.getId(), ...);
    producer.publish(saved);   // ← 仍在事务内
    return saved;
}
```

关键问题：

1. `@Transactional` 的提交发生在方法返回之后；`producer.publish(saved)` 在方法体内执行，因此 **Redis 消息可能先于数据库提交到达消费者**。
2. `repository.save(task)` 不一定立即 flush；即使 flush，事务也未提交，其他连接（消费者/PrContext 请求）在默认隔离级别下看不到未提交行。
3. 若后续逻辑回滚，Redis 中已经存在一条指向不存在任务的 message；消费者会 `mark_running` 失败或读到 404。
4. 12.1-B §8.7 的示例代码同样把 `producer.publish(saved)` 放在 `@Transactional` 方法内，只是在它之前加了快照写入；**这没有解决“提交前投递”的问题**，只是把快照写放到了 publish 之前。

设计要求是“任务/快照先持久化，再投递 Redis”。当前代码与设计示例都不满足“持久化（提交）后再投递”。

**关闭条件：**

- 采用 `TransactionSynchronization.afterCommit()` 在事务提交后 publish；或
- 采用 transactional outbox（同一事务写 outbox，独立发布器投递）；或
- 将 publish 移到事务边界之外（例如 Controller/事件监听器在 service 返回后调用），并确保快照已提交；
- 增加并发测试：消费者在事务提交前拿不到消息；回滚不产生孤儿消息；快照在 PrContext 读取时可见。

**注意：** 这不是“把 publish 移到 snapshot 后面”就能解决的问题；关键是**提交顺序**，不是方法体内的语句顺序。

#### #8 PrContext 内部鉴权，失败时拒绝 rules 内容

**结论：不满足。**

现状证据：

- `PrContextController.java:26-30`：

```java
@GetMapping("/api/tasks/{taskId}/pr-context")
public ResponseEntity<PrContextResponse> getPrContext(@PathVariable Long taskId) {
    return ResponseEntity.ok(prContextService.buildContext(taskId));
}
```

没有 `X-Internal-Token` 校验、没有 Spring Security、没有 IP 限制。

- `PrContextResponse.java:5-15` 当前没有 `rules` 字段，但已返回 `title`、`state`、`baseRef`、`headRef`、`files`；`PrContextFile` 含 `patch`、`content`、`blobUrl`，即源码/补丁。
- `application.yml:29-42` 只有 `review.result.internal-token` 与 `review.history.internal-token`，没有 `review.context.internal-token` / `REVIEW_CONTEXT_INTERNAL_TOKEN`。
- `agent/app/context/pr_context_client.py:41-45` 的 GET 请求没有发送任何认证头。
- 12.1-B §11.4 的推荐方案：

```text
1. 新增 review.context.internal-token（REVIEW_CONTEXT_INTERNAL_TOKEN）；
2. 配置非空时强制校验 X-Internal-Token，fail-closed；
3. 配置为空时保持当前行为，但启动日志 WARN；
...
建议采纳推荐方案，但需用户确认（Q3）。
```

问题：

1. **“配置为空时保持当前行为”就是 fail-open。** 一旦部署时忘记配置令牌，任何能访问 8080 的客户端都可以按 `taskId` 拉取源码；加入 `rules` 后还会泄露内部规范。
2. **Q3 未决策。** 设计自己也把鉴权列为“必须决策”，但 12.1-B 仍是 DRAFT，没有用户确认。
3. **与现有安全约定不一致。** `InternalTokenMatcher` 对空 expected token 是 fail-closed（`InternalTokenMatcher.java:10-23`）；PrContext 若采用“空令牌放行”，会成为项目内唯一的例外。
4. **没有“鉴权失败时不得返回 rules”的明确契约。** 设计要求“失败时拒绝 rules 内容”；设计只写了“配置非空时校验”，没有写 401/403 响应体、是否返回空 `rules`、是否记录审计日志、Python 侧如何处理。

**关闭条件：**

- 用户决策 Q3，并写入 12.1-B 的最终版；
- 至少满足以下之一：
  - A：PrContext 全面强制 `X-Internal-Token`，fail-closed；未配置时启动失败或拒绝所有请求；
  - B：旧上下文可在无令牌下读取，但 `rules` 字段仅在鉴权通过时返回；鉴权失败返回 401/403 且不带 `rules`；
- 更新 `.env.example`（Spring 与 agent 两侧）、`PrContextClient`、所有测试；
- 增加测试：无令牌/错令牌 → 401/403；响应不含 `rules`；正确令牌 → 200 且 `rules` 完整；空配置 → 按选定策略 fail-closed。

**判定理由：** 当前端点完全无鉴权，设计中的空令牌路径仍是 fail-open，且决策未做出；这是 Phase 12.2 的安全前置条件，不能带入实现。

### 3.5 待确认项（1 项）

#### #12 PATTERN 正则超时依赖需明确批准

**结论：待确认（设计已正确标注，但批准未发生）。**

证据：

- §15.4 明确 Python 标准库 `re` 没有超时机制，无法中断灾难性回溯；
- 推荐引入 `regex` 模块，`timeout=50ms`，单任务总预算 2s；
- 原文明确：“该依赖需要用户批准（AGENTS.md §33）；若不批准，备选方案是‘只允许字面量匹配’，功能降级但安全。”
- Q4 将“PATTERN 是否允许引入 `regex` 依赖以获得匹配超时”列为待确认问题。

说明：

- 设计没有擅自加入依赖，符合 AGENTS.md §33；这一点做得正确；
- 但批准尚未发生，因此 12.6 不能按“已批准 `regex`”推进；
- 若用户拒绝，PATTERN 只能做字面量匹配，正则能力降级；这会影响 12.6 的范围与测试集，需在 12.2/12.5 前明确。

**关闭条件：**

- 用户对 Q4 给出明确答复；
- 若批准：在 12.6 前完成依赖版本锁定、许可证/安全审查、`requirements.txt` 更新、超时测试（含 `(a+)+$` 类用例）；
- 若拒绝：把 12.6 的范围改为“字面量匹配”，删除正则相关验收项，并在报告中记录降级。

---

## 4. 未解决问题与阻断项

### 4.1 P0：阻断 Phase 12.2 开工

| ID | 问题 | 影响 | 证据 | 关闭条件 |
|---|---|---|---|---|
| **B1** | Phase 12.1-A 报告缺失 | 设计链路缺少一手调查材料；无法独立复核 12.1-B 的现状假设 | 全仓库无 `Phase12_1_A_Investigation_Report.md`；12.1-B §0.2；12.0-A §7.5 | 补交报告并入库；至少包含调查范围、方法、结论、与 12.1-B 的差异 |
| **B2** | Phase 12.1-B 未验收、基线过期 | 不能作为 12.2 的正式设计输入；§0.1 的“PR #9 OPEN / 禁止开工”已与事实不符 | 文件头 `DRAFT`；§0.1 `state=OPEN`、`main=27e3a41`；当前 `main=8d984fb` | 更新基线到 `8d984fb`；逐项关闭 Q1–Q12；标记 `ACCEPTED` 并记录验收结论 |
| **B3** | `review_task` 真实 DDL 未取得 | 任何 ALTER/迁移缺少可评审基线；索引/唯一键/字符集未知 | 全仓库无 `CREATE TABLE review_task`；`PROJECT_DESIGN.md:885-900` 只有字段清单；本轮无 DB 连接 | 从运行库执行 `SHOW CREATE TABLE review_task` + `SHOW INDEX` + `information_schema`，形成基线文档 |
| **B4** | PrContext 鉴权未决策且设计为 fail-open | 加入 `rules` 后会扩大源码/内部规范暴露面 | `PrContextController.java:26-30` 无鉴权；`application.yml` 无 context token；12.1-B §11.4 空令牌保持现状；Q3 未决 | 用户决策 Q3；选择 fail-closed 方案；更新客户端/配置/测试 |
| **B5** | 任务/快照在 Redis 投递前未提交 | 消费者可能读到未提交/不存在的任务；回滚产生孤儿消息；快照可能尚不可见 | `ReviewTaskService.java:26-41`；12.1-B §8.7 同样在事务内 publish | 改为 after-commit publish 或 outbox；增加并发/回滚测试 |
| **B6** | 重试“自愈补建快照”与“复用原快照”冲突 | 规则在重试时可能被重新解析，产生非原始快照；违反任务级不可变 | 12.1-B §8.7 第 727 行；§8.1 “重试读同一份” | 删除自愈补建或改为显式 backfill；明确 retry 只读；增加测试 |

### 4.2 P1：必须在 12.2 内解决

| ID | 问题 | 影响 | 证据 | 关闭条件 |
|---|---|---|---|---|
| **B7** | “截断”语义不一致，`BUDGET_EXCLUDED` 与 `LIMIT_EXCEEDED` 未统一 | 可能对规则文本做半截注入，违反“不得静默截断” | 12.1-B §6.5、§14.5、§16.4 | 定义“整条规则进入或完全不进入”的不变量；统一原因码；增加测试 |
| **B8** | 逐规则执行记录是 best-effort，`rules_checked` 契约未定稿 | 查询可能看不到逐规则状态；计数与明细可能不一致 | 12.1-B §16.5、§16.8、R13 | 明确字段/持久性/失败 fallback；增加完整性测试 |
| **B9** | `regex` 依赖未批准 | 12.6 无法确定是“正则 + 超时”还是“仅字面量” | 12.1-B §15.4、Q4 | 用户批准或拒绝；按结果调整 12.6 范围 |
| **B10** | 实际 DB 与 Entity/history SQL 的差异未知 | 不能假设 `review_task`/`review_report` 的真实类型、索引、字符集与仓库脚本一致 | 本轮无 DB 连接；仓库仅有 `review_history.sql` / `review_result_delivery.sql` | 采集五张表的 `SHOW CREATE TABLE` + `information_schema`，形成差异表 |
| **B11** | TEAM 的 API 拒绝规则未写出 | 可能写入 `scope=TEAM` 但解析时忽略，形成隐性行为 | 12.1-B §6.1/§6.6 说关闭；§13.3 仍接受 `scope`；§13.8 无 `invalid_scope` | 在 12.3 增加 `scope ∈ {GLOBAL, PROJECT}` 校验与测试 |
| **B12** | Java 未按快照二次核验 CUSTOM Finding | 若 Python 出错/被绕过，Java 会接受快照中不存在的 `rule_id` | 12.1-B §17.4 只做格式校验；§10.5 在 Python 归因 | 12.4/12.5 增加 Java 侧快照成员/版本校验（建议，不强制阻断设计） |
| **B13** | 12.1-A/12.1-B/12.0 报告未入库 | 审计链只存在于本地；PR/代码评审无法引用 | 12.0-C §7.4；本轮无法 `git status` | 通过单独 docs PR 入库；更新 `DEVELOPMENT_STATUS.md` |

### 4.3 非阻断但需记录

| 项目 | 状态 | 说明 |
|---|---|---|
| Phase 11 的 18 项 P3 | **18 项仍开放** | 12.0-C 明确未修复；不属于 12.1 验收范围，但会影响 12.2 的回归信心 |
| CI | **无** | 仓库无 `.github/workflows/`；12.0-B 为本地实测；12.2 仍无自动回归 |
| 真实 GitHub E2E | **未执行** | Phase 9 遗留；Publisher → History → Query 接缝 E2E 也未验证 |
| `phase11/dashboard` 分支 | **仍存在** | 本地/远程均 `57289fa`；用户未要求删除；按 AGENTS §30.1 可在验收后清理 |
| 文档状态 | **未提交/未跟踪** | `DEVELOPMENT_STATUS.md` 修改与多份 Phase 12 报告未入库；本轮未做 Git 写操作 |
| `review_task` 并发幂等 | **风险** | 据 Phase 10.1 实际库记录：无 `(owner, repo, pr_number, commit_sha)` 唯一键、无查询索引（仅 PK）；本轮未复核；`createTask` 为“先查再插”，并发重复 webhook 可能产生重复任务 |

---

## 5. Phase 12.2 前置条件核查

### 5.1 汇总表

| # | 前置条件 | 状态 | 证据 | 结论 |
|---|---|---|---|---|
| 1 | PR #9 已合入 `main` | ✅ PASS | GitHub API `merged=true`；compare `behind_by=0`；本地 `main=8d984fb` | 满足 |
| 2 | Phase 12.1-A 报告存在 | ❌ FAIL | 无 `Phase12_1_A_Investigation_Report.md` | 不满足 |
| 3 | Phase 12.1-B 已验收 | ❌ FAIL | 文件头 `DRAFT`；基线 `27e3a41`；Q1–Q12 未决 | 不满足 |
| 4 | `review_task` 真实 DDL 已取得 | ❌ FAIL | 仓库无 `CREATE TABLE review_task`；本轮无 DB 连接 | 不满足 |
| 5 | 实际 DB 与 Entity/history SQL 差异已澄清 | ⚠️ UNKNOWN | 仅有仓库脚本与历史记录；无本轮 `SHOW CREATE TABLE` | 未知 |
| 6 | PrContext 鉴权已决策 | ❌ FAIL/OPEN | 端点无鉴权；设计空令牌 fail-open；Q3 未决 | 不满足 |
| 7 | 快照/重试语义清晰 | 🟡 PARTIAL | 正常重试复用 taskId；但 §8.7 自愈补建冲突；并发幂等有风险 | 部分满足 |
| 8 | Repository 模型与迁移范围已确认 | 🟡 PARTIAL/OPEN | 设计选 A（最小 `repository` 表）；Q1 未确认；DDL 未执行 | 部分满足 |
| 9 | `regex` 依赖已批准/拒绝 | ⏳ PENDING | 12.1-B §15.4、Q4 | 待确认 |
| 10 | 文档/报告可追溯 | 🟡 PARTIAL | 12.0-C 报告未入库；12.1-B 未跟踪；本轮无法 `git status` | 部分满足 |

### 5.2 `review_task` DDL：为什么这是硬前置

**已知：**

- 全仓库 `*.sql` 只有 `review_history.sql` 与 `review_result_delivery.sql`；
- 没有任何 `CREATE TABLE review_task`；
- 没有 Flyway / Liquibase，`pom.xml` 无迁移依赖；
- `PROJECT_DESIGN.md:885-900` 只列出字段名：`id`、`owner`、`repo`、`pr_number`、`commit_sha`、`status`、`retry_count`、`error_message`、`created_at`、`updated_at`，并明确“字段以 `ReviewTask` Entity 为准”；
- `review_result_delivery.sql:3-4` 的注释承认 `review_task` 是手工创建的表。

**为什么不能从 Entity 推断：**

Entity 只表达 JPA 映射意图，不包含：

- 实际列类型（例如 `VARCHAR(255)` 还是 `TEXT`、`DATETIME` 还是 `DATETIME(6)`）；
- 字符集/排序规则（影响 `owner`/`repo` 大小写与唯一性）；
- 索引与唯一键（影响幂等与查询计划）；
- 默认值、`NULL`/`NOT NULL`、自增策略；
- 实际约束名、存储引擎、行格式。

**历史记录中的线索（不能替代 DDL）：**

`DEVELOPMENT_STATUS.md:2140`（Phase 10.1 调查记录）写：

> 现库事实：`review_task` 无 `(owner, repo, pr_number, commit_sha)` 唯一键、无查询索引（仅 PK）；治理项在 10.1 评估（新增索引 / 可选唯一键，需批准）。

这条记录很有价值，但：

- 它是 2026-10-13 的历史实测，不是本轮复测；
- 它只说明“唯一键/索引”两个点，没有完整列定义、字符集、默认值；
- 不能据此写 `ALTER` 或假设生产库与测试库一致。

**结论：必须从运行库采集完整 DDL，形成 `Phase12_2_DB_Baseline.md`（建议路径），再评审 12.2 的 DDL。**

### 5.3 实际 DB 与 Entity/history SQL 的差异：目前只能确认“仓库级差异”，不能确认“生产库差异”

本轮无法连接数据库，因此不能声称“实际 DB 与 Entity 有 X 处不同”。可以确认的仓库级观察：

1. `review_history.sql:18` 的 `review_report.publish_status` 是 `VARCHAR(20) NOT NULL`；
2. `ReviewReport.java:50-52` 用 `@Enumerated(EnumType.STRING)` 映射到 `VARCHAR(20)`，正常读写兼容；
3. `ReviewHistoryMySqlMappingIT.java:102-103` 明确断言真实 MySQL 列类型为 `varchar(20)`；
4. `ReviewStatisticsMySqlIT.java:99-105` 注释说明：Hibernate `create-drop` 会生成 MySQL `enum` 列，而 Phase 10 批准的 DDL 是 `VARCHAR(20)`，所以测试主动 `MODIFY publish_status VARCHAR(20)` 以模拟真实存储。

这说明“测试自动生成的 schema”和“手工 DDL”可能存在类型差异，但**不等于生产库与 Entity 有差异**。生产库到底如何，必须用 `SHOW CREATE TABLE` 回答。

**12.2 应采集的最小集合：**

```sql
SHOW CREATE TABLE review_task;
SHOW CREATE TABLE review_report;
SHOW CREATE TABLE review_finding;
SHOW CREATE TABLE review_comment;
SHOW CREATE TABLE review_result_delivery;

SHOW INDEX FROM review_task;
SHOW INDEX FROM review_report;
SHOW INDEX FROM review_finding;
SHOW INDEX FROM review_comment;
SHOW INDEX FROM review_result_delivery;

SELECT TABLE_NAME, COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, COLUMN_DEFAULT,
       CHARACTER_SET_NAME, COLLATION_NAME, EXTRA
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME IN ('review_task','review_report','review_finding','review_comment','review_result_delivery')
ORDER BY TABLE_NAME, ORDINAL_POSITION;

SELECT @@version, @@character_set_database, @@collation_database;
```

采集后与以下三者对比：

- JPA Entity 映射；
- `review_history.sql` / `review_result_delivery.sql`；
- 12.1-B 的 DDL 草案（`rule_snapshot`、`review_rule_execution` 等）。

**不要做的事：**

- 不要用 Entity 反推 DDL 后直接写 `ALTER`；
- 不要假设 `utf8mb4_0900_ai_ci`；设计 §7.4 明确依赖“DB 大小写不敏感排序规则”，必须先验证实际 collation；
- 不要在未备份的开发库上直接执行 12.1-B 草案。

### 5.4 PrContext 鉴权：必须二选一，不能留空

设计要求“PrContext 内部鉴权，失败时拒绝 rules 内容”。当前有三个可选方案：

| 方案 | 做法 | 优点 | 缺点 | 与要求 #8 的关系 |
|---|---|---|---|---|
| **A（推荐）** | `REVIEW_CONTEXT_INTERNAL_TOKEN` 强制；未配置则启动失败/拒绝所有请求；Python 发送 `X-Internal-Token` | 最简单、fail-closed、与 `result`/`history` 一致 | 改变本地联调方式，必须配置令牌 | 完全满足 |
| **B** | 旧上下文可匿名读取，但 `rules` 仅在鉴权通过时返回；失败 401/403 且不带 `rules` | 兼容旧联调；规则内容不泄露 | 源码仍匿名可读；实现分支更多 | 满足“失败拒绝 rules” |
| **C** | 保持无鉴权，把规则视为非敏感 | 零改动 | 源码 + 内部规范泄露；任意人可按 taskId 拉取 | 不满足 |

**建议：A 或 B；不接受 C。** 若选 A，需要在 12.2 同步更新：

- `application.yml` 增加 `review.context.internal-token: ${REVIEW_CONTEXT_INTERNAL_TOKEN:}`；
- `.env.example` / `agent/.env.example` 增加占位；
- `PrContextController` 增加令牌校验（复用 `InternalTokenMatcher`）；
- `PrContextClient` 增加 `X-Internal-Token`；
- 测试覆盖：无令牌、错令牌、空配置、正确令牌、响应是否含 `rules`。

**未决策前，不得向 PrContext 响应加入 `rules` 字段。** 这是硬边界。

### 5.5 快照/重试：需要把“自愈”改成“只读或显式 backfill”

当前重试链路的事实：

```text
Worker 失败
  → Java report_failure()
  → retryCount < max
  → Redis re-enqueue 同一条 TaskMessage
  → Worker 重新 POST /api/reviews（同一 task_id）
  → ReviewService 重新 fetch PrContext（同一 task_id）
```

`consumer.py:85-101` 的 `_re_enqueue(message)` 使用原 `message`，没有重新创建 task；`ReviewTaskService.createTask` 在 webhook 重复投递时才走“existing”分支。因此：

- **正常重试**不会重新解析规则；只要快照存在，就会复用；
- **风险点**是 §8.7 的“缺快照补建”：它会在 retry/幂等分支重新解析当前规则；
- **另一个风险点**是并发重复 webhook：由于 `review_task` 可能没有唯一键，两个请求可能各自创建 task，各自生成快照。

**建议的最终语义（供 12.2 设计修订确认）：**

```text
1. 快照只在 createTask 的原始事务中生成；
2. retry / PrContext / 结果回传路径只按 task_id 读快照，不调用 RuleResolutionService；
3. 快照缺失 → UNAVAILABLE + DEGRADED + reason=SNAPSHOT_MISSING，不补建；
4. 如确需补建历史任务，使用独立、显式、可审计的 backfill 作业，不进入 retry 链路；
5. 并发重复 webhook：要么加 review_task 唯一键（需 DDL 变更 + 批准），要么在应用层用数据库锁/幂等表去重。
```

### 5.6 Repository 模型与迁移范围

设计选择 **A：最小 `repository` 表**，范围严格限制：

- 只新增 `repository` 一张表；
- **不修改 `review_task`**（不加 `repository_id`，不做外键）；
- 不做历史回填；
- 不引入 GitHub Installation 关联；
- 不建物理外键，沿用项目“逻辑关联”约定（§7.5、§12.6）；
- 解析时依赖 DB 大小写不敏感排序规则（§7.4）。

需要用户确认/补充的点：

1. **Q1 未确认**：是否在 12.2 引入最小 `repository` 表？设计推荐“是”，但没有用户答复。
2. **实际 collation 未验证**：§7.4 假设 `utf8mb4_0900_ai_ci` 大小写不敏感；若实际库不是，`Owner/Repo` 与 `owner/repo` 可能生成两行。必须在 12.2 基线中查 `@@collation_database`。
3. **迁移脚本范围未评审**：`custom_rules.sql`（新增表）与 `custom_rules_alter.sql`（扩展 `review_finding`、`review_report`、`review_result_delivery`）仍是草案，未执行、未评审、未在测试库验证。
4. **部署顺序未演练**：§12.9 要求“先建表、再部署 Java（`REVIEW_RULES_ENABLED=false`）、再部署 Python、再开开关”；需要一次测试库演练，确认缺表/半迁移时的行为。
5. **回滚策略未定义**：新增表可保留；`ALTER` 加列的回滚、旧代码兼容、双写/读写顺序需要明确。

**结论：Repository 方案方向合理，但仍是“设计建议 + 未确认 + 未执行”，不能算 12.2 前置已满足。**

### 5.7 文档与可追溯性

| 文档 | 状态 | 影响 |
|---|---|---|
| `Phase12_1_A_Investigation_Report.md` | 不存在 | 12.1-B 的现状核验缺少一手材料 |
| `Phase12_1_B_Custom_Rules_Architecture_Design.md` | 未跟踪、DRAFT | 不能作为正式设计输入 |
| `Phase12_0_A/B/C` 报告 | 未跟踪（12.0-C §7.4） | 合并证据只在本地，PR/评审无法引用 |
| `DEVELOPMENT_STATUS.md` | 已修改未提交（12.0-C §7.4） | 状态文档与仓库不一致 |
| 本报告 | 新增未跟踪 | 等待用户验收 |

按 AGENTS.md §30.1，文档变更也应走分支 + PR；本轮不执行 Git 写操作，因此只记录，不提交。

---

## 6. 建议的 Phase 12.2 实施顺序

> 以下只是建议顺序，本轮不执行。原则：**先冻结基线，再改设计，再写 DDL，再写代码，最后才执行数据库变更。**

### Step 0：用户决策包（开工前）

必须由用户明确答复的最小集合：

| 问题 | 需要的答复 | 影响 |
|---|---|---|
| Q1 | 是否引入最小 `repository` 表 | 12.2 范围 |
| Q2 | 是否采用 PrContext 下发快照 | 契约变更面 |
| Q3 | PrContext 是否强制内部令牌（A/B/C） | 安全边界；阻断 #8 |
| Q4 | 是否批准 `regex` 依赖 | 12.6 范围 |
| Q5 | CUSTOM severity 是否以规则为准 | 归因语义 |
| Q6 | 规则失败是否统一 DEGRADED | 状态语义 |
| Q7 | 是否为零规则任务创建快照 | 审计与存储 |
| Q9 | 是否补交 12.1-A 报告 | 可追溯性；阻断 B1 |
| Q12 | 是否补 `review_task` DDL 基线 | 阻断 B3 |

Q8/Q10/Q11 可在 12.3/12.8 前答复，但 Q1–Q4、Q7、Q9、Q12 建议在 12.2 开工前定稿。

### Step 1：数据库基线（只读，不改）

**交付物：** `docs/reports/Phase12_2_DB_Baseline.md`（建议路径）。

内容：

1. 运行库版本、字符集、排序规则；
2. `review_task` / `review_report` / `review_finding` / `review_comment` / `review_result_delivery` 的 `SHOW CREATE TABLE`；
3. 所有索引、唯一键、外键（预期无物理外键）；
4. 与 Entity / `review_history.sql` / `review_result_delivery.sql` 的逐列差异表；
5. 明确标记 `UNKNOWN` 的项，不猜测。

**退出标准：** 五张表的 DDL 与差异表齐全；`review_task` 是否有唯一键/索引有确定答案；不执行任何 DDL。

### Step 2：修订并重新验收 12.1-B

**交付物：** `Phase12_1_B_Custom_Rules_Architecture_Design.md` 更新版（状态 `ACCEPTED`）。

必须修订：

1. 基线改为 `main @ 8d984fb`；删除/更新“PR #9 尚未合并、12.2 不得开始”的旧结论；
2. §8.7 删除“缺快照补建（自愈）”，改为“retry 只读；缺失 → UNAVAILABLE；backfill 独立”；
3. §8.7/§9.3 明确 after-commit publish 或 outbox，不能只在事务内调整语句顺序；
4. §6.5/§14.5 统一“整条规则丢弃 + `LIMIT_EXCEEDED`”，禁止字符级截断；
5. §11.4 按 Q3 的结果写成唯一方案，删除 fail-open 分支；
6. §13.3 增加 `scope ∈ {GLOBAL, PROJECT}` 的拒绝规则与错误码；
7. §16.5/§16.8 明确 `rules_checked` 契约、执行记录持久性、失败 fallback；
8. §17.4 决定是否增加 Java 侧快照成员校验；
9. 逐项关闭 Q1–Q12，记录用户答复；
10. 补交 12.1-A 报告或在 12.1-B 中附“12.1-A 摘要 + 差异”，并明确其不是 12.1-A 的替代品。

**退出标准：** 13 项审查要求全部满足或有明确豁免；文件状态 `ACCEPTED`；用户确认。

### Step 3：PrContext 鉴权（安全前置）

按 Q3 选择实现：

- A：强制令牌，fail-closed；
- B：匿名可读旧上下文，但 `rules` 仅鉴权后返回。

**交付物：**

- `application.yml` + `.env.example` + `agent/.env.example`；
- `PrContextController` 令牌校验；
- `PrContextClient` 请求头；
- 401/403 测试、无 `rules` 泄漏测试、空配置测试。

**退出标准：** 未鉴权请求无法获得 `rules`；测试覆盖全部失败路径；不改变旧上下文在已配置令牌环境下的正常行为。

### Step 4：DDL 草案评审（不执行）

**交付物：**

- `db/custom_rules.sql`（新增 `repository`、`rule_definition`、`rule_set`、`rule_set_item`、`rule_repository_binding`、`rule_snapshot`、`rule_snapshot_item`、`review_rule_execution`）；
- `db/custom_rules_alter.sql`（`review_finding`、`review_report`、`review_result_delivery` 扩展）；
- 回滚/重跑说明（`IF NOT EXISTS`、可重复 ALTER 的人工确认）。

**评审重点：**

- 字符集/排序规则与基线一致；
- 唯一键/索引与查询场景匹配；
- 不建物理外键；
- 不修改 `review_task`；
- 旧行可读（新增列可空/有默认值）；
- `review_report` 的 Phase 10 409 完整性校验不受影响；
- 不把 `payload_json` 当唯一真相（与 `rule_snapshot_item` 双存储一致）。

**退出标准：** DBA/用户评审通过；在测试库执行成功；重复执行不报错（或明确记录不可重复项）；不触碰生产库。

### Step 5：Repository 实体与 Resolver

**交付物：**

- `TrackedRepository`（表名 `repository`）、Repository、`RepositoryResolver`；
- find-or-create + 唯一键冲突重读；
- 大小写不敏感行为按实际 collation 测试；
- 不修改 `review_task`、不加物理外键；
- 12.2 默认 `REVIEW_RULES_ENABLED=false`。

**退出标准：** 单元测试 + MySQL IT 通过；并发 find-or-create 不产生重复行；旧数据无影响。

### Step 6：测试库执行 DDL + IT

**顺序：**

1. 备份测试库；
2. 执行 `custom_rules.sql`；
3. 执行 `custom_rules_alter.sql`；
4. 验证旧行可读、索引存在、唯一键生效；
5. 运行 Testcontainers / 测试库 IT；
6. 记录实际 DDL 与执行日志到 `docs/reports/`。

**退出标准：** 所有 IT 通过；没有“测试用 Hibernate schema”与“手工 DDL”的差异；部署顺序演练通过。

### Step 7：12.2 退出闸门

只有同时满足以下条件，才进入 12.3（规则目录与解析）：

```text
[ ] 12.1-A 报告已入库
[ ] 12.1-B 已标记 ACCEPTED，基线 8d984fb
[ ] 13 项审查要求全部满足或有书面豁免
[ ] review_task 真实 DDL 已记录
[ ] 实际 DB 与 Entity/history SQL 差异已澄清
[ ] PrContext 鉴权已决策并实现/测试
[ ] 任务/快照 after-commit 投递已实现/测试
[ ] 重试只读快照、缺失不补建已实现/测试
[ ] 超限整条丢弃 + LIMIT_EXCEEDED 已定稿/测试
[ ] repository 表 + resolver 已通过 IT
[ ] DDL 在测试库执行成功，生产未执行
[ ] 无规则行为黄金测试仍通过
```

---

## 7. 最终结论

### 7.1 判定

> **BLOCKED。**

### 7.2 判定理由

1. **Phase 12.1-A 未完成。** 没有正式报告，只有 12.1-B 内的二手引用；设计链路缺少一手调查材料。
2. **Phase 12.1-B 未验收。** 文件仍是 `DRAFT`，基线停留在 PR #9 合并前，Q1–Q12 未决；13 项要求中 2 项不满足、3 项部分满足、1 项待确认。
3. **真实数据库基线缺失。** `review_task` 没有可执行 DDL；实际类型、索引、唯一键、字符集均未知；任何 12.2 的 ALTER 都无法完整评审。
4. **PrContext 鉴权未决策。** 当前端点无鉴权，设计中的空令牌路径仍 fail-open；加入 `rules` 会扩大暴露面。
5. **事务/重试语义未定稿。** 任务/快照在 Redis 投递前未提交；重试“自愈补建快照”与“复用原快照”冲突。
6. **PATTERN 依赖未批准。** `regex` 是否引入未决，12.6 的范围无法确定。

### 7.3 什么情况下可以改为 PASS WITH WARNINGS

至少满足：

- 12.1-A 报告已补交并入库；
- 12.1-B 更新基线并标记 `ACCEPTED`；
- 13 项要求全部满足，或对剩余项有用户书面豁免；
- `review_task` 真实 DDL 已记录，实际 DB 差异已澄清；
- PrContext 鉴权已决策（A 或 B），并写入设计；
- 任务/快照 after-commit 投递、重试只读快照、整条规则丢弃语义已定稿；
- 剩余仅为非阻断技术债（如 18 项 P3、无 CI、真实 GitHub E2E 未执行）。

### 7.4 什么情况下可以改为 PASS

在 7.3 基础上，再满足：

- DDL 在测试库执行成功并通过 IT；
- `repository` 表 + resolver 已实现并通过并发测试；
- 无规则行为黄金字符串测试实际通过；
- 12.2 退出闸门全部打勾。

### 7.5 本轮没有做什么

- 没有修改任何业务代码、测试、配置、SQL、数据库；
- 没有执行 DDL；
- 没有 `git add` / `commit` / `push` / `merge`；
- 没有切换或删除分支；
- 没有开始 Phase 12.2；
- 没有重跑 Phase 12.0 测试；
- 没有修复任何 P3；
- 没有创建/修改 PR、评论、Review。

---

## 8. 合规声明与环境限制

### 8.1 合规声明

- 本轮是**只读审计 + 报告**，唯一新增文件是本报告。
- 未修改业务代码、测试、配置、数据库结构或数据。
- 未执行 `git add` / `git commit` / `git push` / `git merge` / `git reset` / `git clean`。
- 未切换分支，未删除 `phase11/dashboard`。
- 未开始 Phase 12.2，未实现 Custom Rules。
- 未重跑 Phase 12.0 测试；历史测试数字只作为引用，不作为本轮新证据。
- GitHub 操作均为只读 GET。

### 8.2 环境限制

1. **`shell` 工具不可用**：启动 `pwsh.exe` 失败（`OS Error -1073283067`），因此无法执行 `git status`、`mvn test`、`pytest`、MySQL 客户端或 `gh` 命令。
2. **无数据库连接**：本轮没有执行 `SHOW CREATE TABLE`，所以 `review_task` 实际 DDL 仍为 `UNKNOWN`。
3. **Git 工作区状态**：只能依据 `.git` 元数据与 12.0-C 报告；不能声称当前精确的未跟踪/修改文件列表。
4. **`phase11/dashboard`**：本地/远程 ref 仍为 `57289fa`；本轮未删除、未切换。

---

## 9. 证据索引

### 9.1 设计与状态文档

| 文件 | 关键位置 | 证明 |
|---|---|---|
| `docs/reports/Phase12_1_B_Custom_Rules_Architecture_Design.md` | 第 4–8 行 | 文件状态 `DRAFT`，未验收 |
| 同上 | 第 14–39 行 | 基线为 PR #9 OPEN、`main=27e3a41` |
| 同上 | 第 41–53 行 | 12.1-A 报告缺失（W-1） |
| 同上 | 第 93–116 行 | 现状核验 20 条 |
| 同上 | 第 118–127 行 | F1–F6 修正 |
| 同上 | 第 394–431 行 | 优先级与解析算法 |
| 同上 | 第 460–474 行 | 上限与“截断”表述 |
| 同上 | 第 573–733 行 | 快照设计与 §8.7 事务/自愈 |
| 同上 | 第 1039–1053 行 | PrContext 鉴权与空令牌 fail-open |
| 同上 | 第 1291–1307 行 | 既有表扩展 |
| 同上 | 第 1577–1592 行 | Prompt 预算与 `BUDGET_EXCLUDED` |
| 同上 | 第 1696–1708 行 | `regex` 依赖需批准 |
| 同上 | 第 1752–1841 行 | 执行记录与 best-effort |
| 同上 | 第 1877–1889 行 | Java 对 CUSTOM 的格式校验 |
| 同上 | 第 2180–2193 行 | 12.5 PROMPT / 12.6 PATTERN |
| 同上 | 第 2341–2356 行 | Q1–Q12 待确认 |
| `docs/DEVELOPMENT_STATUS.md` | 第 22–30 行 | Phase 11 已合并、Phase 12 未开始 |
| 同上 | 第 1908 行 | 12.2 开工前仍需补 12.1-A / DDL / 鉴权 / 12.1-B 验收 |
| 同上 | 第 2140 行 | Phase 10.1 实际库记录：`review_task` 无唯一键/查询索引（仅 PK） |
| `docs/PROJECT_DESIGN.md` | 第 877–900 行 | `review_task` 字段以 Entity 为准，无 DDL |
| `docs/reports/Phase12_0_A_Pre_Merge_Audit_Report.md` | 第 461–478 行 | `review_task` 无 DDL |
| 同上 | 第 480–496 行 | PrContext 无鉴权且返回源码 |
| 同上 | 第 526–537 行 | 12.1-A 缺失、12.1-B 未跟踪/DRAFT |
| `docs/reports/Phase12_0_C_Merge_Report.md` | 第 160–191 行 | PR #9 合并结果 |
| 同上 | 第 237–272 行 | 本地 `main` 同步、分支保留 |
| 同上 | 第 308–326 行 | 文档未提交/未跟踪状态 |
| `docs/reports/Phase12_0_C_Pre_Merge_Report.md` | 第 498–504 行 | 12.2 开工前的 5 项前置 |

### 9.2 代码与 SQL

| 文件 | 关键位置 | 证明 |
|---|---|---|
| `backend/.../task/ReviewTaskService.java` | 26–41 | `@Transactional` 内 publish |
| `backend/.../controller/PrContextController.java` | 26–30 | PrContext 无鉴权 |
| `backend/.../prcontext/PrContextResponse.java` | 5–15 | 当前无 `rules` 字段 |
| `backend/.../security/InternalTokenMatcher.java` | 10–23 | 空 expected token fail-closed |
| `backend/.../task/ReviewResultRequest.java` | 19–23 | 只有 3 字段，`report` 丢弃 |
| `backend/.../task/ReviewResultService.java` | 76–80 | 只接受 `COMPLETED` / `DEGRADED` |
| `backend/.../task/ReviewTask.java` | 16–50 | Entity 映射（不是 DDL） |
| `backend/.../resources/application.yml` | 29–42 | 只有 result/history token，无 context token |
| `backend/.../resources/db/review_history.sql` | 13–48 | `review_report` / `review_finding` 定义；无 `rule_source/version` |
| `backend/.../resources/db/review_result_delivery.sql` | 26–38 | 无 `rule_execution_json` |
| `agent/app/worker/consumer.py` | 85–101 | 重试重入队同一条 message |
| `agent/app/worker/java_client.py` | 55–76 | 结果只发 3 字段，`report` 不发 |
| `agent/app/context/pr_context_client.py` | 41–45 | GET 不带认证头 |
| `backend/.../test/.../ReviewStatisticsMySqlIT.java` | 99–105 | Hibernate create-drop 与手工 DDL 的 `publish_status` 类型差异（测试级） |
| `backend/.../test/.../ReviewHistoryMySqlMappingIT.java` | 101–103 | 真实 MySQL 断言 `varchar(20)` |

### 9.3 Git 元数据

| 文件 | 值 |
|---|---|
| `.git/HEAD` | `ref: refs/heads/main` |
| `.git/refs/heads/main` | `8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2` |
| `.git/refs/remotes/origin/main` | `8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2` |
| `.git/refs/heads/phase11/dashboard` | `57289fa341121403af8b322444be81e80d388db8` |
| `.git/refs/remotes/origin/phase11/dashboard` | `57289fa341121403af8b322444be81e80d388db8` |
| `.git/logs/HEAD` 最后一条 | `27e3a41 -> 8d984fb merge origin/main: Fast-forward` |

### 9.4 GitHub 只读 API

| 端点 | 关键结果 |
|---|---|
| `GET /repos/zhangyu1108l/CodeSentinel/pulls/9` | `state=closed`、`merged=true`、`merged_at=2026-11-16T12:01:29Z`、`merge_commit_sha=8d984fb...` |
| `GET /repos/zhangyu1108l/CodeSentinel/compare/57289fa...main` | `status=ahead`、`ahead_by=1`、`behind_by=0` |

---

## 附录 A：判定口径

| 判定 | 含义 |
|---|---|
| **PASS** | 交付物齐全；13 项要求全部满足；前置条件全部满足；可以进入下一阶段 |
| **PASS WITH WARNINGS** | 交付物齐全；核心要求满足；剩余为非阻断技术债或已书面豁免的风险 |
| **BLOCKED** | 存在至少一项硬阻断：交付物缺失、关键要求不满足、前置基线缺失、安全决策未做出 |

本报告判定为 **BLOCKED**，因为同时存在 B1–B6 六项硬阻断。

---

## 附录 B：12.1-B 的 Q1–Q12 状态

| # | 问题 | 当前状态 | 是否阻断 12.2 |
|---|---|---|---|
| Q1 | 是否引入最小 `repository` 表 | 设计推荐“是”，用户未确认 | 是（范围） |
| Q2 | 是否采用 PrContext 下发快照 | 设计推荐“是”，用户未确认 | 是（契约） |
| Q3 | PrContext 是否新增内部令牌 | 设计推荐 fail-closed，用户未确认 | **是（安全）** |
| Q4 | 是否批准 `regex` 依赖 | 未批准 | 否（阻断 12.6） |
| Q5 | CUSTOM severity 是否以规则为准 | 设计推荐“是”，用户未确认 | 是（归因） |
| Q6 | 规则失败是否统一 DEGRADED | 设计推荐“是”，用户未确认 | 是（状态） |
| Q7 | 是否创建 0 条规则的任务快照 | 设计推荐“是”，用户未确认 | 否（审计） |
| Q8 | 规则集编辑是否立即生效 | 设计推荐“是”，用户未确认 | 否（管理体验） |
| Q9 | 是否补交 12.1-A 报告 | 未补交 | **是（可追溯）** |
| Q10 | 12.8 是否包含只读规则页 | 可选 | 否 |
| Q11 | 是否接受服务级令牌边界 | 设计推荐“是”，用户未确认 | 是（安全） |
| Q12 | 是否补 `review_task` DDL 基线 | 未补 | **是（数据库）** |

---

## 附录 C：本轮未验证 / 不可声称的事项

以下事项本轮**没有**验证，报告中不得表述为“已通过”：

- `review_task` 的真实 DDL、索引、唯一键、字符集、排序规则；
- 实际数据库与 Entity / `review_history.sql` 的逐列差异；
- Phase 12.2 的 DDL 是否可在测试库执行；
- `regex` 依赖是否获批、是否与 Python 3.12 兼容；
- PrContext 鉴权实现是否可用；
- after-commit publish / outbox 是否已实现；
- 重试“只读快照”是否已实现；
- 13 项要求对应的代码/测试是否已落地（本轮只评审设计）；
- Phase 12.0 测试是否仍全绿（未重跑）；
- 真实 GitHub E2E、Publisher → History → Query 接缝 E2E；
- 18 项 P3 是否修复（未修复）；
- `phase11/dashboard` 是否应删除（未删除）；
- 当前精确的 `git status`（shell 不可用）。

---

**报告结束。**

> 本报告只提供 Phase 12.1 的收尾验收结论与 Phase 12.2 前置条件分析，不构成代码实现、数据库变更、Git 操作或 Phase 12.2 开工许可。
> 最终是否进入 Phase 12.2，由用户根据本报告与自身决策确定。
