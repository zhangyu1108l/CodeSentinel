# Phase 12.4-B/C 契约修订报告（REV 3.2 DRAFT）

> 项目：CodeSentinel（代码哨兵）
> 阶段：Phase 12.4-B/C — Custom Rules 执行结果契约修订
> 报告状态：**DRAFT，待人工 / ChatGPT 评审**
> 日期：2026-12-03
> 基线分支：`feature/phase12-4-python-snapshot-ingestion`
> 基线 HEAD：`8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2`
> 本轮性质：**仅文档修订，不实现 B/C，不执行 DDL，不修改代码/测试/SQL/配置/fixture**

> **历史说明：** 本文档是 Phase 12.4-B/C 的历史合同修订文档，文中出现的步骤编号
> （如“3a”）仅用于追溯当时的决策过程，不构成当前执行依据。当前迁移执行步骤以
> REV 3.2 设计文档 `Phase12_1_B_Custom_Rules_Architecture_Design.md` §12.9 的
> 0–7 步及 5.1–5.6 子步骤为准。

---

## 1. 变更文件

| 类型 | 文件 | 说明 |
|---|---|---|
| 修改 | `docs/reports/Phase12_1_B_Custom_Rules_Architecture_Design.md` | REV 3.1 → REV 3.2 DRAFT；保留 REV 3.1 与附录 D/E 历史记录；新增附录 F |
| 新增 | `docs/reports/Phase12_4_BC_Contract_Amendment.md` | 本报告 |

**本任务实际只做了以上两项文档操作。**

补充事实（与预检摘要不同，以 Git 实测为准）：

- `docs/reports/Phase12_1_B_Custom_Rules_Architecture_Design.md` 在本任务开始前就是 **untracked**（`git ls-files` 查不到），属于既有 Phase 12 报告集；
- 因此本任务没有新增 tracked 修改；对本文件的编辑不会出现在 `git diff` 中，只表现为既有 untracked 文件内容变化；
- 任务开始时的工作区基线为 **31 modified / 46 untracked / 0 deleted / 0 renamed**；新增本报告后实测为 **31 modified / 47 untracked / 0 deleted / 0 renamed**。

---

## 2. 新设计版本

| 项 | 值 |
|---|---|
| 原版本 | REV 3.1 ACCEPTED（2026-11-17 用户验收） |
| 新版本 | **REV 3.2 DRAFT** |
| 修订日期 | 2026-12-03 |
| 修订范围 | Phase 12.4-B/C 执行结果契约、状态语义、快照校验、任务开关冻结、Finding 归属、共享 fixture |
| 生效条件 | 待人工 / ChatGPT 评审；评审通过前不得据此宣称 B/C 已实现 |
| 历史保留 | REV 3.1 正文、附录 D（REV 2）、附录 E（REV 3）、Q1–Q12 结论全部保留 |
| 变更标记 | 正文使用 `[REV 3.2]`；汇总见设计文档 §0.4、§23.4、附录 F |

REV 3.2 **不撤销** Q8 `IMMEDIATE_ACTIVATION` 与 Q10 `OUT_OF_SCOPE`，也不改变 Phase 12 的 PROMPT-only 边界。

---

## 3. 契约决策与依据（D1–D8）

### D1：SHADOWED 语义

| 项 | 内容 |
|---|---|
| 原决策 | §10.2 禁止 `items` 与 `excluded` 任意 `rule_key` 重叠；`RuleExecutionService` 的 coverage 校验又要求 winner 必须有 record，导致 winner + SHADOWED 同 key 时死锁 |
| 新决策 | winner 在 `items` 中只出现一次；`SHADOWED` 是唯一允许与 winner 共享 `rule_key` 的排除项；`SHADOWED` 不产生 execution record；保留自身 `rule_version` 与 `reason`；重复 `(rule_key, rule_version, SHADOWED)` 拒绝；两个 winner 同 key 拒绝；非 SHADOWED 排除项不得与 included winner 重叠 |
| 依据 | winner 必须可执行且有记录；SHADOWED 只用于审计“该定义被更高优先级遮蔽”，不应被当成执行项；死锁是实际预检发现的问题 |
| Java 影响 | C1 修改 `RuleExecutionService` 的 excluded 唯一性/覆盖校验；`RuleResolutionService` 对相同 SHADOWED 元组去重 |
| Python 影响 | B1 在结果 DTO 中保留 excluded；不产生 SHADOWED record |
| DB 影响 | 无；`rule_snapshot.exclusions_json` 结构不变 |
| 测试影响 | 新增 winner+SHADOWED、重复 SHADOWED、双 winner、非 SHADOWED 重叠案例 |
| Phase 12.5 影响 | 执行器只为 `items` 生成 records；SHADOWED 只随结果回显 |

