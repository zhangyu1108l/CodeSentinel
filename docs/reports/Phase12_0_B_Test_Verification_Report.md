# Phase 12.0-B：PR #9 合并前测试验证报告

> 项目：CodeSentinel（代码哨兵）
> 阶段：Phase 12.0-B — PR #9 合并前测试验证
> 验证日期：2026-11-16（Asia/Shanghai）
> 验证对象：PR #9 `feat(dashboard): add review history and quality insights`
> 代码基线：`phase11/dashboard` @ `57289fa341121403af8b322444be81e80d388db8`
> 验证性质：**实际执行验证**。本轮真实运行了 Java 单元测试、MySQL Testcontainers 集成测试和前端四项检查。
> 范围约束：未修改业务代码、测试代码、配置文件；未启用 Acceptance DB IT；未连接外部/生产数据库；未执行 `git add/commit/push/merge`；未合并 PR #9；未开始 Phase 12.2。

---

## 0. 结论速览

| 维度 | 本轮结果 |
|---|---|
| 执行环境 | **可用**：JDK 21.0.8、Maven 3.9.4、Node 24.14.0、npm 11.9.0、Docker 29.6.2 |
| Java 单元测试 | **PASS**：538 tests / 0 failures / 0 errors / 0 skipped |
| MySQL Testcontainers IT | **PASS**：77 discovered / 65 executed & passed / 12 skipped（Acceptance 按约束未启用） / 0 failures / 0 errors |
| 前端 type-check | **PASS** |
| 前端 lint:check | **PASS**：0 warnings / 0 errors |
| 前端 test:unit | **PASS**：16 files / 150 tests / 0 failures |
| 前端 build | **PASS**：1758 modules transformed，构建产物生成 |
| 测试失败数 | **0** |
| Testcontainers | 实际启动 `mysql:8.0.46`，至少 3 个独立实例，随机端口，测试后清理 |
| PR #9 | **OPEN**、`merged=false`、`mergeable_state=clean`、head `57289fa`，本轮未合并 |
| **最终结论** | **PASS** |

一句话结论：

> **本轮所有要求的测试范围均已实际执行并通过：Java 538/538、MySQL IT 65/65（Acceptance 12 个按安全约束跳过）、前端 type-check / lint / 150 个单元测试 / build 全部通过。未发现代码失败项；Acceptance DB IT 未启用属于任务约束，不构成失败。**

---

## 1. 验证环境与执行方式

### 1.1 环境与工具链

环境检查时间：**2026-11-16 19:35:39**（命令见 `backend/spring-service/target/phase12_0_b_env.log`）。

| 项目 | 实际值 |
|---|---|
| 操作系统 | Windows 11（`win32`） |
| 工作目录 | `D:\opencode\CodeSentinel` |
| 当前分支 | `phase11/dashboard` |
| 当前 HEAD | `57289fa341121403af8b322444be81e80d388db8` |
| JDK | Oracle JDK `21.0.8`（`C:\Program Files\Java\jdk-21`） |
| Maven | Apache Maven `3.9.4`（`D:\develop\develop\apache-maven-3.9.4`） |
| Maven Wrapper | 不存在；使用系统 Maven |
| Node | `v24.14.0` |
| npm | `11.9.0` |
| Docker Client | `29.6.2`，API `1.55` |
| Docker Server | Docker Desktop `4.84.0`，Engine `29.6.2`，`linux/amd64` |
| Testcontainers | `2.0.3`（运行日志） |
| Ryuk | `0.13.0` |
| MySQL 镜像 | `mysql:8.0.46` |
| 前端测试/构建 | Vitest `4.1.12`、Vite `8.3.7` |

### 1.2 命令执行通道

harness 的默认 `shell` 工具仍存在宿主级启动故障：

```text
failed to spawn C:\Program Files\WindowsApps\Microsoft.PowerShell_7.7.0.0_x64__8wekyb3d8bbwe\pwsh.EXE:
OS Error -1073283067 (FormatMessageW() returned error 317)
```

该故障发生在进程启动层，导致 `shell` 工具无法执行任何命令。为完成测试，本轮通过本机 OpenCode HTTP API 创建 `cmd.exe` PTY，把真实命令交给 `cmd.exe` 执行，并将 stdout/stderr 重定向到 `target/` 下的日志文件。**测试命令是实际执行的，不是读取历史报告或模拟结果。**

相关说明：

