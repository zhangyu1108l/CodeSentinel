# Phase 12.4-A2 预检报告（跨语言 Canonical Hash）

> 项目：CodeSentinel（代码哨兵）<br>
> 阶段：Phase 12.4-A2 — 跨语言 Canonical Hash（**仅调查与方案设计**）<br>
> 设计依据：`docs/reports/Phase12_1_B_Custom_Rules_Architecture_Design.md`（ACCEPTED REV 3.1）<br>
> 代码基线：`main` @ `8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2` + Phase 12.2/12.3/12.4-A1 未提交工作区<br>
> 当前分支：`feature/phase12-4-python-snapshot-ingestion`<br>
> 调查日期：2026-11-18<br>
> 报告状态：**PREFLIGHT / READ-ONLY**<br>
> 结论：**A2 可以实施，但必须先确认一个 NFC 语义差异；本次未修改任何代码。**

---

## 0. 结论速览

| 项目 | 调查结果 |
|---|---|
| Java Canonicalizer | 已存在，位于 `backend/spring-service/src/main/java/cn/codesentinel/rule/RuleCanonicalizer.java` |
| 规范化形式 | **不是 JSON canonicalization**，而是显式 Tab 分隔文本格式 `v1` |
| 排序 | 仅按 `rule_key` 升序排序 items；数组字段本身不排序 |
| 编码 | UTF-8，无 BOM，硬编码 `\n` |
| 哈希 | `lowercase_hex(SHA-256(UTF-8(canonical)))` |
| 参与哈希的字段 | **仅 `items`**；`hash`、`snapshot_id`、`task_id`、`repository`、`status`、`reason`、`excluded` 等均不参与 |
| NFC | **Java canonicalizer 实际不做 NFC**；Javadoc/设计写“NFC before hashing”，但代码只在独立的 `normalize()` 和写入校验中使用 NFC |
| 黄金向量 | 实际文件为 `test-vectors/custom-rules/hash-vectors.json`，共 **4 个**向量 |
| Python 生产实现 | **不存在**；A1 只做 DTO 与状态门控，没有 canonicalizer、SHA-256 校验或向量测试 |
| Python 生成脚本 | `test-vectors/custom-rules/generate_hash_vectors.py` 内含一份非生产 canonical 实现，当前与 4 个向量完全一致 |
| Java 测试消费 | `RuleCanonicalizerTest` 读取共享向量，断言 canonical 字符串与 hash；**未显式断言 UTF-8 bytes** |
| A2 推荐方案 | 新增纯函数 `agent/app/rules/canonical.py` + 共享向量测试；不修改 A1 代码、不接 Runtime、不改 Java 算法 |
| 是否需要用户决策 | **需要**：NFC 语义、是否增加 Java 测试的显式 bytes 断言、分隔符歧义是否在 A2 处理 |
| 本次代码修改 | **0**（仅新增本报告） |

### 0.1 一句话结论

> Java 侧的 canonical hash 是一个字节级固定的 Tab 文本协议，不是 JSON；Python 目前完全没有生产实现。A2 应新增一个只读、纯函数的 Python canonicalizer，并以同一份 `hash-vectors.json` 同时约束 Java 与 Python 的 canonical bytes 和 SHA-256。最大的风险不是算法本身，而是“设计文档说 NFC、Java 实际不 NFC”这一契约差异。

---

## 1. Git 状态与工作区保护情况

### 1.1 当前 Git 状态

| 检查项 | 实际结果 |
|---|---|
| 当前分支 | `feature/phase12-4-python-snapshot-ingestion` |
| 当前 HEAD | `8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2` |
| 已跟踪修改 | **31** |
| 未跟踪条目 | **42**（本报告生成前） |
| 合计 | **73** |
| 删除 / 重命名 | **0** |
| A1 是否已提交 | 否；A1 代码与报告仍在当前工作区 |
| Phase 12.2/12.3 是否保留 | 是；Java rule 包、SQL、报告、test-vectors 均存在 |

### 1.2 A1 文件仍然存在

| 文件 | 状态 |
|---|---|
| `agent/app/rules/__init__.py` | 存在 |
| `agent/app/rules/models.py` | 存在 |
| `agent/app/rules/gate.py` | 存在 |
| `agent/tests/test_rule_models.py` | 存在 |
| `agent/tests/test_rule_gate.py` | 存在 |
| `agent/app/schemas/pr_context.py` | 存在，仍包含 `rulesEnabled` / `rules` |
| `agent/app/context/pr_context_client.py` | 存在，仍包含规则解析与日志 |
| `agent/tests/test_pr_context_schemas.py` | 存在 |
| `agent/tests/test_pr_context_client.py` | 存在 |
| `docs/reports/Phase12_4_A1_Implementation_Report.md` | 存在，未跟踪 |

### 1.3 Phase 12.2 / 12.3 成果仍然保留

- `backend/spring-service/src/main/java/cn/codesentinel/rule/` 下的规则实体、解析、快照、执行契约文件均存在；
- `backend/spring-service/src/main/resources/db/custom_rules.sql`、`custom_rules_alter.sql` 存在；
- `test-vectors/custom-rules/hash-vectors.json`、`generate_hash_vectors.py` 存在；
- `docs/reports/Phase12_2_*`、`Phase12_3_*`、`Phase12_4_A1_*` 报告均存在；
- 没有删除、覆盖或重命名任何 Phase 12.2/12.3 文件。

### 1.4 本次调查的 Git 操作

- 未执行 `git stash`；
- 未执行 `git reset`；
- 未执行 `git clean`；
- 未执行 `git checkout` / `git switch`；
- 未执行 `git add` / `commit` / `push` / `merge`；
- 未删除或覆盖任何已有工作区文件。

