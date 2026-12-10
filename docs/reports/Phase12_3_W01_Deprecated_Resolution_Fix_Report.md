# Phase 12.3 W-01 修复报告（DEPRECATED 解析语义）

> 项目：CodeSentinel（代码哨兵）<br>
> 阶段：Phase 12.3 — 设计遗留问题 W-01 修复<br>
> 设计依据：`docs/reports/Phase12_1_B_Custom_Rules_Architecture_Design.md`（ACCEPTED REV 3.1）<br>
> 修复日期：2026-11-18<br>
> 报告状态：**FINAL**<br>
> 最终判定：**PASS**

---

## 0. 结论速览

| 项目 | 结果 |
|---|---|
| W-01 问题 | **已解决** |
| 采用语义 | `ACTIVE` 与 `DEPRECATED` 均参与规则解析 |
| 代码变更 | `RuleResolutionService` 状态准入条件 |
| 设计文档 | 已更新为 REV 3.1，§5.3 / §6.2 / §12.7 已澄清 |
| 单元测试 | **653 passed / 0 failed / 0 errors / 0 skipped**（本轮 +1） |
| MySQL IT | **87 run / 0 failed / 0 errors / 12 skipped**（本轮 +1） |
| 构建 | `mvn -o -Pmysql-it verify` **BUILD SUCCESS**（3 分 11 秒） |
| 数据库变更 | 无 |
| API 变更 | 无 |
| 优先级/预算/快照语义 | 未改变 |
| Git 写操作 | **0 次**（未 add / commit / push / merge） |
| `DEVELOPMENT_STATUS.md` | 未覆盖用户已有修改 |
| 最终判定 | **PASS** |

### 0.1 一句话结论

> W-01 已按「`DEPRECATED` 仍参与解析」的语义修复：解析器现在接受 `ACTIVE` 与 `DEPRECATED` 两种规则定义状态，设计文档、单元测试和真实 MySQL 测试已同步；规则内容仍按不可变版本读取，未改变优先级、预算、快照或任何其他行为。

---

## 1. 问题与决策

### 1.1 原矛盾

REV 3 中存在两处不一致：

- §5.3：`DEPRECATED` 表示“不再推荐，但历史集合仍引用”，因此**仍可解析**，否则历史集合会静默变空。
- §6.2 步骤 3：解析过滤写成“`item.enabled = 1` 且 `definition.status = ACTIVE`”，实际排除了 `DEPRECATED`。

Phase 12.3 验收时按 §6.2 保守实现，并将该矛盾记录为 W-01 警告。

### 1.2 本次决策

采用 §5.3 语义：

- `ACTIVE` 与 `DEPRECATED` 都是合法可解析状态；
- 生命周期状态只表达推荐程度，不是启用/停用开关；
- 要停止某条规则参与解析，应通过 `rule_set_item.enabled = 0`、解绑仓库或归档规则集实现；
- 全局弃用不会移除历史集合引用，不会导致规则静默消失。

该决策不改变规则优先级、winner 选择、预算裁决或快照冻结语义。

---

## 2. 代码修复

### 2.1 `RuleResolutionService`

修改前：

```java
if (definition == null
        || definition.getStatus() != RuleStatus.ACTIVE) {
    continue;
}
```

修改后：

```java
if (definition == null
        || !isResolvableStatus(definition.getStatus())) {
    continue;
}
```

新增私有判断：

```java
private static boolean isResolvableStatus(RuleStatus status) {
    return status == RuleStatus.ACTIVE || status == RuleStatus.DEPRECATED;
}
```

说明：

- 不存在（`null`）的定义仍被跳过，因为无法读取内容。
- `RuleStatus` 当前只有 `ACTIVE` / `DEPRECATED` 两个枚举值；显式白名单避免未来新增状态时被意外解析。
- 其他解析逻辑未改动：绑定排序、规则集/成员启用过滤、`SHADOWED`、严重度覆盖、`LIMIT_EXCEEDED`、`RULE_COUNT_EXCEEDED`、`TOTAL_TEXT_EXCEEDED`、`INVALID_RULE`、哈希与 `READY` / `DEGRADED` 判定全部保持不变。

### 2.2 不可变版本设计

- 解析仍通过 `rule_set_item.rule_definition_id` 读取具体的 `rule_definition` 版本行。
- 状态标志只修改 `status`，不修改 `rule_key`、`version`、`title`、`description`、`instruction`、`path_globs` 等内容字段。
- 本次测试显式断言：弃用后解析到的是原版本号与原内容；严重度覆盖仍只作用于 winner。
- 新增版本仍使用 `appendVersion + expectedLatestVersion`，不存在内容原地更新入口。

---

## 3. 设计文档更新

文件：`docs/reports/Phase12_1_B_Custom_Rules_Architecture_Design.md`