- PTY 进程返回了真实退出码（0/非 0）。
- 每个测试套件都有独立的开始/结束时间和完整输出日志。
- 本轮没有修改 harness 配置，也没有修复/重装 PowerShell；PTY 是可用的非破坏性替代通道。

### 1.3 Docker 环境

`docker version` 在 19:35:39 成功返回 Client 与 Server 信息，Server 端为 Linux 容器模式，Docker Desktop 正常运行。这是后续 Testcontainers 能启动 MySQL 的前提。

### 1.4 本轮完整日志

| 内容 | 路径 |
|---|---|
| 环境检查 | `backend/spring-service/target/phase12_0_b_env.log` |
| Java 单元测试完整输出 | `backend/spring-service/target/phase12_0_b_mvn_test.log` |
| Java 单元测试汇总 | `backend/spring-service/target/phase12_0_b_mvn_test_summary.txt` |
| MySQL IT 完整输出 | `backend/spring-service/target/phase12_0_b_mvn_mysql_it.log` |
| MySQL IT 汇总 | `backend/spring-service/target/phase12_0_b_mvn_mysql_it_summary.txt` |
| 执行前 failsafe 快照 | `backend/spring-service/target/phase12_0_b_failsafe_before.log` |
| 执行前 surefire 快照 | `backend/spring-service/target/phase12_0_b_surefire_before.log` |
| 本次 Failsafe XML | `backend/spring-service/target/failsafe-reports/TEST-*.xml` |
| 本次 Failsafe 汇总 | `backend/spring-service/target/failsafe-reports/failsafe-summary.xml` |
| 前端 type-check | `target/phase12_0_b_frontend_type-check.log` |
| 前端 lint | `target/phase12_0_b_frontend_lint.log` |
| 前端单元测试 | `target/phase12_0_b_frontend_test-unit.log` |
| 前端构建 | `target/phase12_0_b_frontend_build.log` |

`target/` 与 `frontend/dist/` 为被 Git 忽略的构建/测试产物；本轮唯一修改的仓库文件是本报告。

---

## 2. Java 单元测试

### 2.1 执行命令

```bat
cd /d D:\opencode\CodeSentinel\backend\spring-service
mvn.cmd test
```

实际通过 `cmd.exe` 调用系统 Maven：

```text
D:\develop\develop\apache-maven-3.9.4\bin\mvn.cmd test
```

### 2.2 执行时间

| 项目 | 时间 |
|---|---|
| 开始 | 2026-11-16 19:36:09.50 |
| 结束 | 2026-11-16 19:36:38.59 |
| 墙钟耗时 | 约 29.1 秒 |
| Maven `Total time` | 26.831 秒 |

### 2.3 结果

| 指标 | 数值 |
|---|---:|
| 测试类（本轮新生成的 surefire XML） | 46 |
| Tests run（总数） | **538** |
| Passed（通过） | **538** |
| Failures（失败） | **0** |
| Errors（错误） | **0** |
| Skipped（跳过） | **0** |
| Maven 退出码 | **0** |
| 构建结果 | **BUILD SUCCESS** |

原始汇总行：

```text
[INFO] Tests run: 538, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Total time:  26.831 s
MVN_EXIT=0
ENDED=2026/11/16 ... 19:36:38.59
```

### 2.4 覆盖范围

本轮 46 个单元测试类覆盖了：

- 应用启动与 Spring 上下文：`CodeSentinelApplicationTests`
- Webhook 与签名：`WebhookControllerTest`、`WebhookSignatureVerifierTest`
- GitHub Client / JWT / PR / Commit / File / Comment：`Github*Test`、`ReviewComment*Test`
- 任务与结果：`ReviewTaskServiceTest`、`ReviewTaskProducerTest`、`ReviewResultServiceTest`、`ReviewResultPublishServiceTest`、`ReviewHistoryServiceTest`
- Dashboard Controller / Filter：`DashboardReviewControllerTest`、`DashboardReviewDetailControllerTest`、`DashboardStatisticsControllerTest`、`DashboardLocalAccessFilterTest`、`DashboardLocalAccessFilterTomcatTest`
- History / Statistics / PR Context：`ReviewHistory*Test`、`ReviewStatisticsServiceTest`、`PrContextServiceTest`
- 配置、安全、持久化与模型：`ReviewContextPropertiesTest`、`InternalToken*Test`、`UniqueKeyViolationClassifierTest`、`ReviewTaskTest` 等