### D2：状态映射

| 项 | 内容 |
|---|---|
| 原决策 | 有 FAILED 或预算排除 → `PARTIAL`，其余 → `COMPLETE`；`INVALID_SNAPSHOT` 语义分散；DEGRADED 快照与 COMPLETE 的关系不明确 |
| 新决策 | READY + 全部成功 → `COMPLETE`；READY + FAILED/BUDGET_EXCLUDED → `PARTIAL`；READY + 仅 SKIPPED → COMPLETE 或 PARTIAL 均允许；DEGRADED + 全部成功 → `COMPLETE`，但 review 必须 `DEGRADED`；DEGRADED + FAILED/BUDGET/PARTIAL → `PARTIAL`；UNAVAILABLE → `rule_execution.status=UNAVAILABLE`、records 为空、review `DEGRADED`；创建时关闭且无快照 → `NOT_APPLICABLE`、records 为空 |
| 依据 | 执行状态必须同时表达“快照是否可信”和“规则是否全部执行”；DEGRADED 是解析阶段事实，不能因执行全成功而消失；UNAVAILABLE 是输入问题，不是执行失败 |
| Java 影响 | C2 在结果接收强制合法组合；review 状态与执行状态一致性校验 |
| Python 影响 | B1/B2 定义 `RuleExecutionTaskStatus` 与组合校验；构建器不得从空 records 推断 COMPLETE |
| DB 影响 | `review_report.rule_execution_status` 只存 4 值；`UNAVAILABLE` 不写入 `rule_snapshot.status` |
| 测试影响 | 新增 15 类共享 fixture 中的状态组合案例 |
| Phase 12.5 影响 | 真实执行结果必须按此映射提交；不得把未执行规则报为 COMPLETE |

### D3：excluded 回显

| 项 | 内容 |
|---|---|
| 原决策 | 未定义结果路径的 excluded 比较语义；存在 Python 翻译/重算或顺序导致误判的风险 |
| 新决策 | 快照存在时必须回显 excluded；按 `(rule_key, rule_version, reason)` 做语义集合比较；顺序无关；重复项拒绝；`source_rule_set_id` 只要求非空、不参与相等判断；不翻译、不重算；UNAVAILABLE 但快照存在时仍回显；快照缺失时为空；允许稳定排序。安全例外：`task_mismatch` / `repository_mismatch` 不跨任务/跨仓回显，excluded 置空 |
| 依据 | excluded 是 Java 解析阶段的产物，Python 只应原样传递；`source_rule_set_id` 是实现细节，不应成为跨语言契约的相等键；顺序不应导致 409 |
| Java 影响 | C2 语义比较 `rule_execution_json`；不得直接字符串比较 |
| Python 影响 | B2 稳定排序并原样回显；B1 校验重复 |
| DB 影响 | 无；`review_result_delivery.rule_execution_json` 继续保存原始回显 |
| 测试影响 | excluded 乱序、重复、缺项、额外项案例 |
| Phase 12.5 影响 | 结果提交必须带 excluded；不得在 Python 侧重新判定预算 |

### D4：任务创建时规则开关冻结

| 项 | 内容 |
|---|---|
| 原决策 | `PrContextService` 读取当前全局 `review.rules.enabled`；任务创建后关闭全局开关会让已有快照被静默隐藏 |
| 新决策 | 新增任务级不可变 `review_task.rules_enabled_at_creation`；创建任务时与 task + snapshot + outbox 同一事务写入；有快照始终返回冻结快照，不受后续全局开关影响；全局开关只影响新任务；紧急停止使用独立 kill switch，不得复用全局启用开关 |
| 依据 | 快照的意义是冻结任务输入；运维开关不应改变已创建任务的规则语义；同时必须保留“创建时规则关闭”的合法空规则路径 |
| Java 影响 | C3 修改 `ReviewTaskService` 写入与 `PrContextService` 读取；`rulesEnabled` 语义改为任务级 |
| Python 影响 | PrContext DTO 的 `rules_enabled` 语义同步；不重新解析 |
| DB 影响 | 新增 `TINYINT(1) NOT NULL DEFAULT 0`；历史已有快照行回填为 1；无索引；DDL 需单独批准 |
| 测试影响 | 开关切换矩阵、历史回填、快照优先案例 |
| Phase 12.5 影响 | 12.5 不改变全局开关语义；真实执行仍读取冻结快照 |

