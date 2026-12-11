# Phase 12.4-A2 实施报告（Python / Java 规则快照 Canonical Hash 一致性）

> 项目：CodeSentinel（代码哨兵）
>
> 阶段：Phase 12.4-A2 — Python / Java 规则快照 Canonical Hash 一致性
>
> 设计依据：`docs/reports/Phase12_1_B_Custom_Rules_Architecture_Design.md`（ACCEPTED REV 3.1）
>
> 预检依据：`docs/reports/Phase12_4_A2_Preflight_Report.md`
>
> 代码基线：`main` @ `8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2` + Phase 12.2/12.3/12.4-A1 未提交工作区
>
> 实施分支：`feature/phase12-4-python-snapshot-ingestion`
>
> 完成日期：2026-11-18
>
> 报告状态：**FINAL**
>
> 最终判定：**PASS**

---

## 0. 结论速览

| 项目 | 结果 |
|---|---|
| A2 功能范围 | 已完成 |
| 新增 Python 源码 | 1 个：`agent/app/rules/canonical.py` |
| 新增 Python 测试 | 1 个：`agent/tests/test_rule_canonical.py` |
| 修改 Java 测试 | 1 个：`RuleCanonicalizerTest.java`（仅测试） |
| 修改 Java 生产代码 | **无** |
| 修改 A1 DTO / Gate / PrContext | **无** |
| 新增 Python 测试 | **23 个，全部通过** |
| 共享哈希向量 | **4 / 4 通过** |
| Java UTF-8 字节断言 | 已增加，5 / 5 通过 |
| 定向 Python 测试 | **103 passed / 0 failed** |
| Python 全量测试 | **2776 passed / 8 skipped / 1 warning / 0 failed**（24.85s） |
| Java Rule 测试 | **99 passed / 0 failed / 0 skipped** |
| Java 全量单元测试 | **670 passed / 0 failed / 0 skipped** |
| `git diff --check` | 存在 1 处**既有**尾随空格（`docs/DEVELOPMENT_STATUS.md:1645`），非本阶段引入；本阶段文件无尾随空格 |
| Git 写操作 | **0 次**（未 add / commit / push / merge） |
| 最终判定 | **PASS，可进入 Phase 12.4-B/C 评审** |

### 0.1 一句话结论

> Phase 12.4-A2 已新增一个与 Java `RuleCanonicalizer` 逐字节一致的 Python canonicalizer；两边测试都读取同一份 `test-vectors/custom-rules/hash-vectors.json`，并同时断言 canonical UTF-8 字节与 SHA-256。4 个共享向量全部通过，Python 全量 2776 个测试和 Java 全量 670 个单元测试均无失败。

---

## 1. 实际修改文件清单

### 1.1 新增文件

| 文件 | 行数 | 用途 |
|---|---:|---|
| `agent/app/rules/canonical.py` | 134 | `v1` canonical 文本、UTF-8 字节、SHA-256、payload hash 校验 |
| `agent/tests/test_rule_canonical.py` | 254 | 共享向量、字节、哈希、Unicode、边界和错误行为测试 |
| `docs/reports/Phase12_4_A2_Implementation_Report.md` | 本文件 | A2 实施报告 |

### 1.2 修改文件

| 文件 | 修改内容 |
|---|---|
| `backend/spring-service/src/test/java/cn/codesentinel/rule/RuleCanonicalizerTest.java` | 在共享向量测试中增加 `assertArrayEquals(expected UTF-8 bytes, actual UTF-8 bytes)`；新增 `StandardCharsets` 和 `assertArrayEquals` 导入。现有断言和测试预期未改变。 |

> 该 Java 测试文件本身仍属于 Phase 12.2 的未跟踪工作区文件（`??`），不是已跟踪文件；A2 只在其内部追加了字节断言。

### 1.3 明确未修改