### 2.5 说明

1. 本轮执行的是 `mvn test`，**没有执行 `mvn clean`**。编译阶段输出 `Nothing to compile - all classes are up to date`，属于增量编译；随后测试和打包均成功。工作区源码在本轮之前已编译，且本轮未修改源码。
2. 在 19:37 启动的 `mvn -Pmysql-it verify` 生命周期中，Surefire 再次执行了同一批 538 个单元测试，结果仍为 **538 / 0 / 0 / 0**，可作为第二次独立确认。
3. 两次执行都会重写 `target/surefire-reports/TEST-*.xml`；本报告使用 19:36 运行结束时生成的汇总快照（46 个文件、538 个测试）作为 `mvn test` 的直接证据，并用 19:37 的 IT 日志交叉确认。

### 2.6 失败分析

**无失败项。** 不存在需要修复的 Java 单元测试失败。

---

## 3. MySQL Testcontainers 集成测试

### 3.1 前置检查

Docker 在 19:35:39 已验证：

```text
Client: 29.6.2 (API 1.55)
Server: Docker Desktop 4.84.0, Engine 29.6.2, linux/amd64
```

### 3.2 执行命令

```bat
cd /d D:\opencode\CodeSentinel\backend\spring-service
mvn.cmd -Pmysql-it verify
```

未附加 `-Dcodesentinel.acceptance.db=true`，未提供任何外部数据库 URL、用户名或密码。

### 3.3 Profile 与测试发现

- `mysql-it` 是显式启用的 Maven Profile，未默认激活。
- Failsafe 仅在该 Profile 中绑定 `integration-test` 与 `verify`。
- Failsafe includes 为 `**/*IT.java`。
- 普通 `mvn verify` 不会执行 Failsafe；本次明确使用 `-Pmysql-it`，因此 Failsafe 实际运行。
- 仓库中共有 **10 个具体 `*IT.java`**；另有 1 个抽象支撑类 `ReviewHistoryMySqlTestBase` 不计入测试类。

### 3.4 执行时间

| 项目 | 时间 |
|---|---|
| 开始 | 2026-11-16 19:37:24.70 |
| 结束 | 2026-11-16 19:40:24.19 |
| 墙钟耗时 | 约 2 分 59.5 秒 |
| Maven `Total time` | 02:57 min |

其中：

- Surefire 单元测试阶段：约 19:37:24–19:37:53；
- Failsafe 集成测试阶段：约 19:37:54–19:40:23。

### 3.5 结果总览

| 指标 | 数值 |
|---|---:|
| Failsafe 发现的测试总数 | **77** |
| 实际执行并通过的 Testcontainers 测试 | **65** |
| Failures | **0** |
| Errors | **0** |
| Skipped | **12**（全部属于 `ReviewStatisticsAcceptanceDbIT`） |
| 运行的 `*IT.java` 类 | **10 / 10**（9 个执行，1 个按条件跳过） |
| Maven 退出码 | **0** |
| 构建结果 | **BUILD SUCCESS** |

Failsafe 汇总行：

```text
[WARNING] Tests run: 77, Failures: 0, Errors: 0, Skipped: 12
[INFO] --- failsafe:3.5.2:verify (default) @ codesentinel ---
[INFO] BUILD SUCCESS
[INFO] Total time:  02:57 min
MVN_EXIT=0
```

### 3.6 逐类结果（本次生成的 Failsafe 报告）

| 测试类 | Tests | Failures | Errors | Skipped | Time (s) | 报告时间 |
|---|---:|---:|---:|---:|---:|---|
| `ReviewHistoryListMySqlIT` | 5 | 0 | 0 | 0 | 44.445 | 19:38:40 |
| `ReviewHistoryMySqlConcurrencyIT` | 3 | 0 | 0 | 0 | 33.750 | 19:39:13 |
| `ReviewHistoryMySqlConstraintIT` | 6 | 0 | 0 | 0 | 1.186 | 19:39:14 |
| `ReviewHistoryMySqlL1IT` | 4 | 0 | 0 | 0 | 0.894 | 19:39:15 |
| `ReviewHistoryMySqlMappingIT` | 7 | 0 | 0 | 0 | 1.028 | 19:39:16 |
| `ReviewHistoryMySqlQueryIT` | 12 | 0 | 0 | 0 | 3.527 | 19:39:20 |
| `ReviewHistoryMySqlWriteIT` | 17 | 0 | 0 | 0 | 3.512 | 19:39:23 |
| `ReviewResultDeliveryMySqlRaceIT` | 1 | 0 | 0 | 0 | 0.184 | 19:39:24 |
| `ReviewStatisticsAcceptanceDbIT` | 12 | 0 | 0 | **12** | 0.001 | 19:39:24 |
| `ReviewStatisticsMySqlIT` | 10 | 0 | 0 | 0 | 57.897 | 19:40:22 |
| **合计** | **77** | **0** | **0** | **12** | — | — |