### D5：结果路径快照重校验

| 项 | 内容 |
|---|---|
| 原决策 | 结果接收只做字段校验；快照存在性/hash/状态校验只在 PrContext 路径 |
| 新决策 | 结果接收必须重新读取**同一份冻结快照**，校验存在性、status、`snapshot_id`、hash、items/excluded 不变量、task 绑定；不得重新解析当前规则；`UNAVAILABLE` 永不接受为 `COMPLETE`/`PARTIAL` |
| 依据 | 结果路径是外部输入入口，必须与 PrContext 使用同一信任边界；否则 Python 可提交与冻结快照不一致的结果 |
| Java 影响 | C2 抽取/复用快照校验；`ReviewResultService` 调用同一实现 |
| Python 影响 | 无生产执行接入；B1/B2 只产出契约 |
| DB 影响 | 无 |
| 测试影响 | 结果路径 hash 不符、状态不符、snapshot_id 不符、任务绑定不符案例 |
| Phase 12.5 影响 | 生产结果提交只能通过该重校验路径 |

### D6：Finding 归属

| 项 | 内容 |
|---|---|
| 原决策 | CUSTOM 按 `(task, key)` 查；`source=null` 直接放行；AI/STATIC 可命中快照 key |
| 新决策 | CUSTOM 必须带 `rule_source=CUSTOM` + `rule_version`，并命中校验后快照的 **included items**；severity 以快照为准；AI/STATIC 不得命中 included key；null source 命中快照任意 key（items 或 excluded）即拒绝；不无条件要求所有 AI/STATIC finding 都带 source |
| 依据 | 关闭 null source 绕过；防止自定义规则伪装成 AI；同时保留 Phase 7/8/12.5 之前无 source 字段的历史兼容 |
| Java 影响 | C2 修改 `RuleFindingValidator`；只在 items 中查找 CUSTOM |
| Python 影响 | B1 增加 `rule_source` / `rule_version`；归因器从快照推导 |
| DB 影响 | 已有 `review_finding.rule_source/rule_version` 列；无新 DDL |
| 测试影响 | null source 命中、AI 伪装 CUSTOM、CUSTOM 版本/severity 不符案例 |
| Phase 12.5 影响 | 真实 CUSTOM Finding 从此契约产出；历史 null source 不回填 |

### D7：共享结果 fixture

| 项 | 内容 |
|---|---|
| 原决策 | 无统一结果 fixture；hash vectors 路径在 REV 3.1 中写作 `test-cases/custom-rules/` |
| 新决策 | 新增 `test-vectors/rule-execution-vectors.json`，Java/Python 共同读取；至少 15 类案例；本轮只设计、不创建；hash vectors 修正为 `test-vectors/custom-rules/hash-vectors.json`（A2 已按此落地） |
| 依据 | 双端对同一契约必须有同一真相；路径必须与实际仓库一致 |
| Java 影响 | C4 读取 fixture 并断言 |
| Python 影响 | C4 读取同一 fixture 并断言 |
| DB 影响 | 无 |
| 测试影响 | 15 类案例见设计文档 §19.3.1 |
| Phase 12.5 影响 | 可复用 fixture 扩展真实执行案例 |

### D8：B/C 实施边界

| 项 | 内容 |
|---|---|
| 原决策 | 12.4 范围仅“快照与分发”，B/C 边界模糊，存在把契约工作误做成“已执行规则”的风险 |
| 新决策 | B1/B2 只交付 Python DTO/构建器/测试；C1–C4 只做 Java SHADOWED 修复、快照/状态校验、任务开关冻结、共享测试；真实规则执行、Prompt 注入、Finding 生成、生产结果提交留到 Phase 12.5 |
| 依据 | Phase 12.4 的目标是让契约可验证，不是让规则真正参与审查；提前执行会绕开 12.5 的 Prompt/Guard/评估设计 |
| Java 影响 | C1–C4 范围锁定，不接入真实规则执行 |
| Python 影响 | B1–B2 不接入 `ReviewService`，不伪造 `CHECKED` |
| DB 影响 | C3 的新列单独批准；本轮不执行 |
| 测试影响 | 每个子阶段有明确退出标准 |
| Phase 12.5 影响 | 12.5 才接入执行链路 |