```text
agent/app/rules/models.py
agent/app/rules/gate.py
agent/app/rules/__init__.py
agent/app/context/pr_context_client.py
agent/app/schemas/pr_context.py
agent/app/services/review_service.py
agent/app/schemas/review.py
backend/spring-service/src/main/java/cn/codesentinel/rule/RuleCanonicalizer.java
backend/spring-service/src/main/java/cn/codesentinel/rule/RulePayload.java
backend/spring-service/src/main/java/cn/codesentinel/rule/RulePayloadItem.java
test-vectors/custom-rules/hash-vectors.json
test-vectors/custom-rules/generate_hash_vectors.py
数据库 / SQL / Migration
前端
docs/DEVELOPMENT_STATUS.md
```

### 1.4 开工前 / 完成后 Git 状态

| 时点 | 分支 | HEAD | 已跟踪修改 | 未跟踪 | 合计 | 删除/重命名 |
|---|---|---|---:|---:|---:|---:|
| A2 开工前 | `feature/phase12-4-python-snapshot-ingestion` | `8d984fb9` | 31 | 43 | 74 | 0 |
| A2 实现后、报告生成前 | 同上 | `8d984fb9` | 31 | 44 | 75 | 0 |
| 报告生成后 | 同上 | `8d984fb9` | 31 | 45 | 76 | 0 |

说明：

- `agent/app/rules/canonical.py` 位于已存在的未跟踪目录 `agent/app/rules/` 内，因此目录条目数量只增加测试文件和报告；
- `agent/tests/test_rule_canonical.py` 是新增的未跟踪文件；
- `docs/reports/Phase12_4_A2_Implementation_Report.md` 是本报告；
- 全程无 `D`（删除）或 `R`（重命名）；
- 未覆盖、删除或清理任何原有未提交文件。

---

## 2. Python API 设计及行为

### 2.1 模块

```text
agent/app/rules/canonical.py
```

### 2.2 公开 API

```python
FORMAT_VERSION = "v1"

def canonical_text(items: Iterable[RuleSpec]) -> str
def canonical_bytes(items: Iterable[RuleSpec]) -> bytes
def hash_items(items: Iterable[RuleSpec]) -> str
def verify_payload_hash(payload: RulePayload) -> bool | None
```

### 2.3 行为

| 函数 | 行为 |
|---|---|
| `canonical_text` | 返回完整的 `v1\n` + 每项一行 Tab 文本；items 按 `rule_key` 升序排序 |
| `canonical_bytes` | 返回 `canonical_text(...).encode("utf-8")`，无 BOM |
| `hash_items` | 返回 `hashlib.sha256(canonical_bytes(...)).hexdigest()`，小写十六进制 |
| `verify_payload_hash` | `UNAVAILABLE` 返回 `None`；其余状态比较 `payload.hash.lower()` 与重算 hash，返回 `bool` |

### 2.4 精确格式

```text
v1\n
每项：
  esc(rule_key) \t
  rule_version \t
  category \t
  severity \t
  esc(join(languages, ",")) \t
  esc(join(path_globs, "|")) \t
  detection_type \t
  esc(title) \t
  esc(description) \t
  esc(instruction) \t
  esc(pattern) \t
  esc(join(references, "|")) \n
```

### 2.5 关键约束