执行并通过的测试数为 **65**（77 − 12 skipped）。

### 3.7 Testcontainers 启动证据

Failsafe XML 与完整日志中均记录了真实 Docker/Testcontainers 启动过程：

```text
19:37:56.330 [main] INFO org.testcontainers.DockerClientFactory -- Testcontainers version: 2.0.3
19:37:57.424 [main] INFO ...DockerClientProviderStrategy -- Found Docker environment with local Npipe socket
19:37:57.458 [main] INFO org.testcontainers.DockerClientFactory -- Connected to docker:
  Server Version: 29.6.2
19:37:57.688 [main] INFO tc.testcontainers/ryuk:0.13.0 -- Creating container for image: testcontainers/ryuk:0.13.0
19:37:58.831 [main] INFO ...RyukResourceReaper -- Ryuk started
19:37:58.837 [main] INFO tc.mysql:8.0.46 -- Creating container for image: mysql:8.0.46
19:37:59.135 [main] INFO tc.mysql:8.0.46 -- Container mysql:8.0.46 is starting: afbc2143...
19:37:59.560 [main] INFO tc.mysql:8.0.46 -- Waiting for database connection ... jdbc:mysql://localhost:28246/codesentinel_dashboard_it
19:38:28.848 [main] INFO tc.mysql:8.0.46 -- Container mysql:8.0.46 started in PT30.0105058S
19:38:28.848 [main] INFO tc.mysql:8.0.46 -- Container is started (JDBC URL: jdbc:mysql://localhost:28246/codesentinel_dashboard_it)
```

本次运行至少启动了 3 个独立的 `mysql:8.0.46` 实例：

| 时间 | 数据库 / 端口 | 启动耗时 | 证据位置 |
|---|---|---|---|
| 19:37:59 → 19:38:28 | `codesentinel_dashboard_it` / `28246` | 30.01s | `ReviewHistoryListMySqlIT` XML |
| 19:38:40 → 19:39:09 | `codesentinel_it` / `40405` | 29.53s | `ReviewHistoryMySqlConcurrencyIT` XML |
| 19:39:24 → 19:39:59 | `codesentinel_statistics_it` / `37308` | 34.87s | `ReviewStatisticsMySqlIT` XML |

补充证据：

- Concurrency IT 的容器启动后，Testcontainers 执行了 `db/review_history.sql` 与 `db/review_result_delivery.sql`（日志中有 `Executing database script ...`）。
- Hibernate 在连接后记录 `Database version: 8.0.46`。
- 其余 History IT 在同一个 Failsafe JVM 内复用已启动的测试容器，因此不是每个类都重复打印一次启动日志；至少 3 个独立实例已足以证明真实启动。
- 测试结束后，随机命名的 Testcontainers 容器已被清理；未残留 `mysql:8.0.46` 的 Testcontainers 容器。

### 3.8 本次 Failsafe 报告证据

执行前快照（`phase12_0_b_failsafe_before.log`）显示：目录中最新文件时间为 **2026-11-15 21:09**，且没有任何 2026-11-16 的 failsafe 结果。

本次运行后：

- 10 个 `TEST-cn.codesentinel.*IT.xml` 的修改时间为 **2026-11-16 19:38:40 至 19:40:22**。
- `failsafe-summary.xml` 修改时间为 **2026-11-16 19:40:23**。
- 新增 dumpstream：`2026-11-16T19-37-54_134.dumpstream`。
- `failsafe-summary.xml` 内容：

```xml
<failsafe-summary ... result="null" timeout="false">
    <completed>77</completed>
    <errors>0</errors>
    <failures>0</failures>
    <skipped>12</skipped>
    <flakes>0</flakes>
    <failureMessage xsi:nil="true"/>
</failsafe-summary>
```

说明：`result="null"` 是 Maven Failsafe 在没有失败时写出的属性形态；判定以 `completed=77`、`errors=0`、`failures=0`、`skipped=12`、逐类 XML 以及 `BUILD SUCCESS` 为准。