---

## 4. 修改的 REV 3.1 章节

| 章节 | 修改 |
|---|---|
| 文档头 / §0.4 | 版本改为 REV 3.2 DRAFT；新增修订摘要 D1–D8；保留 REV 3.1 验收事实 |
| §6.2 | 解析算法补充 winner 唯一性、SHADOWED 版本保留、重复 SHADOWED 去重、非 SHADOWED 重叠禁止 |
| §6.3 | 冲突矩阵新增“双 winner”“重复 SHADOWED”“SHADOWED 与 winner 同 key”“非 SHADOWED 重叠”四行 |
| §6.4 | 澄清 `source_rule_set_id` 记录 winner 来源、SHADOWED 不产生 record、winner 被排除时 SHADOWED 仍可存在 |
| §7.2 | 明确 `review_task` 既有业务列不扩展，但新增 REV 3.2 例外：`rules_enabled_at_creation` |
| §8.4 | NFC 改为写入时约束；canonicalizer 不做 NFC；hash vectors 路径修正；`schema_version != 1` 不验证 hash |
| §8.6 | `UNAVAILABLE` 改为读取时视图状态；缺失快照/损坏/不支持 schema/PATTERN 的矩阵重写；禁止 `INVALID_SNAPSHOT` |
| §8.6.1（新增） | 任务创建时规则开关冻结：字段、默认值、写入时机、历史兼容、回填、PrContext 读取逻辑、不变量、紧急停止 |
| §10.2 | Python Schema 增加 `RuleSnapshotStatus`、`reason`、languages/instruction 校验、items/excluded 不变量、hash 校验 |
| §10.3.1（新增） | B1/B2/C1/C2/C3/C4 边界表 |
| §10.6 | 修正 Guard 表：`rule_id` 不在 included items → 归为 AI；在 included items 但 Guard 失败 → 丢弃，与 §10.5 一致 |
| §10.7 | 任务级状态表、records 规则、review 一致性、DEGRADED/COMPLETE 关系 |
| §11.3 | `rulesEnabled` 改为任务级冻结语义；`UNAVAILABLE` 视图状态 |
| §11.5 | 拆为 PrContext 读取路径与结果接收路径；新增快照重校验表 |
| §12.3.2 | 增加 `review_task.rules_enabled_at_creation` 独立迁移草案 |
| §12.9 | 部署顺序增加独立迁移步骤 3a；明确不得追加到已执行的 `custom_rules_alter.sql` |
| §15.2 / §15.5 | `INVALID_SNAPSHOT` 改为 `UNAVAILABLE` + `rule_type_unsupported` |
| §16.3 | 逐规则状态与任务级状态分开；明确合法组合与 review 映射 |
| §16.4 | 原因码大小写约定；快照原因为小写 snake_case |
| §16.5 | 写入链路加入快照重校验、状态组合、excluded 回显、Finding 归属；`rule_execution` 必填性 |
| §16.6 | 幂等比较改为语义比较；`source_rule_set_id` 不参与；禁止字符串直接比较 |
| §16.8 | 完整性按 included items + 预算排除项判断；SHADOWED 不产生 record；空 records 仅允许 `UNAVAILABLE` / `NOT_APPLICABLE` / 0 条规则 `COMPLETE` |
| §17.4 | Finding 校验改为快照视图；CUSTOM 只在 items 查找；null source 命中任意 key 即拒绝；不强制 AI/STATIC 带 source |
| §17.5 / §17.6 | 兼容矩阵加入 null source；迁移约定明确“可空是历史兼容，不是绕过” |
| §18.5 | 补充全局开关关闭后的行为 |
| §19.2 | 新增 #27–#39 测试点（SHADOWED、状态组合、开关冻结、结果重校验、null source、共享 fixture、0 条规则） |
| §19.3 | 新增共享 fixture 路径与 Python 测试文件；新增 §19.3.1 15 类案例设计 |
| §20.1 | 12.4 拆分为 A1/A2/B1/B2/C1–C4 |
| §23.4（新增） | D1–D8 决策记录 |
| 附录 F（新增） | 8 项修订的前后对照与 Java/Python/DB/测试/12.5 影响 |
| 页脚 | 明确 REV 3.1 ACCEPTED、REV 3.2 DRAFT、本轮仅文档 |