| 位置 | 修改 |
|---|---|
| 文档头 | 状态更新为 **ACCEPTED REV 3.1**，记录 2026-11-18 按 W-01 澄清 |
| §5.3 | `DEPRECATED` 明确为“**仍参与解析**”；新增“解析准入规则”段落，说明状态不是启用开关，停止解析应通过成员禁用/解绑/归档实现 |
| §6.2 步骤 3 | 过滤条件改为 `definition` 必须存在且 `status ∈ {ACTIVE, DEPRECATED}` |
| §12.7 | “全局弃用规则”的历史影响补充“仍可解析；旧快照已冻结” |

未修改 §6.1 的优先级表、§6.2 的排序/预算步骤、§8 的快照与哈希契约。

---

## 4. 测试补充

### 4.1 单元测试

文件：`backend/spring-service/src/test/java/cn/codesentinel/rule/RuleResolutionServiceTest.java`

新增：

- `shouldResolveActiveAndDeprecatedDefinitionsWithStoredVersions`
  - 同一规则集中同时存在 `ACTIVE` v2 与 `DEPRECATED` v3；
  - 两者均进入解析结果，`READY`、无排除项；
  - 断言版本号、标题、描述保持原内容；
  - 断言 `DEPRECATED` 规则仍可应用 `severity_override`（LOW → CRITICAL）；
  - 断言弃用状态不被解析过程修改。

调整：

- 原 `shouldIgnoreDisabledBindingsItemsSetsAndDefinitions` 改为
  `shouldResolveDeprecatedDefinitionButIgnoreDisabledItemsAndArchivedSets`：
  - 归档规则集仍被跳过；
  - 禁用成员仍被跳过；
  - `DEPRECATED` 定义不再被跳过，而是正常解析。

测试结果：`RuleResolutionServiceTest` **12 / 0 / 0**。

### 4.2 MySQL IT

文件：`backend/spring-service/src/test/java/cn/codesentinel/rule/RuleMySqlIT.java`

新增：

- `shouldResolveActiveAndDeprecatedDefinitionsIntoSnapshot`
  - 真实 MySQL 中保存 `ACTIVE` 与 `DEPRECATED` 两条定义；
  - 同一规则集启用两个成员并绑定仓库；
  - 快照为 `READY`、规则数 2、排除数 0；
  - 冻结载荷同时包含两条规则；
  - 断言 `ACTIVE` 版本 1、`DEPRECATED` 版本 2、描述与严重度覆盖正确；
  - 查询投影 `RuleSnapshotItem` 验证弃用规则版本仍为 2、标题未被修改。

测试结果：`RuleMySqlIT` **10 / 0 / 0**。

---

## 5. 验证证据

### 5.1 命令

```powershell
cd backend/spring-service
mvn -o -Pmysql-it verify
```

### 5.2 结果

| 指标 | 结果 |
|---|---|
| 单元测试 | **653 run / 0 failures / 0 errors / 0 skipped** |
| MySQL IT | **87 run / 0 failures / 0 errors / 12 skipped** |
| `RuleResolutionServiceTest` | **12 run / 0 failed** |
| `RuleMySqlIT` | **10 run / 0 failed** |
| 构建 | **BUILD SUCCESS** |
| 总耗时 | **3 分 11 秒** |
| 证据日志 | `D:\opencode\phase12_3_w01_final_verify.log` |

基线对照：

- 修复前：652 单元测试 / 86 MySQL IT（12.3 最终验证）；
- 修复后：653 单元测试 / 87 MySQL IT；
- 12 个 skipped 仍为既有 opt-in 验收用例，不是本次失败。

---

## 6. 边界合规

- [x] 只解决 W-01，未开始 Phase 12.4。
- [x] 未修改 Python、Agent、Prompt、LangGraph。
- [x] 未修改前端、Dashboard。
- [x] 未修改数据库 Schema、迁移脚本、规则优先级、预算或快照结构。
- [x] 未执行 `git add` / `commit` / `push` / `merge`。
- [x] 未覆盖 `docs/DEVELOPMENT_STATUS.md` 用户已有修改。
- [x] 未新增 RAG、Milvus、自动修复、PATTERN 执行等无关功能。

---

## 7. 风险与说明

- 无阻塞风险。
- `DEPRECATED` 现在仍参与解析，这是本次用户确认的目标语义；若未来产品希望“弃用即停用”，必须重新定义生命周期并同步修改设计、解析器和测试，不能只改过滤条件。
- `RuleDefinitionService.changeStatus` 仍对同一 `rule_key` 的所有版本生效（既有设计）；这不会修改内容，但重新启用时需要再次切换状态。
- 历史快照保持不可变：本次修复只影响新快照；旧快照继续按写入时的内容执行。
- 未做并发压测；本次变更不涉及并发路径。

---

## 8. 最终判定

### **PASS**

W-01 已按用户要求修复并验证。`ACTIVE` 与 `DEPRECATED` 均参与解析；设计文档已同步为 REV 3.1；单元测试与真实 MySQL 测试全部通过；未改变其他规则优先级、预算和快照语义。