### 3.9 Acceptance DB IT 未启用

`ReviewStatisticsAcceptanceDbIT` 被 Failsafe 发现，但 12 个用例全部因条件不满足而跳过：

```text
<skipped message="System property [codesentinel.acceptance.db] does not exist"/>
```

结果：

- 该类 `tests="12"`、`skipped="12"`、`failures="0"`、`errors="0"`。
- 没有设置 `-Dcodesentinel.acceptance.db=true`。
- 没有提供任何外部数据库 URL、用户名或密码。
- 因此既没有连接 `codesentinel_accept_1123b`，也没有连接其他外部/生产数据库。

这属于**按任务安全约束主动不启用**，不是测试失败。

### 3.10 安全边界

- Testcontainers 使用随机端口的一次性 MySQL 容器，仅用于测试。
- 测试 schema 由测试脚本/ Hibernate 在一次性容器内创建，未触碰任何外部数据库。
- 未执行任何针对外部数据库的 DDL/DML。
- 未修改数据库结构、数据或项目配置。
- 未把 Acceptance IT 的 URL、账号或密码写入本报告。

### 3.11 失败分析

**无失败项。** 65 个实际执行的 MySQL IT 全部通过，0 failures / 0 errors。

---

## 4. 前端测试

### 4.1 执行命令与时间

在 `D:\opencode\CodeSentinel\frontend` 下依次执行（Windows 使用 `npm.cmd`）：

```bat
npm.cmd run type-check
npm.cmd run lint:check
npm.cmd run test:unit
npm.cmd run build
```

| 命令 | 实际脚本 | 开始 | 结束 | 耗时 | 退出码 |
|---|---|---|---|---|---:|---:|
| `npm run type-check` | `vue-tsc --build` | 19:39:07.41 | 19:39:18.92 | 11.51s | 0 |
| `npm run lint:check` | `oxlint . && eslint .` | 19:39:27.95 | 19:39:32.15 | 4.20s | 0 |
| `npm run test:unit` | `vitest run` | 19:39:42.84 | 19:40:07.07 | 24.23s | 0 |
| `npm run build` | `npm run type-check && npm run build-only`（`vite build`） | 19:40:12.58 | 19:40:25.78 | 13.20s | 0 |

说明：前端四项检查在 19:39–19:40 与 MySQL IT 的容器等待阶段并行执行；两者使用不同资源（npm/Vite 与 Docker/Java），互不依赖，且各自日志与退出码独立完整。

### 4.2 type-check

结果：**PASS**。

```text
> codesentinel-dashboard@0.1.0 type-check
> vue-tsc --build
NPM_EXIT=0
```

无 TypeScript 错误。

### 4.3 lint:check

结果：**PASS**。

```text
> codesentinel-dashboard@0.1.0 lint:check
> oxlint . && eslint .

Found 0 warnings and 0 errors.
Finished in 26ms on 56 files with 144 rules using 16 threads.
NPM_EXIT=0
```

`oxlint` 阶段 0 warnings / 0 errors；后续 `eslint .` 也未报告错误，整体退出码 0。

### 4.4 test:unit

结果：**PASS**。

```text
 Test Files  16 passed (16)
      Tests  150 passed (150)
   Start at  19:39:44
   Duration  22.73s (transform 84.44s, setup 1.88s, import 123.89s, tests 21.94s, environment 38.74s)
NPM_EXIT=0
```

| 指标 | 数值 |
|---|---:|
| 测试文件 | 16 |
| 测试总数 | **150** |
| 通过 | **150** |
| 失败 | **0** |
| 跳过 | **0** |

运行中出现一条**非失败**的 Vue 警告：

```text
[Vue warn]: Invalid event arguments: event validation failed for event "click".
```

该警告出现在 `DashboardView.spec.ts > ignores a stale response that arrives after a newer request` 的 stderr 中，但该用例最终通过，Vitest 汇总为 150/150 通过。它是测试渲染过程中的告警，不是本轮测试失败。

### 4.5 build

结果：**PASS**。

```text
> codesentinel-dashboard@0.1.0 build
> npm run type-check && npm run build-only

> codesentinel-dashboard@0.1.0 build-only
> vite build

vite v8.3.7 building client environment for production...
✓ 1758 modules transformed.
...
✓ built in 995ms
NPM_EXIT=0
```

构建产物已生成到 `frontend/dist/`：