**未修改：** 附录 D（REV 2）、附录 E（REV 3）、Q1–Q12 历史结论、Q8/Q10 决策、PATTERN 延后结论。

---

## 5. B1/B2/C1/C2/C3/C4 边界

### B1：Python 结果模型

**交付：**

- `RuleExecutionStatus` / `RuleExecutionTaskStatus` / `RuleExecutionRecord` / `RuleExecutionTotals` / `RuleExecutionPayload`；
- `ReviewFinding.rule_source` / `rule_version`；
- `ReviewTaskResult.rule_execution`；
- 快照 gate 硬化：`schema_version`、hash、languages、instruction、items/excluded 不变量；快照优先（`false` + 快照不得隐藏）；`rulesEnabled=true` + `rules=null` → `UNAVAILABLE` + `snapshot_missing`；`task_mismatch` / `repository_mismatch` 清空 `excluded`。

**不做：**

- 不接入 `ReviewService`；
- 不伪造 `CHECKED`；
- 不改变现有审查输出。

**退出标准：** DTO 单测通过；无规则任务结果字段保持 `None`；A1 回归全绿。

### B2：Python 结果构建器

**交付：**

- totals 自动计算；
- excluded 稳定排序；
- 状态组合校验；
- 共享 fixture 的 Python 测试；
- 构建器要求显式 results，禁止从空输入推断成功。

**不做：**

- 不凭空生成 `COMPLETE`；
- 不从空 records 推断成功；
- 不执行 LLM。

**退出标准：** 每个 fixture 断言通过；构建器拒绝非法组合。

### C1：Java SHADOWED 修复

**交付：**

- winner + SHADOWED 同 key 不再死锁；
- 重复 SHADOWED 拒绝；
- excluded 唯一键从 `(rule_key, rule_version)` 改为 `(rule_key, rule_version, reason)`，允许同一版本因不同原因同时出现；
- excluded 语义保持；
- 保留 INVALID_RULE / 预算排除行为。

**不做：**

- 不放宽 INVALID_RULE / 预算排除；
- 不改变快照内容。

**退出标准：** winner + SHADOWED + winner record → 通过；重复 SHADOWED → 422。

### C2：Java 快照与状态校验

**交付：**

- 结果接收重校验冻结快照；
- 强制状态合法组合；
- 强制 review 与 `rule_execution` 关系；
- null `rule_source` 绕过修复；
- `snapshot_id` 必填性。

**不做：**

- 不重新解析当前规则；
- 不把快照视图 `UNAVAILABLE` 写入 `rule_snapshot.status`；执行状态 `UNAVAILABLE` 仍写入 `review_report.rule_execution_status`。

**退出标准：** UNAVAILABLE + COMPLETE → 422；DEGRADED + COMPLETE → review DEGRADED；null source 命中快照 → 422。

### C3：PrContext 与任务开关冻结

**交付：**

- `rules_enabled_at_creation`；
- 有快照始终返回冻结快照；
- 快照缺失时返回 `rules=null` + `rulesEnabled=true`，由 Python 合成 `UNAVAILABLE` + `snapshot_missing`；不得返回 `snapshot_id=0` 的伪 payload；
- 区分 `NOT_APPLICABLE` 与 `snapshot_missing`；
- 全局开关只影响新任务；
- 不变量：有快照 ⇒ 字段为 1。

**不做：**

- 不把全局开关当 kill switch；
- 不在本轮执行 DDL；
- 新列 DDL 单独批准。

**退出标准：** 开关切换矩阵测试通过；已有快照不被隐藏。

### C4：共享契约测试与回归

**交付：**

- Java/Python 共读 `test-vectors/rule-execution-vectors.json`；
- Python 全量测试；
- Java 单测；
- MySQL IT；
- `git diff --check`。

**不做：**

- 不引入新执行逻辑；
- 不改共享 hash vectors。

**退出标准：** 双端 fixture 全绿；无新增尾随空格。

### 明确留到 Phase 12.5

- 真正的规则执行；
- Prompt 注入；
- CUSTOM Finding 生成；
- 生产结果提交；
- 执行器与 `ReviewService` 集成。

B/C 产出的 DTO、构建器和校验是 12.5 的输入，不是 12.5 的替代。

---

## 6. 数据库变更评估

### 6.1 新增字段（设计，不执行）