- 只排序 `items`，排序键为 `rule_key`；
- `languages`、`path_globs`、`references` 保持输入顺序，不排序；
- 只转义 `\`、`\n`、`\t`，且先转义反斜杠；
- `None` 字符串输出为空列；
- 空列表 join 后输出为空列；
- `rule_version` 使用十进制字符串；
- 不做 NFC 归一化；
- 不使用 `json.dumps`；
- 不使用 `os.linesep`；
- 不引入第三方依赖；
- 不改变 A1 DTO、Gate、PrContext 的行为。

### 2.6 `verify_payload_hash` 的语义

`verify_payload_hash(payload)` 接收 A1 的 `RulePayload`：

| payload 状态 | 返回 |
|---|---|
| `READY` | `True` / `False` |
| `DEGRADED` | `True` / `False` |
| `UNAVAILABLE` | `None`（不可验证，不当作 mismatch） |
| 非 `RulePayload` | 抛出 `TypeError` |

比较使用 `payload.hash.lower()`，对应 Java `String.equalsIgnoreCase`。空 hash 自然返回 `False`。

### 2.7 错误行为

- `canonical_text(None)`、字符串、非可迭代对象 → `TypeError`，消息包含 `iterable of RuleSpec`；
- 列表元素不是 `RuleSpec`（例如 dict） → `TypeError`，消息包含 `RuleSpec`；
- `verify_payload_hash` 收到非 `RulePayload` → `TypeError`，消息包含 `RulePayload`；
- 以上均为调用方契约错误，不静默跳过、不生成部分 hash。

---

## 3. 与 Java v1 的逐项一致性说明

以 `RuleCanonicalizer.java` 的实际代码为唯一行为基准。

| 维度 | Java 实际实现 | Python 实现 | 一致性 |
|---|---|---|---|
| 格式版本 | `v1` + `\n` | 相同 | ✅ |
| 格式类型 | Tab 分隔文本，非 JSON | 相同 | ✅ |
| item 排序 | `Comparator.comparing(RulePayloadItem::ruleKey)` | `sorted(..., key=rule_key)` | ✅（合法 key 为 ASCII） |
| 列顺序 | 12 列，见 §2.4 | 相同 | ✅ |
| `rule_version` | `StringBuilder.append(int)` | `str(int)` | ✅ |
| `category` / `severity` | Java enum 名称 | Python enum `.value` | ✅ |
| `detection_type` | Java enum 名称 | Python enum `.value` | ✅ |
| languages 分隔 | `String.join(",", ...)` | `",".join(...)` | ✅ |
| path_globs 分隔 | `String.join("|", ...)` | `"|".join(...)` | ✅ |
| references 分隔 | `String.join("|", ...)` | `"|".join(...)` | ✅ |
| 列表顺序 | 保持原序，不排序 | 保持原序，不排序 | ✅ |
| 转义字符 | `\`、`\n`、`\t` | 相同 | ✅ |
| 转义顺序 | 先 `\`，再 `\n`，再 `\t` | 相同 | ✅ |
| null 字符串 | `escape(null)` → `""` | `_escape(None)` → `""` | ✅ |
| null 列表 | 构造器转为空列表 | A1 DTO 默认空列表 | ✅ |
| 空列表 | join 后为空列 | 相同 | ✅ |
| 行尾 | 每项末尾 `\n` | 相同 | ✅ |
| 编码 | `getBytes(StandardCharsets.UTF_8)` | `.encode("utf-8")` | ✅ |
| 哈希 | SHA-256 | `hashlib.sha256` | ✅ |
| 输出大小写 | 小写十六进制 | `.hexdigest()` 小写 | ✅ |
| 哈希覆盖范围 | 仅 `items` | 仅 `items` | ✅ |
| NFC | `canonical()` 不归一化 | 不归一化 | ✅ |
| 哈希比较 | `equalsIgnoreCase` | `.lower() ==` | ✅ |

### 3.1 关于 NFC 的重要说明

预检已确认：

- `RuleCanonicalizer` Javadoc 声称 “all content is NFC-normalized before hashing”；
- 但 `canonical()` 实际没有调用 `Normalizer.normalize()`；
- NFC 仅存在于 `RuleValidationService.text()` 的写入校验和 `budgetLength()`；
- 黄金向量 `unicode-nfc` 的输入本身已经是 NFC，不能证明 canonicalizer 会归一化。

A2 的选择是**镜像 Java 实际行为：Python canonicalizer 不执行 NFC**。测试 `test_nfc_and_nfd_are_not_normalized` 明确锁定该行为。

### 3.2 关于 `\r` 的说明

Java `escape()` 不转义 `\r`，Python 也不转义。测试 `test_carriage_return_is_not_escaped` 锁定该行为。生产写入校验通常会拒绝除 `\n` 外的控制字符，因此正常规则不会包含 `\r`；canonicalizer 本身不做额外清洗。

---

## 4. 4 个共享向量测试结果

共享文件：

```text
test-vectors/custom-rules/hash-vectors.json
```

每个 vector 都断言：

1. `canonical_text(items) == vector["canonical"]`
2. `canonical_bytes(items) == vector["canonical"].encode("utf-8")`
3. `hash_items(items) == vector["hash"]`
4. `hashlib.sha256(vector["canonical"].encode("utf-8")).hexdigest() == vector["hash"]`

| # | name | items | canonical UTF-8 字节数 | 预期 SHA-256 | 结果 |
|---|---|---:|---:|---|---|
| 1 | `empty` | 0 | 3 | `2d27fbdf4e8ca207afbfa388ca9172fbcc6c70e534af2476b3b704f87debadcf` | PASS |
| 2 | `single-basic` | 1 | 164 | `d54ca12a54f8859f6555bf8b1de40985f8c0c003639076890d2a633b5e93d569` | PASS |
| 3 | `escaping-and-sorting` | 2 | 254 | `c6d6f82f19cc7aa6d0e00460b5d23c498eb04b95d7319729b6e78b8845ce4d0b` | PASS |
| 4 | `unicode-nfc` | 1 | 128 | `15fca84c0e9e7a445e9b62deb0aa9a3948b449bac33c87bb4bd9e3abcea91735` | PASS |

测试命令与结果：

```text
cd agent
python -m pytest -q tests/test_rule_canonical.py
```

```text
23 passed in 0.11s
```

其中共享向量测试本身为：

```text
TestSharedVectors::test_format_version_and_vectors_are_present
TestSharedVectors::test_every_vector_reproduces_text_bytes_and_hash
```

---

## 5. UTF-8 字节级验证结果

### 5.1 Java 侧

在 `RuleCanonicalizerTest.shouldReproduceEverySharedHashVector()` 中新增：

```java
assertArrayEquals(
        vector.path("canonical").asText()
                .getBytes(StandardCharsets.UTF_8),
        RuleCanonicalizer.canonical(items)
                .getBytes(StandardCharsets.UTF_8),
        "canonical byte mismatch: " + vector.path("name").asText());