### 1.5 与 `DEVELOPMENT_STATUS.md` 的差异

`docs/DEVELOPMENT_STATUS.md` 第 22–30 行仍写“Phase 12 未开始”，但当前工作区已有 Phase 12.2/12.3/12.4-A1 的代码、测试与报告。按“实际代码与已验收报告优先”的原则，本次调查以工作区为准；**未修改该文件**。

---

## 2. Java Canonicalizer 实际实现位置与算法

### 2.1 实现位置

| 项目 | 路径 |
|---|---|
| Canonicalizer | `backend/spring-service/src/main/java/cn/codesentinel/rule/RuleCanonicalizer.java` |
| 规则项 DTO | `.../rule/RulePayloadItem.java` |
| 规则载荷 DTO | `.../rule/RulePayload.java` |
| 快照创建/读取 | `.../rule/RuleSnapshotService.java` |
| 解析与 hash 生成入口 | `.../rule/RuleResolutionService.java` |
| Java 契约测试 | `backend/spring-service/src/test/java/cn/codesentinel/rule/RuleCanonicalizerTest.java` |
| 共享向量 | `test-vectors/custom-rules/hash-vectors.json` |

### 2.2 Hash 生成入口

实际调用链：

```text
RuleResolutionService.resolve()
  → 过滤 / 预算 / 排除
  → included.sort(ruleKey ASC)
  → payloadItems = included.map(payloadItem)
  → RuleCanonicalizer.hash(payloadItems)          // RuleResolutionService.java:172
  → Resolution.hash

RuleSnapshotService.createSnapshot()
  → payload.hash = resolution.hash()
  → snapshot.snapshotHash = resolution.hash()
  → snapshot.payloadJson = JSON(payload)

RuleSnapshotService.loadForPrContext()
  → parse(payloadJson)
  → 校验 task / repository / schema / rule type / exclusions
  → recomputed = RuleCanonicalizer.hash(payload.items())
  → recomputed.equalsIgnoreCase(payload.hash())
  → 不一致：UNAVAILABLE + snapshot_hash_mismatch
```

要点：

- hash 在规则解析阶段生成，不是 PrContext 返回时临时生成；
- 快照只读，不重新解析当前规则；
- 读取侧重新计算 hash，说明 Java 自己已经做了完整性校验；
- 读取侧比较的是 **payload 内的 `hash` 字段**，不是数据库 `snapshot_hash` 列；数据库列用于响应/审计。

### 2.3 精确 canonical 格式

Java 源码（`RuleCanonicalizer.java`）实际格式：

```text
canonical =
  "v1\n" +
  for each item sorted by rule_key ASC:
      esc(rule_key) + "\t" +
      rule_version + "\t" +
      category + "\t" +
      severity + "\t" +
      esc(join(languages, ",")) + "\t" +
      esc(join(path_globs, "|")) + "\t" +
      detection_type + "\t" +
      esc(title) + "\t" +
      esc(description) + "\t" +
      esc(instruction) + "\t" +
      esc(pattern) + "\t" +
      esc(join(references, "|")) + "\n"
```

固定为 **12 列 + 每项末尾 `\n`**，首行是格式版本 `v1`。

### 2.4 排序规则

- **只对 items 排序**，排序键为 `rule_key`，升序；
- 使用 Java `String.compareTo`（UTF-16 code unit 顺序）；
- 合法 `rule_key` 受正则 `^[A-Z][A-Z0-9_-]{2,63}$` 限制，都是 ASCII，因此 Python 的普通字符串排序结果与 Java 一致；
- `languages`、`path_globs`、`references` **不排序**，保留 payload 中的顺序；
- `languages` 在写入校验时会被 Java 排序，但 canonicalizer 本身不再排序；
- 相同 `rule_key` 的 item 理论上非法；Java 排序是稳定的，Python 的 `sorted` 也是稳定的。

### 2.5 Null、空数组与空字符串

| 情况 | Java 实际行为 |
|---|---|
| `null` 字符串字段 | `escape(null)` 返回 `""`，该列留空 |
| `null` `instruction` / `pattern` | 留空列 |
| 空 `languages` / `path_globs` / `references` | `String.join` 返回 `""`，留空列 |
| `null` 列表 | `RulePayloadItem` 构造器转为 `List.of()`，等价空列表 |
| 缺少字段 | Jackson 反序列化为 `null`；字符串列留空；列表构造器转空 |
| `title` / `description` 为 null | canonicalizer 可处理为空，但 Java 规则校验要求非空，正常不会出现 |

### 2.6 转义规则

Java `escape`：

```java
value.replace("\\", "\\\\")
     .replace("\n", "\\n")
     .replace("\t", "\\t")
```

实际语义：