- `dist/index.html`
- `dist/assets/*.js`
- `dist/assets/*.css`
- `dist/favicon.svg`

构建过程同时再次执行了 `vue-tsc --build`，因此 `npm run build` 的通过也覆盖了类型检查。

### 4.6 Node 版本约束

`frontend/package.json` 的 `engines` 要求为：

```text
^22.18.0 || >=24.12.0
```

本轮实际 Node 为 `v24.14.0`，满足要求。

### 4.7 失败分析

**无失败项。** type-check、lint、150 个单元测试和生产构建全部通过。

---

## 5. 历史结果与本次结果的区分

### 5.1 执行前状态

- **Failsafe**：执行前目录中最新文件时间为 **2026-11-15 21:08–21:09**，没有任何 2026-11-16 的 failsafe 结果。
- **Surefire**：执行前目录中已有 2026-11-16 19:20–19:24 的一次外部运行产物（含 19:24 的 `CodeSentinelApplicationTests` 报告）；此外还有更早的 stale IT 报告和大量历史 dumpstream。
- **前端**：`frontend/dist` 已存在，但不能证明本轮 type-check / lint / test / build 通过；本轮重新构建并覆盖了 `dist`。

### 5.2 本次状态

| 证据 | 本次实际值 |
|---|---|
| Java 单元测试 | 2026-11-16 19:36 执行，46 个新 surefire 报告，538 tests / 0 failures / 0 errors / 0 skipped |
| MySQL IT | 2026-11-16 19:37–19:40 执行，10 个新 Failsafe XML，77 tests / 65 passed / 12 skipped / 0 failures / 0 errors |
| Failsafe summary | 2026-11-16 19:40:23，`completed=77`、`errors=0`、`failures=0`、`skipped=12` |
| Testcontainers | 2026-11-16 19:37–19:39 启动 `mysql:8.0.46`，随机端口，3 个实例 |
| 前端 | 2026-11-16 19:39–19:40 四项命令全部退出码 0 |

### 5.3 关键对照

| 项目 | 历史产物（本轮之前） | 本次结果（2026-11-16） | 是否可混用 |
|---|---|---|---|
| 单元测试 | 19:20–19:24 的外部运行；更早的 48 文件/555 算术合计（含 IT 残留） | 19:36 全新 46 文件/538 tests，0/0/0 | **否** |
| MySQL IT | 最新 2026-11-15 21:09；历史 `failsafe-summary` 曾为 `completed=12`（Acceptance 单独运行） | 19:40 全新 10 文件/77 tests，65 执行通过，12 skipped | **否** |
| 前端 build | 旧 `dist` 产物 | 19:40 重新执行 `vite build`，1758 modules | **否** |
| PR 描述声明 | 作者声明 538 / 77 / 150 等 | 本轮独立复现出相同数量级结果 | 可交叉参考，但不能替代本轮日志 |

### 5.4 历史 failsafe 口径说明

历史目录中曾出现：

- 10 个 IT 报告合计 77 个测试；
- 但 `failsafe-summary.xml` 只记录 `completed=12`。

原因是历史上有两次不同的运行：一次完整 IT 运行（65 个 Testcontainers 测试 + 12 个 Acceptance 跳过），随后一次仅 Acceptance 的运行覆盖了 Acceptance 报告和 summary，导致“10 个 XML 合计 77”与“summary=12”不是同一轮快照。

**本轮已由一次 `mvn -Pmysql-it verify` 重新生成全部 10 个 XML，并把 summary 更新为 `completed=77 / skipped=12`，因此本轮不存在该口径分裂。**

### 5.5 与 PR #9 描述的关系

PR #9 描述中的测试声明为：

- 后端 538 tests，0 failures / 0 errors / 0 skipped；
- MySQL IT 77 tests，0 failures / 0 errors / 12 skipped；
- 前端 16 files / 150 tests；
- type-check / lint / build 通过；
- Acceptance DB IT 12/12（显式启用时）。

本轮独立执行得到的前三项数量与描述一致，但：

- 本轮**没有启用** Acceptance DB IT，因此不接受“12/12 已在本轮通过”的说法；
- 本轮以 2026-11-16 的实际日志和 XML 为准，不把 PR 描述或历史报告当作本轮证据。

---

## 6. 失败、警告与未执行项

### 6.1 失败项

**本轮没有测试失败。**