```

结果：

```text
Tests run: 5, Failures: 0, Errors: 0, Skipped: 0
```

### 5.2 Python 侧

```python
expected_bytes = vector["canonical"].encode("utf-8")
assert canonical_text(items) == vector["canonical"]
assert canonical_bytes(items) == expected_bytes
assert hash_items(items) == vector["hash"]
assert hashlib.sha256(expected_bytes).hexdigest() == vector["hash"]
```

### 5.3 跨语言等式

```text
Java:
  RuleCanonicalizer.canonical(items)
    == vector["canonical"]
  RuleCanonicalizer.canonical(items).getBytes(UTF_8)
    == vector["canonical"].getBytes(UTF_8)

Python:
  canonical_text(items) == vector["canonical"]
  canonical_bytes(items) == vector["canonical"].encode("utf-8")

因此:
  Java UTF-8 canonical bytes == Python UTF-8 canonical bytes

并且:
  Java SHA-256(canonical bytes) == vector["hash"]
  Python SHA-256(canonical bytes) == vector["hash"]
```

4 个向量的 Java 字节断言和 Python 字节断言全部通过；不是 JSON 对象比较，而是 canonical 字符串的 UTF-8 字节比较与 SHA-256 比较。

---

## 6. Unicode / NFC / NFD 测试结果

### 6.1 共享向量

`unicode-nfc` 向量包含：

- `title = "Café rule"`
- `description = "naïve"`

Python 测试断言：

```text
Café 的 UTF-8 字节包含 C3 A9
naïve 的 UTF-8 字节包含 C3 AF
```

结果：PASS。

### 6.2 NFC / NFD 不归一化

测试 `test_nfc_and_nfd_are_not_normalized`：

```python
nfc = spec(title="Café")          # U+00E9
nfd = spec(title="Cafe\u0301")    # U+0065 U+0301
```

断言：

1. `unicodedata.normalize("NFC", nfd.title) == nfc.title`；
2. `canonical_text([nfc]) != canonical_text([nfd])`；
3. `canonical_bytes([nfc]) != canonical_bytes([nfd])`；
4. `hash_items([nfc]) != hash_items([nfd])`；
5. NFD 的 canonical 字节中包含 `b"Cafe\xcc\x81"`。

结果：PASS。

这证明 Python canonicalizer 不会把 NFD 主动归一化为 NFC；与 Java `canonical()` 的实际行为一致。

---

## 7. 边界测试覆盖情况

新增测试共 23 个，分为 4 个测试类。

| 测试类 | 数量 | 覆盖内容 |
|---|---:|---|
| `TestSharedVectors` | 2 | 格式版本、4 个共享向量的 text / bytes / hash |
| `TestCanonicalText` | 10 | 空 items、排序、列表顺序、转义、`\r`、空值、Unicode、NFC/NFD、多位数版本、小写 hex |
| `TestVerifyPayloadHash` | 6 | READY、DEGRADED、UNAVAILABLE、篡改 hash、空 hash、大小写 |
| `TestInvalidInput` | 5 | 非 RuleSpec、None、字符串、非可迭代、非 RulePayload |

### 7.1 关键边界

| 场景 | 预期 | 结果 |
|---|---|---|
| 空 items | `v1\n` / 3 bytes / 固定 hash | PASS |
| 输入顺序倒置 | bytes 与 hash 不变 | PASS |
| `languages` / `path_globs` / `references` 乱序 | 保持原序，hash 不同 | PASS |
| `a\b\nc\td` | `a\\b\nc\td`（只转义三种字符且顺序正确） | PASS |
| `a\rb` | `\r` 原样保留 | PASS |
| 空字符串 + 空列表 + `instruction=None` + `pattern=None` | 空列 | PASS |
| `Café` / `naïve` | UTF-8 字节正确 | PASS |
| NFC vs NFD | 不归一化，hash 不同 | PASS |
| `rule_version=123` | 十进制 `123` | PASS |
| hash 输出 | 64 位小写十六进制 | PASS |
| 错误 hash | `verify_payload_hash` 返回 `False` | PASS |
| 大写正确 hash | `verify_payload_hash` 返回 `True` | PASS |
| `UNAVAILABLE` + 任意 hash | 返回 `None` | PASS |
| 非 RuleSpec 元素 | 清晰 `TypeError` | PASS |

### 7.2 未覆盖或不在 A2 范围

以下输入在 Java v1 中没有独立契约，A2 未自行发明兼容规则：

- lone surrogate / 非法 UTF-16；
- 列表元素包含 `,` 或 `|` 导致的格式歧义；
- 重复 `rule_key`；
- 空 `title` / `description` 的生产合法性（Java 写入校验会拒绝；canonicalizer 本身可处理空串）；
- `rule_key` 非 ASCII 的排序；
- Java 与 Python JSON 反序列化 coercions 的差异（例如数字/布尔到字符串）。

这些在 §10 记录为已知限制。

---

## 8. Java 测试增强情况

### 8.1 修改文件

```text
backend/spring-service/src/test/java/cn/codesentinel/rule/RuleCanonicalizerTest.java
```

### 8.2 修改内容

新增导入：

```java
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
```

在 `shouldReproduceEverySharedHashVector()` 的 canonical 字符串断言之后新增：

```java
assertArrayEquals(
        vector.path("canonical").asText()
                .getBytes(StandardCharsets.UTF_8),
        RuleCanonicalizer.canonical(items)
                .getBytes(StandardCharsets.UTF_8),
        "canonical byte mismatch: " + vector.path("name").asText());