| 输入字符 | canonical 中的输出 |
|---|---|
| 反斜杠 `\` | 两个反斜杠 `\\` |
| 换行 `\n` | 反斜杠 + 字母 `n`（两个字符） |
| Tab `\t` | 反斜杠 + 字母 `t`（两个字符） |
| 其他字符 | 原样保留 |
| `null` | 空字符串 |

关键点：

- **只转义这三个字符**；
- 必须先转义反斜杠，再转义换行/Tab；否则会把转义产生的反斜杠再次转义；
- **不转义** `\r`、双引号、逗号、竖线、Unicode 行分隔符等；
- 生产写入校验 `RuleValidationService.text()` 会拒绝除 `\n` 外的 ISO 控制字符，因此正常规则不会含 `\r` 或 Tab；但 canonicalizer 本身不负责拒绝这些字符。

### 2.7 Unicode / UTF-8 / NFC

- canonical 字符串最终通过 `getBytes(StandardCharsets.UTF_8)` 编码；
- 无 BOM，无平台默认编码，无 `System.lineSeparator()`；
- SHA-256 对 UTF-8 字节计算；
- **`canonical()` 本身不调用 `Normalizer.normalize()`**；
- `RuleCanonicalizer.normalize()` 是独立方法，仅用于：
  - `RuleValidationService.text()` 写入时的 NFC 归一化；
  - `budgetLength()` 的字符长度计算；
- 因此：
  - 正常通过 API 写入的规则，文本在入库前已经是 NFC；
  - 但 canonicalizer 对“已经是分解形式”的输入不会主动归一化；
  - Javadoc 第 16–17 行“all content is NFC-normalized before hashing”与 `canonical()` 实际代码不一致。

这是 A2 最重要的契约发现，详见 §8。

### 2.8 数字、布尔值与浮点数

`RulePayloadItem` 的字段类型中没有布尔值或浮点数：

- 唯一的数字字段是 `rule_version`（`int`）；
- Java 用 `StringBuilder.append(int)`，输出十进制、无前导零、无小数点；
- `schema_version`、`snapshot_id`、`task_id`、`excluded_count` 不在 canonical item 中；
- 因此 **不存在布尔值、浮点数、指数格式、负零等 JSON 数字格式问题**；
- 不应把 Python 的 `json.dumps` 当作 canonicalizer。

### 2.9 不是 JSON canonicalization

这一点必须明确：

- Java 没有对 payload JSON 做 key 排序、JSON 转义或紧凑序列化；
- Jackson 只负责把 `payload_json` 解析成 `RulePayload` 记录；
- canonical 是随后用固定列顺序拼接的文本；
- 因此 JSON 字段顺序、JSON 空白、JSON 的 `\uXXXX` 表示方式都不影响 hash；
- Python 必须先按 A1 DTO 解析 JSON，再对解码后的字段做同样的文本拼接；
- **禁止**用 `model_dump_json()`、`json.dumps(..., sort_keys=True)` 或对象相等比较代替 canonical bytes。

### 2.10 Hash 计算细节

```java
byte[] digest = sha256(canonical(items).getBytes(StandardCharsets.UTF_8));
// 每个 byte 转两个小写十六进制字符
```

- 算法：SHA-256；
- 输出：64 位小写十六进制；
- 无盐、无密钥、无 HMAC；
- 空 items 的 canonical 是 `"v1\n"`，对应 hash `2d27fbdf4e8ca207afbfa388ca9172fbcc6c70e534af2476b3b704f87debadcf`；
- 读取侧比较使用 `equalsIgnoreCase`，即 Java 接受大写十六进制。

### 2.11 Hash 参与范围

`RuleCanonicalizer.hash(items)` 只接收 item 列表，未接收 `RulePayload`，因此以下字段**全部不参与**：

```text
hash
schema_version
snapshot_id
task_id
repository
status
reason
excluded_count
excluded[]
created_at
```

只参与：

```text
items[].rule_key
items[].rule_version
items[].category
items[].severity
items[].languages
items[].path_globs
items[].detection_type
items[].title
items[].description
items[].instruction
items[].pattern
items[].references
```

---

## 3. 黄金向量 `hash-vectors.json` 结构与覆盖范围

### 3.1 实际路径

| 来源 | 路径 | 状态 |
|---|---|---|
| 用户本次描述 | `test-vectors/hash-vectors.json` | **不存在** |
| 实际文件 | `test-vectors/custom-rules/hash-vectors.json` | 存在 |
| Java 测试引用 | `../../test-vectors/custom-rules/hash-vectors.json`（相对 `backend/spring-service`） | 存在 |
| REV 3.1 设计稿 §19.3 | `test-cases/custom-rules/hash-vectors.json` | 与实际不一致，属于文档漂移 |

实际以 `test-vectors/custom-rules/hash-vectors.json` 为准。

### 3.2 文件结构

```json
{
  "format_version": "v1",
  "description": "...",
  "vectors": [
    {
      "name": "...",
      "items": [ ... ],
      "canonical": "...",
      "hash": "..."
    }
  ]
}
```

- `format_version`：固定 `v1`；
- `vectors`：4 个；
- 每个 vector 的 `items` 是 Java `RulePayloadItem` 的 JSON 形式；
- `canonical` 是**精确的 canonical 字符串**（JSON 中的 `\t` / `\n` 是转义表示，解析后是真实 Tab/换行）；
- `hash` 是该 canonical 字符串 UTF-8 字节的 SHA-256，小写十六进制。

### 3.3 四个向量逐项说明

| # | name | items | canonical UTF-8 字节数 | 预期 SHA-256 |
|---|---|---:|---:|---|
| 1 | `empty` | 0 | 3 | `2d27fbdf4e8ca207afbfa388ca9172fbcc6c70e534af2476b3b704f87debadcf` |
| 2 | `single-basic` | 1 | 164 | `d54ca12a54f8859f6555bf8b1de40985f8c0c003639076890d2a633b5e93d569` |
| 3 | `escaping-and-sorting` | 2 | 254 | `c6d6f82f19cc7aa6d0e00460b5d23c498eb04b95d7319729b6e78b8845ce4d0b` |
| 4 | `unicode-nfc` | 1 | 128 | `15fca84c0e9e7a445e9b62deb0aa9a3948b449bac33c87bb4bd9e3abcea91735` |

### 3.4 各向量 canonical 内容（JSON 字符串转义表示）

> 下面显示的是 `canonical` 字段的 JSON 字符串值；`\t` 表示真实 Tab，`\n` 表示真实换行，`\\` 表示一个反斜杠。

**1. empty**

```text
"v1\n"
```

**2. single-basic**

```text
"v1\nPROJ-AUTH-001\t3\tSECURITY\tHIGH\tJAVA\t**/*Controller.java\tPROMPT\tControllers must authorize\tEvery handler must check.\tFlag handlers without a check.\t\tPROJECT-SEC-3\n"
```

**3. escaping-and-sorting**

输入顺序是 `PROJ-LOG-002` 在前、`PROJ-AUTH-001` 在后；canonical 按 `rule_key` 排序后输出：

```text
"v1\nPROJ-AUTH-001\t3\tSECURITY\tHIGH\tJAVA\t**/*Controller.java\tPROMPT\tControllers must authorize\tEvery handler must check.\tFlag handlers without a check.\t\tPROJECT-SEC-3\nPROJ-LOG-002\t1\tQUALITY\tLOW\tJAVA,PYTHON\t\tPROMPT\tLog\\twith\\ttabs\tline1\\nline2\tback\\\\slash\t\t\n"
```

对应实际文本中的转义：

- title `Log<TAB>with<TAB>tabs` → `Log\twith\ttabs`（反斜杠 + t）
- description `line1<NEWLINE>line2` → `line1\nline2`（反斜杠 + n）
- instruction `back\slash` → `back\\slash`（两个反斜杠）

**4. unicode-nfc**

```text
"v1\nPROJ-UNI-003\t3\tSECURITY\tHIGH\tJAVA\t**/*Controller.java\tPROMPT\tCafé rule\tnaïve\tFlag handlers without a check.\t\tPROJECT-SEC-3\n"
```

`Café` 与 `naïve` 是预组合形式（NFC）；UTF-8 中 `é` 为 `C3 A9`，`ï` 为 `C3 AF`。

### 3.5 Java 测试如何消费

`RuleCanonicalizerTest.shouldReproduceEverySharedHashVector()`：

1. 从 `../../test-vectors/custom-rules/hash-vectors.json` 读取；
2. 断言 `format_version == "v1"`；
3. 断言 `vectors` 是非空数组；
4. 对每个 vector：
   - 把 `items` 映射成 `RulePayloadItem`；
   - 断言 `RuleCanonicalizer.canonical(items)` 等于 `vector.canonical`；
   - 断言 `RuleCanonicalizer.hash(items)` 等于 `vector.hash`；
5. 没有显式读取 `canonical` 的 UTF-8 字节，也没有 `assertArrayEquals`；
6. 但 `hash()` 内部对 `canonical(...).getBytes(UTF_8)` 计算 SHA-256，因此 hash 断言间接锁定了 UTF-8 字节。

同一测试类还有 4 个测试：

- `shouldSortByRuleKeyBeforeHashing`：顺序无关；
- `shouldEscapeBackslashNewlineAndTabOnly`：直接测试 escape；
- `shouldCountBudgetLengthWithNfcAndEightSeparators`：预算长度；
- `shouldNormalizeToNfc`：只测试 `normalize()` 辅助方法，**不测试 canonical 是否归一化**。

### 3.6 覆盖范围与缺口

已覆盖：

- 空 items（仅 `v1\n`）；
- 单条规则；
- 两条规则乱序输入；
- 反斜杠、换行、Tab 转义；
- 空 `path_globs` / `references`；
- 多语言 join（`JAVA,PYTHON`）；
- null `pattern`；
- 预组合 Unicode（`Café`、`naïve`）；
- 排序稳定性；
- 所有字段的基本拼接。

未覆盖：

- **null `instruction`**（三个非空向量都没有 null instruction；只有 `budgetLength` 单元测试用了 null）；
- **多元素 `path_globs` / `references`**，因此 `|` 分隔符没有被真正测试；
- **列表字段顺序保留**（`languages` 向量已排序，无法证明 canonicalizer 不排序）；
- **多位数 `rule_version`**（只有 1 和 3）；
- **分解形式 Unicode 输入到 canonical()**（`unicode-nfc` 的输入已经是 NFC，不能区分“归一化”与“不归一化”）；
- **`\r` 或其他控制字符**；
- **`|` / `,` 出现在列表元素中**导致的格式歧义；
- **重复 `rule_key`**；
- **空 title/description**（正常非法，但 canonicalizer 可处理 null）；
- **lone surrogate / 非法 UTF-16**；
- **大于 2 个 items 的排序**。

### 3.7 生成脚本

`test-vectors/custom-rules/generate_hash_vectors.py`：

- 包含一份独立的 Python `canonical()` 实现；
- 当前 4 个向量与它完全一致（本次只读验证通过）；
- 它不是生产代码，不被 `agent/app` 导入，也没有测试锁定它；
- 因此当前存在 **三份算法**：Java 生产实现、Python 生成脚本、未来 Python 生产实现；
- A2 不应创建第二套测试数据，但需要决定是否让生成脚本复用生产实现，或增加一致性测试。

---

## 4. Python 当前实现情况

### 4.1 A1 已有内容

`agent/app/rules/models.py`：

- `RuleSnapshotStatus`：`READY` / `DEGRADED` / `UNAVAILABLE`；
- `RuleDetectionType`：`PROMPT` / `PATTERN`；
- `RuleExclusion`；
- `RuleSpec`；
- `RulePayload`。

字段与 Java 契约一致；`extra="allow"` 保留未知字段，`hide_input_in_errors=True` 防止错误信息泄漏正文。

`agent/app/rules/gate.py`：

- `gate_rules(rules_enabled, rules)`；
- `UNAVAILABLE` 不返回任何可执行 item；
- `READY` / `DEGRADED` 返回 items；
- `DEGRADED` 保留 `excluded`；
- 不做 hash 校验。

### 4.2 没有 Canonicalizer

在 `agent/` 下搜索 `canonical`、`sha256`、`hashlib`、`hash-vectors`：

- 没有生产 `canonical.py`；
- 没有 `hashlib` / `sha256` 调用；
- 没有读取 `hash-vectors.json` 的测试；
- 没有 Python 侧的 snapshot hash 重算；
- `PrContextClient` 只记录状态和数量，不校验 hash；
- `ReviewService` 当前完全不消费规则，更没有 hash 校验。

唯一相关的“Python canonical 实现”是 §3.7 的生成脚本，不属于应用代码。

### 4.3 A1 测试现状

已有：

- `agent/tests/test_rule_models.py`；
- `agent/tests/test_rule_gate.py`；
- `agent/tests/test_pr_context_schemas.py` 中的规则字段测试；
- `agent/tests/test_pr_context_client.py` 中的规则解析与日志测试。

没有：

- canonical bytes 测试；
- SHA-256 向量测试；
- Java/Python 字节一致性测试；
- `verify_payload_hash` 测试。

A1 报告记录的 Python 全量基线为 **2753 passed / 8 skipped / 1 warning**；本次调查未重新运行测试。

### 4.4 结论

Python 目前只能“识别”快照，不能“验证”快照。A2 的核心缺口是：

```text
Java canonical bytes / hash  →  Python 无对应实现、无校验、无测试
```

---

## 5. Java / Python 之间的差异

| 维度 | Java 当前 | Python 当前 | A2 需要做什么 |
|---|---|---|---|
| canonical 文本格式 | 已实现 `v1` | 无 | 新增 |
| 排序 | 按 `rule_key` 升序 | A1 保留输入顺序 | 新增排序 |
| 转义 | `\`、`\n`、`\t` | 无 | 新增 |
| null / 空列表 | 空列 | 无 | 对齐 |
| UTF-8 编码 | `getBytes(UTF_8)` | 无 | 新增 `encode("utf-8")` |
| SHA-256 | 小写 hex | 无 | 新增 `hashlib.sha256` |
| hash 范围 | 仅 items | 无 | 仅 items |
| NFC | canonical 不归一化，写入时归一化 | 无 | **不要**在 canonical 中归一化 |
| hash 比较 | `equalsIgnoreCase` | 无 | 大小写不敏感 |
| 向量消费 | Java 测试读取 | 无 | Python 测试读取同一文件 |
| Runtime 校验 | `loadForPrContext` 重算 | 无 | A2 可只提供纯函数，后续接线 |
| 生成脚本 | 无 | 存在非生产实现 | 记录漂移风险 |

---

## 6. A2 推荐实现方案

### 6.1 范围原则

A2 只做：

```text
共享向量
  → Python canonicalizer
  → canonical bytes
  → SHA-256
  → 字节/hash 契约测试