| 套件 | Failures | Errors |
|---|---:|---:|
| Java 单元测试 | 0 | 0 |
| MySQL Testcontainers IT | 0 | 0 |
| 前端 type-check | — | —（退出码 0） |
| 前端 lint | 0 | 0 |
| 前端 test:unit | 0 | 0 |
| 前端 build | — | —（退出码 0） |

### 6.2 非阻断观察

1. **Vue 测试告警**：`DashboardView.spec.ts` 的一个通过用例输出 `Invalid event arguments` 警告；不影响 150/150 通过，但可作为后续清理项。
2. **Acceptance DB IT 12 个用例 skipped**：这是任务安全约束下的预期行为，不是失败；不得把它计为“本轮通过”。
3. **历史测试产物仍留在目录中**：Failsafe/Surefire 目录包含旧 dumpstream 和旧 IT 报告；本报告按文件修改时间与本次日志区分，未把旧文件计入本轮统计。
4. **harness `shell` 仍不可用**：本轮通过本机 PTY 执行命令；这是执行通道问题，不是被测代码问题。后续如继续使用该环境，仍需保留该替代通道或修复 PowerShell。
5. **未执行 `mvn clean`**：本轮按任务要求执行 `mvn test` 与 `mvn -Pmysql-it verify`，编译为增量模式；源码未修改，测试与打包均成功。若需要“从零构建”的额外保证，可在后续单独执行 `mvn clean verify`（本轮未做，以避免删除已有证据和扩大范围）。
6. **Failsafe summary 的 `result="null"`**：Maven 在无失败时写出的属性形态；实际判定依据是 `completed=77`、`errors=0`、`failures=0`、`skipped=12`、逐类 XML 和 `BUILD SUCCESS`。

### 6.3 未执行清单

| 项目 | 状态 | 原因 |
|---|---|---|
| `ReviewStatisticsAcceptanceDbIT`（12 个用例） | **NOT EXECUTED / SKIPPED** | 任务明确禁止启用 Acceptance DB IT；未设置 `codesentinel.acceptance.db=true`，未提供外部数据库凭据 |
| 外部/生产数据库连接 | **NOT EXECUTED** | 安全约束；本轮只使用 Testcontainers 一次性实例 |
| `mvn clean test` / `mvn clean verify` | **NOT EXECUTED** | 任务要求为 `mvn test` / `mvn -Pmysql-it verify`；未扩大范围 |
| 浏览器 E2E / 真实 UI 第 2 页 / 多浏览器 / 移动端 | **NOT EXECUTED** | 不在 Phase 12.0-B 测试范围；属于 Phase 11 已知 P3 遗留 |
| GitHub PR 全链路 E2E | **NOT EXECUTED** | 不在本轮范围 |
| Phase 12.2 / Custom Rules | **NOT STARTED** | 任务明确禁止 |
| PR #9 合并 | **NOT EXECUTED** | 任务明确禁止；PR 仍为 OPEN |

---

## 7. 范围与合规声明

- 未修改任何业务代码、测试代码、配置文件、数据库结构或数据。
- 未连接任何外部/生产数据库；仅使用 Testcontainers 启动的临时 MySQL 8.0.46 实例。
- 未启用 Acceptance DB IT，未提供其 URL/账号/密码。
- 未执行 `git add`、`git commit`、`git push`、`git merge`。
- 未创建、切换、删除或重命名分支。
- 未合并 PR #9；GitHub 当前状态仍为 OPEN、`merged=false`、`mergeable_state=clean`、head `57289fa`。
- 未开始 Phase 12.2。
- 本轮唯一修改的仓库文件是本报告；测试日志写入被 Git 忽略的 `target/`，前端构建输出写入被忽略的 `frontend/dist/`。
- 临时批处理/汇总脚本放在系统临时目录，测试完成后已删除；仓库根目录与 `frontend/` 下的临时 `.cmd` / 探针文件已清理。
- `git status --porcelain` 复核结果仅包含本轮之前已存在的未跟踪报告文件，以及本报告；没有已跟踪源码被修改。

---

## 8. 最终验收结论

### 8.1 结论

**PASS**