```

### 8.3 约束遵守

- 未修改 Java 生产代码；
- 未改变现有测试预期；
- 未修改共享向量；
- 未新增 Java 运行时逻辑；
- 现有测试结构适合增加该断言，因此没有重构。

### 8.4 执行结果

```text
mvn -q -o -Dtest=RuleCanonicalizerTest test
```

```text
Tests run: 5, Failures: 0, Errors: 0, Skipped: 0
```

---

## 9. 完整测试命令和真实结果

以下均为本次实际执行结果，未引用历史测试结果。

### 9.1 新增 Python canonical 测试

```text
cd D:\opencode\CodeSentinel\agent
python -m pytest -q tests/test_rule_canonical.py
```

```text
23 passed in 0.11s
```

> 开发过程中首次运行曾出现 2 个测试自身的期望字符串笔误（`endswith` 断言和空列 Tab 数量），修正测试后重新运行得到上述最终结果；实现代码未因测试失败而改变语义。

### 9.2 相关 rules / PrContext 测试

```text
python -m pytest -q tests/test_rule_canonical.py tests/test_rule_models.py tests/test_rule_gate.py tests/test_pr_context_schemas.py tests/test_pr_context_client.py
```

```text
103 passed in 0.52s
```

### 9.3 Python 全量测试

```text
python -m pytest -q
```

```text
2776 passed, 8 skipped, 1 warning in 24.85s
```

warning 为既有的 `StarletteDeprecationWarning`（`httpx` / `starlette.testclient`），与 A2 无关。

### 9.4 Java Canonicalizer 测试

```text
cd D:\opencode\CodeSentinel\backend\spring-service
mvn -q -o -Dtest=RuleCanonicalizerTest test
```

surefire 报告：

```text
Tests run: 5, Failures: 0, Errors: 0, Skipped: 0
```

### 9.5 Java Rule 相关测试

```text
mvn -q -o "-Dtest=RuleApiGuardTest,RuleBindingServiceTest,RuleCanonicalizerTest,RuleDefinitionServiceTest,RuleExecutionServiceTest,RuleFindingValidatorTest,RuleResolutionServiceTest,RuleSetServiceTest,RuleSnapshotServiceTest,RuleValidationServiceTest" test
```

汇总 surefire 报告：

```text
TOTAL tests=99 failures=0 errors=0 skipped=0
```

### 9.6 Java 全量单元测试

```text
mvn -q -o test
```

汇总 60 个 surefire 报告：

```text
reports=60 TOTAL tests=670 failures=0 errors=0 skipped=0
```

日志中出现若干 `ERROR` 行（例如 Redis 连接失败、Webhook 非法 JSON），均为负向测试的预期日志，不是测试失败。

### 9.7 `git diff --check`

```text
git diff --check
```

结果：退出码 1，输出包含：

```text
docs/DEVELOPMENT_STATUS.md:1645: trailing whitespace.
```

该尾随空格属于既有未提交修改，A2 未修改 `docs/DEVELOPMENT_STATUS.md`。另有若干 `LF will be replaced by CRLF` 的 Git 换行提示，也是既有工作区状态。

本阶段新增/修改文件的独立检查：

```text
agent/app/rules/canonical.py:            trailing whitespace: none
agent/tests/test_rule_canonical.py:      trailing whitespace: none
RuleCanonicalizerTest.java:              trailing whitespace: none
```

---

## 10. 未解决问题和已知限制

### 10.1 Javadoc / 设计文档与 Java 实际 NFC 行为不一致

- `RuleCanonicalizer` Javadoc 和 REV 3.1 §8.4 写“哈希前 NFC”；
- Java `canonical()` 实际不执行 NFC；
- A2 按要求没有修改 Java 生产代码，也没有在 Python 中擅自加入 NFC；
- `canonical.py` docstring 已记录“NFC 是写入时约束，canonical 不归一化”；
- 后续应单独决定是修正 Javadoc/设计文字，还是升级 canonical 格式并同步修改 Java、Python 和共享向量。当前不阻塞 A2。

### 10.2 v1 列表分隔符歧义

`languages` 使用 `,`、`path_globs` / `references` 使用 `|`，但 `escape()` 不转义这些分隔符。因此：

```text
["a|b"] 与 ["a", "b"] 生成相同 canonical
["a,b"] 与 ["a", "b"] 生成相同 canonical
```

A2 未改变 v1 格式。该问题属于格式层歧义，不是 SHA-256 碰撞；当前规则由管理员写入，风险有限。后续可通过写入校验禁止分隔符或升级 `v2`。

### 10.3 控制字符

- canonicalizer 只转义 `\`、`\n`、`\t`；
- `\r` 原样保留；
- 生产写入校验 `RuleValidationService.text()` 会拒绝除 `\n` 外的 ISO 控制字符；
- 若未来出现绕过写入校验的异常 payload，canonicalizer 不会静默清洗，保持与 Java 一致的字节行为。

### 10.4 Lone surrogate / 非法 UTF-16

- Java `String.getBytes(UTF_8)` 对非法 surrogate 使用替换字节；
- Python `str.encode("utf-8")` 默认抛出 `UnicodeEncodeError`；
- MySQL utf8mb4 / 正常 JSON 不应产生 lone surrogate；
- A2 选择 fail-closed，不使用 `errors="replace"` 伪造 Java 字节；
- 该差异未在 A2 中解决，属于极端异常输入。

### 10.5 排序的 UTF-16 vs Unicode code point

- Java `String.compareTo` 按 UTF-16 code unit；
- Python `sorted` 按 Unicode code point；
- 合法 `rule_key` 受 `^[A-Z][A-Z0-9_-]{2,63}$` 限制，全部为 ASCII，因此二者一致；
- 非 ASCII / 非法 key 不应进入快照，A2 不实现 UTF-16 排序。

### 10.6 没有 CI

仓库当前没有 CI。A2 的跨语言契约依赖手动同时运行：

```text
mvn -o -Dtest=RuleCanonicalizerTest test
python -m pytest -q tests/test_rule_canonical.py
```

在任何提交/合并前应把这两条命令纳入 Phase 12.4 验收清单。

### 10.7 共享向量仍是未跟踪文件

`test-vectors/custom-rules/hash-vectors.json` 与 `generate_hash_vectors.py` 当前仍是未跟踪文件。A2 未提交任何内容；最终 Phase 12 提交时必须把向量文件纳入版本控制，否则跨语言契约无法在干净检出中运行。

### 10.8 `generate_hash_vectors.py` 仍是第三份实现

该脚本内含独立 canonical 实现，当前与 4 个向量一致，但不在生产代码中，也没有测试锁定。A2 按要求没有重构它。后续可让其复用 `app.rules.canonical`，或增加“生成脚本与生产实现一致”的测试。

### 10.9 Runtime 尚未接线

A2 只交付纯函数。`gate_rules()`、`ReviewService`、Prompt 构建均未调用 `verify_payload_hash`。当前 Java `loadForPrContext()` 已在服务端重算 hash 并对 mismatch 返回 `UNAVAILABLE`，因此正常链路已有第一道校验；Python 侧校验属于纵深防御，建议在 Phase 12.5 执行/渲染前接线。

### 10.10 Python DTO 与 Jackson coercion 的差异

Python `RuleSpec` 对 `list[str]`、enum、int 的校验规则与 Jackson 并非完全等价（例如某些数字/布尔 coercion）。A2 的 canonicalizer 只消费已通过 A1 DTO 校验的 `RuleSpec`；这类差异属于 A1 输入契约问题，不影响共享向量和正常 Java 输出。

---

## 11. 意外修改检查

### 11.1 修改范围

本阶段实际改动仅包括：

```text
新增:
  agent/app/rules/canonical.py
  agent/tests/test_rule_canonical.py
  docs/reports/Phase12_4_A2_Implementation_Report.md