```

A2 **不做**：

- 不修改 A1 已验收的 `models.py`、`gate.py`、`pr_context_client.py`；
- 不修改 `ReviewService` / `build_messages`；
- 不注入 Prompt；
- 不调用 LLM；
- 不实现规则执行；
- 不实现 `rule_execution` 回传；
- 不修改 Java `RuleCanonicalizer` 算法；
- 不修改 `hash-vectors.json`；
- 不修改数据库、SQL、前端；
- 不修改 `DEVELOPMENT_STATUS.md`。

### 6.2 新增模块与 API

建议新增：

```text
agent/app/rules/canonical.py
```

建议公开 API：

```python
FORMAT_VERSION = "v1"

def canonical_text(items: Iterable[RuleSpec]) -> str: ...
def canonical_bytes(items: Iterable[RuleSpec]) -> bytes: ...
def hash_items(items: Iterable[RuleSpec]) -> str: ...
def verify_payload_hash(payload: RulePayload) -> bool | None: ...
```

语义：

- `canonical_text`：返回精确的 `v1` 文本；
- `canonical_bytes`：`canonical_text(...).encode("utf-8")`；
- `hash_items`：`hashlib.sha256(canonical_bytes(...)).hexdigest()`；
- `verify_payload_hash`：
  - `UNAVAILABLE` → 返回 `None`，不校验（hash 可能为空或保留旧值）；
  - `READY` / `DEGRADED` → 返回 `actual.lower() == expected.lower()`；
  - 预期 hash 为空或 `None` → `False`。

### 6.3 算法骨架

```python
from collections.abc import Iterable
import hashlib