```sql
ALTER TABLE review_task
    ADD COLUMN rules_enabled_at_creation TINYINT(1) NOT NULL DEFAULT 0;
```

| 项 | 评估 |
|---|---|
| 表 | `review_task` |
| 类型 | `TINYINT(1) NOT NULL` |
| 默认值 | `0` |
| 写入时机 | `ReviewTaskService.createInTransaction`，与 task + snapshot + outbox 同一事务 |
| 历史兼容 | 无快照的历史任务默认 0，按 `NOT_APPLICABLE`；已有快照的历史行迁移时回填 1 |
| 索引 | 不需要；只按主键/taskId 读取 |
| 外键 | 无 |
| 回滚 | 可删除列；旧代码忽略未知列 |
| 不变量 | 有 `rule_snapshot` ⇒ 字段为 1；观察到 0 但有快照时快照优先并写 ERROR 日志 |
| 迁移文件 | 必须新建独立脚本；**不得**追加到已执行过的 `db/custom_rules_alter.sql` |
| 执行状态 | **本轮未执行任何 DDL** |

### 6.2 不新增/不修改的内容

- 不新增表；
- 不修改 `rule_snapshot.status` 的持久化取值（仍只有 `READY` / `DEGRADED`）；
- 不把 `UNAVAILABLE` 写入数据库；
- 不修改 `review_finding.rule_source/rule_version` 的既有 DDL（若尚未执行，仍按原 `custom_rules_alter.sql` 草案）；
- 不修改 `test-vectors/custom-rules/hash-vectors.json`；
- 不创建 `test-vectors/rule-execution-vectors.json`；
- 不修改任何 SQL 文件。

### 6.3 迁移顺序

见设计文档 §12.9：新增表 → 既有表扩展 → **单独批准的 3a 列迁移** → 令牌配置 → Python → Java → 开启规则。3a 必须与 12.2/12.3 已执行脚本分离，避免重复执行风险。

---

## 7. 待决问题（Open Questions）

| # | 问题 | 建议 | 需要谁确认 |
|---|---|---|---|
| Q1 | 是否批准 `review_task.rules_enabled_at_creation` 新列及独立迁移？ | 批准；默认 0 + 有快照回填 1；单独脚本 | 用户 / ChatGPT |
| Q2 | 紧急停止开关是否本轮设计为 `review.rules.execution-enabled`？ | 本轮只记录建议，不实现；12.5 前单独评审 | 用户 |
| Q3 | READY + 仅 SKIPPED 时，v1 固定 COMPLETE 还是允许 PARTIAL？ | 设计允许两者；实现时建议 v1 固定 COMPLETE，减少状态分叉 | ChatGPT |
| Q4 | 旧 Python + 新 Java 时，旧 Python 不提交 `rule_execution` 是否会被 422？ | 规则功能默认关闭；开启前必须同版本部署；不提供静默跳过 | 用户 / 运维 |
| Q5 | 共享 fixture 的 hash 值如何生成？ | C4 使用 A2 canonicalizer 生成并双端校验；本轮不创建 | 实现阶段 |
| Q6 | 设计文档当前为 untracked，是否需要在后续阶段纳入版本控制？ | 本轮禁止 `git add`；由用户在评审后决定 | 用户 |

---

## 8. 兼容性与风险

| # | 风险 | 影响 | 缓解 | 残余风险 |
|---|---|---|---|---|
| R1 | 旧 Python 不提交 `rule_execution` | 新 Java 在规则开启时 422 | 规则默认关闭；开启前同版本部署；C4 契约测试 | 中 |
| R2 | 旧 Python 的 Finding 无 `rule_source`，且 `rule_id` 恰好命中快照 key | 被 422 拒绝 | 历史兼容只允许“未命中”；命中即拒绝是安全优先 | 低 |
| R3 | excluded 顺序/序列化差异导致假 409 | 重复投递被误判 | 语义比较；稳定排序；`source_rule_set_id` 不参与 | 低 |
| R4 | SHADOWED 去重键遗漏 `reason` | 误删合法排除项 | 去重键固定 `(rule_key, rule_version, reason)` | 低 |
| R5 | `rules_enabled_at_creation` 迁移与已有快照不一致 | 快照被隐藏 | 回填 + “快照优先”不变量 + ERROR 日志 | 低 |
| R6 | 全局开关被误当 kill switch | 已有任务规则被隐藏 | 设计明确独立 kill switch；C3 测试锁定 | 中 |
| R7 | 快照视图 `UNAVAILABLE` 被误写入 `rule_snapshot.status` | 状态污染 | 设计明确 `rule_snapshot.status` 只存 READY/DEGRADED；C2 校验 | 低 |
| R8 | 共享 fixture 与真实 canonical hash 不一致 | 双端测试假绿 | C4 用 A2 hash 生成并双端验证 | 中 |
| R9 | 设计文档 untracked，评审基线不唯一 | 追溯困难 | 本报告记录路径与 Git 状态；后续由用户决定是否纳入版本控制 | 中 |
| R10 | 本轮未运行测试/构建 | 无法证明实现 | 本轮仅文档；实现阶段按 B/C 退出标准执行 | 已知 |