修改（仅测试）:
  backend/spring-service/src/test/java/cn/codesentinel/rule/RuleCanonicalizerTest.java
```

### 11.2 未发生的修改

- 未修改 A1 的 `models.py`、`gate.py`、`pr_context_client.py`、`pr_context.py`；
- 未修改 Java 生产 `RuleCanonicalizer` / `RulePayload` / `RulePayloadItem`；
- 未修改 `test-vectors/custom-rules/hash-vectors.json`；
- 未修改 `generate_hash_vectors.py`；
- 未修改数据库、SQL、Migration；
- 未修改前端；
- 未修改 Prompt / LLM / ReviewService；
- 未修改 `docs/DEVELOPMENT_STATUS.md`；
- 未执行任何 Git 写操作。

### 11.3 最终 Git 状态

```text
branch: feature/phase12-4-python-snapshot-ingestion
HEAD:   8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2
modified: 31
untracked: 45
deleted/renamed: 0
```

`git diff --check` 的唯一尾随空格位于既有的 `docs/DEVELOPMENT_STATUS.md:1645`，不是本阶段引入；本阶段新增/修改文件均无尾随空格。

**结论：Phase 12.4-A2 已完成并通过定向、全量和跨语言契约验证；未提交、未推送，等待 ChatGPT 审查和用户验收。**