from app.rules.models import (
    RulePayload,
    RuleSnapshotStatus,
    RuleSpec,
)

FORMAT_VERSION = "v1"


def _escape(value: str | None) -> str:
    if value is None:
        return ""
    return (
        value.replace("\\", "\\\\")
        .replace("\n", "\\n")
        .replace("\t", "\\t")
    )


def _line(item: RuleSpec) -> str:
    return "\t".join(
        [
            _escape(item.rule_key),
            str(item.rule_version),
            item.category.value,
            item.severity.value,
            _escape(",".join(item.languages)),
            _escape("|".join(item.path_globs)),
            item.detection_type.value,
            _escape(item.title),
            _escape(item.description),
            _escape(item.instruction),
            _escape(item.pattern),
            _escape("|".join(item.references)),
        ]
    )


def canonical_text(items: Iterable[RuleSpec]) -> str:
    ordered = sorted(items, key=lambda item: item.rule_key)
    body = "".join(_line(item) + "\n" for item in ordered)
    return FORMAT_VERSION + "\n" + body


def canonical_bytes(items: Iterable[RuleSpec]) -> bytes:
    return canonical_text(items).encode("utf-8")


def hash_items(items: Iterable[RuleSpec]) -> str:
    return hashlib.sha256(canonical_bytes(items)).hexdigest()