**兼容性结论：**

- 规则功能默认关闭时，现有审查行为不变；
- 规则开启时必须 Java/Python 同版本部署；
- 历史 Finding 的 null source 保持可读，但不得绕过快照；
- 快照 `UNAVAILABLE` 是传输/读取视图，不写入 `rule_snapshot.status`；执行 `UNAVAILABLE` 仍写入 `review_report.rule_execution_status`。

---

## 9. 分支、HEAD 与工作区状态

实测命令：`git rev-parse --abbrev-ref HEAD`、`git rev-parse HEAD`、`git worktree list`、`git status --porcelain=v1`。

```text
branch   = feature/phase12-4-python-snapshot-ingestion
HEAD     = 8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2
worktree = D:/opencode/CodeSentinel  8d984fb [feature/phase12-4-python-snapshot-ingestion]
```

任务开始前基线：

```text
31 modified
46 untracked
0 deleted
0 renamed
```

新增本报告后实测：

```text
31 modified
47 untracked
0 deleted
0 renamed
```

说明：

- 31 个 modified 全部为本任务开始前已有的工作区改动，本任务未触碰；
- `docs/reports/Phase12_1_B_Custom_Rules_Architecture_Design.md` 在任务前后均为 untracked；
- 本任务未执行 `git add` / `commit` / `push` / `merge` / `stash` / `reset` / `clean`；
- 未切换分支、未创建 worktree、未删除文件。

---

## 10. 未修改代码/测试/SQL/配置/fixture 的证明

### 10.1 操作边界

本任务只执行了：

1. 只读查看文档与代码；
2. 只读 Git 命令：`status`、`rev-parse`、`worktree list`、`diff --stat`、`diff --check`、`ls-files`、`check-ignore`；
3. 编辑 `docs/reports/Phase12_1_B_Custom_Rules_Architecture_Design.md`；
4. 新建 `docs/reports/Phase12_4_BC_Contract_Amendment.md`。

未执行：

- 编译、测试、构建、格式化、代码生成；
- Java/Python/SQL/配置修改；
- DDL/DML；
- 依赖安装；
- `git add/commit/push/merge/stash/reset/clean`；
- 分支切换或 worktree 创建/删除。

### 10.2 Git 证据

- `git status --porcelain=v1`：任务前后均为 **31 modified**；untracked 由 46 变为 47（仅新增本报告）；
- `git diff --stat`：仍为 31 个已存在的 tracked 修改，`1262 insertions(+), 172 deletions(-)`；本任务未新增 tracked diff；
- `git diff --check`：只有 **1 条既有问题** `docs/DEVELOPMENT_STATUS.md:1645 trailing whitespace`，不是本任务引入，且未修复；
- 两份本轮文档（设计文档、本报告）手动检查尾随空白：**0 条**；
- 设计文档为 untracked，因此不在 `git diff` 中；其内容修改只通过编辑记录体现；
- `test-vectors/custom-rules/hash-vectors.json` 未修改；
- `test-vectors/rule-execution-vectors.json` 未创建。

### 10.3 未运行验证

本轮是文档任务，未运行 Maven / pytest / 前端构建 / MySQL IT。
因此本报告**不声称** B/C 已实现或测试通过；所有实现验证留到后续子阶段。

---

## 结论

REV 3.2 已完成文档层面的契约修订，D1–D8 均已落入设计文档，并保留 REV 3.1 验收历史。B/C 的实现边界已锁定，数据库仅提出一个待批准的新列，未执行任何 DDL。

**下一步：等待人工 / ChatGPT 评审本报告与设计文档 REV 3.2；评审通过前不开始 B1 实现，不创建后续实现任务。**