| 验收维度 | 结论 |
|---|---|
| Java 单元测试 | **PASS**（538/538，0 failures / 0 errors / 0 skipped） |
| MySQL Testcontainers IT | **PASS**（65 个实际执行全部通过；Acceptance 12 个按约束 skipped） |
| Testcontainers 真实启动 | **PASS**（`mysql:8.0.46`，至少 3 个实例，随机端口） |
| Failsafe 本次报告 | **PASS**（10 个 XML，19:38–19:40 生成；summary 77/0/0/12） |
| 前端 type-check | **PASS** |
| 前端 lint:check | **PASS**（0 warnings / 0 errors） |
| 前端 test:unit | **PASS**（16 files / 150 tests） |
| 前端 build | **PASS**（1758 modules，dist 生成） |
| 安全边界 | **PASS**（未启用 Acceptance DB IT；未连接外部数据库） |
| 范围合规 | **PASS**（未改代码、未合并 PR、未开始 Phase 12.2） |

### 8.2 为什么是 PASS 而不是 PASS WITH WARNINGS

- 本阶段要求的测试范围已全部实际执行并通过。
- 不存在失败用例、错误或未解释的阻断。
- Acceptance DB IT 的 12 个 skipped 是**任务明确要求不要启用**的安全边界，不属于“应执行而未执行”的验证缺口。
- 历史产物、Vue 测试告警、未执行 `mvn clean` 等属于非阻断观察，不影响本轮核心测试结论。

### 8.3 合并建议

- 从测试验证角度：**本轮没有发现阻塞合并的测试失败**。
- 本报告只提供 Phase 12.0-B 的测试证据，**不构成 PR #9 的合并操作或最终批准**；是否合并仍由用户/审查者决定。
- PR #9 当前仍为 OPEN、未合并；本任务未执行任何合并动作。
- 如需覆盖 Acceptance DB IT，应在后续单独、明确地提供隔离验收库，并人工确认 host/port 不是生产库后再启用；本轮未做。

---

## 附录 A：本次运行的命令与日志索引

| 套件 | 命令 | 日志 |
|---|---|---|
| 环境检查 | `cmd /c ...`（版本、Docker） | `backend/spring-service/target/phase12_0_b_env.log` |
| Java 单元测试 | `mvn.cmd test` | `backend/spring-service/target/phase12_0_b_mvn_test.log` |
| MySQL IT | `mvn.cmd -Pmysql-it verify` | `backend/spring-service/target/phase12_0_b_mvn_mysql_it.log` |
| Failsafe 汇总 | PowerShell 解析 10 个 XML | `backend/spring-service/target/phase12_0_b_mvn_mysql_it_summary.txt` |
| 前端 type-check | `npm.cmd run type-check` | `target/phase12_0_b_frontend_type-check.log` |
| 前端 lint | `npm.cmd run lint:check` | `target/phase12_0_b_frontend_lint.log` |
| 前端单元测试 | `npm.cmd run test:unit` | `target/phase12_0_b_frontend_test-unit.log` |
| 前端构建 | `npm.cmd run build` | `target/phase12_0_b_frontend_build.log` |

---

## 附录 B：最终统计

| 套件 | Total | Passed | Failed | Errors | Skipped | 退出码 |
|---|---:|---:|---:|---:|---:|---:|
| Java 单元测试 | 538 | 538 | 0 | 0 | 0 | 0 |
| MySQL IT（Failsafe 口径） | 77 | 65 | 0 | 0 | 12 | 0 |
| 前端 type-check | — | PASS | 0 | — | — | 0 |
| 前端 lint | — | PASS | 0 | 0 | 0 | 0 |
| 前端 test:unit | 150 | 150 | 0 | 0 | 0 | 0 |
| 前端 build | — | PASS | — | — | — | 0 |

---

## 附录 C：历史与本次的边界声明

1. 2026-11-15 及更早的 Surefire/Failsafe XML、dumpstream、`dist` 产物，均为**历史证据**，未计入本轮统计。
2. 2026-11-16 19:20–19:24 的外部 Surefire 产物也是本轮之前的运行；本轮 `mvn test` 于 19:36 重新执行并生成 46 个新报告。
3. 本报告只把以下内容作为本轮证据：
   - 19:36 的 `mvn test` 日志与 46 个新 Surefire 报告；
   - 19:37–19:40 的 `mvn -Pmysql-it verify` 日志、10 个新 Failsafe XML 与 `failsafe-summary.xml`；
   - 19:39–19:40 的四份前端日志与重新生成的 `dist`。
4. 所有原始输出均保留在上述 `target/` 路径中，可逐行复核。

---

*报告结束。本报告不构成 PR #9 的合并操作或最终批准；合并决定由用户/审查者在测试验证完成后作出。*