```

注意：

- **不要**在 `_escape` 或 `canonical_text` 中调用 `unicodedata.normalize`；
- 不要排序 `languages` / `path_globs` / `references`；
- 不要使用 `json.dumps`；
- 不要使用 `os.linesep`；
- 不要输出 BOM；
- 不要对 `items` 去重或过滤 `PATTERN`（canonicalizer 只负责字节；类型/状态由 Java 与 A1 gate 负责）。

### 6.4 读取共享向量

测试文件建议：

```text
agent/tests/test_rule_canonical.py
```

路径解析：

```python
REPO_ROOT = Path(__file__).resolve().parents[2]
VECTORS = REPO_ROOT / "test-vectors" / "custom-rules" / "hash-vectors.json"
```

从 `agent/tests/test_rule_canonical.py` 出发：

```text
agent/tests/file.py
  parents[0] = agent/tests
  parents[1] = agent
  parents[2] = repo root
```

要求：

- 文件不存在时测试明确失败，不能静默跳过；
- 断言 `format_version == FORMAT_VERSION`；
- 断言 `vectors` 非空；
- 用 `RuleSpec.model_validate(item)` 解析向量，确保测试走真实 DTO 契约；
- 不把向量复制到测试文件里，避免第二套数据。

### 6.5 字节与 hash 验证方式

对每个 vector：

```python
expected_bytes = vector["canonical"].encode("utf-8")
items = [RuleSpec.model_validate(item) for item in vector["items"]]

assert canonical_bytes(items) == expected_bytes
assert canonical_text(items).encode("utf-8") == expected_bytes
assert hash_items(items) == vector["hash"]
assert hashlib.sha256(expected_bytes).hexdigest() == vector["hash"]
```

跨语言等式：

```text
Java:
  RuleCanonicalizer.canonical(items) == vector["canonical"]
  RuleCanonicalizer.hash(items) == vector["hash"]
  （hash 内部对 canonical UTF-8 bytes 计算 SHA-256）

Python:
  canonical_bytes(items) == vector["canonical"].encode("utf-8")
  hash_items(items) == vector["hash"]
  hash_items == SHA-256(canonical_bytes)

因此：
  Java canonical bytes == Python canonical bytes
  Java SHA-256 == Python SHA-256
```

说明：

- 这不是比较两个 JSON 对象，而是比较**字节序列和摘要**；
- Java 测试当前没有显式 `assertArrayEquals`，但 `hash()` 使用 UTF-8 bytes，且测试断言 hash 等于向量 hash，因此字节被间接锁定；
- 如果要求字面意义的 Java bytes 断言，建议在 A2 的测试阶段只修改 `RuleCanonicalizerTest`（测试代码），增加：

```java
assertArrayEquals(
    vector.path("canonical").asText().getBytes(StandardCharsets.UTF_8),
    RuleCanonicalizer.canonical(items).getBytes(StandardCharsets.UTF_8));
```

- 这属于测试加固，不修改 `RuleCanonicalizer` 算法；是否纳入 A2 由用户决定。

### 6.6 测试矩阵

建议至少覆盖：

| 测试 | 目的 |
|---|---|
| `test_vector_format_version` | 向量文件版本与 `FORMAT_VERSION` 一致 |
| `test_all_vectors_canonical_bytes` | 4 个向量逐字节一致 |
| `test_all_vectors_hash` | 4 个向量 SHA-256 一致 |
| `test_vector_hash_is_consistent` | `vector.hash == SHA-256(vector.canonical bytes)` |
| `test_empty_items` | `[]` → `b"v1\n"` |
| `test_sorting_is_order_independent` | 反转 items 后 bytes/hash 不变 |
| `test_escape_only_backslash_newline_tab` | 只转义三个字符，顺序正确 |
| `test_list_order_is_preserved` | `languages`、`path_globs`、`references` 不排序 |
| `test_null_instruction_and_pattern` | 空列 |
| `test_empty_lists` | 空列 |
| `test_utf8_non_ascii_bytes` | `Café` / `naïve` 的 UTF-8 字节正确 |
| `test_no_nfc_normalization` | 分解形式不被 Python 单方面归一化（需用户确认） |
| `test_ready_and_degraded_hash_match` | `verify_payload_hash` 对 READY/DEGRADED 返回 True |
| `test_unavailable_hash_is_skipped` | `UNAVAILABLE` 返回 `None` |
| `test_hash_mismatch_detected` | 篡改 hash 返回 False |
| `test_hash_comparison_is_case_insensitive` | 大写 hash 与 Java `equalsIgnoreCase` 一致 |
| `test_multidigit_rule_version` | 10/123 的十进制输出 |

### 6.7 防止契约漂移

1. **单一黄金文件**：Java 与 Python 都只消费 `test-vectors/custom-rules/hash-vectors.json`；不得复制第二套向量。
2. **双方断言同一 `canonical` 字节和同一 `hash`**：任何一方单独改算法，至少一方测试失败。
3. **版本断言**：`format_version` 必须等于 `FORMAT_VERSION`；格式升级必须新增 `v2`，不能静默改 `v1`。
4. **哈希自洽测试**：向量文件里的 `hash` 必须等于 `SHA-256(canonical bytes)`，防止手工编辑 `canonical` 忘改 hash。
5. **双套件门禁**：本仓库没有 CI，A2 验收必须手动同时运行：
   - `mvn -o -Dtest=RuleCanonicalizerTest test`（在 `backend/spring-service`）；
   - `python -m pytest -q tests/test_rule_canonical.py`（在 `agent`）。
6. **生成脚本治理**：`generate_hash_vectors.py` 是第三份实现；建议后续让它复用 `app.rules.canonical`，或增加一致性测试。A2 最小实现可先不改它，但必须记录为风险。
7. **禁止对象相等测试**：测试不得只比较 `RuleSpec.model_dump()` 与 `vector["items"]`；必须比较 bytes/hash。

### 6.8 Runtime 接线边界

A2 建议**不**修改 `gate.py` / `ReviewService`，原因：

- A1 已验收，用户明确要求不要修改 A1 代码；
- 当前 Java 已在 `loadForPrContext` 中重算 hash，正常链路不会把坏 hash 的 READY/DEGRADED 快照交给 Python；
- Python 的 hash 校验属于 defense in depth，适合在 12.5 执行阶段接线：
  ```text
  gate_rules(...)
    → verify_payload_hash(payload)
    → 不匹配：视为 UNAVAILABLE / 不执行
  ```
- A2 先交付纯函数和字节契约，避免改变生产行为。

---

## 7. 预计新增和修改文件

| 文件 | 类型 | 说明 |
|---|---|---|
| `agent/app/rules/canonical.py` | 新增 | `v1` canonical 文本、UTF-8 bytes、SHA-256、payload hash 校验 |
| `agent/tests/test_rule_canonical.py` | 新增 | 共享向量、字节、hash、边界测试 |
| `docs/reports/Phase12_4_A2_Implementation_Report.md` | 后续新增 | A2 实施报告（本次不生成） |
| `backend/spring-service/src/test/java/cn/codesentinel/rule/RuleCanonicalizerTest.java` | **可选修改（仅测试）** | 增加显式 UTF-8 bytes 断言；是否纳入 A2 待确认 |

明确不修改：

```text
agent/app/rules/models.py
agent/app/rules/gate.py
agent/app/rules/__init__.py
agent/app/context/pr_context_client.py
agent/app/schemas/pr_context.py
agent/app/services/review_service.py
agent/app/schemas/review.py
backend/spring-service/src/main/java/.../RuleCanonicalizer.java
backend/spring-service/src/main/java/.../RulePayload*.java
test-vectors/custom-rules/hash-vectors.json
db/*.sql
前端
docs/DEVELOPMENT_STATUS.md
```

---

## 8. 风险与需要用户决策的问题

### 8.1 R1（高）NFC 语义与文档冲突

**事实：**

- REV 3.1 §8.4 写“所有字段写入时先做 Unicode NFC 归一化”；
- `RuleCanonicalizer` Javadoc 写“all content is NFC-normalized before hashing”；
- 但 `RuleCanonicalizer.canonical()` 实际不调用 `normalize()`；
- 只有 `RuleValidationService.text()`（写入校验）和 `budgetLength()` 使用 NFC；
- `RuleResolutionService.toResolved()` 直接使用数据库中的字符串，不重新归一化；
- 黄金向量 `unicode-nfc` 的输入已经是 NFC，无法证明 canonicalizer 会归一化。

**影响：**

- 如果 Python 在 canonical 中做 NFC，而 Java 不做，则对于分解形式的旧数据/异常数据，两边 hash 会不同；
- 如果 Python 不做 NFC，而 Java 未来改成做 NFC，则同样会漂移。

**建议：**

- A2 **镜像 Java 实际行为：canonical 不归一化**；
- 把“写入时 NFC”作为上游不变量记录在模块 docstring；
- 增加一个“不归一化”的回归测试，防止 Python 单方面归一化；
- 如果产品决定 canonicalizer 必须归一化，则应修改 Java、升级格式版本并更新黄金向量，不能只在 Python 侧改。

**需要用户确认：** 接受“canonical 不 NFC，NFC 是写入时约束”这一现状，还是要求 A2 同时修改 Java/格式版本？推荐前者。

### 8.2 R2（中）Java 测试没有显式 bytes 断言

- Java 测试断言 canonical 字符串和 hash；
- hash 内部使用 UTF-8 bytes，因此字节被间接锁定；
- 如果验收要求字面意义的 `assertArrayEquals`，需要在 `RuleCanonicalizerTest` 增加一条测试断言；
- 这不修改算法，但属于 Java 测试修改。

**需要用户确认：** A2 是否包含这条测试加固？推荐包含，成本很低。

### 8.3 R3（中）列表分隔符歧义

canonical 使用：

- `languages` join `,`
- `path_globs` join `|`
- `references` join `|`

但 `escape` 不转义 `,` 或 `|`，所以：

```text
["a|b"] 与 ["a", "b"] 生成相同 canonical
["a,b"] 与 ["a", "b"] 生成相同 canonical
```

这不是 SHA-256 碰撞，而是格式层面的表示歧义。Java 校验没有禁止这些字符，黄金向量也没有覆盖。

**影响：**

- hash 不能唯一区分某些列表内容；
- 但 hash 主要用于完整性/重放一致性，不是安全签名；
- 规则由管理员写入，风险有限。

**建议：**

- A2 先镜像 v1，不改变格式；
- 在报告中记录为 v1 已知限制；
- 后续可通过写入校验禁止列表元素包含分隔符，或升级 `v2` 使用长度前缀；不要在 A2 静默改变算法。

### 8.4 R4（中）控制字符与 `\r`

- `RuleValidationService.text()` 拒绝除 `\n` 外的 ISO 控制字符，因此正常规则不含 `\r`、Tab；
- `RuleCanonicalizer.escape()` 不转义 `\r`；
- 黄金向量包含 Tab（测试专用，正常 API 不能写入）；
- Python 必须镜像 Java：只转义三个字符，不额外转义 `\r`；
- 若收到异常 payload，应保持字节一致，或在更高层拒绝，不要在 canonicalizer 中静默清洗。

### 8.5 R5（低）Lone surrogate / 非法 UTF-16

- Java `String.getBytes(UTF_8)` 对非法 surrogate 使用替换字节；
- Python `str.encode("utf-8")` 默认抛出 `UnicodeEncodeError`；
- MySQL utf8mb4 / 正常 JSON 不应产生 lone surrogate；
- 建议 Python 默认 fail-closed（抛错），不要用 `errors="replace"` 静默生成不同字节；
- 如需与 Java 完全一致，需单独决策并加测试。

### 8.6 R6（低）排序的 UTF-16 vs Unicode code point

- Java `String.compareTo` 按 UTF-16 code unit；
- Python `sorted` 按 Unicode code point；
- 合法 `rule_key` 是 ASCII 正则，二者一致；
- 非 ASCII/非法 key 不应进入快照；
- 记录为约束，不需要在 A2 实现 UTF-16 排序。

### 8.7 R7（中）生成脚本是第三份实现

- `generate_hash_vectors.py` 的 `canonical()` 当前与 4 个向量一致；
- 但它不在生产代码中，也没有测试锁定；
- 如果未来修改生产 canonicalizer 而忘记同步生成脚本，重新生成向量可能产生漂移；
- 建议 A2 后让生成脚本复用 `app.rules.canonical`，或增加“生成脚本与生产实现一致”的测试。

### 8.8 R8（中）没有 CI，向量文件未提交

- 仓库没有 `.github` 或其他 CI 配置；
- `test-vectors/custom-rules/hash-vectors.json` 当前是未跟踪文件；
- 契约测试只有在 Java 和 Python 两套测试都运行时才有效；
- A2 验收必须手动运行两套测试；最终 Phase 12 提交时必须把向量文件纳入版本控制。

### 8.9 R9（低）向量覆盖不足

- 没有 null `instruction`、多元素 `path_globs`/`references`、列表乱序、分解 Unicode、多位数版本、`\r` 等；
- A2 可以在不修改现有向量的前提下，用独立单元测试补充这些边界；
- 如果要把它们变成跨语言契约，应向现有 `hash-vectors.json` 增加向量（需同时更新 Java/Python 测试），不要创建第二套文件。

### 8.10 R10（低）`UNAVAILABLE` 的 hash 不可校验

- `RulePayload.withUnavailable()` 保留原 hash/items；
- `unavailable()`（snapshot_missing）使用空 hash、空 items；
- Python `verify_payload_hash` 必须对 `UNAVAILABLE` 返回 `None`，不能把空 hash 当作 mismatch；
- 这与 A1 的“UNAVAILABLE 不是空规则集”语义一致。

### 8.11 需要用户决策的清单

| # | 决策 | 推荐 |
|---|---|---|
| D1 | canonical 是否做 NFC？ | **不做**，镜像 Java 实际行为；NFC 留在写入校验 |
| D2 | 是否增加 Java `assertArrayEquals` bytes 断言？ | **增加**，仅测试 |
| D3 | 列表分隔符歧义是否在 A2 处理？ | **不处理**，记录为 v1 限制，后续升级/校验 |
| D4 | A2 是否接 Runtime hash 校验？ | **不接**，A2 只交付纯函数；12.5 执行前接线 |
| D5 | 是否让生成脚本复用生产 canonicalizer？ | 可作为 A2 后续小任务，不阻塞 A2 |

---

## 9. 本次没有修改代码

### 9.1 未修改

除新增本报告外，本次调查**没有修改**：

- Java 源码、测试、`pom.xml`；
- Python 源码、测试、依赖；
- `agent/app/rules/models.py`、`gate.py`、`pr_context_client.py`；
- `test-vectors/custom-rules/hash-vectors.json`、`generate_hash_vectors.py`；
- 数据库、SQL、迁移；
- 前端；
- Prompt、LLM 调用、ReviewService；
- `docs/DEVELOPMENT_STATUS.md`；
- 任何 Phase 12.2/12.3/12.4-A1 已验收文件。

### 9.2 未执行

- 未执行 Git add / commit / push / merge / reset / clean / checkout / switch / stash；
- 未运行 Maven 编译或测试；
- 未运行 Pytest（A1 全量结果引用自 A1 报告；本次未重跑）；
- 未启动 Spring Boot、Python 服务、MySQL 或 Redis；
- 未执行 SQL；
- 未实现 Canonicalizer；
- 未实现 A2 代码或测试。

### 9.3 只读操作

- `git status` / `git rev-parse` / `git ls-files` 只读查询；
- 读取 AGENTS.md、PROJECT_DESIGN、DEVELOPMENT_WORKFLOW、DEVELOPMENT_STATUS、REV 3.1、A1 报告；
- 读取 Java canonicalizer、snapshot service、resolution service、测试与向量；
- 读取 Python A1 模型、门控与测试；
- 只读 Python 脚本校验 4 个向量的 canonical 字节和 hash，并验证生成脚本与向量一致；
- 导入生成脚本产生的临时 `__pycache__` 已清理，未进入 Git 状态。

---

## 10. 报告保存与最终 Git 状态

报告路径：

```text
docs/reports/Phase12_4_A2_Preflight_Report.md
```

报告生成后再次执行 `git status` 的结果见本次回复末尾；预期为：

- 分支 `feature/phase12-4-python-snapshot-ingestion`；
- HEAD `8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2`；
- 31 个已跟踪修改；
- 未跟踪条目在报告生成后增加 1 个（本报告）；
- 无删除/重命名；
- A1 与 Phase 12.2/12.3 成果仍全部保留。

**结论：** Phase 12.4-A2 的现状调查完成；建议在用户确认 §8.11 的 D1/D2 后进入 A2 实现。当前不自动开始实现，等待审查。
