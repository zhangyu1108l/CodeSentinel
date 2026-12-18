# CodeSentinel Development Status

> 本文件用于记录 CodeSentinel 的**实际开发进度**。<br>
> 与 `AGENTS.md`、`docs/PROJECT_DESIGN.md` 配合使用。
>
> - `AGENTS.md`：项目开发规则与约束
> - `PROJECT_DESIGN.md`：项目方案、架构与技术路线
> - `DEVELOPMENT_STATUS.md`：当前实际做到哪里

---

# 1. 当前项目状态

## 项目名称

**CodeSentinel**

中文名称：**代码哨兵——AI 智能代码审查系统**

## 当前阶段

**Phase 13.0：PATTERN / Regex 已实现 — ✅ 13.0-A–J 完成并合并 `main`，生产默认关闭（2026-12-18；PR #11 / merge `3e51d4c`）**

> Phase 12 历史状态在下方相应段落中保留原文（不改写）；Phase 12 合并事实见 PR #10。

## 下一阶段

**Phase 13.0 已合并 `main`；按发布顺序决定是否小范围开启 PATTERN，默认双端开关保持 `false`；Phase 14 尚未开始。**

## 当前任务

Phase 1–11 已全部完成并合并 `main`：Phase 10 通过 PR #8 合并（merge commit `27e3a41`，2026-11-10），Phase 11 Dashboard 通过 PR #9 合并（merge commit `8d984fb`，2026-11-16），六项目标 6/6，11.3-C 结论为 **PASS WITH WARNINGS**，11.3-D 文档收尾与 11.4-A 报告验收已完成。Phase 12 Custom Rules 的 12.1–12.7 已完成；12.7 文档审计（E）、提交前清理（F）与暂存清单预检（G）均已完成。REV 3.2 于 2026-12-09 验收为 **ACCEPTED**，D1–D8 全部 **IMPLEMENTED**；D4 迁移已执行，30 VERIFY 返回 `migration_status=PASS`，历史 8 条任务均为 `rules_enabled_at_creation=0`。Phase 12 目前已在临时分支 `feature/phase12-4-python-snapshot-ingestion` 上提交并推送，等待 PR 审核与合并，尚未合并 `main`（历史原文；合并事实见 PR #10）；仓库仍无 CI，真实 GitHub PR 全链路 E2E 与 Publisher → History → Query 接缝 E2E 仍未覆盖，本地 `.env` 仍需配置 `REVIEW_HISTORY_INTERNAL_TOKEN`。

2026-12-18：Phase 13.0-A–J 已在分支 `feature/phase13-0-pattern-rules` 上完成最终独立复核与硬化，并通过 PR #11 合并 `main`（merge commit `3e51d4c`）。本轮修复 P2-1 共享仓库路径规则、P2-2 `content_truncated` fail-closed 传播、P3-1 PROMPT 候选块边界拒绝，并确保 Python PATTERN 开关关闭时 gate 不调用 `regex.compile`、扫描器不运行；新增 59 例仓库路径共享向量。Java/Python 双端 pattern 开关保持 `false`；未连接真实 GitHub / DeepSeek / MySQL / Redis，未执行数据库迁移；4 个 Phase 10 未跟踪报告保持原样。详细结果见 `docs/CUSTOM_RULES.md` §15–§17、`docs/reports/Phase13_INDEX.md` 与下方开发记录。

全新复跑证据（2026-12-18）：Python 全量 **3636 passed / 8 skipped**；Java 全量 **804 tests / 0 failures / 0 errors / 0 skipped**；PATTERN 定向 Python **506 passed**、Java **142 tests**；PATTERN 评测 10 例仍为历史 Fake LLM 结果 **TP=5 / FP=0 / FN=1**，Precision **1.0000**、Recall **0.8333**、F1 **0.9091**、Duplicate Rate **0.0000**、candidate confirmation **4/6=0.6667**。评测与 canary 使用确定性 Fake LLM / Fake PR Context；真实 DeepSeek 质量与真实 GitHub PR canary **未测量**。

## 当前总体进度

```text
Phase 1  基础工程                 ✅ 已完成
Phase 2  GitHub App + Webhook     ✅ 已完成
Phase 3  GitHub API               ✅ 已完成
Phase 4  Review Task + Redis      ✅ 已完成
Phase 5  Python AI Service        ✅ 已完成
Phase 6  Code Context             ✅ 已完成（6.1~6.7.6，真实 PR E2E 验收通过）
Phase 7  Static Analysis          ✅ 已完成并合并 main（PR #5 / d305b47；PMD/Checkstyle 真实联调通过；Ruff/Bandit/Semgrep 真实联调待完成）
Phase 8  LangGraph Multi-Agent    ✅ 已完成并合并 main（PR #6 / merge `87c8d31`；2026-10-12 用户确认；8.1~8.9；全量 2698 passed / 8 skipped）
Phase 9  GitHub 评论              ✅ 已完成并合并 main（PR #7 / merge `ccfaecc`；9.5.3B1/B2/C；真实 GitHub E2E 未执行，保留为后续验证项）
Phase 10 MySQL 历史记录           ✅ 已完成并合并 main（PR #8 / merge `27e3a41`；合并后验证 PASS；445 单元 + 50 MySQL IT；2715 Python passed / 8 skipped）
Phase 11 Dashboard               ✅ 已完成并合并 main（PR #9 / merge `8d984fb`；11.3-C PASS WITH WARNINGS；11.4-A 报告验收通过；6/6；12.0-B 测试 PASS）
Phase 12 Custom Rules            ✅ 已完成并合并 main（PR #10；12.1–12.7；REV 3.2 / D1–D8；D4 VERIFY PASS；历史行保留原文）
Phase 13.0 PATTERN / Regex       ✅ 13.0-A–J 完成并合并 main（PR #11 / merge `3e51d4c`；默认关闭）
```

Phase 1–11 已全部完成；Phase 11 Dashboard 六项目标已实现，并已通过 PR #9 合并 `main`（merge commit `8d984fb`，2026-11-16）：11.3-C 审计为 PASS WITH WARNINGS，11.3-D 文档收尾与 11.4-A 报告验收已完成，Phase 12.0-B 测试验证 PASS。Phase 12.1–12.7 已完成并合并 `main`（PR #10），REV 3.2 于 2026-12-09 验收为 ACCEPTED，D1–D8 全部 IMPLEMENTED。Phase 13.0-A–J 已完成：PATTERN / Regex 实现、共享向量、评测、安全审计、受控 canary、文档收尾与最终复核硬化均完成；生产默认关闭，已合并 `main`（PR #11 / merge `3e51d4c`）。

---

# 2. 已确定的项目决策

以下内容已经确定，除非用户明确要求，否则不要擅自修改。

| 方向 | 当前决策 |
|---|---|
| 产品入口 | GitHub Pull Request 自动审查 |
| 支持语言 | Java + Python |
| 检测方向 | Bug + Security + Performance + Quality |
| 后端 | Spring Boot 3 |
| 后端语言 | Java 21 |
| AI 服务 | Python + FastAPI |
| Agent | LangChain + LangGraph |
| LLM | DeepSeek API |
| GitHub | GitHub App + Webhook + GitHub API |
| 数据库 | MySQL 8 |
| 异步任务 | Redis |
| MVP RAG | 不做 |
| MVP Milvus | 不做 |
| GitHub 输出 | PR Summary + Inline Comment |
| Dashboard | 第二阶段 |
| VS Code | 后续阶段 |
| GitHub Action | 后续阶段 |
| 用户代码执行 | MVP 不执行 |
| 自动修复 | 后续阶段 |
| GitHub Review 状态 | MVP 只使用 COMMENT，不自动 APPROVE / REQUEST_CHANGES |

---

# 3. 总体开发路线

```text
Phase 1
基础工程
    ↓
Phase 2
GitHub App + Webhook
    ↓
Phase 3
GitHub API
    ↓
Phase 4
Review Task + Redis
    ↓
Phase 5
Python AI Service + DeepSeek
    ↓
Phase 6
Code Context
    ↓
Phase 7
Static Analysis
    ↓
Phase 8
LangGraph Multi-Agent
    ↓
Phase 9
GitHub Summary + Inline Comment
    ↓
Phase 10
MySQL 历史记录
    ↓
MVP 完成
```

后续扩展：

```text
Phase 11 Dashboard
    ↓
Phase 12 Custom Rules
    ↓
Phase 13 RAG / Milvus
    ↓
Phase 14 GitHub Action
    ↓
Phase 15 VS Code
    ↓
Phase 16 Sandbox + Auto Fix
```

---

# 4. Phase 1：基础工程

## 目标

建立最小可运行的项目骨架。

### Spring Boot

```text
backend/
└── spring-service/
```

目标：

- Spring Boot 3
- Java 21
- 基础 REST API
- 基础配置管理
- 基础日志
- 基础异常处理
- 基础测试

### Python

```text
agent/
```

目标：

- Python 3.12+
- FastAPI
- 基础配置
- 基础日志
- `/health`
- 基础测试
- LLM Service 骨架

### 基础设施

```text
infra/
└── docker-compose.yml
```

目标：

- MySQL 8
- Redis
- Spring Boot / Python 服务的基础容器配置

## Phase 1 状态

**✅ 已完成**

## 已完成

- [x] 创建 Monorepo
- [x] 创建 Spring Boot 项目
- [x] 创建 Python 项目
- [x] 创建 Docker Compose
- [x] 配置 MySQL
- [x] 配置 Redis
- [x] 基础测试通过

## 当前任务

Phase 1 基础工程全部完成。下一步：Phase 2（GitHub App + Webhook）。

## 阻塞问题

暂无。

---

# 5. Phase 2：GitHub App + Webhook

## 目标

实现 GitHub → Spring Boot 的自动事件触发链路。

目标流程：

```text
GitHub PR
   ↓
GitHub App
   ↓
Webhook
   ↓
Spring Boot
   ↓
验证签名
   ↓
解析事件
```

## 子任务

- [x] 创建 GitHub App
- [x] 配置 App ID
- [x] 配置 Private Key (PEM 文件路径方式)
- [x] 配置 Webhook Secret (待用户填写 .env)
- [x] 配置 Repository 权限
- [x] Webhook Controller
- [x] `X-Hub-Signature-256` 验证
- [x] `pull_request` Event 解析
- [x] 支持 `opened`
- [x] 支持 `synchronize`
- [x] 支持 `reopened`
- [x] 真实 GitHub Webhook 联调（Smee + Spring Boot）

## Phase 2 状态

**✅ 已完成**

Webhook 全链路已打通：

```text
GitHub PR → GitHub App → Smee → Spring Boot /api/github/webhook
                                ↓
                         X-Hub-Signature-256 验证通过
                                ↓
                         pull_request 事件解析成功
                                ↓
                         返回 200 OK
```

Webhook 幂等设计依赖后续 Task 系统（Phase 4），届时再统一实现。

## 当前任务

Phase 2 已完成。下一步：Phase 3（GitHub API）。

## 阻塞问题

暂无。

---

# 6. Phase 3：GitHub API

## 目标

让 Spring Boot 能够获取 PR 审查所需的全部代码信息。

## 子任务

- [x] Installation Token 获取
- [x] Repository API
- [x] Pull Request API
- [x] Commit API
- [x] Changed Files / Diff 获取
- [x] 文件内容获取
- [x] GitHub API 错误处理
- [ ] Token 缓存 / 刷新（Phase 3.x 后续）
- [ ] Rate Limit 处理基础机制（Phase 3.x 后续）

## 关键输出

系统已经能够获得：

```text
Repository
PR
Commit
Diff
Changed Files
File Content
```

## Phase 3 状态

**✅ 已完成**

完整数据获取链路：

```text
Webhook (Phase 2)
    ↓
GithubPullRequestClient.getPullRequest(owner, repo, prNumber)
    ↓ PullRequest { number, title, state, head: { sha, ref }, base: { ref } }
    ↓
GithubCommitClient.getCommit(owner, repo, head.sha)
    ↓ Commit { sha, message, files: [{ filename, status, patch }] }
    ↓
GithubFileContentClient.getFileContent(owner, repo, file.filename, head.sha)
    ↓ FileContent { path, content }
    ↓
AI Review (Phase 5+)
```

## Phase 3 子阶段

### Phase 3.1：GitHub App JWT + Installation Token

- [x] `GithubJwtService` — RS256 JWT 生成（纯 Java 标准库，零额外依赖）
- [x] `GithubAuthService` — App JWT → Installation Access Token
- [x] `InstallationToken` record — token + expires_at
- [x] `GithubApiException` — 统一异常，含 HTTP statusCode
- [x] 测试：GithubJwtServiceTest（20 tests）+ GithubAuthServiceTest（13 tests）

### Phase 3.2：GitHub API Client 基础设施

- [x] `GithubApiClient` — 共享 RestClient（baseUrl + Accept header + 错误处理）
- [x] 非 2xx 响应 → `GithubApiException(statusCode, body)`
- [x] 测试：GithubApiClientTest（10 tests）

### Phase 3.3：Repository API

- [x] `GithubRepositoryClient` — GET /repos/{owner}/{repo}
- [x] `Repository` record — id, full_name, name
- [x] 测试：GithubRepositoryClientTest（8 tests）

### Phase 3.4：Pull Request API

- [x] `GithubPullRequestClient` — GET /repos/{owner}/{repo}/pulls/{number}
- [x] `PullRequest` record — number, title, state, head{sha, ref}, base{ref}
- [x] 测试：GithubPullRequestClientTest（10 tests）

### Phase 3.5：Commit / Diff / Changed Files API

- [x] `GithubCommitClient` — GET /repos/{owner}/{repo}/commits/{sha}
- [x] `Commit` record — sha, message, files[{ filename, status, patch }]
- [x] 测试：GithubCommitClientTest（11 tests）

### Phase 3.6：File Content API

- [x] `GithubFileContentClient` — GET /repos/{owner}/{repo}/contents/{path}?ref={sha}
- [x] `FileContent` record — path, content（Base64 解码后）
- [x] 测试：GithubFileContentClientTest（11 tests）

## 当前测试

全量测试：**104/104** 通过，BUILD SUCCESS。

## 当前任务

Phase 3 已完成。下一步：Phase 4（Review Task + Redis）。

## 阻塞问题

暂无。

---

# 7. Phase 4：Review Task + Redis

## 目标

实现 GitHub Webhook 和 AI Review 的异步解耦。

目标流程：

```text
Webhook
   ↓
ReviewTask
   ↓
MySQL / Redis
   ↓
Python Worker
```

## 子任务

- [x] ReviewTask Entity
- [x] ReviewTask Repository
- [x] ReviewTask Service
- [x] Task Status (PENDING / RUNNING / COMPLETED / FAILED)
- [x] Redis Task Producer
- [x] Python Worker (BLPOP consumer)
- [x] Task 消费
- [x] 基础失败处理
- [x] retry_count
- [x] 幂等控制 (owner + repo + prNumber + commitSha)

## Phase 4 子阶段

- [x] Phase 4.1：ReviewTask Entity + TaskStatus
- [x] Phase 4.2：ReviewTaskRepository + ReviewTaskService
- [x] Phase 4.3：Webhook → ReviewTaskService.createTask
- [x] Phase 4.4：Redis Producer (RPUSH to codesentinel:review:tasks)
- [x] Phase 4.5：Python Worker (BLPOP + TaskHandler)
- [x] Phase 4.6：Retry + Idempotency

## Phase 4 完成链路

```text
GitHub Webhook
    ↓
WebhookController
    ↓
ReviewTaskService.createTask()  ← 幂等 (owner+repo+pr+sha)
    ↓
ReviewTask(PENDING) → MySQL
    ↓
ReviewTaskProducer.publish() → Redis RPUSH
    ↓
Redis List "codesentinel:review:tasks"
    ↓
Python Worker BLPOP → TaskHandler
    ↓
Java 状态 API (Running / Complete / Failure)
    ↓
成功 → COMPLETED
失败 → retryCount < 3 → PENDING → Redis 重入队
         retryCount >= 3 → FAILED
```

## Retry 配置

- MAX_RETRY_COUNT: 3（环境变量 REVIEW_TASK_MAX_RETRIES）
- retryCount 由 Java / MySQL 作为唯一数据源
- Python Worker 不自己计算 retryCount

## Java 内部 API

| 端点 | 说明 |
|---|---|
| POST /api/tasks/{taskId}/running | 标记 RUNNING |
| POST /api/tasks/{taskId}/complete | 标记 COMPLETED |
| POST /api/tasks/{taskId}/failure | 返回 {"retry":bool, "taskId":int, "retryCount":int, "status":"PENDING"/"FAILED"} |

## 测试结果

| 服务 | 总数 | 通过 | 状态 |
|---|---|---|---|
| Java (Spring Boot) | 152 | 152 | ✅ BUILD SUCCESS |
| Python (agent) | 25 | 25 | ✅ 全部通过 |

> 注：test_health.py 在 Windows 临时端口耗尽时偶发 WinError 10055 失败，属于系统环境问题（已通过 `netsh int ipv4 set dynamicport tcp start=10000 num=55535` 解决），非 Phase 4 代码问题。

## Phase 4 状态

**✅ 已完成**

## 当前任务

Phase 4 全部完成。下一步：Phase 5（Python AI Service + DeepSeek）。

## 阻塞问题

暂无。

---

# 8. Phase 5：Python AI Service + DeepSeek

## 目标

先完成最小 AI Review 链路，不急着实现完整 Multi-Agent。

目标：

```text
Spring Boot
   ↓
Python AI Service
   ↓
DeepSeek
   ↓
Structured Finding
   ↓
Spring Boot
```

## 子任务

- [x] LLM Service（LLMService：调用 + JSON 解析 + Pydantic 校验）
- [x] DeepSeek 配置（DEEPSEEK_API_KEY / MODEL / BASE_URL / TIMEOUT / TEMPERATURE）
- [x] Timeout（DeepSeek 调用 60s；Worker → AI Service 120s，AI_SERVICE_TIMEOUT）
- [x] Retry（复用 Phase 4 外层 task retry：LLM 失败 → FastAPI 500 → Worker → failure/retry 链路；LLM 内部 retry/repair 未实现，属后续优化）
- [x] Pydantic Schema（ReviewTaskRequest / ReviewTaskResult / ReviewFinding / LlmReviewOutput）
- [x] Structured Output（DeepSeek json_object → json.loads → LlmReviewOutput.model_validate）
- [x] 基础 Review Prompt（agent/app/prompts/review.py，system + user）
- [ ] Java Review（依赖 Phase 6 Code Context 提供代码内容）
- [ ] Python Review（依赖 Phase 6 Code Context 提供代码内容）
- [x] Service-to-Service API（POST /api/reviews，Phase 5.1）

## Phase 5 子阶段

- [x] Phase 5.1：Python AI Service HTTP 边界（Review DTO / Mock ReviewService / Worker 接线）— commit `d9fa710`
- [x] Phase 5.2：DeepSeek LLM 真实调用（LLMService / DeepSeekClient / Prompt / 结构化输出）

## Phase 5 完成链路

```text
Redis BLPOP "codesentinel:review:tasks"
    ↓
Python Worker (TaskHandler)
    ↓ HTTP POST /api/reviews (timeout=AI_SERVICE_TIMEOUT, 默认 120s)
FastAPI ReviewService (async)
    ↓ prompts.build_messages (system + user)
LLMService
    ↓ DeepSeekClient (httpx.AsyncClient, json_object 模式)
DeepSeek API POST {DEEPSEEK_BASE_URL}/chat/completions
    ↓ choices[0].message.content (JSON 字符串)
json.loads → LlmReviewOutput.model_validate → ReviewFinding[]
    ↓
ReviewTaskResult (status=COMPLETED, report 统计)
    ↓
Worker → Java POST /api/tasks/{id}/complete
    ↓
MySQL: COMPLETED
```

异常传播（复用 Phase 4 机制，零新增 retry）：

```text
LLMConfigError / LLMException / LLMResponseError
    ↓
FastAPI 500 → AiServiceClient raise_for_status
    ↓
handler._process 抛出 → consumer._handle_task_failure
    ↓
Java report_failure → retry 判定 → RPUSH 重入队 / FAILED
```

## 关键设计

- DeepSeek 使用 httpx.AsyncClient 直连 OpenAI-compatible API，未引入 OpenAI SDK / LangChain / LangGraph
- API 层 → ReviewService → LLMService → DeepSeekClient 四层职责分离；Prompt 独立在 app/prompts/
- LLM 只产出 findings；task_id / status / report 由 ReviewService 组装
- 当前 files=[]（无代码内容），LLM 正确返回 findings=[]，属预期行为
- test_deepseek_live.py 在 DEEPSEEK_API_KEY 未配置时自动 skip，默认 pytest 不依赖真实 API

## 测试结果

| 服务 | 总数 | 通过 | 状态 |
|---|---|---|---|
| Java (Spring Boot) | 152 | 152 | ✅ |
| Python (agent) | 79 | 79 | ✅（含 2 个真实 DeepSeek live 测试） |

真实 DeepSeek 联调（Phase 5.2 收尾时执行）：
- live 单测：files=[] / files=[路径] 均返回 findings=[]，2 passed
- 全链路：Redis → Worker → FastAPI → DeepSeek（HTTP 200，content_length=16 即 `{"findings": []}`）→ Java → MySQL COMPLETED（5 秒内）

## 已知问题 / 技术债

- DEEPSEEK_API_KEY 当前来自系统环境变量，agent/.env 未持久化（建议统一到 agent/.env）
- 本机 redis-server 与 Docker Redis 均监听 6379，localhost 解析到本机实例（手工验证时消息需投递本机 Redis）
- 环境实装 redis-py 8.1.0，requirements.txt 声明 redis>=5.0,<6.0 不符
- MySQL review_task 表由手动 DDL 创建（JPA ddl-auto 默认 none）
- LLM 内部 retry / repair / JSON 自动修复未实现（按 Phase 5.2 边界，走外层 task retry）

## Phase 5 状态

**✅ 已完成**

核心目标"先证明 Spring Boot → Python → DeepSeek → Structured Finding → Spring Boot 链路是通的"已达成。Java/Python 代码的真实分析能力在 Phase 6 提供 Code Context 后自然生效。

## 当前任务

Phase 5 已完成。下一步：Phase 6（Code Context）。

## 阻塞问题

暂无。

---

# 9. Phase 6：Code Context

## 目标

避免只把 Git Diff 直接交给 LLM。

目标：

```text
Diff
 ↓
Changed File
 ↓
Changed Method
 ↓
Class
 ↓
Imports
 ↓
Related Code
 ↓
Code Context
```

## 第一阶段优先技术

- AST
- Tree-sitter
- JavaParser
- ripgrep
- 简单依赖分析

暂不使用：

- Milvus
- RAG

**实际采用（6.1~6.5）**：统一 diff 行号语义 + 正则识别 + 行扫描 + 字符串/注释掩码 + Java 大括号深度 + Python 缩进。**未引入任何第三方解析依赖，未使用 AST / Tree-sitter / JavaParser / ripgrep**；所有定位结果标记 `source=HEURISTIC` 并携带 `confidence`，后续若精度不足可在不改契约的前提下替换实现（`SymbolSource.AST` 已预留）。

## 子任务

- [x] Diff Parser（Phase 6.1，commit `5c8c703`）
- [x] File Context（Phase 6.2，commit `f29190e`）
- [x] Method Context（Phase 6.3，commit `4cbdd6b`）
- [x] Class Context（Phase 6.4，commit `c6b5391`）
- [x] Related Code（Phase 6.5，commit `6c9bc48`）
- [x] Context Size Control（Phase 6.6.1 ~ 6.6.3，commits `ca97606` / `e3f0b3c` / `f4192dd`）
- [x] Token 控制（Phase 6.6.4，commit `d3ecb2f`）

## Phase 6 完成情况（6.1~6.7.6 全部闭环，已合并 main）

6.1~6.6 完成的是**纯 Python、可离线测试的 Code Context 构建链与预算控制**；6.7.1 提供了 Java 侧 PR Context 只读接口；6.7.2~6.7.5 完成取码、装配、接线与 Prompt 渲染；6.7.6 完成真实 PR E2E 验收。6.1~6.7.6 均已提交并合并至 `main`（commit `16ac526`，PR #4 merge `35ba7a67`）：

- [x] Java 侧 PR Context 只读接口（Phase 6.7.1：`GET /api/tasks/{taskId}/pr-context`，含分页 / 内容保护 / 单 Token 复用；已提交 `16ac526`，PR #4 已合并）
- [x] Python 侧 `PrContext` DTO + `PrContextClient`（Phase 6.7.2：`schemas/pr_context.py` + `context/pr_context_client.py`；已提交 `16ac526`，PR #4 已合并）
- [x] `CodeContextBuilder`：`PrContext → CodeContext` 装配（Phase 6.7.3：`context/code_context_builder.py`；已提交 `16ac526`，PR #4 已合并）
- [x] `ReviewService` 接线（Phase 6.7.4：取码 → 装配 → 预算；取码失败降级 `degraded`，不触发 Phase 4 无限重试；已提交 `16ac526`，PR #4 已合并）
- [x] Prompt 渲染 Code Context + `file_path` / 行号硬约束（Phase 6.7.5：`prompts/code_context.py` + `build_messages(request, context, context_report)`；已提交 `16ac526`，PR #4 已合并）
- [x] 真实 PR 端到端联调（Phase 6.7.6：PR #3，webhook → Task → Redis → Worker → PR Context → CodeContext → Budget → Prompt → DeepSeek → Findings 全部通过；含受控 degraded 演练；已提交 `16ac526`，PR #4 已合并）

因此当前 `handler.py` 仍传 `files=[]`（仅影响 Prompt header 的文件列表显示，Context 按 task_id 获取）；`prompts/review.py` 已在 Context 可用时渲染真实代码（diff / changed methods / related code / 不可用原因 / 截断声明），仅在无 Context 配置时保留 Phase 5 的 "no file content" 声明。

## Phase 6 子阶段

### Phase 6.1：Diff Parser + Code Context 数据契约（commit `5c8c703`）

- [x] `agent/app/schemas/code_context.py`：Phase 6 全套内部契约（Language / FileStatus / DiffLine / Hunk / ChangedRange / SymbolRef / FileStructure / CodeSnippet / FileDiff / FileContext / CodeContext）
- [x] `agent/app/context/diff_parser.py`：`detect_language` / `parse_file_status` / `parse_hunks` / `merge_changed_ranges` / `parse_patch`
- [x] 行号一律 1-based 且以 **diff 新文件侧**为准（Phase 9 行级评论的前提）
- [x] 替换语义（`-` 紧跟 `+`）只报新增侧；纯删除锚定到最近的新侧行；整文件删除不产出区间（不伪造行号）
- [x] 按 hunk header 声明行数关闭 hunk，避免把下一个文件的 `--- a/x` 误读为删除行
- [x] `patch=None`（binary / 纯 rename / 超大 diff）、空 patch、畸形 header 全部降级为 `notes`，不抛异常
- [x] 测试 138 项（`test_diff_parser.py` 77 + `test_code_context_schemas.py` 61）

### Phase 6.2：File Context（commit `f29190e`）

- [x] `FileContent { path, revision, content, error }` 输入模型（命名对齐 Java `FileContent` record）
- [x] `FileContext` 追加 `content` / `line_count`（向后兼容，6.1 字段与语义未变）
- [x] `agent/app/context/file_context_builder.py`：`split_lines` / `count_lines` / `build_file_context` / `build_file_contexts`
- [x] 行号采用 **Git 行模型**：先归一 CRLF/CR，再 `split("\n")` 并只剥离末尾一个空元素；**不使用 `str.splitlines()`**（它会在 `\x0b`、`\x0c`、`\u2028` 处额外断行，导致与 diff 行号错位）
- [x] 关联键 = 新路径；`content.path != file_diff.path` 时拒绝使用（防止张冠李戴）
- [x] REMOVED 文件不要求 head 内容，传入的内容被忽略并记 note
- [x] 一致性检查：`revision` 不符、`changed_ranges` 超出文件长度、ADDED 文件行数少于新增行数 → 记 note，不修正事实数据
- [x] 测试 90 项（`test_file_context_builder.py` 76 + 契约 14）

### Phase 6.3：Method Context（commit `4cbdd6b`）

- [x] `MethodContext { name, start_line, end_line, kind, language, enclosing_class, signature, code, source, confidence, changed_ranges }`
- [x] `agent/app/context/method_context_builder.py`：`find_methods` / `match_methods` / `build_method_contexts` / `attach_method_contexts`
- [x] 共享扫描原语：字符串/字符字面量/行注释/块注释/Java 文本块/Python 三引号掩码（掩码与原行等长，列号可直接回用于切片）
- [x] Java：大括号深度 ≥ 1 + 签名正则 + 块关键字与前缀 token 双重排除 + 大括号配对求 body；接口/抽象的无 body 声明仅在 depth==1 接受（因此方法体内的 `foo(bar);` 不会被当方法）
- [x] Java 构造方法：无前缀候选需满足 depth==1 + 首字母大写 + **参数列表形状**（据此区分 `E(int v)` 构造方法与 `VALUE(1)` / `CODE("s")` 枚举常量）
- [x] Python：`def` / `async def` + 括号平衡 0 处的 `:` 求 header + 缩进求 block 尾；`kind` 由最近外层块头判定（class → METHOD，def/无 → FUNCTION，故嵌套函数是 FUNCTION）
- [x] 注解 / 装饰器计入 `start_line`（含跨行写法）
- [x] 关联采用 **overlap 而非 containment**：命中签名、命中注解行、一个区间跨多方法、多个区间落同一方法（合并为一个 MethodContext）均正确处理
- [x] 置信度：Java body 0.9 / 构造方法 0.7 / 无 body 声明 0.6 / Python 0.85
- [x] 真实代码自检：项目 28 个 Python 文件识别数与 `def` 行数全一致；Java main 69 个方法范围全部合法
- [x] 测试 120 项

### Phase 6.4：Class Context（commit `c6b5391`）

- [x] `TypeKind`（CLASS / INTERFACE / ENUM / RECORD / ANNOTATION_TYPE）+ `ClassContext { name, start_line, end_line, kind, language, depth, signature, code, source, confidence }`
- [x] `MethodContext.enclosing_class`、`FileContext.classes` 追加；6.1 就存在的 `FileContext.enclosing_class` 首次真正填充
- [x] `agent/app/context/class_context_builder.py`：`find_classes` / `find_anonymous_regions` / `innermost_scope` / `innermost_class` / `enclosing_class_name` / `build_class_contexts` / `attach_class_contexts`
- [x] 抽取 `agent/app/context/source_scanner.py`：6.3/6.4/6.5 共用掩码、大括号扫描、缩进块扫描、注解回溯、签名折叠与切片原语（避免多套解析器）
- [x] Java 支持 class / interface / enum / record / `@interface` / abstract class / static nested / inner / 多层嵌套 / 方法内 local class；`depth` = 同文件中包含它的类型个数（Java 与 Python 语义一致）
- [x] Python 支持 class / 多层 nested class / 装饰器；docstring 与字符串内的 `class X:` 被掩码忽略；顶格 docstring 内容不会截断块
- [x] **anonymous class 不生成 ClassContext**（无名可报，避免伪造），但其体区间作为"无名作用域"参与最近作用域竞争 → 匿名体内方法 `enclosing_class=None`，不会错误归属外层类；匿名体内的命名 local class 仍按最内层胜出
- [x] `FileContext.enclosing_class` 仅在无歧义时填充（变更方法的唯一 enclosing，或无方法时唯一的顶层类型），否则为 `None`
- [x] 真实代码自检：Java 48 个类型 / 246 个方法，0 处范围或切片错误；Python class 数量与独立统计 0 处不符
- [x] 测试 116 项 + 契约 14 项

### Phase 6.5：Related Code（commit `6c9bc48`）

- [x] `RelatedKind`（METHOD / CONSTRUCTOR / FIELD / NESTED_TYPE）+ `RelatedReason`（SIBLING_OF_CHANGED_METHOD / MEMBER_OF_CHANGED_CLASS）+ `RelatedCodeContext { path, name, start_line, end_line, reason, kind, owner_class, code, source, confidence }`；`FileContext.related_code` 追加
- [x] `agent/app/context/related_code_builder.py`：`build_related_code` / `attach_related_code`
- [x] 选择链路：`changed_ranges + changed methods → innermost_class 得 anchor → 取 anchor 的直接成员（同类方法 / 字段 / 构造方法 / 嵌套类型）→ 去重 → 稳定排序`
- [x] 排序优先级：同类方法 > 同类字段 > 构造方法 > 同类嵌套类型，同级按 `(start_line, name)`
- [x] 只取**结构证据**：`innermost_class == anchor`（方法/字段）、`depth == anchor.depth + 1` 且被包含（嵌套类型）；不做名称相似度、子串、语义或调用推断
- [x] 与 `changed_ranges` 重叠的候选一律丢弃 → 变更方法自身、被改字段、anchor 类型本身都不会重复出现，也不复制整个类源码
- [x] Java 字段：类体大括号深度 + `java_declaration_end` 遇 `;` 才算字段（正确排除方法、`static {}`、局部变量、`record = 1;`、枚举常量）；支持注解独立行、跨行初始化、数组、接口常量
- [x] Python 类属性：赋值与"仅注解"两种形态；按语句级游标消费，跨行初始化器的续行不会成为独立字段；多行 class header 的参数行不进入扫描；方法体内局部变量、模块级常量、嵌套类属性均不外泄
- [x] 跨文件搜索 / symbol index / call graph / imports / 继承解析 **一律未实现**（仅当前 FileContext）
- [x] 输入 FileContext 不可变（全部 `model_copy`），content 不可用 / REMOVED / 空文件 / OTHER / 畸形源码一律返回空列表
- [x] 真实代码自检：36 个文件跑完整 6.1→6.5，123 条 related code，切片与行号 0 问题、0 重复嵌套
- [x] 测试 89 项 + 契约 16 项

### Phase 6.6.1：Context 预算数据模型（commit `ca97606`）

- [x] `ContextBudget { max_item_chars=6000, max_related_chars=12000, max_file_chars=24000, max_total_chars=None, min_file_chars=4000, keep_changed_code=True, allow_nested_header_only=True }`（默认值来自真实测量）
- [x] `ContextStats { prompt_chars, prompt_chars_by_kind, estimated_tokens, related_total/kept/dropped, truncated_items, retained_source_chars }`
- [x] `Truncation { applied, reasons, dropped_items, trimmed_items, removed_chars }`
- [x] `RelatedCodeContext.truncated`、`MethodContext.truncated`、`ClassContext.header_end_line` 追加；`FileContext` / `CodeContext` 追加 `stats` / `truncation`（全部带默认值，向后兼容）
- [x] `agent/app/context/context_size_controller.py`：`estimate_tokens(text) = ceil(other_chars/3) + cjk_chars`（确定性、无 tokenizer、无网络）
- [x] 测试 30 项

### Phase 6.6.2：单文件 Context Size Control（commit `e3f0b3c`）

- [x] `measure_context(file_context) -> ContextStats`：只测不裁；`prompt_chars` 仅计 diff / changed methods / related / 元数据，`content` 与未变更 `classes[].code` 只进 `retained_source_chars`
- [x] `apply_context_budget(file_context, budget) -> FileContext`：related 按优先级整条删除；单条超限时 METHOD / CONSTRUCTOR / FIELD 整条删、NESTED_TYPE 可降级为声明头（依赖 `ClassContext.header_end_line`）；changed code 永不为 related 让路；diff 不裁
- [x] 优先级：reason（SIBLING > MEMBER）→ kind（METHOD > FIELD > CONSTRUCTOR > NESTED_TYPE）→ confidence → 与 changed_range 的行距 → start_line / name；保留条目**保持输入顺序**
- [x] `class_context_builder.py` 最小改动：填充 `header_end_line`（6.4 检测行为不变）
- [x] 输入不可变（`model_copy`）、幂等（已降级条目不二次收缩）；测试 61 项 + 契约 16 项

### Phase 6.6.3：多文件 Context Budget（commit `f4192dd`）

- [x] `plan_file_budgets(weights, budget)`：权重 = `1 + changed_method_count`；floor 优先、按权重分配、total 不足时按权重顺序确定性降级；输出顺序 = 输入顺序
- [x] `apply_context_budget_to_files(files, budget)`：逐文件复用 6.6.2，设置 `max_total_chars` 时进入全局二次削减（低重要度文件 → 同文件低优先级 related 先删；changed code 仍受保护；仍超则记录 `changed code exceeds total budget` 留给 Prompt 层）
- [x] `aggregate_stats(files)`：数值求和、`prompt_chars_by_kind` 首见序合并、`stats=None` 即时测量
- [x] 测试 40 项

### Phase 6.6.4：Token 控制（commit `d3ecb2f`）

- [x] `tokens_for_chars` / `chars_for_tokens`：与估算器同源（默认 3 字符/token，rate 下限 1；零/None/负数 → 0；精确往返）
- [x] `budget_from_tokens(...) -> ContextBudget`：把 token 限额换算为字符预算（单文件 / 多文件 / item / related / min-file），其余沿用 `base`（默认 `DEFAULT_BUDGET`），不修改 `base`
- [x] 未引入 tiktoken / tokenizers 等任何 Token SDK；未改 6.6.1~6.6.3 行为
- [x] 测试 49 项

### Phase 6.7.1：Java 侧 PR Context 读取（已提交并合并：PR #4）

- [x] `config/ReviewContextProperties`（`review.context.max-files=50` / `max-file-bytes=262144` / `max-fetch-pages=5` / `include-content-extensions=[java, py]`，含缺省值与扩展名归一化）；已登记到 `@EnableConfigurationProperties`，`application.yml` 同步
- [x] `github/GithubPullRequestFilesClient`：`GET /repos/{owner}/{repo}/pulls/{number}/files`，`per_page=100`，解析 `Link rel="next"` 分页；达到 `max-files` 立即停止后续请求；`max-fetch-pages` 安全上限；Link 缺失/畸形视为无下一页；保持 GitHub 返回顺序
- [x] `github/PullRequestFile`：`path / previousPath(previous_filename) / status / additions / deletions / changes / patch / blobUrl`
- [x] `prcontext/PrContextFile` / `PrContextResponse`：稳定 JSON 契约；空 `patch` 归一为 `null`；`content_available` / `content_truncated` / `content_reason`（蛇形字段，供 6.7.2 Python 侧对齐）
- [x] `prcontext/PrContextService`：从 ReviewTask 取 owner/repo/prNumber/commitSha → PR metadata → changed files → 逐文件内容决策；removed 与非 Java/Python 文件**在请求前**跳过；单文件 HTTP 失败仅降级该文件
- [x] `controller/PrContextController`：`GET /api/tasks/{taskId}/pr-context`；task 不存在 → 404（控制器内局部 `@ExceptionHandler(TaskNotFoundException)`）
- [x] `github/GithubFileContentClient` 修复：路径按段 `UriUtils` 编码（空格 / `#` / 中文安全）；`encoding != base64`、`type != file`、NUL 二进制、`size`/解码长度超限 → 明确标记 `content` 不可用且**不进入 JSON**；合法空文件（`size=0 + base64 + content=""`）仍返回空字符串
- [x] `github/GithubPullRequestClient` 追加 Token overload（原签名保留并委托，公共语义不变）
- [x] `github/FileContent` 追加 `contentReason` + `REASON_TOO_LARGE` / `REASON_BINARY`
- [x] Installation Token 单次复用：`PrContextService` 每次构建只取一次 Token 并贯穿 PR / files / contents 三个客户端（无全局缓存）
- [x] `content_reason` 取值：`removed` / `unsupported_language` / `too_large` / `binary` / `fetch_failed:<status>`（未知 HTTP 错误为 `fetch_failed:unknown`）
- [x] Java 测试 202/202（基线 152 + 新增 50：files client 14 / file content 9 / service 13 / controller 5 / properties 9）
- [x] `git diff --check` 通过；Python 本次零修改

**6.7.1 设计决策（已确认，不要再改）**

- `max-file-bytes` **无法**在 `GET /pulls/{n}/files` 阶段提前获知（该 API 不返回字节大小），因此采用 **contents 响应后的 `size` / 解码长度防护**；**不新增 Git Trees / Blobs API**（removed 与非 Java/Python 仍按规格在请求前跳过）
- `TaskNotFoundException` 在 `PrContextController` 内局部返回 404；其他 GitHub / Token 异常**沿用项目现有异常传播方式**（容器转 5xx），**不新增全局错误响应体系**
- `content_available` / `content_truncated` / `content_reason` 保持**蛇形字段名**，作为 6.7.2 Python 侧契约（其余字段沿用项目既有驼峰：taskId / owner / repo / prNumber / commitSha / previousPath / patch / blobUrl）

### Phase 6.7.2：Python PrContext DTO + PrContextClient（已提交并合并：PR #4）

- [x] `agent/app/schemas/pr_context.py`：`PrContext` + `PrContextFile`，严格对应 Java `GET /api/tasks/{taskId}/pr-context` 返回结构
  - Java 普通字段沿用项目既有 camelCase 映射（与 `TaskMessage` 一致：taskId / prNumber / commitSha / previousPath / blobUrl / baseRef / headRef）
  - `content_available` / `content_truncated` / `content_reason` 固定为**蛇形**（camelCase 变体不被接受，保持契约唯一）
  - `content` 允许 `null`；空字符串 `content=""` 仍表示**合法空文件**（`content_available=true`）
  - `content_reason` 原样保留 `removed` / `unsupported_language` / `too_large` / `binary` / `fetch_failed:*`
  - 必需字段：`path`、`status`（缺失 → ValidationError）；计数器与可选字段带容错默认值（0 / None / false）
- [x] `agent/app/context/pr_context_client.py`：`PrContextClient.fetch(task_id) -> PrContext`（async）
  - 使用既有 `httpx`（AsyncClient，与 DeepSeekClient 同风格），**未新增 HTTP 客户端依赖**
  - base URL 复用 `settings.JAVA_SERVICE_URL`，超时新增 `settings.PR_CONTEXT_TIMEOUT`（默认 30s，已同步 `.env.example`）
  - 非 2xx / 非 JSON / Schema 不符：记录日志后**原样抛出**（与 `AiServiceClient` / `JavaServiceClient` 约定一致），由调用方决定降级
  - 纯传输层：不做 Context 装配、不构建 Prompt、不做业务判断；日志不输出文件内容
- [x] 测试 44 项（`test_pr_context_schemas.py` 29 + `test_pr_context_client.py` 15）：完整解析 / 多文件顺序 / content=null 与 reason / 蛇形字段映射 / camelCase 变体拒绝 / 空文件保留 / 缺字段默认值 / 必需字段校验 / 404 / 5xx / 非 JSON / 空 files / 超时与 base URL 复用 / 传输层边界
- [x] Python 全量 948/948（基线 904 + 新增 44）

**6.7.2 设计决策**

- DTO 普通字段采用**与 `TaskMessage` 相同的 camelCase 字段名**（直接反序列化 Java JSON，无需 alias）；仅内容状态三字段使用蛇形，与 Java `@JsonProperty` 完全对齐
- 客户端为 **async**（未来消费者 `ReviewService` 也是 async；与 `DeepSeekClient` 风格一致），传输失败不包装成自定义异常，保持既有客户端约定
- 超时独立于 `AI_SERVICE_TIMEOUT`（上下文抓取涉及 Java 侧多次 GitHub 调用），但仍是同一套 `settings` 配置体系

### Phase 6.7.3：CodeContextBuilder（已提交并合并：PR #4）

- [x] `agent/app/context/code_context_builder.py`：`CodeContextBuilder.build(pr_context) -> CodeContext`（装配，无 IO、无预算、无 Prompt）
- [x] 复用 6.1~6.5 既有链路，不重复实现解析：`parse_patch → build_file_context → attach_method_contexts → attach_class_contexts → attach_related_code`
- [x] 字段映射：
  - `CodeContext.repository = "owner/repo"`、`pr_number`、`head_sha = commitSha`；**`base_sha` 保持 `None`**（Java 契约只提供 base 分支名而非 base SHA，不得把 ref 名当作 SHA 记录）
  - `PrContextFile.path/status/patch/previousPath` → `FileDiff`（patch=None → `patch_available=false` + note；renamed → `previous_path` 与新的 `path`）
  - `PrContextFile.content` → `FileContent { path, revision=commitSha, content, error=content_reason }` → `FileContext.content` / `line_count` / `content_available`
  - `content_reason` 保留在 `FileContext.content.error` 与 `notes` 中（removed / unsupported_language / too_large / binary / fetch_failed:*）
  - 文件顺序与 Java 返回顺序一致
- [x] 不可用内容安全语义：`content=null` 一律不伪造代码（methods/classes/changed_symbols/related_code 全为空、`line_count=0`、无 snippets/structure）；单个文件不可用不影响整体构建；REQUIRED 字段（如 removed 的 `skipped_reason`）与 note 保留原因
- [x] title / state / baseRef / headRef 不复制进 CodeContext（需要的调用方保留 PrContext；未为未来 Prompt 预设计字段）；未做任何 schema 结构调整
- [x] 未应用预算：`CodeContext.stats/truncation` 与各 `FileContext.stats/truncation` 保持 `None`（预算由 6.6.3 的 `apply_context_budget_to_files` 在接线阶段调用，留给 6.7.4）
- [x] 测试 30 项（`test_code_context_builder.py`）：正常映射 / 多文件顺序 / patch 保留 / patch=None / 可用内容与 6.1~6.5 联动（methods/classes/related）/ Python 文件 / 空文件 / renamed / removed / unsupported_language / too_large / binary / fetch_failed:* / 空 files / 不伪造不可用 content / 单个不可用不影响整体 / 输入不可变 / 确定性 / 预算未应用 / 无全局 note
- [x] Python 全量 978/978（基线 948 + 新增 30）；现有 6.1~6.6 测试零回归

**6.7.3 设计决策**

- `base_sha` 保持 `None`：Java `PrContextResponse` 只有 `baseRef`（分支名）没有 base SHA；**不新增字段**，也不把分支名写入 SHA 字段
- 不把 title/state/refs 复制进 `CodeContext`，避免为 Prompt 阶段提前扩 schema；6.7.4/6.7.5 可同时持有 `PrContext` 与 `CodeContext`
- 装配阶段不触发预算裁剪（保持 `stats/truncation=None`），预算作为显式步骤由调用方决定

### Phase 6.7.4：ReviewService 接线（已提交并合并：PR #4）

- [x] `agent/app/services/review_service.py`：`ReviewService` 新增可选注入 `pr_context_client` / `context_builder` / `context_budget`；`review()` 流程变为
  `_load_context(request) → build_messages(request) → llm_service.generate_findings(...)`
- [x] `agent/app/api/review_router.py`：生产注入 `PrContextClient`（新增 `get_pr_context_client` 依赖），正式接入取码
- [x] 正常路径：`PrContextClient.fetch(task_id)` → `CodeContextBuilder.build(pr_context)` → **Phase 6.6 预算**：`apply_context_budget_to_files(context.files, budget)`（默认 `DEFAULT_BUDGET`），并把 `aggregate_stats(files)` / `aggregate_truncation(files)` 回填到 `CodeContext.stats/truncation`
- [x] `agent/app/context/context_size_controller.py`：**最小追加** `aggregate_truncation(files) -> Truncation`（与既有 `aggregate_stats` 对称的汇总函数，未改 6.6 任何既有语义）
- [x] 失败降级（本阶段核心）：
  - `_load_context` 内 `fetch / build / budget` 的任何异常都被捕获 → **不向上抛出**（因此不会进入 Phase 4 的 `report_failure → retry` 链，避免对 404/契约不符/网络错误做无意义重试）
  - `ReviewTaskResult.status = "DEGRADED"`，`report.context = {available:false, degraded:true, reason:<短原因>}`，`report.summary` 明确写 "Review degraded ... PR context unavailable."
  - `reason` 只暴露失败类别：`http_error:<status>`（404/5xx）/ `ConnectError` / `ReadTimeout` / `ValidationError` / 其他类名；**不把异常 message 写进报告**（validator 消息可能回显代码内容）；完整堆栈仅 DEBUG 记录
  - `ReviewTask` 生命周期不受影响：worker 仍按原流程 `mark_completed`（degraded 不等于任务失败）
- [x] CodeContext **未接入 Prompt / LLM**：`build_messages(request)` 与 `llm_service.generate_findings(messages)` 与 Phase 5.2 完全一致（测试用 `messages == build_messages(request)` 静态证明）；CodeContext 仅被装配、预算并汇总进 `report.context`
- [x] Phase 4 重试策略**未改动**：LLM 失败（`LLMException` 等）仍照旧向上抛出触发既有 retry；只有 context 失败被本地降级
- [x] 未注入 `pr_context_client` 时保持 Phase 5 行为：`status=COMPLETED`、`report.context = {available:false, degraded:false, reason:"not_configured"}`
- [x] 测试 22 项（`test_review_service.py` 新增 17 + `test_context_size_controller.py` 新增 5）：正常装配与预算 / 多文件汇总 / prompt 未被改变 / 预算生效（related 被裁） / 404·5xx·网络异常·ValueError·ValidationError 全部 degraded / builder 异常 degraded / 不抛出 / not_configured 保持 Phase 5 / LLM 失败仍传播（含 degraded 情况下） / 请求不可变 / 确定性 / `aggregate_truncation` 汇总
- [x] Python 全量 1000/1000（基线 978 + 新增 22）；6.1~6.6 与 Phase 4/5 测试零回归

**6.7.4 设计决策**

- `status="DEGRADED"` 作为既有 `ReviewTaskResult.status` 的新取值表达降级；任务生命周期仍为 COMPLETED（degraded ≠ failed），不新增状态机
- 降级边界只包住 context 获取/装配/预算；**LLM 调用在边界之外**，因此真正的审查失败仍走 Phase 4 retry
- 预算始终执行（未显式传入时用 `DEFAULT_BUDGET`），装配与预算解耦但都由 `ReviewService` 显式调用
- 不在本阶段把 CodeContext 放进 Prompt（留 6.7.5）；`report.context` 只放摘要（数量/estimated_tokens/truncated），不放代码内容

### Phase 6.7.5：Prompt 接线（已提交并合并：PR #4）

- [x] `agent/app/prompts/code_context.py`（新）：`render_code_context(context)` / `render_context_unavailable(reason)`；纯渲染，无 IO、无预算逻辑、无 schema 变更
  - 渲染载荷与 6.6 预算度量同一口径（metadata / diff / changed methods / related code）+ 内容可用性 + stats / truncation 声明
  - `content` 全文与未变更 `classes[].code` 按 6.6 契约仍不发送（只进 `retained_source_chars`）；可用内容以 diff / changed method 切片 / related 切片呈现，Prompt 明示 "selection of the changed files, not the whole repository"
  - 行号只来自已有字段（hunk header、methods/classes/related 的 start-end、changed_ranges），不新算行号
- [x] `agent/app/prompts/review.py`：`build_messages(request, context=None, context_report=None)` 三态
  - 无 report（旧调用方）→ Phase 5.2 user message **逐字节不变**（回归测试锁定）
  - context 可用 → header + 渲染块；degraded → "PR context unavailable (reason: ...)"，不伪造代码
  - `SYSTEM_PROMPT` 追加硬约束：`file_path` 必须来自提供的上下文、行号必须存在于提供的 diff/代码、不得编造行号、截断/内容不可用不得当作"没有问题"的证据；既有 JSON schema 与规则全部保留
- [x] `agent/app/services/review_service.py`：`_load_context` 返回 `(context | None, report)`；`review()` 把两者交给 `build_messages`，并 DEBUG 记录 prompt 字符数（不记录内容）
- [x] 不可用内容：`content: unavailable (reason: ...)` 可区分 removed / unsupported_language / too_large / binary / fetch_failed:<status>；无代码围栏、无 "None" 文本
- [x] 截断声明：`Context truncation: THE CODE CONTEXT BELOW IS INCOMPLETE ...`（含 reasons / dropped / trimmed / removed_chars）；未截断时无任何截断声明
- [x] 测试 52 项（新 `test_code_context_prompt.py` 48 + `test_review_service.py` 净增 4：6.7.4 的 "prompt 不变" 静态断言被 context-in-prompt / 不可用 / 截断 / degraded / not_configured 取代）
- [x] Python 全量 1052/1052（1000 + 52）；6.1~6.7.4 与 Phase 4/5 零回归；`git diff --check` 通过

**6.7.5 设计决策**

- 渲染载荷严格对齐 6.6 预算口径（metadata + diff + changed methods + related）：full content 属 `retained_source_chars`（设计上不发送），Prompt 明确说明内容以切片呈现，避免"以下即完整仓库"的暗示
- classes / changed_symbols 只渲染定位性标签（名称 / 行号 / kind / source / confidence），不重复发送类体代码；字段变更由 related code 的 FIELD 项覆盖
- 可用性（reason）、截断（applied）、统计（stats）全部来自现有模型字段，Prompt 层不重新计算预算
- `build_messages` 保持向后兼容三态；只有 degraded 输出 unavailable 语句，`not_configured` 保持 Phase 5 行为
- 渲染文本含不可信源码，禁止写日志；ReviewService 只记录字符数

### Phase 6.7.6：真实 PR E2E 联调（已提交并合并：PR #4）

环境修复（均为本机配置/环境，未改业务代码）：
- [x] `.env` 陈旧项修复（gitignored，不入库）：私钥路径指向实际存在的 pem 文件；补充真实 `GITHUB_INSTALLATION_ID`（165170316，zhangyu1108l / app codesentinel-lab）
- [x] Docker Desktop 启动 + `docker compose up -d mysql`（3307，复用既有 volume）；未启动 compose Redis（6379 沿用本机实例）
- [x] `codesentinel.review_task` 表存在且列与实体一致（未新建/修改表）
- [x] Spring 以 `-Dspring-boot.run.workingDirectory=<repo root>` 启动（私钥路径按进程 CWD 解析，`spring-boot:run` 默认工作目录为模块目录——启动方式问题，非代码缺陷）
- [x] Python 侧从 `.env` 显式导出环境变量后启动 FastAPI / Worker（settings.py 按 CWD 读取 `.env` 的既有约定）
- [x] Smee 转发重建（GitHub App webhook URL → `http://localhost:8080/api/github/webhook`）

真实 PR 联调（PR #3，分支 `test/phase6-e2e`，经 GitHub API 创建，未合并）：
- [x] 测试内容：`e2e-fixtures/Phase6Sample.java`（added）、`e2e-fixtures/phase6_sample.py`（added）、`e2e-fixtures/notes.md`（added，unsupported）、`agent/app/worker/java_client.py`（modified，单方法注释变更）
- [x] **task 4**（synchronize，cf2f13fb）：webhook → Task → Redis → Worker → `/pr-context` 200（files=3, withContent=2）→ 预算（estimatedTokens=377, truncated=false）→ Prompt → DeepSeek 200 → **COMPLETED, findings=2**
- [x] **task 5**（modified 文件，9c5f4199）：files=4, withContent=3, estimatedTokens=1188, related_kept=2 → **COMPLETED, findings=2**
- [x] A：`/pr-context` 返回真实 path / status / additions / deletions / changes / patch；Java/Python 有 content；md = `unsupported_language` 无 content；文件顺序 = GitHub 顺序
- [x] B：`PrContextClient` 解析真实 Java JSON，snake_case 三字段映射正确；`CodeContextBuilder` 构造真实 CodeContext；输入顺序保留；不可用文件未伪造代码
- [x] C：真实上下文进入 6.6 预算；stats 与渲染载荷口径一致（prompt_chars=1126 / 3559，estimated_tokens=377 / 1188）；本 PR 未触发截断（整文件 added / 单行 modified），无虚假截断声明
- [x] D：录制最终 messages 验证：repository / PR / commit SHA / 文件路径 / diff / changed methods（真实代码切片）/ related code（task 5：`related_kept=2`）/ 不可用原因 / 硬约束全部存在；15 项检查全 OK
- [x] E：真实 DeepSeek findings 逐条核验：`file_path` ∈ 提供上下文；`start_line/end_line` 均落在该文件被提供的行区间内（Java 7-10 ⊂ 变更方法 7-10；Python 1-2 ⊂ 方法 1-2）
- [x] F（受控 degraded）：Spring 以坏私钥路径运行（仅上下文接口 500）→ task 6：`/pr-context` 500 → 日志 "PR context unavailable ... reason=http_error:500" → DeepSeek 仍被调用（Phase 5 流程保留）→ **status=DEGRADED, findings=0**；degraded Prompt 含 "PR context unavailable" 且无代码/围栏；**不进入 Phase 4 retry**（MySQL：COMPLETED、retry_count=0、无 error_message）
- [x] F 恢复：还原 Spring 后 task 7（69b0c3aa）：files=4, withContent=3, estimatedTokens=1203 → **COMPLETED, findings=1**（同 PR 仅 commit 变化 → 新 task，幂等正常）
- [x] G 回归：Python **1052/1052**；Java **202/202**（BUILD SUCCESS）；`git diff --check` 通过
- [x] 安全检查：Spring / Worker / AI 正常日志无 API Key、JWT、私钥、密码模式命中；未输出完整敏感源码

**6.7.6 结论**

- **真实 E2E PASS**：真实 PR 从 webhook → Task → Redis → Worker → PR Context → CodeContext → Budget → Prompt → DeepSeek → Findings 全链路成功（task 4 / 5 / 7）；受控 degraded 演练通过（task 6）
- **未发现 6.7.x 业务代码缺陷**（无需最小修复）；发现的问题均为环境/启动配置类（见 §已知问题）
- **Phase 6 正式完成**，下一阶段为 Phase 7（Static Analysis）

## Phase 6 当前链路（纯 Python，离线可测）

```text
GitHub patch / status / path / previous_path
    ↓ diff_parser.parse_patch
FileDiff { hunks, changed_ranges, additions, deletions, patch_available, notes }
    ↓ file_context_builder.build_file_context(+ FileContent)
FileContext { content, line_count, content_available, skipped_reason, notes }
    ↓ method_context_builder.attach_method_contexts
FileContext.methods[]  +  changed_symbols[]
    ↓ class_context_builder.attach_class_contexts
FileContext.classes[]  +  methods[].enclosing_class  +  FileContext.enclosing_class
    ↓ related_code_builder.attach_related_code
FileContext.related_code[]
    ↓ （6.7.3 已实现）CodeContextBuilder.build 装配为 CodeContext
    ↓ （6.7.4 已实现）apply_context_budget_to_files（6.6 预算）→ CodeContext.stats/truncation
    ↓ （6.7.5 已实现）render_code_context → build_messages user message（diff + methods + related + 声明）
    ↓ （6.7.6 已验收）真实 PR 端到端联调通过（PR #3：task 4/5/7 COMPLETED + task 6 DEGRADED 演练）
```

共享层：

```text
source_scanner.py     掩码 / 大括号深度 / 声明终止符 / 缩进块 / 注解回溯 / 签名折叠 / 切片
file_context_builder  split_lines / count_lines（Git 行模型）
```

## 关键设计

- 行号统一为 **1-based + diff 新文件侧**，Method / Class / Related 三级范围可直接与 `changed_ranges` 比较
- 所有降级都显式化：`notes` / `skipped_reason` / `patch_available` / `content_available` / `confidence`，禁止静默丢数据、禁止伪造行号或名称
- 全部为纯函数、无 IO、无第三方依赖；`build_*` 不抛异常，`attach_*` 一律返回 `model_copy`，输入不可变
- `source` + `confidence` 贯穿三级符号，为后续 Validator / 行级评论定位提供可信度依据
- 代码内容属不可信用户源码：**禁止写日志**，后续若要把 context 摘要写进 report 必须先剥离 `content` / `code`

## 测试结果

| 服务 | 总数 | 通过 | 状态 |
|---|---|---|---|
| Python (agent) | 1052 | 1052 | ✅（6.7.5 新增 52：1000 → 1052） |
| Java (Spring Boot) | 202 | 202 | ✅（6.7.1 新增 50：152 → 202） |

Phase 6 测试分布：

```text
test_diff_parser.py                   77
test_code_context_schemas.py         152
test_file_context_builder.py          76
test_method_context_builder.py       120
test_class_context_builder.py        131
test_related_code_builder.py          89
test_context_size_controller.py      185
test_pr_context_schemas.py            29
test_pr_context_client.py             15
test_code_context_builder.py          30
test_code_context_prompt.py           48（6.7.5 新增）
test_review_service.py                29（含 6.7.5 新增 4）
Phase 5 及更早（不含 review_service）   71
```

Java 6.7.1 新增分布：

```text
GithubPullRequestFilesClientTest      14
GithubFileContentClientTest           20（11 → 20）
PrContextServiceTest                  13
PrContextControllerTest                5
ReviewContextPropertiesTest            9
```

## 已知问题 / 技术债

- 6.7.1 ~ 6.7.6 全链路已就绪并完成真实 PR E2E 验收（PR #3，task 3~8）；**未发现 6.7.x 业务代码缺陷**
- Phase 6 已提交并合并：commit `16ac526`，PR #4 merge `35ba7a67`，分支 `feature/phase6-code-context` 已删除；测试 PR #3 与分支 `test/phase6-e2e` 保留在远端（未合并），MySQL task 3~8 为联调记录
- 规模观察（PR #4 自动审查，task 8）：48 文件 PR 的 Java PR Context 构建实测 **30.09s**，超过 Python `PR_CONTEXT_TIMEOUT` 默认 30s → `ReadTimeout` → DEGRADED（降级语义正确，但多文件 PR 会系统性降级）；后续可选：调大超时 / Java 侧并发取 contents / 限制取内容文件数
- 联调环境问题（非代码缺陷，已在本地处理，`.env` 不入库）：
  - Spring 私钥路径按进程 CWD 解析：`spring-boot:run` 默认工作目录为模块目录 → 需 `-Dspring-boot.run.workingDirectory=<repo root>` 或绝对路径；`.env` 中陈旧私钥文件名与缺失 `GITHUB_INSTALLATION_ID` 已修复
  - Docker Desktop 引擎需先启动（MySQL 走 compose 3307；本机 3306 为无关实例）；Redis 沿用本机 6379
- `handler.py` 仍传 `files=[]`：仅影响 Prompt header 的文件列表显示；Context 按 task_id 获取，不影响链路（观察项）
- Worker 日志每分钟出现 `Redis BLPOP error: Timeout reading from socket`：redis-py 8.1.0 与 requirements 声明不符的既有债务（超时抛异常而非返回 nil），不影响任务消费
- `max-file-bytes` 只能在 contents 响应后判定（`pulls/{n}/files` 无字节大小），超大文件仍会各发一次 contents 请求后才判为 `too_large`；严格"不请求"需要 Git Trees/Blobs size（已决策不引入）
- `content_truncated` 当前恒为 `false`：超限内容按不可用处理，不返回截断正文
- 单文件 contents 的**网络级异常**（非 `GithubApiException`）会终止整个 PR Context；仅 HTTP 4xx/5xx 按 `fetch_failed:<status>` 降级
- 降级语义已在 6.7.4 实现：context 失败 → `status=DEGRADED` + `report.context.reason`（`http_error:<status>` / 异常类名），不进入 Phase 4 retry；**LLM 失败仍照旧抛出触发既有 retry**（Phase 4 未改动）
- 预算已由 `ReviewService` 在 6.7.4 显式应用（默认 `DEFAULT_BUDGET`，可注入覆盖），`CodeContext.stats/truncation` 已回填（新增 `aggregate_truncation` 汇总，未改 6.6 既有语义）
- Prompt 渲染对齐 6.6 预算口径：**full content 不发送**（`retained_source_chars`），可用内容以 diff / changed-method / related 切片呈现；`estimated_tokens` 度量的是该切片载荷（含少量固定声明文本未计入）
- 状态可见性限制：degraded 目前只体现在 `ReviewTaskResult.status/report`，worker 仍 `mark_completed`（Java 侧 MySQL 为 COMPLETED）；若需要把 degraded 回传 Java，属后续阶段（不新增数据库结构）
- `_anchors` 对每个 `changed_range` 只探测首尾两行，单个区间跨越 3 个及以上类型时中间类型可能漏成 anchor（只影响完整性，不产生错误项）
- Python 多行字符串属性（`TEXT = """` 跨行）的 `end_line` 停在起始行，`code` 只含首行（不产生误报，其内部行由 `in_triple` 跳过）
- Java 已知漏识别：4 层以上嵌套泛型返回类型的方法、字段初始化含匿名类或双花括号初始化、嵌套在类内部的 interface / abstract 无 body 声明方法（depth ≥ 2）、行内注解含嵌套括号
- Java 多声明符字段 `private String a, b;` 只取首个名字
- Python 属性识别不跨反斜杠续行；`x += 1` 不算声明（有意排除）
- 启发式定位固有误差：全部 `source=HEURISTIC`，`confidence ≤ 0.9`

## Phase 6 状态

**✅ 已完成**

6.1~6.7.6 全部完成并通过真实 PR E2E 验收：构建链（Diff → File → Method → Class → Related）、大小 / Token 预算、Java PR Context 只读接口、Python `PrContext` DTO / Client、`CodeContextBuilder` 装配、`ReviewService` 接线（含取码失败降级）、Prompt 渲染（diff + changed methods + related code + 可用性/截断声明 + file_path/行号硬约束），以及真实 PR 全链路联调（PR #3：task 4/5/7 COMPLETED + task 6 受控 DEGRADED；Python 1052 / Java 202）。已提交 `16ac526` 并合并至 `main`（PR #4，merge `35ba7a67`）。已知限制：Imports / namespace / package 分析未实现（不影响本阶段验收，留待后续按需）。

## 当前任务

Phase 7 已完成（正式验收通过）：7.1（统一静态分析数据结构）、7.2（工具执行框架）、7.3（Ruff 适配器）、7.4（Bandit 适配器）、7.5（Semgrep 适配器）、7.5.1（公共路径校验重构）、7.6（PMD 适配器）、7.6.1（PMD 启动方式安全补丁）、7.6.2（PMD 7.28.0 真实联调）、7.7.1（Checkstyle 适配器）、7.7.2（Checkstyle 14.3.0 真实联调）已完成（见 §10）。

## 阻塞问题

暂无。

---

# 10. Phase 7：Static Analysis

## Java

计划使用：

```text
PMD
Checkstyle
Semgrep
```

后续可选：

```text
SpotBugs
```

## Python

计划使用：

```text
Ruff
Bandit
Semgrep
```

## 目标

统一转换为：

```text
StaticAnalysisResult
```

然后提供给 Agent：

```text
Static Analysis
      +
Code Context
      ↓
LLM Agent
```

## 子任务

- [x] 统一结果 Schema（Phase 7.1）
- [ ] Java analyzer adapter
- [ ] Python analyzer adapter
- [x] PMD（Phase 7.6）
- [x] Checkstyle（Phase 7.7.1）
- [x] Semgrep（Phase 7.5）
- [x] Ruff（Phase 7.3）
- [x] Bandit（Phase 7.4）
- [x] Tool Error Handling（Phase 7.2 执行层）

## Phase 7 子阶段

### Phase 7.1：统一静态分析数据结构（已完成，待验收）

- [x] `agent/app/schemas/static_analysis.py`（新）：`StaticAnalysisTool`（RUFF / BANDIT / SEMGREP / PMD / CHECKSTYLE）、`StaticAnalysisStatus`（OK / UNAVAILABLE / TIMEOUT / ERROR / PARSE_ERROR）、`StaticAnalysisErrorCode`（TOOL_NOT_FOUND / SPAWN_FAILED / TIMEOUT / PROCESS_FAILED / INVALID_OUTPUT / SCHEMA_MISMATCH / UNKNOWN）、`StaticAnalysisFinding`、`StaticAnalysisResult`
- [x] `category` / `severity` 直接复用 `app.schemas.review` 既有枚举，不新建第二套分类；Finding 不含 confidence（工具不产出校准置信度，不得凭空赋予）
- [x] Finding 约束：`rule_id` / `message` 非空白；`start_line` ≥ 1；`end_line` ≥ `start_line`；`file_path` 必须为非空仓库相对路径（拒绝绝对路径、UNC、Windows 盘符、`..` 穿越、首尾空白）；行号 1-based（与 Phase 6 契约一致）
- [x] Result 约束：`OK` 必须无 `error_code` 且允许 findings 为空；非 OK 状态必须有安全 `error_code` 且 findings 必须为空（部分/未验证结果不得伪装成功）；findings 的 `tool` 必须与 result 一致
- [x] 非零退出码 ≠ 失败：`OK + exit_code=1 + findings` 合法（工具检出问题）；`exit_code` / `duration_ms`（≥0）可选；错误字段只允许有限安全类别，原始 stdout / stderr / 源码 / 异常详情不得进入
- [x] 测试 126 项（`agent/tests/test_static_analysis_schemas.py`）：枚举、缺失字段、空白值、行号、路径（含绝对/盘符/穿越/合法相对）、OK 空 findings、非 OK 约束、退出码区分、duration_ms 边界、序列化/反序列化、工具一致性；全部合成数据，无网络 / 无外部工具 / 无 DeepSeek
- [x] Python 全量 1178/1178（基线 1052 + 新增 126）；不改依赖与构建文件；未接入 ReviewService / Prompt；未实现 runner / 适配器

**Phase 7.1 设计决策**

- 路径与行号校验放在 Schema 层（`field_validator` / `model_validator`），后续适配器只负责把工具原始输出规范化到该契约
- 非 OK 状态强制要求 `error_code` 且禁止 findings：无独立的"部分结果"字段，杜绝失败结果被当作完整成功结果消费
- `findings[].tool` 保留工具来源，允许未来多工具结果合并时不丢溯源
- 工具规则到 `Category` / `Severity` 的映射由适配器（7.3+）负责，Schema 只复用枚举

### Phase 7.2：工具执行框架（已完成，待验收）

- [x] `agent/app/analyzers/`（新包）：`execution.py`（执行请求 / 结果模型、`Executor` 协议、默认 `SubprocessExecutor`）、`json_output.py`（JSON 解析边界）、`tool_runner.py`（`ToolRunner` 封装）
- [x] `CommandExecutionRequest`：command 必须为非空参数列表（首元素非空白、禁 NUL；字符串命令直接拒绝）；`cwd` 可选（非空白、禁 NUL，执行器启动前校验必须为已存在目录）；`timeout_seconds` 默认 60s（0 < t ≤ 600）；`max_output_bytes`（每流）默认 1 MiB（1 ≤ n ≤ 16 MiB）
- [x] `CommandExecutionResult`：`status` / `exit_code`（无法取得为 None）/ `stdout` / `stderr` / `duration_ms` / `stdout_truncated` / `stderr_truncated` / `error_code` / `truncated` 派生属性；`COMPLETED` 允许任意退出码且不得带 `error_code`（非零退出码 ≠ 失败）；非 COMPLETED 必须带安全 `error_code`；`UNAVAILABLE` 不得带退出码
- [x] 执行语义：`shell=False` 恒成立；可执行文件缺失 → `UNAVAILABLE` + `TOOL_NOT_FOUND`（不启动进程）；cwd 无效 / 启动 OSError → `ERROR` + `SPAWN_FAILED`；超时 → 杀进程（POSIX 杀进程组）→ `TIMEOUT` + `TIMEOUT`；意外异常 → `ERROR` + `UNKNOWN`
- [x] 输出限制：stdout / stderr 各由 daemon 线程并行读取，最多保留 `max_output_bytes` 字节，超出部分持续排空并丢弃（避免子进程因管道写满阻塞），内存上限 = 每流限额；截断 / 未排空均显式标记，不伪装完整输出
- [x] `parse_json_output`：区分 `VALID` / `EMPTY`（空白输出）/ `INVALID`（非空但非法 JSON）；普通文本绝不当作 JSON 成功；非 VALID 一律 `INVALID_OUTPUT`，不携带异常文本或源码
- [x] `ToolRunner`：可注入 `Executor`（默认 `SubprocessExecutor`），统一默认超时 / 输出上限并支持单次覆盖；不解析 JSON、不解释退出码、不产出 findings
- [x] 测试 3 个文件共 133 项（`test_analyzer_execution.py` / `test_analyzer_json_output.py` / `test_analyzer_tool_runner.py`）：fake executor 覆盖分支；真实子进程仅用 `sys.executable`（可信、无外部分析器、无网络）验证退出码 / 超时 / 截断 / 缺失工具 / cwd
- [x] 未安装任何工具、未改依赖与构建文件、未实现适配器 / 调度器 / 聚合器 / Prompt / Java 改动

**Phase 7.2 设计决策**

- 执行层只回答"进程如何结束"，与"分析是否成功 / 有无 findings"解耦：非零退出码保持 `COMPLETED`，最终 `StaticAnalysisStatus` 由适配器结合 JSON 解析决定
- `ExecutionStatus`（COMPLETED / UNAVAILABLE / TIMEOUT / ERROR）与 7.1 状态语义对齐但不复用，避免把进程完成误当分析成功
- 错误只暴露 `StaticAnalysisErrorCode`；默认日志仅记录可执行文件名 / 状态 / 退出码 / 耗时与异常类型，不记录 stdout / stderr 内容
- 同步执行（subprocess 阻塞）；未来接入 async `ReviewService` 时由调用方用 `asyncio.to_thread` 包装，本阶段不引入 async executor
- 命令由调用方（适配器）以固定参数列表构造；框架拒绝字符串命令，PR 内容不进入命令拼接

### Phase 7.3：Ruff 适配器（已完成，待验收）

- [x] `agent/app/analyzers/ruff_adapter.py`（新）：`RuffAdapter.analyze(repo_dir, file_paths) -> StaticAnalysisResult`，经 `ToolRunner` 执行，复用 `parse_json_output`
- [x] 命令构造：`ruff check --output-format json --isolated --no-cache <files...>`（参数列表、`shell=False`；`--isolated` 禁止读取被审仓库配置，`--no-cache` 不在工作区留缓存；规则选择暂用 Ruff 默认，留待规则引擎阶段）
- [x] 输入校验：`repo_dir` 必须为已存在目录；目标必须为仓库相对 `.py` / `.pyi` 且存在于仓库内（拒绝绝对 / 盘符 / UNC / `..`、`.`、空段、首尾空白、字符串形式的 file_paths、空列表；反斜杠归一为正斜杠；重复目标去重）；非法输入抛 `ValueError`，不启动进程
- [x] 状态映射：执行层 UNAVAILABLE / TIMEOUT / ERROR 原样映射并透传安全 `error_code`；`COMPLETED` 且退出码 ∈ {0, 1} 才进入 JSON 解析（Ruff：0 无诊断 / 1 有诊断；非零退出码 ≠ 失败）；其他退出码 → `ERROR` + `PROCESS_FAILED`
- [x] 解析策略：stdout 被截断 → `PARSE_ERROR` + `INVALID_OUTPUT`；空 / 非法 JSON → `PARSE_ERROR` + `INVALID_OUTPUT`；非 list、条目缺失 / 非法字段（含缺失或非法行号、code 为 null / 空白、message 空白、end_row < row）→ `PARSE_ERROR` + `SCHEMA_MISMATCH`；任一非法条目使整次运行失败，不输出部分 findings；仅 stderr 截断不影响 JSON 结果
- [x] 诊断映射：`tool=RUFF`；`rule_id` 取 Ruff 规则码；`file_path` 归一为仓库相对正斜杠路径且必须属于请求目标（仓库内绝对路径可归一；仓库外 / 穿越 / 未请求文件一律拒绝）；行号 1-based；`message` 原样保留
- [x] 类别映射：前缀表（`S`→SECURITY、`B`/`TRY`/`BLE`→BUG、`PERF`→PERFORMANCE、其余→QUALITY）+ 精确覆盖（`F811`/`F821`/`F822`/`F823`→BUG）；严重度由类别派生（SECURITY→HIGH、BUG→MEDIUM、PERFORMANCE→LOW、QUALITY→INFO）；未新增枚举值
- [x] 安全：不拼接 PR 内容、不扫描整个仓库；错误字段只暴露 `StaticAnalysisErrorCode`；日志不含 stdout / stderr / 诊断消息 / 源码
- [x] 测试 126 项（`test_analyzer_ruff_adapter.py`，fake executor + 合成 JSON，未安装 / 未调用真实 Ruff）：命令构造、单 / 多条映射、类别与严重度、非零退出码、工具缺失、超时、启动失败、空 / 非法 / 结构错误 JSON、非法行号、截断、路径穿越 / 绝对路径、输入校验、结果契约
- [x] Python 全量 1437/1437（基线 1311 + 新增 126）；未安装 Ruff、未改依赖 / 构建 / 7.1 Schema / 7.2 框架

**Phase 7.3 设计决策**

- 退出码只作为进入 JSON 解析的门槛（0/1），不直接等同失败或成功；最终结论由 JSON 结果决定
- 对工具输出保持零信任：任一无法安全映射的条目使整次运行 `SCHEMA_MISMATCH`，与 7.1“非 OK 不携带 findings”一致，杜绝部分结果伪装成功
- 路径映射要求诊断文件必须属于调用方请求的目标集合，防止工具输出把 finding 锚定到未请求文件
- `--isolated` / `--no-cache`：结果不受被审仓库配置影响，且不在被审工作区留下缓存

### Phase 7.4：Bandit 适配器（已完成，待验收）

- [x] `agent/app/analyzers/bandit_adapter.py`（新）：`BanditAdapter.analyze(repo_dir, file_paths) -> StaticAnalysisResult`，经 `ToolRunner` 执行，复用 `parse_json_output` 与 Ruff 适配器的路径守卫（只导入，未修改 RuffAdapter）
- [x] 命令构造：`bandit -f json <files...>`（参数列表、`shell=False`；不带 `-r` —— 不扫描目录，且 Bandit 仅在 `-r` 时自动读取仓库 `.bandit` 配置；不带 `--exit-zero` —— 保留退出码 1；规则集为 Bandit 默认）
- [x] 输入校验：与 Ruff 适配器共用同一守卫（`repo_dir` 必须存在；目标为仓库内已存在 `.py` / `.pyi`；拒绝绝对 / 盘符 / UNC / `..`、`.`、空段 / 首尾空白 / 字符串 targets / 空列表；反斜杠归一、重复去重）；非法输入抛 `ValueError`，不启动进程
- [x] 状态映射：执行层 UNAVAILABLE / TIMEOUT / ERROR 原样映射并透传安全 `error_code`；`COMPLETED` 且退出码 ∈ {0, 1} 才进入 JSON 解析（Bandit：0 无问题 / 1 发现问题；非零 ≠ 失败）；其他退出码 → `ERROR` + `PROCESS_FAILED`
- [x] 解析策略：stdout 截断 → `PARSE_ERROR` + `INVALID_OUTPUT`；空 / 非法 JSON → `PARSE_ERROR` + `INVALID_OUTPUT`；顶层非对象、缺 `results` / `errors`、类型错误、条目非法（缺字段、test_id / issue_text 空白、行号非法、line_range 非法、severity / confidence 非法、end < start）→ `PARSE_ERROR` + `SCHEMA_MISMATCH`；`errors` 非空 → `ERROR` + `PROCESS_FAILED`（扫描不完整不得伪装成功）；任一非法条目使整次运行失败，不输出部分 findings；仅 stderr 截断不影响 JSON 结果
- [x] 诊断映射：`tool=BANDIT`、`category=SECURITY`；`rule_id=test_id`；`message=issue_text`；`start_line=line_number`；`end_line=max(line_range)`（有可信跨度时），否则等于 `start_line`（保守、不伪造跨度）；`file_path` 归一为仓库相对正斜杠且必须属于请求目标
- [x] 严重度：`issue_severity` 1:1 映射（LOW / MEDIUM / HIGH → 既有枚举），不代表最终漏洞风险；`issue_confidence` 仅校验（LOW / MEDIUM / HIGH），不写入 Schema、不影响严重度
- [x] 安全：不拼接 PR 内容、不扫描整个仓库、不读取仓库配置；错误字段只暴露 `StaticAnalysisErrorCode`；日志不含 stdout / stderr / 扫描错误原因
- [x] 测试 133 项（`test_analyzer_bandit_adapter.py`，fake executor + 合成 JSON，未安装 / 未调用真实 Bandit）：命令构造、状态与退出码、单 / 多条映射、严重度与类别、置信度处理、行号与跨度、空 / 非法 / 结构错误 JSON、扫描 errors、截断、路径归一与拒绝、输入校验、结果契约
- [x] Python 全量 1570/1570（基线 1437 + 新增 133）；未安装 Bandit、未改依赖 / 构建 / 7.1 Schema / 7.2 框架 / RuffAdapter

**Phase 7.4 设计决策**

- 显式文件目标 + 不使用 `-r`：既不扫描整个仓库，也天然避免读取被审仓库的 `.bandit` 配置（Bandit 官方文档：`.bandit` 仅在 `-r` 时自动发现）
- `errors` 非空即判 `PROCESS_FAILED`：Bandit 已声明部分文件未完成分析，与 7.1"非 OK 不携带 findings"一致，不把部分扫描当完整结果
- `end_line` 缺省为 `start_line`：Bandit 无跨度时保守处理，绝不外推伪造范围；跨度与起始行矛盾时整次运行失败
- 路径守卫复用 `ruff_adapter` 的私有辅助函数（导入方式，未修改其代码）；两个适配器执行完全相同的路径规则，后续适配器增多时可抽取公共模块

### Phase 7.5：Semgrep 适配器（已完成，待验收）

- [x] `agent/app/analyzers/semgrep_adapter.py`（新）：`SemgrepAdapter.analyze(repo_dir, file_paths) -> StaticAnalysisResult`，经 `ToolRunner` 执行，复用 `parse_json_output`
- [x] 可信规则配置：构造器要求调用方提供 `config_path`（必须存在且为文件；每次运行校验不得位于被审仓库内）；命令只传 `--config=<绝对可信路径>`，不使用 `--config auto` / 注册表 / URL / 被审仓库 `.semgrep`、`semgrep.yml`
- [x] 命令构造：`semgrep scan --json --metrics=off --disable-version-check --no-git-ignore --config=<trusted> <files...>`（参数列表、`shell=False`；`--metrics=off` 禁遥测、`--disable-version-check` 禁版本检查、`--no-git-ignore` 防仓库 .gitignore 隐藏显式目标）
- [x] 目标校验自带路径守卫（不新增跨模块私有依赖）：仓库内已存在文件、拒绝绝对 / 盘符 / `..`、`.`、空段、NUL、首尾空白、字符串 targets；反斜杠归一正斜杠、重复去重；多语言（无后缀限制）
- [x] 状态映射：执行层 UNAVAILABLE / TIMEOUT / ERROR 原样映射并透传安全 `error_code`；`COMPLETED` 且退出码 ∈ {0, 1} 才进入 JSON 解析（Semgrep：0 OK / 1 有发现；2 fatal / 3 invalid target / 5 YAML / 7 missing config 等 → `ERROR` + `PROCESS_FAILED`）
- [x] 解析策略：stdout 截断 → `PARSE_ERROR` + `INVALID_OUTPUT`；空 / 非法 JSON → `PARSE_ERROR` + `INVALID_OUTPUT`；顶层非对象、缺 `results` / `errors` / `paths.scanned`、类型错误、条目非法（check_id / message 空白或非法、severity 未知、start / end 行号非法、end < start）→ `PARSE_ERROR` + `SCHEMA_MISMATCH`；任一非法条目使整次运行失败
- [x] 扫描完整性：`errors` 非空 → `ERROR` + `PROCESS_FAILED`；`paths.scanned` 归一后必须覆盖全部请求目标，否则 `ERROR` + `PROCESS_FAILED`（`.semgrepignore` 静默跳过等不完整扫描不伪装成功）；多余 scanned 条目容忍
- [x] 诊断映射：`tool=SEMGREP`；`rule_id=check_id`；`message=extra.message`；`start_line=start.line`；`end_line=end.line`（存在时）否则等于 `start_line`（不伪造位置）；`file_path` 归一为仓库相对正斜杠且必须属于请求目标（Windows 下按文件系统大小写不敏感匹配并回传目标拼写）
- [x] 严重度：`extra.severity` 明确映射（ERROR→HIGH、WARNING→MEDIUM、INFO→LOW），不代表最终风险结论；未知值 → `SCHEMA_MISMATCH`
- [x] 类别：优先可信规则元数据 `extra.metadata.category`（security→SECURITY、correctness→BUG、performance→PERFORMANCE、best-practice / maintainability / portability→QUALITY），其次 check_id 稳定段回退，保守默认 QUALITY（不武断归为安全漏洞）
- [x] 安全：不拼接 PR 内容、不扫描目录、不读取仓库配置、不隐式联网；错误只暴露 `StaticAnalysisErrorCode`；日志不含 stdout / stderr / message / 源码
- [x] 测试 159 项（`test_analyzer_semgrep_adapter.py`，fake executor + 合成 JSON，未安装 / 未调用真实 Semgrep）：命令与可信配置、状态与退出码、严重度与类别映射、行号、解析失败、扫描完整性与 errors、截断、路径映射、输入校验、多语言目标、安全与结果契约
- [x] Python 全量 1729/1729（基线 1570 + 新增 159）；未安装 Semgrep、未改依赖 / 构建 / 7.1 Schema / 7.2 框架 / RuffAdapter / BanditAdapter

**Phase 7.5 设计决策**

- 规则配置安全边界：可信配置由调用方传入且必须在被审仓库之外；`--config` 只接受文件路径（目录 / URL / 注册表均被校验拒绝），因此无需先做架构改造即可满足"不得信任仓库内配置"
- 完整性双闸门：`errors` 非空与 `paths.scanned` 覆盖不足都判 `PROCESS_FAILED`；已知 `.semgrepignore` 无法用稳定 CLI 关闭，由覆盖检查兜底而非静默部分成功
- 路径守卫自带（不复用 Ruff / Bandit 私有函数，不新增跨模块依赖）；识别的技术债：建议后续抽取公共 `path_guard` 模块，但本轮不修改既有适配器
- 类别默认 QUALITY（自定义规则无元数据时不冒充安全漏洞）；严重度为工具级翻译，最终风险由 Validator 判定

### Phase 7.5.1：适配器公共路径校验重构（已完成，待验收）

- [x] `agent/app/analyzers/path_guard.py`（新）：公共路径守卫 `validate_repo_dir` / `validate_targets`（可选后缀策略）/ `normalize_output_path` / `map_output_path`（可选 `fold_case`）/ `is_within`
- [x] 消除 BanditAdapter 对 RuffAdapter 私有路径函数的跨模块依赖；Ruff / Bandit / Semgrep 统一调用公共模块（仅剩 `_OutputError` 跨模块导入，属输出映射类，按范围未动）
- [x] 行为保持：Ruff / Bandit 仍限 `.py` / `.pyi`（后缀策略由适配器传入）；Semgrep 无后缀限制；绝对 / 盘符 / UNC / 穿越 / `.` / 空段 / NUL / 首尾空白 / 仓库外目标一律拒绝；归一仓库相对正斜杠；重复去重；存在性校验保留
- [x] 路径安全：所有包含判断基于 `os.path.realpath` + `os.path.commonpath`（非字符串前缀），符号链接 / junction 逃逸被拒绝；`is_within` 对 `/a/repo` 与 `/a/repository` 不误判；不同盘符不视为包含
- [x] Windows 大小写：Ruff / Bandit 保持精确匹配，Semgrep 保持 `os.path.normcase` 折叠并回传目标拼写（`fold_case=True`），行为与重构前一致
- [x] 测试 76 项（`test_analyzer_path_guard.py`）：合法相对路径 / 绝对 / 盘符 / UNC / 穿越 / 空路径 / 重复目标 / 扩展名策略 / 符号链接逃逸（目录级在本机经 junction 实际执行；文件级无权限时 skip 2 项）/ 仓库外输出 / 未请求文件 / Windows 分隔符与大小写映射 / `is_within` 前缀相似不误判
- [x] Ruff / Bandit / Semgrep 适配器既有测试 418/418 通过（未改任何测试），Python 全量 1805 passed / 2 skipped（基线 1729 + 新增 76）；`git diff --check` 通过
- [x] 未改公共 API、状态映射、规则映射、Schema、ToolRunner；未安装依赖

**Phase 7.5.1 设计决策**

- 接口按现有调用点最小化：后缀策略作为参数（而非统一限制），`fold_case` 保留 Semgrep 与 Ruff / Bandit 在 Windows 上的既有差异，避免借重构改变行为
- 目录级逃逸测试在无符号链接权限的 Windows 上使用 junction 回退（`cmd /c mklink /J`）实际执行；文件级符号链接测试无权限时显式 skip
- `_OutputError` 仍从 ruff_adapter 导入到 bandit_adapter（非路径辅助，属输出映射公共化，留待后续按需处理）

### Phase 7.6：PMD 适配器（已完成，待验收）

- [x] `agent/app/analyzers/pmd_adapter.py`（新）：`PMDAdapter.analyze(repo_dir, file_paths) -> StaticAnalysisResult`，经 `ToolRunner` 执行，复用 `parse_json_output` 与 `path_guard`
- [x] 依据（已核对官方文档与源码）：PMD 7.x CLI（`pmd check`；`--rulesets` 必填，可为 classpath 引用 / 文件 / URL；`--dir` 支持文件；`--no-cache`、`--no-progress`、`--format`）；退出码 0=无问题 / 4=发现问题 / 1=异常 / 2=用法错误 / 5=可恢复错误；JSON 结构按 PMD `JsonRenderer` 源码核对（`formatVersion` / `pmdVersion` / `timestamp` / `files` / `suppressedViolations` / `processingErrors` / `configurationErrors` 恒存在；violation 含 beginline / begincolumn / endline / endcolumn / description / rule / ruleset / priority / 可选 externalInfoUrl）
- [x] 命令构造：`pmd check --no-cache --no-progress --format=json --rulesets=<ref>... --dir=<file>...`（参数列表、`shell=False`；全部选项值用 `=` 挂接，文件名以 `-` 开头也不会被解析为选项；不用 `--report-file`（报告留在 stdout，日志走 stderr）；不用 `--no-fail-on-violation` / `--no-fail-on-error`（保留退出码 4/5 可观测））
- [x] 规则集可信边界：构造函数必须传入规则集引用；classpath 引用（`category/…xml` / `rulesets/…xml`）直接通过，外部文件须存在且每次运行校验不得位于被审仓库内；拒绝 http / https / file URL（不联网、不下载规则）
- [x] 目标：仅显式仓库相对 `.java` 文件（项目 Java 审查范围），不扫描目录；绝对 / 盘符 / UNC / 穿越 / `.` / 空段 / NUL / 首尾空白 / 不存在 → `ValueError` 且不启动进程
- [x] 状态映射：UNAVAILABLE / TIMEOUT / ERROR 透传安全 `error_code`；`COMPLETED` 且退出码 ∈ {0, 4} 才解析 JSON（4 = 发现问题，非零 ≠ 失败）；1 / 2 / 5 → `ERROR` + `PROCESS_FAILED`
- [x] 解析策略：stdout 截断 → `PARSE_ERROR` + `INVALID_OUTPUT`；空 / 非法 JSON → `PARSE_ERROR` + `INVALID_OUTPUT`；顶层非对象、缺 `files` / 三个数组字段、类型错误、条目非法（缺字段、rule / description 空白、priority 非法、行号非法、end < start、ruleset 空白）→ `PARSE_ERROR` + `SCHEMA_MISMATCH`；任一非法条目使整次运行失败
- [x] 扫描完整性：`processingErrors` 或 `configurationErrors` 非空 → `ERROR` + `PROCESS_FAILED`（可恢复错误可能意味着漏报，不伪装成功）；`suppressedViolations` 忽略（代码已主动抑制）
- [x] 诊断映射：`tool=PMD`；`rule_id=rule`；`message=description`；`start_line=beginline`；`end_line=endline`（缺省等于 beginline，不伪造）；`file_path` 仓库相对正斜杠且必须属于请求目标（未请求文件 → `SCHEMA_MISMATCH`）
- [x] 严重度：priority 明确映射（1→HIGH、2→MEDIUM、3→MEDIUM、4→LOW、5→INFO），工具级翻译非最终风险；非法值 → `SCHEMA_MISMATCH`
- [x] 类别：按 ruleset 映射（Error Prone / Multithreading→BUG、Security→SECURITY、Performance→PERFORMANCE、Best Practices / Code Style / Design / Documentation→QUALITY），未知或缺失保守默认 QUALITY
- [x] 安全：不拼接 PR 内容、不扫描目录、不读仓库规则、不联网；错误只暴露 `StaticAnalysisErrorCode`；日志不含 stdout / stderr / 描述 / 源码
- [x] 测试 169 项（`test_analyzer_pmd_adapter.py`，fake executor + 合成 JSON，未安装 / 未调用真实 PMD）：命令与规则集校验、状态与退出码、字段与类别 / 严重度映射、行号、解析失败、扫描完整性、截断、路径映射、输入校验、安全与结果契约
- [x] 回归：Ruff / Bandit / Semgrep / PathGuard 494 passed / 2 skipped（既有测试未改）；Python 全量 1974 passed / 2 skipped（基线 1805 + 新增 169）；`git diff --check` 通过
- [x] 未安装 PMD、未改依赖 / 构建 / 7.1 Schema / 7.2 框架 / `path_guard` / 既有适配器

**Phase 7.6 设计决策**

- 目标版本 PMD 7.x（本机未安装；CLI、退出码与 JSON 结构均按官方文档与 `JsonRenderer` 源码核对；PMD 6.x 无 `check` 子命令且退出码不同，不在支持范围）
- 规则集引用由可信调用方提供；classpath 引用与外部文件两种形态，URL 一律拒绝；文件引用必须在被审仓库之外
- 仅接受 `.java` 目标；语言版本使用 PMD 默认，未加 `--use-version`（避免臆造版本标识）
- 选项值统一 `=` 挂接，杜绝文件名以 `-` 开头导致的选项注入
- 可恢复错误（exit 5 / `processingErrors` / `configurationErrors`）一律 `PROCESS_FAILED`，遵循"部分结果不伪装成功"

### Phase 7.6.1：PMD 启动方式安全补丁（已完成，待验收）

- [x] 背景：实测确认 Windows 下经 `pmd.bat` 启动时参数会被系统命令解释器二次解析（无空格的 `&` 可执行额外命令）；PMD 目标路径来自不可信 PR 文件名，必须先修复再联调
- [x] `pmd_adapter.py` 改为 **java 直连**：`java -cp "<pmd_home>/conf<pathsep><pmd_home>/lib/*" net.sourceforge.pmd.cli.PmdCli check ...`（参数列表、无 shell、`os.pathsep` 拼接；JVM 展开 `lib/*` 通配符；与发行包 `bin\pmd.bat` 的 classpath 布局一致）
- [x] 主类与布局依据（对本地 PMD 7.28.0 发行包只读核对）：`bin\pmd.bat` 调用 `net.sourceforge.pmd.cli.PmdCli`、classpath 为 `conf;lib/*`；`jar tf pmd-cli-7.28.0.jar` 确认 `PmdCli.class` 存在；直连 `--version` / `check --help` 实测 exit 0
- [x] 新增 `pmd_home` 配置与校验：目录、`conf`、`lib`、lib 至少 1 个 jar；相对路径解析为 realpath；缺失 / 非目录 / lib 无 jar → `ValueError`
- [x] Java 启动器校验：按执行器同款解析（裸名 `shutil.which`、显式路径 realpath），对**解析结果**拒绝 `.bat` / `.cmd`（防 PATH 中同名批处理绕过），且必须为已存在文件；不再使用 `executable` 参数
- [x] 行为保持：退出码 0/4 接受、1/2/5 → `PROCESS_FAILED`；JSON 解析、错误映射、超时、输出限流、`path_guard`、finding 映射全部不变
- [x] 测试 204 项（原 169 + 净增 35）：命令构造（java / -cp / 主类）、多 ruleset / target、pmd_home 含空格、目录与 JAR 校验、java 启动器校验（含裸名解析到 .bat 的拒绝）、敌意文件名（`&` `%` `!` `^` 括号与空格）逐字传递且映射回填、真实 `SubprocessExecutor` 参数不经 shell 的回归
- [x] 回归：Ruff / Bandit / Semgrep / PathGuard / PMD 698 passed / 2 skipped；Python 全量 2009 passed / 2 skipped（基线 1974 + 净增 35）；`git diff --check` 通过
- [x] 未改通用执行器、其他适配器、Schema、依赖；真实 PMD 文件扫描联调仍未执行（下一步）

**Phase 7.6.1 设计决策**

- 用"移除 shell"结构性消除参数注入，而不是黑名单拒绝文件名中的元字符（后者不完整且会误伤合法文件）
- 启动器校验基于**解析结果**而非输入后缀；解析成功后命令使用解析出的绝对路径，避免执行时 PATH 再次解析的竞态
- java 缺失时构造即失败（fail-fast）；执行层 `UNAVAILABLE` / `TOOL_NOT_FOUND` 映射保留并在单测中覆盖
- 直连模式不读取 `PMD_JAVA_OPTS`（pmd.bat 特性）；如需 JVM 调优可后续加 `java_options` 参数

### Phase 7.6.2：PMD 7.28.0 真实联调（已完成，待验收）

- [x] 环境：本地发行包 `<pmd-install-dir>`（PMD 7.28.0 / Java 21）；联调夹具与脚本仅位于系统临时目录（`%TEMP%\pmd-it-7.6.2`），未创建 / 修改任何项目文件；未绕过适配器（全部经 `PMDAdapter` + 真实 `SubprocessExecutor`）
- [x] A 干净文件（`package demo;` 的 `Clean.java`）：exit_code=0，status=OK，findings=0，files=[]（PMD 解析成功且无违规；文件缺失 / 不可解析时 PMD 会 exit 1，故 exit 0 可证明已实际分析）
- [x] B 违规文件（未使用 import）：exit_code=4 → 适配器按既有策略判 OK；findings=1：`rule_id=UnnecessaryImport`、`file_path=Violation.java`、`start_line=3`、`end_line=3`、`severity=LOW`（priority 4）、`category=QUALITY`（Code Style）——字段与 CLI JSON 一致，非零退出码未被误判为失败
- [x] C 无效 ruleset：
  - C1 不存在的外部规则集文件 → 构造即 `ValueError`（未启动进程）
  - C2 不存在的内建引用 `category/java/nonexistent-ruleset.xml` → PMD exit_code=1 → 适配器 `ERROR` + `PROCESS_FAILED`，findings=0（配置错误未伪装成成功的空结果）
  - C3 存在但引用无效规则的外部 ruleset（XML 合法、ref 不存在）→ 同样 exit_code=1 → `ERROR` + `PROCESS_FAILED`，findings=0
- [x] D 含空格 PMD_HOME：将发行包 `conf` + `lib` 复制到 `...\pmd home\` 后真实扫描；`pmd_home` 解析保留空格，干净文件 exit 0 / 违规文件 exit 4 + 1 finding，classpath 与参数传递正确
- [x] E 特殊文件名：`A&b.java`、`Sp ace.java`、`Bang!.java`、`Caret^.java`、`(Paren).java`、`Percent%.java` 六个文件全部被 PMD 扫描（exit 4），findings=6 且 `file_path` 与文件名逐字一致；仅静态分析，未执行 / 导入任何源码
- [x] 退出码实测（PMD 7.28.0）：无违规=0、有违规=4、规则集 / 配置异常=1；与适配器接受的 {0, 4} 及 1/2/5 → `PROCESS_FAILED` 的映射一致
- [x] 回归：PMD 适配器 204 passed；agent 全量 2009 passed / 2 skipped；`git diff --check` 通过；无代码改动、无 Git 操作
- [x] 跳过项：无（A~E 全部实际执行）；临时目录保留供复核，可由用户自行删除

**Phase 7.6.2 结论**

- PMD 7.28.0 真实联调通过：java 直连启动、classpath（含空格路径）、退出码语义、JSON 解析、字段映射、敌意文件名逐字传递、配置错误识别全部符合适配器设计与安全要求
- 未发现适配器缺陷，无需代码修改；Phase 7.6 / 7.6.1 / 7.6.2 的验收条件已具备

### Phase 7.7.1：Checkstyle 适配器（已完成，待验收）

- [x] `agent/app/analyzers/checkstyle_adapter.py`（新）：`CheckstyleAdapter(runner, config, checkstyle_jar, java_executable="java")`；`analyze(repo_dir, file_paths) -> StaticAnalysisResult`
- [x] 输出格式依据（Checkstyle 14.3.0 官方 CLI 文档核对）：Checkstyle 无 JSON 渲染器（仅 `xml` / `sarif` / `plain`），故使用 `-f xml` 并以标准库 `xml.etree` 解析；CLI 会在报告后追加 `Checkstyle ends with N errors.`，因此从 stdout 中提取 `<checkstyle>…</checkstyle>` 文档（自闭合根亦可），对前后杂项文本容错
- [x] 命令构造：`java -jar <checkstyle-all.jar> -c <config> -f xml <files...>`（参数列表、无 shell；java 直连而非 `checkstyle.bat`，复用 PMD 的启动器解析校验，对解析结果拒绝 `.bat` / `.cmd`）
- [x] picocli 安全：Checkstyle CLI 基于 picocli 且启用 AtFiles，以 `-` 或 `@` 开头的目标会被解析为选项 / 参数文件 → 适配器直接拒绝此类目标（路径内部的 `src/-X.java` 不受影响）
- [x] 配置边界：`config` 为可信调用方提供——内建 `google_checks.xml` / `sun_checks.xml`（可带前导 `/`，随 jar 分发）或仓库外已存在文件；URL 一律拒绝；文件型 config 每次运行校验不得位于被审仓库内
- [x] `checkstyle_jar` 校验：已存在文件且 `.jar` 后缀（realpath）；部署约定为 `checkstyle-<version>-all.jar`（普通 jar 无依赖与入口）
- [x] 状态策略：执行层 UNAVAILABLE / TIMEOUT / ERROR 透传；stdout 截断 → `PARSE_ERROR` + `INVALID_OUTPUT`；可完整解析的 XML → `OK`（记录真实退出码，不设白名单——Checkstyle 以违例数作为退出码）；输出不可用且退出码非零 → `ERROR` + `PROCESS_FAILED`；输出不可用且退出码 0 → `PARSE_ERROR` + `INVALID_OUTPUT`（配置 / 运行错误不会伪装成干净结果）
- [x] 映射：`tool=CHECKSTYLE`；`rule_id=source`（检查类全限定名）；`message` 原样；`start_line=line`；`end_line=start_line`（Checkstyle 不报结束行，不外推）；severity `error/warning/info` → HIGH / MEDIUM / LOW；category `checks.coding` → BUG，其余核心包（javadoc / whitespace / naming / imports / …）与未知包保守默认 QUALITY；`file_path` 归一为仓库相对正斜杠且必须属于请求目标
- [x] 复用：`path_guard`、`ToolRunner`、`_resolve_java_launcher`（自 pmd_adapter 导入）、`_OutputError`（自 ruff_adapter 导入）；未修改任何既有适配器
- [x] 测试 161 项（`test_analyzer_checkstyle_adapter.py`，fake executor + 合成 XML）：命令构造、内建 / 外部 / URL / 仓库内配置、jar 校验、Java 启动器校验、`-` / `@` 目标拒绝、XML 提取与容错（前导 / 尾随文本、自闭合根）、字段 / 类别 / 严重度映射、无效行 / 严重度 / 属性 / 结构、单条非法使整次失败、截断、退出码策略、路径映射（穿越 / 仓库外 / 未请求 / 大小写）、执行状态、安全与结果契约
- [x] 回归：Ruff / Bandit / Semgrep / PMD / Checkstyle / PathGuard 859 passed / 2 skipped；Python 全量 2170 passed / 2 skipped（基线 2009 + 新增 161）；`git diff --check` 通过
- [x] 真实 Checkstyle 联调未执行（本机无发行包）；未实现调度器 / ReviewService / Agent / Prompt 接线；未改依赖

**Phase 7.7.1 设计决策**

- Checkstyle 无 JSON 输出：不套用 `parse_json_output`，在适配器内实现窄范围 XML 提取 + 标准库解析，统一 Result Schema 不变
- 退出码不作为成功门槛：完整 XML 报告是"审计完成"的可信证据；无报告时按退出码区分工具失败（PROCESS_FAILED）与输出异常（INVALID_OUTPUT）
- picocli / AtFiles 注入面（`-`、`@` 前缀目标）在适配器层关闭，不依赖工具解析行为
- 真实联调前置条件：提供 `checkstyle-<version>-all.jar`；实测确认 CLI 输出尾部文本与退出码与本文档假设一致（7.7.2）

### Phase 7.7.2：Checkstyle 14.3.0 真实联调（已完成；收尾审查同步）

- [x] JAR：`<checkstyle-jar>`（14,731,429 bytes；8529 条目；Main-Class `com.puppycrawl.tools.checkstyle.Main`；`-V` → Checkstyle 14.3.0；内建 `google_checks.xml` / `sun_checks.xml` 均在包内）；全部经 `CheckstyleAdapter` + 真实 `SubprocessExecutor`（带请求录制），夹具仅在 `%TEMP%\checkstyle-it-7.7.2`
- [x] Java 启动器：适配器实际解析为 `...\<java-launcher>\java.exe`（非 `.bat` / `.cmd`）
- [x] A 干净文件（外部最小配置，仅 UnusedImports）：exit_code=0，status=OK，findings=0；录制命令 / cwd / 仓库相对目标与设计一致
- [x] B 违规文件（未使用 import）：exit_code=1（非零 ≠ 失败）；finding `rule_id=...checks.imports.UnusedImportsCheck`、severity=HIGH、category=QUALITY、file_path=Violation.java、行 1-1、message UTF-8 正确解码
- [x] C 无效配置：缺失外部文件 → 构造 `ValueError`；引用不存在模块的配置 → exit_code=4294967294（异常退出 -2）→ `ERROR` + `PROCESS_FAILED`，findings=0
- [x] D 含空格 JAR 路径：复制到 `...\checkstyle home\` 后扫描正常（exit_code=1，findings=1）
- [x] E 特殊文件名：`A&b.java` / `Sp ace.java` / `Bang!.java` / `Caret^.java` / `(Paren).java` / `Percent%.java` 全部被扫描（exit_code=6，findings=6，file_path 逐字一致）
- [x] 内建配置探测：`google_checks.xml`、`/google_checks.xml`、`sun_checks.xml`、`/sun_checks.xml` 四种形式全部可用
- [x] 实测修正设计假设：stdout 为纯 XML；`Checkstyle ends with N errors.` 实际在 **stderr**（本地化输出，不参与 findings）；退出码只统计 **error 级违例**（google 默认 warning → 2 findings / exit 0；sun 默认 error → 1 finding / exit 1），异常退出 -2；报告输出绝对路径，适配器正确折叠为仓库相对路径 —— "不设退出码白名单、XML 决定成功"的设计被验证正确
- [x] 收尾审查修正：`checkstyle_adapter.py` docstring 中 summary 输出位置与退出码语义已按实测改写（纯文档、零行为变更）
- [x] 收尾回归（本轮实际运行）：Checkstyle 161 passed；Python 全量 2170 passed / 2 skipped；`git diff --check` 通过；未跟踪文件与既有修改全部保留
- [x] 已知边界：Ruff / Bandit / Semgrep 未做真实工具联调（环境未安装）；§10 清单 `Java analyzer adapter` / `Python analyzer adapter` 两项语义待确认；未引入 JVM locale 参数（英文消息属产品决策）

## Phase 7 状态

**✅ 已完成（正式验收通过，2026-10-10）**

## 当前任务

Phase 7 已正式验收通过并合并至 `main`（PR #5，merge commit `d305b47`，2026-10-11）。全量测试 2170 passed / 2 skipped / 1 warning；PMD 7.28.0（7.6.2）与 Checkstyle 14.3.0（7.7.2）真实联调通过；Ruff / Bandit / Semgrep 为单元级实现与回归，真实工具联调待完成（已知边界）。§10 清单 `Java analyzer adapter` / `Python analyzer adapter` 两项语义待确认（记录保留，未改写）。下一步：Phase 8（LangGraph Multi-Agent，待启动；本阶段尚未开始实现）。

## 阻塞问题

暂无。

---

# 11. Phase 8：LangGraph Multi-Agent

## 目标

构建完整 Agent 工作流。

目标：

```text
START
  ↓
Load Context
  ↓
Detect Language
  ↓
Static Analysis
  ↓
Planner
  ↓
┌──────────────┬──────────────┬──────────────┬──────────────┐
│              │              │              │
Bug Agent   Security Agent  Performance   Quality Agent
                             Agent
│              │              │              │
└──────────────┴──────────────┴──────────────┘
                       ↓
                Merge Findings
                       ↓
                  Deduplicate
                       ↓
                  Validator
                       ↓
              Severity / Confidence
                       ↓
                 Reporter
                       ↓
                      END
```

## Agent

- [ ] Planner Agent
- [ ] Bug Agent
- [ ] Security Agent
- [ ] Performance Agent
- [ ] Quality Agent
- [ ] Validator Agent
- [ ] Reporter Agent

## 重点原则

- Agent 职责单一
- 统一 Finding Schema
- 证据优先
- 不允许无依据推测
- Validator 是最终质量闸门

## Phase 8 状态

**✅ 已完成并合并 `main`（2026-10-12 用户确认；PR #6 / merge commit `87c8d31`）**：8.1~8.9 全部实现；合并前最终默认全量 **2698 passed / 8 skipped / 1 warning**。

## 当前任务

Phase 8（LangGraph Multi-Agent）已完成并合并 `main`（PR #6 / merge commit `87c8d31`）。本阶段后续决策项仍保留：生产路由切换（需评测数据 + 映射接入替换式改造）、真实静态工具/真实 DeepSeek 联调、评测集实测 Precision/Recall、Validator 语义闸门（规则引擎/真实性判定）、finding 语义级合并与行号定位校验。Phase 9、Phase 10 已完成；Phase 11 Dashboard 六项目标已实现并通过 PR #9 合并 `main`（merge commit `8d984fb`，2026-11-16；11.3-C PASS WITH WARNINGS；11.3-D 文档收尾与 11.4-A 报告验收已完成；12.0-B 测试 PASS）；Phase 12.1–12.7 已完成；12.7 文档审计与提交前清理已完成，功能分支已提交并推送，等待 PR 审核与合并，尚未合并 `main`。

## 阻塞问题

暂无。

---

# 12. Phase 9：GitHub Summary + Inline Comment

## 目标

把经过 Validator 确认的 Finding 反馈到 GitHub PR。

目标：

```text
Finding
   ↓
File
   ↓
Line
   ↓
Commit SHA
   ↓
GitHub Inline Comment
```

同时生成：

```text
PR Summary
```

## 子任务

- [x] PR Summary Generator
- [x] Inline Comment Builder
- [x] Line Mapping
- [x] Commit SHA 映射
- [x] GitHub Comment API
- [x] Comment 失败处理
- [x] Comment 幂等
- [x] 无法定位行时的降级策略

## MVP 输出

```text
COMMENT
```

暂不自动：

```text
APPROVE
REQUEST_CHANGES
```

## Phase 9 状态

**✅ 已完成并合并 main（2026-10-13；PR #7 / merge commit `ccfaecc`；9.5.3B1/B2/C 全部实现并通过自动化回归；真实 GitHub E2E 发布验证未执行，保留为后续验证项）**

9.5.3B1 已完成（2026-10-13 验收）：

- 结果接收端、校验与幂等持久化实现已完成：内部令牌认证（fail-closed）、载荷/字段校验、`(task_id, commit_sha)` 唯一键幂等、重复/冲突语义（初始 `publish_status=PENDING`）
- `review_result_delivery` 已在 Docker MySQL 8.0.46 创建并通过核验（唯一键 / InnoDB / utf8mb4 / 9 列与 Entity/SQL 一致）
- 真库接口验证通过：首次接收 202、相同载荷重投 200、冲突 409、并发首投最终仅一行；认证、任务绑定、字段校验、未知字段兼容性均通过
- 测试记录保留于任务 4、5、7（共 3 条）；`review_task` 状态与重试计数未改变；Spring 验证进程已停止
- **真库验证条件已关闭**

9.5.3B2 已实现（2026-10-13，自动化测试验收通过）：

- Worker 结果回传接入：`settings` 新增 `REVIEW_RESULT_INTERNAL_TOKEN` / `RESULT_SUBMIT_TIMEOUT`；`java_client.submit_result`（`X-Internal-Token`、独立超时、载荷仅 `commit_sha/status/findings`）；`handler` 顺序 `mark_running → review → submit_result → mark_completed`
- HTTP 语义：202/200 成功；409 返回冲突标识（已有结果保留、不覆盖）；401/422/其他/5xx/网络异常与超时抛出进入既有有界重试；令牌未配置时安全失败、不发出请求
- 语义：DEGRADED 经 `ai_status` 写入 `review_result_delivery`；Java `review_task.status` 仍为 COMPLETED（不新增 DEGRADED 状态）

9.5.3C 实现完成（2026-10-13，测试通过；随后随 PR #7 合并）：

- 同步发布接线：首次接收成功后调用 `ReviewResultPublishService` 发布 Inline Comments（`ReviewCommentPublisher`）与 PR Summary（`GithubIssueCommentClient` + `ReviewSummaryMarkdownBuilder`）；duplicate 不重复发布；`publish_status` 返回并持久化实际状态
- 状态判定：全成功→PUBLISHED；有成功项且存在失败/跳过/不确定→PARTIAL；无成功项且无不确定性→FAILED；transport 级失败计为"外部副作用不确定"（PARTIAL，已知成功不丢弃）；setup 失败（token/files）→FAILED 且无评论 POST
- 持久化：`publish_outcome_json`（逐项 filePath/行号/status/reason/commentId + summary 结果）、`published_at`（仅≥1 项确认发布时写入）；B1 冻结字段不变

后续验证项（不阻塞代码合并）：

- 真实 GitHub E2E 发布验证（需出网与用户授权，另行安排）

注：B1/B2 负责结果接收与回传，C 负责同步发布接线；**真实 GitHub E2E 尚未执行**；发布失败不会回滚外部副作用，也不会被伪装成全失败（详见记录 2026-10-13 (3)）。

## 当前任务

Phase 9 已合并；Phase 10 也已通过 PR #8 合并并完成合并后验证（PASS）。真实 GitHub E2E 发布验证仍为后续验证项（需出网与用户授权），不阻塞代码合并。Phase 11 Dashboard 六项目标已实现并通过 PR #9 合并 `main`（merge commit `8d984fb`，2026-11-16；11.3-C PASS WITH WARNINGS；11.3-D 文档收尾与 11.4-A 报告验收已完成）；Phase 12.1–12.7 已完成；12.7 文档审计与提交前清理已完成，功能分支已提交并推送，等待 PR 审核与合并，尚未合并 `main`。

## 阻塞问题

暂无。

---

# 13. Phase 10：MySQL 历史记录

## 核心表（实际状态）

```text
本阶段已实现：
review_report
review_finding
review_comment

既有、本阶段未改造：
review_task
review_result_delivery

尚未实现：
github_installation
repository
pull_request
```

## 子任务

- [x] 数据库 Schema（`review_history.sql` 手工 DDL，无迁移工具）
- [x] Migration 决策（明确不引入迁移工具；本地/新环境手工执行 `review_history.sql`；不作为 Phase 10 未完成项）
- [x] Entity / Model
- [x] Repository
- [x] Service
- [x] Review Report 保存
- [x] Finding 保存
- [x] Comment 保存
- [x] Review 查询 API
- [x] 历史 Review 查询

## Phase 10 子阶段

- [x] **10.1 历史表 Schema + 手工 DDL**：`review_report` / `review_finding` / `review_comment`，InnoDB + utf8mb4，报告 `task_id` 唯一、finding `(report_id, ordinal)` 唯一、comment `(report_id, finding_ordinal)` 唯一、`github_comment_id` 非空唯一且允许多 NULL；未修改 `review_task` / `review_result_delivery`
- [x] **10.2 Entity / Repository**：`ReviewReport` / `ReviewFinding` / `ReviewComment` 与三个 Repository；真实 JPA 映射（CHAR(40) / DATETIME(6) / TEXT / DOUBLE / EnumType.STRING / nullable）
- [x] **10.3 接收流结构化写入**：`ReviewHistoryService.ensureHistory` 幂等创建 report/findings；长度校验前置；0-based 快照 ordinal；中断后按缺失 ordinal 自愈；失败隔离，不改变 Phase 9 接收/发布语义
- [x] **10.4 发布结果写入**：`ensurePublishHistory` 仅保存 PUBLISHED 评论项；回写 report 的 `publish_status` / `published_comment_count` / `summary_comment_id` / `published_at`；失败隔离
- [x] **10.5 查询 API**：`GET /api/reviews/{taskId}`、`/findings`、`/comments`；独立服务级内部令牌 fail-closed；分页上限 100；404/400/409/500 安全语义；REPEATABLE_READ 只读事务 + 计数一致性闸门
- [x] **10.6.2 真实 MySQL 集成测试**：Testcontainers `mysql:8.0.46`；44 项 IT（映射/约束/写入/查询/并发/T5 故障注入与重试收敛）；428 项单元测试通过（10.6.2 阶段结果；10.6.3 已扩展为 50 项 IT / 445 项单元测试）
- [x] **10.6.3 唯一键冲突分类与幂等加固**：`UniqueKeyViolationClassifier` 接入四个 catch；非唯一键原始异常重抛；finding 完整内容身份校验；真实 1062 + 四入口非唯一键故障注入；delivery 真实 1062（U6）+ 真实并发 1062 → Service catch → 幂等重读（`ReviewResultDeliveryMySqlRaceIT`）；50 项 IT / 445 项单元测试通过

## Phase 10 状态

**✅ 已完成并合并 `main`（PR #8 / merge commit `27e3a41161cfa86ee2956ba0b3626a2bcc71eec7`，2026-11-10；合并后验证 PASS）**

合并信息：

| 项目 | 值 |
|---|---|
| PR | #8 <https://github.com/zhangyu1108l/CodeSentinel/pull/8> |
| Base / Head | `main` / `feature/phase10-mysql-history` |
| Phase 10 原始 Commit | `5d93028b703a6a02034b6c1d9525c561c5a7fcb9` |
| Merge Commit | `27e3a41161cfa86ee2956ba0b3626a2bcc71eec7` |
| 合并时间 | 2026-11-10 19:39:25 +0800 |
| 合并方式 | 普通 Merge Commit（非 Squash / Rebase） |
| 合并后验证 | **PASS**（2026-11-10） |

合并后实际测试结果（2026-11-10）：

| 项目 | 结果 |
|---|---|
| Java 编译 | BUILD SUCCESS（85 个源文件） |
| Java 单元测试 | 445 passed / 0 failed / 0 errors / 0 skipped |
| MySQL 集成测试 | 50 passed / 0 failed / 0 errors / 0 skipped（Testcontainers `mysql:8.0.46`） |
| Python 单元测试 | 2715 passed / 8 skipped / 1 warning |

本地运行前置条件：

- 本地 MySQL 已存在 `review_report` / `review_finding` / `review_comment` 三张表（当前 0 行）；新环境仍需手工执行 `backend/spring-service/src/main/resources/db/review_history.sql`。
- `.env` 尚未配置 `REVIEW_HISTORY_INTERNAL_TOKEN`；未配置时 `/api/reviews/**` 会 fail-closed 返回 401。
- `.env` 中已有 `REVIEW_RESULT_INTERNAL_TOKEN`，但应用不会自动加载 `.env`，启动前需导出到运行环境。

### Phase 10 MVP 已接受的历史记录可靠性边界

Phase 10 的结构化历史记录采用 best-effort 写入策略。以下是 MVP 阶段明确接受的产品限制，不代表系统已经实现自动恢复：

1. 历史写入采用 best-effort 策略：首次接收路径调用 `ensureHistory`，发布终态路径调用 `ensurePublishHistory`。
2. `ensureHistorySafely` 失败时会记录 ERROR 日志，但不会阻断原有的接收、发布和 delivery 更新流程。
3. `ensurePublishHistorySafely` 失败时同样不会改变原有发布流程，只记录 ERROR 日志。
4. 历史报告和 finding 可能出现部分写入：例如 `review_report` 已创建、部分 `review_finding` 已提交，后续 finding 写入失败。
5. 发布 comment 已写入但 report 更新失败时，`review_report.published_comment_count` 与实际 comment 行数可能不一致，结构化历史查询会因计数闸门返回 409（`review_history_incomplete`），而不是返回部分数据。
6. 后续相同结果再次投递（相同 task、commit 和 payload）会再次 best-effort 调用 `ensureHistory` / `ensurePublishHistory`，可以触发部分历史数据的自愈；不会重新发布 GitHub 评论。
7. 当前没有定时补偿、自动回填或独立重试任务；系统不保证失败后自动收敛。
8. 字段超长、JSON 解析失败、finding/comment 身份不一致等确定性校验错误不会通过简单重试解决，需要修正输入或人工处理。
9. MVP 阶段接受上述限制。
10. 不承诺历史记录自动最终一致。

补充说明：

- `review_result_delivery` 仍然是已接收结果的原始记录（包含 `findings_json` / `publish_outcome_json`）；结构化历史是从该记录派生的数据，不是唯一结果来源。
- 结构化历史查询可能返回 404（report 不存在）或 409（report 计数与实际 finding/comment 行数不一致）。这两个响应只表示当前查询状态，不代表系统已经自动恢复或完成补偿。
- 不得把上述 404/409 描述成系统已经自动恢复。

## 当前任务

Phase 10 已完成并通过 PR #8 合并到 `main`（merge commit `27e3a41`）；合并后本地验证 PASS（Java 编译 BUILD SUCCESS；445 Java 单元测试、50 MySQL IT、2715 Python 单元测试通过）。Phase 11 Dashboard 六项目标已实现并通过 PR #9 合并 `main`（merge commit `8d984fb`，2026-11-16）；11.3-C 审计为 PASS WITH WARNINGS（6/6）；11.3-D 文档收尾与 11.4-A 报告验收已完成，Phase 12.0-B 测试验证 PASS；Phase 12.1–12.7 已完成；12.7 文档审计与提交前清理已完成，功能分支已提交并推送，等待 PR 审核与合并，尚未合并 `main`。真实 GitHub E2E（Phase 9）仍未执行；Publisher → History → Query 接缝 E2E 尚未覆盖；仓库尚无 CI；本地 `REVIEW_HISTORY_INTERNAL_TOKEN` 尚未配置。

## 阻塞问题

暂无技术阻塞。Phase 10 已完成并合并；本地使用历史查询 API 前需配置 `REVIEW_HISTORY_INTERNAL_TOKEN`（配置动作，不构成代码阻塞）。

---

# 14. MVP 验收标准

以下全部完成后，MVP 才视为完成：

```text
[ ] 创建 GitHub PR
        ↓
[ ] GitHub Webhook 自动触发
        ↓
[ ] Spring Boot 正确接收并验证
        ↓
[ ] 创建 ReviewTask
        ↓
[ ] Redis 异步投递
        ↓
[ ] Python Worker 获取任务
        ↓
[ ] 获取 Diff / Code Context
        ↓
[ ] Java / Python 静态分析
        ↓
[ ] LangGraph Multi-Agent 分析
        ↓
[ ] Validator 验证 Finding
        ↓
[ ] Report Generator 输出结果
        ↓
[ ] Spring Boot 保存 MySQL
        ↓
[ ] GitHub PR Summary
        ↓
[ ] GitHub Inline Comments
```

> 当前状态（2026-11-10）：Phase 1–10 开发阶段已完成，Phase 10 已合并并验证 PASS。MVP 验收仍受未执行的真实 GitHub E2E、未覆盖的 Publisher → History → Query 接缝 E2E 等事项约束，不能仅凭阶段完成标记 MVP 最终验收通过。

---

# 15. AI 评测状态

## 测试集

计划建立：

```text
test-cases/
├── java/
│   ├── bug/
│   ├── security/
│   ├── performance/
│   └── quality/
└── python/
    ├── bug/
    ├── security/
    ├── performance/
    └── quality/
```

## 评测指标

- Precision
- Recall
- False Positive Rate
- Line Localization Accuracy

## 当前状态

**🟡 基础已建立（Phase 8.8）：`test-cases/` 含 8 个最小用例（Java / Python × Bug / Security / Performance / Quality），`agent/app/evaluation/` 提供 loader / models / metrics；尚未用真实 Reviewer 输出回放，未定义质量阈值，不构成评测结论。**

---

# 16. 第二阶段计划

MVP 完成后：

> **Phase 11：Dashboard — ✅ 已完成并合并 `main`（PASS WITH WARNINGS；六项目标 6/6；PR #9 / merge commit `8d984fb`，2026-11-16；Phase 11.4-A 文档收尾报告已验收）。**
> 最终审计证据见 `docs/reports/Phase11_3_C_Final_Closeout_Audit_Report.md`；文档收尾报告见 `docs/reports/Phase11_3_D_Documentation_Closeout_Report.md`（840 行 / 38,935 bytes，Phase 11.4-A 修正后验收通过）。
>
> **Phase 12：Custom Rules — ✅ 已完成并合并 `main`（PR #10，2026-12-10）。** REV 3.2 设计于 2026-12-09 **ACCEPTED**，D1–D8 全部 **IMPLEMENTED**；D4 迁移已执行且 30 VERIFY = PASS。阶段索引见 `docs/reports/Phase12_INDEX.md`，使用说明见 `docs/CUSTOM_RULES.md`。
>
> **Phase 13.0：PATTERN / Regex — ✅ 13.0-A–J 完成并合并 `main`（PR #11 / merge `3e51d4c`，2026-12-18），生产默认关闭。** D1–D14 已实现；5 个原因码、88 例方言向量、59 例仓库路径向量、48 例执行向量、跨端 fixture、10 例 PATTERN 评测语料、Fake LLM E2E、安全审计、受控 canary 与最终复核硬化均完成。未连接真实 GitHub / DeepSeek / MySQL / Redis；真实模型质量与真实 PR canary 未测量；残留 P3-2 Unicode Regex 语义差异、P3-3 许可等待不计入 2s 预算。设计基线见 `docs/reports/Phase13_0_A_Design.md`。

## Dashboard

- [x] Review History
- [x] Finding Statistics
- [x] Security Trend
- [x] Bug Trend
- [x] Performance Trend
- [x] Quality Trend

### Phase 11 状态

| 项目 | 状态 |
|---|---|
| 六项目标 | ✅ 6/6 已实现（Review History / Finding Statistics / Security Trend / Bug Trend / Performance Trend / Quality Trend） |
| Phase 11 验收状态 | ✅ **PASS WITH WARNINGS**（Phase 11.3-C 最终审计） |
| P0 / P1 / P2 | 0 / 0 / 0 |
| Phase 11.3-D 文档收尾 | ✅ 已完成（报告：`docs/reports/Phase11_3_D_Documentation_Closeout_Report.md`） |
| Phase 11.4-A | ✅ 报告修正后已验收通过（840 行 / 38,935 bytes） |
| PR 准备 | ✅ 已完成（PR #9：https://github.com/zhangyu1108l/CodeSentinel/pull/9） |
| 分支 | `main`（PR 源分支 `phase11/dashboard` 已合并，尚未删除） |
| HEAD | `8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2`（Phase 11 PR #9 merge commit） |
| `main...HEAD` | `0 0` |
| 提交 / PR / 合并 | ✅ 原始提交 `57289fa`、已创建 PR #9、已通过 **Create a merge commit** 合并 `main`（2026-11-16 20:01 +08） |
| Phase 12 | 🟡 功能分支已提交并推送，等待 PR 审核与合并（12.1–12.7 已完成；12.7 文档审计与提交前清理完成；REV 3.2 / D1–D8 ACCEPTED；D4 迁移 VERIFY PASS；尚未合并 `main`） |

### Phase 11 P3 技术债（待后续处理）

> 以下均为 **P3**，不阻断六项目标验收；本阶段只登记，不修复。详细证据见 Phase 11.3-C 最终审计报告、Phase 11.3-D 文档收尾报告与 `docs/reports/Phase11_Pre_PR_Audit_Report.md`。
>
> 登记口径：A 类 2 项、B 类 7 项、C 类 3 项、D 类 6 项，合计 **18 项**。Phase 11.3-D 只在文档/UI 层面清理了过期文案与状态文档滞后的表现，**不代表任何底层 P3 已修复**；以下各项仍为“未修复”或“NOT VERIFIED”，不得标记为已解决。

**A. 性能技术债**

- `review_report.created_at` 缺少索引，统计查询可能全表扫描。（未修复）
- `/api/dashboard/statistics/reviews` 仍在 Java 内存排序和分页。（未修复）

**B. 测试与验证债**

- `ReviewStatisticsAcceptanceDbIT` 默认禁用，需要显式启用。（未修复）
- 真实 UI 第 2 页尚未验证。（NOT VERIFIED）
- 生产构建产物上的浏览器 E2E 尚未验证。（NOT VERIFIED）
- 多浏览器和真实移动设备尚未验证。（NOT VERIFIED）
- 当前项目尚无 CI 自动回归。（未修复）
- 真实 GitHub PR 全链路 E2E 尚未验证。（NOT VERIFIED）
- Publisher → History → Query 接缝 E2E 尚未验证。（NOT VERIFIED）

**C. 文档与界面债**

- 范围条显示时间省略微秒。（未修复）
- History Controller 缺少通用异常兜底。（未修复）
- 首页尚未展示真实动态统计摘要（非阶段阻断项）。（未修复）

**D. 契约与数据边界债**

- B1 审计中的排序 tie-breaker 与早期设计示例存在差异。（未修复）
- History `commitSha` 数据来源与早期设计示例不同。（未修复）
- SQL `NOT IN` 对 `NULL` 的处理需要未来外部数据导入时关注。（未修复）
- SQL 枚举比较与 Java 状态判断的大小写语义需要统一。（未修复）
- 验收数据库 URL 尚未限制 host/port。（未修复）
- 部分早期报告的错误响应字段和测试计数存在口径差异。（未修复）

> 以上 18 项均标记为“待后续处理/技术债”，尚未修复；不得据此修改业务代码、数据库或测试。

### Phase 12 状态

| 项目 | 状态 |
|---|---|
| 阶段范围 | ✅ 12.1–12.7 实质性开发、测试与文档收尾已完成；12.7 文档审计与提交前清理已完成；🟡 功能分支已提交并推送，等待 PR 审核与合并，尚未合并 `main`（2026-12-10） |
| 设计验收 | ✅ REV 3.2 **ACCEPTED**（2026-12-09）；D1–D8 全部 **IMPLEMENTED** |
| 规则目录 / 规则集 / 绑定 | ✅ `rule_definition` / `rule_set` / `rule_set_item` / `rule_repository_binding`；可写 scope 仅 `GLOBAL` / `PROJECT`，`TEAM` 为保留枚举 |
| 解析与快照 | ✅ 确定性优先级、`SHADOWED`、预算排除、跨语言 canonical hash；任务创建事务内一任务一快照 |
| Python 执行 | ✅ gate / applicability / renderer / scanner / attribution / result builder；支持 `PROMPT` 与 `PATTERN` |
| 结果回传 | ✅ Java 重校验冻结快照、Finding 归属、执行记录与报告摘要 |
| 数据库 | ✅ `custom_rules.sql` / `custom_rules_alter.sql` 已执行；D4 `rules_enabled_at_creation` 迁移已执行，30 VERIFY = PASS |
| 测试证据 | Python 定向 174 passed；Java B/C 契约 96 tests；D4 冻结/迁移 37 tests；共享向量 34 类；评测 38 例（26 正 / 12 负）RESULT PASS（以上为 Phase 12.6 / 12.7-C 历史结果；最终收尾轮未重新运行测试） |
| 规则管理页面 | ⬜ OUT_OF_SCOPE（Phase 12.7 不新增） |
| PATTERN / Regex | ✅ Phase 13.0-A–J 已实现并测试；生产默认关闭；已合并 `main`（PR #11 / merge `3e51d4c`） |
| 合并状态 | ✅ Phase 12 已合并 `main`（PR #10）；Phase 13.0 已合并 `main`（PR #11 / merge `3e51d4c`） |
| CI | ⬜ 仓库尚无 CI |

## Custom Rules

- [x] Project Rules（`PROJECT` / `GLOBAL` 规则集与仓库绑定）
- [ ] Team Rules（`TEAM` 为保留枚举；规则集创建与绑定均拒绝）
- [x] Custom Review Policy（`PROMPT` 规则注入、Finding 归属与执行记录）
- [x] PATTERN / Regex Rules（Phase 13.0 已实现；候选 + LLM 确认；默认关闭）

---

# 17. 第三阶段计划

只有存在实际需求后再实施：

## RAG / Milvus

可能用于：

```text
企业规范
项目规范
安全规范
框架文档
历史 Review
```

## GitHub Action

```text
GitHub Action
    ↓
CodeSentinel
```

## VS Code

```text
VS Code
    ↓
CodeSentinel API
```

## Auto Fix

```text
Finding
 ↓
Fix Agent
 ↓
Patch
 ↓
Sandbox
 ↓
测试
 ↓
用户确认
```

---

# 18. 当前已知问题

Phase 6（Code Context）相关：此前记录的“未接入真实 PR 数据 / 未实现 Context Size Control”均已关闭（6.7.1~6.7.6 完成并合并 main）。仍保留的限制：

- [ ] `_anchors` 只探测每个 changed range 的首尾两行
  - 影响：单个区间跨越 3 个及以上类型时，中间类型可能漏成 anchor，其成员不会进入 related code（只影响完整性，不产生错误项）
  - 原因：为控制实现复杂度，锚点探测只取区间端点
  - 临时方案：无
  - 最终方案：需要时对区间覆盖行抽样/逐行探测，或建立"行 → 类型"映射

- [ ] Imports / namespace / package 分析未实现
  - 影响：跨文件依赖与导入关系不进入 Code Context
  - 原因：Phase 6 范围限定为当前 FileContext 的结构证据
  - 临时方案：无
  - 最终方案：后续按需增加跨文件符号索引

Phase 9（GitHub 评论）相关：

- [ ] 真实 GitHub E2E 发布验证未执行
  - 影响：PR Summary / Inline Comment 的真实外部副作用（权限、速率限制、行锚定漂移）尚未在真实 PR 上验证
  - 原因：需要出网与用户授权，按阶段边界后置
  - 临时方案：已用 MockRestServiceServer 与单元测试覆盖请求构造、状态判定与失败语义
  - 最终方案：在测试仓库执行一次受控真实发布验证

Phase 10（MySQL 历史记录）相关：

- [x] Phase 10 已通过 PR #8 合并到 `main`（merge commit `27e3a41`，2026-11-10）
  - 合并后验证：Java 编译 BUILD SUCCESS；Java 单元测试 445 passed；MySQL 集成测试 50 passed；Python 单元测试 2715 passed / 8 skipped
  - 说明：Phase 10 原始提交 `5d93028` 已进入 `main` 历史

- [ ] 本地尚未配置 `REVIEW_HISTORY_INTERNAL_TOKEN`
  - 影响：`/api/reviews/**` 会 fail-closed 返回 401，历史查询不可用
  - 原因：本地 `.env` 尚未补充该令牌，当前 shell 环境也未导出
  - 临时方案：本地运行前配置强随机令牌并导出到 Spring Boot 运行环境
  - 最终方案：按本地运行清单完成配置；不得把令牌写入 Git、日志或浏览器

- [ ] Publisher → History → Query 接缝 E2E 尚未覆盖
  - 影响：真实 publisher outcome JSON → 历史写入 → 查询 API 的完整接缝未被单一 E2E 测试锁定；契约变化可能只在运行时以 best-effort ERROR 日志暴露
  - 原因：既有 m-6 测试缺口；Phase 10 合并后验证未新增该测试
  - 临时方案：由单元测试与真实 MySQL IT 分别覆盖各组件
  - 最终方案：后续补充端到端接缝测试

- [ ] 仓库尚无 CI
  - 影响：445 单元 + 50 MySQL IT + 2715 Python 测试无法在 PR/分支上自动复验
  - 原因：仓库未配置 `.github` Workflows；无 Check Runs / Commit Status
  - 临时方案：本地按文档执行编译与测试命令
  - 最终方案：后续增加 CI 流水线并固定 Docker endpoint

- [x] L-1（非唯一键异常误吞）已关闭（Phase 10.6.3，2026-11-06 复核）
  - 关闭证据：`UniqueKeyViolationClassifier` 仅接受 `DuplicateKeyException` 或 `SQLException(1062, "23000")`；delivery / report / finding / comment 四个 catch 均先分类，非唯一键异常原样重抛，不再触发幂等重读；唯一键冲突只有在重新读取并确认目标行身份后才按幂等成功处理
  - 测试证据：`UniqueKeyViolationClassifierTest` 12 项分类用例；`ReviewHistoryMySqlConstraintIT` U1~U6 真实 MySQL 1062；`ReviewResultDeliveryMySqlRaceIT` 真实并发 1062 → Service catch → 重读；`ReviewHistoryMySqlL1IT` 四入口非唯一键 1048 注入；`ReviewHistoryMySqlWriteIT` T5 中途失败 + 重试收敛
  - 验证结果：445 单元 + 50 MySQL IT，0 失败/0 错误/0 跳过

- [ ] 既有 3 条 `review_result_delivery` 没有结构化历史
  - 影响：当前 `review_report=0`，这些历史任务通过 `/api/reviews/{taskId}` 查询会得到 404
  - 原因：结构化写入从 Phase 10.3 起仅对新接收结果生效，未做历史回填
  - 临时方案：无
  - 最终方案：如需要，单独设计一次性回填（不属于当前 Phase）

- [ ] 查询 API 使用服务级共享内部令牌
  - 影响：`REVIEW_HISTORY_INTERNAL_TOKEN` 不是用户级授权，不能直接暴露给浏览器前端
  - 原因：MVP 不实现多租户 / 用户权限体系
  - 临时方案：仅限服务间调用
  - 最终方案：Dashboard 阶段再设计用户级鉴权

- [x] Phase 10.6.3 测试覆盖缺口（本轮已关闭）
  - 关闭证据：`ReviewHistoryMySqlConstraintIT.u6DuplicateDeliveryTaskCommitIsRejectedWithMySql1062` 对 delivery 的 `(task_id, commit_sha)` 唯一键执行真实 MySQL 重复插入，断言 `DataIntegrityViolationException` → 最具体原因 `SQLException(errorCode=1062, SQLState=23000)` → 分类器识别 → 仅 1 行；`ReviewResultDeliveryMySqlRaceIT` 使用真实 `ReviewResultService` + 真实 Repository + 两线程 `CyclicBarrier`，确定性产生真实 1062，失败线程进入 Service catch 并重读，最终 1 条 delivery、1 次 publish
  - 说明：`ReviewHistoryMySqlL1IT` 仍是测试专用 Repository 代理注入非唯一键异常（1048）的回归测试，不作为真实 1062 证据

- [ ] MySQL IT 依赖 Docker Desktop 环境
  - 影响：`mvn test` 默认不执行 `*IT`；`mvn -Pmysql-it verify` 在本机需要设置 `DOCKER_HOST=npipe:////./pipe/dockerDesktopLinuxEngine`
  - 原因：Testcontainers 2.0.3 + Docker Desktop 的本地连接方式
  - 临时方案：按上述命令显式运行
  - 最终方案：CI 环境固定 Docker endpoint 并纳入流水线

Phase 11（Dashboard）相关：

- [ ] P3 技术债 A–D 共 18 项
  - 影响：生产规模性能、验证完整度、文档准确性与契约边界；不阻断六项目标验收
  - 原因：Phase 11 收尾阶段只登记，不修复
  - 临时方案：无
  - 最终方案：Phase 11 合并后按优先级逐项处理；详见 §16

Phase 12（Custom Rules）相关：

- [x] `PATTERN` / Regex 检测类型未实现（已于 Phase 13.0 解决）
  - 历史影响：Phase 12 规则只能通过 `PROMPT` 注入检查指令；`PATTERN` 载荷会被安全地判为 `UNAVAILABLE`，不会执行
  - 原因：Phase 12 明确只交付 `PROMPT`；REV 3.2 将 PATTERN/Regex 留给 Phase 13.0
  - Phase 13.0 结果：已完成方言、扫描器、候选块、归属、安全与评测；生产默认关闭，见 `docs/CUSTOM_RULES.md` §17

- [ ] 规则管理 / 查看页面为 OUT_OF_SCOPE
  - 影响：当前只有内部管理 API，没有 Dashboard 规则页面或前端 API
  - 原因：Q10 明确 OUT_OF_SCOPE；Phase 12.7 不新增页面
  - 临时方案：通过内部 API + `X-Internal-Token` 管理
  - 最终方案：后续阶段按实际需求另行设计

- [ ] 真实 GitHub PR 全链路 E2E 尚未完成
  - 影响：Webhook → Review Task → Python AI → GitHub Summary / Inline Comment 的真实外部链路尚未在测试仓库验证
  - 原因：需要出网与用户授权；Phase 12 只完成本地单元、契约与本地 E2E 验证
  - 临时方案：以单元测试、契约测试和本地 E2E 分别覆盖各组件与接缝
  - 最终方案：合并后按受控测试仓库执行一次真实 PR 发布验证

- [ ] 12.5 / 12.6 独立阶段报告未落盘
  - 影响：12.5/12.6 的验收证据以代码、测试、共享向量和评测语料为准，没有独立报告可链接
  - 原因：本轮范围只做文档收尾，不创建新的阶段验收报告
  - 临时方案：`docs/reports/Phase12_INDEX.md` 登记真实证据入口
  - 最终方案：如后续流程要求，再补独立报告

- [ ] 仓库尚无 CI
  - 影响：跨语言 canonical / execution 契约仍依赖手工命令复验
  - 原因：仓库未配置 `.github` Workflows
  - 临时方案：按 `docs/CUSTOM_RULES.md` 与 `Phase12_INDEX.md` 中的命令本地执行
  - 最终方案：后续引入 CI 并固定 Docker endpoint

- [ ] 规则管理 API 使用服务级内部令牌
  - 影响：`REVIEW_RULES_INTERNAL_TOKEN` 不是用户级授权，不能直接暴露给浏览器或第三方
  - 原因：MVP 不实现多租户 / 用户权限体系
  - 临时方案：仅限服务间 / 受控内部调用
  - 最终方案：后续按 Dashboard 鉴权模型统一设计

Phase 5 及更早的遗留技术债见 §8「已知问题 / 技术债」。

格式：

```text
- [ ] 问题描述
  - 影响：
  - 原因：
  - 临时方案：
  - 最终方案：
```

---

# 19. 当前开发记录

## 记录规则

每完成一个任务，更新：

1. Current Phase
2. Current Task
3. Completed
4. Known Issues
5. Next Step

不要删除重要历史记录。

---

## 开发记录

### 2026-12-18（Phase 13.0-F–J 最终复核、全量复跑与 PR #11 合并）

本轮完成 PR #11 的最终独立复核与最小硬化修复，已提交、推送并通过 PR #11 合并 `main`（merge commit `3e51d4c`，2026-12-18）。

已完成：

- [x] 复核 Phase 13.0-A–J diff：Java/Python 方言与路径校验、扫描预算/超时/并发、候选渲染与归属、快照校验、PROMPT 兼容、共享向量与文档。
- [x] P2-1：新增 Java `RulePathValidator`，与 Python `is_repo_relative_path` 共享 POSIX/Unicode 仓库路径规则；新增 `test-vectors/repo-path-vectors.json`（59 例）及双端测试；`path_globs` 与 applicability 使用同一规则且不再重写反斜杠。
- [x] P2-2：`content_truncated` 从 Java PrContext 传播到 Python `FileContent` / `FileContext`；任一截断标志为真时扫描器 fail-closed，不扫描不完整文件。
- [x] P3-1：PROMPT 规则文本拒绝 `<pattern_candidates>` / `</pattern_candidates>` 边界；Java 写入校验同步拒绝。
- [x] 开关关闭：Python gate 增加 `compile_patterns` 开关，`ReviewService` 在 `RULES_PATTERN_ENABLED=false` 时只做结构校验、不调用 `regex.compile`；扫描器不运行，历史 PATTERN 快照记录 `SKIPPED/DISABLED`，并补充回归测试。
- [x] 更新 `docs/CUSTOM_RULES.md`、`docs/reports/Phase13_INDEX.md` 与本文档的最终状态；未新增额外 Phase 13 报告文件。
- [x] Git 发布与合并：最终提交 `73ce48a` 推送至 `feature/phase13-0-pattern-rules`；PR #11（base `main`）在无分支保护、无 CI 检查/评审阻塞下以 merge commit 合并，merge commit `3e51d4c0058369961c179e7380ae01935cee83b9`；本地 `main` 以 `--ff-only` 同步并确认包含 `73ce48a`。
- [x] 合并后核验：`main` HEAD `3e51d4c`；PR #11 `MERGED`；4 个 Phase 10 报告 SHA-256 未变；双端 pattern 开关保持 `false`；无数据库/SQL 变更。

验证（2026-12-18 全新复跑）：

- [x] Python 全量：`3636 passed / 8 skipped`（1 warning）。
- [x] Java 全量：`804 tests / 0 failures / 0 errors / 0 skipped`（`BUILD SUCCESS`）。
- [x] PATTERN 定向 Python：`506 passed`（含方言 88 例、仓库路径 59 例、扫描/渲染/归属/安全/评测/跨端）。
- [x] PATTERN 定向 Java：`142 tests / 0 failures / 0 errors / 0 skipped`（9 个测试类）。
- [x] `git diff --check` 退出码 0；4 个 Phase 10 未跟踪报告 SHA-256 未变；双端 pattern 开关保持 `false`；无数据库/SQL 变更。

已知限制：真实 DeepSeek 质量、真实 GitHub App/PR Webhook E2E、真实 MySQL/Redis 生产联调未执行；保持 P3-2（Python `regex` Unicode `\d`/`\w`/`\s` 与 Java 默认 ASCII 语义差异）与 P3-3（进程许可等待不计入 2s 扫描预算）为已知残留风险。

### 2026-12-11（Phase 13.0-A PATTERN / Regex 设计冻结）

本轮只做设计冻结与文档，不修改 Java/Python 业务代码、测试、SQL、依赖或数据库；不安装 `regex`、不执行迁移、不提交/推送/合并。

已完成：

- [x] 从最新 `origin/main` 创建并切换到 `feature/phase13-0-pattern-rules`；基线 `beb12595bdfbd82208ff6af0f632d6be24a9f16e`。
- [x] 核对 Phase 12 已进入 `origin/main`；保留 4 个 Phase 10 未跟踪报告，未执行 stash/reset/clean。
- [x] 冻结 D1–D14：候选 + LLM 确认、`regex` 超时、5 个原因码、`schema_version=1`、pattern ≤200 无迁移、可移植子集、独立开关、候选元数据块、category 覆盖、`executed_keys`、初始预算、`asyncio.to_thread`、固定依赖、最新 main 分支。
- [x] 明确 12 个技术细节：方言校验、拒绝规则、原因码映射、截断 vs 失败、head-side changed_ranges、去重、路径编码/注入、重叠检查、PROMPT 兼容、双端状态一致、开关关闭行为、编译/线程池风险。
- [x] 新增 `docs/reports/Phase13_0_A_Design.md`：状态矩阵、B–E 文件/测试/验收/回归风险、共享向量、安全与开放问题。
- [x] 更新 `docs/CUSTOM_RULES.md`：新增 §17，明确 PATTERN “设计冻结、未实现、默认关闭”；修正配置/向量/限制说明。
- [x] 更新 `docs/DEVELOPMENT_STATUS.md`：仅记录 13.0-A 设计进度；Phase 12 历史保留。
- [x] 在 Phase 12 设计文档追加附录 G（Round 13.0-A），不覆盖 REV 3.2 历史。

验证（轻量）：

- [x] 文档链接/章节/代码块围栏检查。
- [x] `git status --short --branch` 确认只有 4 个 Phase 10 报告未跟踪；本阶段文档变更未提交。
- [x] 未运行 Phase 12 全量测试，未连接数据库，未安装依赖。

已知限制：

- PATTERN 仍未实现；13.0-B–E 未开始。
- `regex==2026.5.9` 仅本机 Python 3.13 验证，Python 3.12+ 需在 13.0-C 复验。
- 候选块 8000 字符、候选 20/50、5000 changed lines 等预算可能造成截断或规则失败；需在 13.0-E 评测。

### 2026-12-10（Phase 12 最终收尾）

Phase 12.7 文档审计与提交前清理完成；本轮更新本文件，并完成最终 Git 发布（暂存审核通过的 244 个 Phase 12 文件、创建提交、推送功能分支）。未修改 Java / Python / SQL / 配置 / 测试，未连接数据库、未合并 `main`、未删除分支。

已完成：

- [x] 12.7-E 文档审计与暂存范围审计：确认按显式路径暂存，不使用 `git add .` / `git add -A` / `git add -f`；4 个 Phase 10 历史报告明确排除。
- [x] 12.7-F 提交前清理：5 个文档中 **31 处**本机路径脱敏为 `<TEMP>/opencode/...`，保留全部子目录与文件名；5 个文档中 **34 行**尾随空格清理，并以 `<br>` 保留原两空格硬换行语义；全部待提交 `.md` 文档尾随空格为 0，`git diff --check` 退出码 0。
- [x] 12.7-G 暂存清单预检：建议暂存 **244** 个 Phase 12 文件；244/244 路径存在且为普通文件；精确重复 0、大小写重复 0、未分类 0；清单内无 `.env`、`secrets/`、测试 PEM、`target/`、`node_modules/`、`dist/` 或缓存。
- [x] 更新本文件：同步 Phase 12.1–12.7 完成状态、12.7 文档审计与清理结果、D4 迁移结果、已知限制和当前 Git 发布状态。
- [x] 最终 Git 发布：已暂存、提交并推送 `feature/phase12-4-python-snapshot-ingestion`（commit `6d9da38`）。

Phase 12.6 历史回归结果（本轮未重新运行测试）：

- [x] Phase 12.6-C E2E **12/12 passed**；Phase 12.6-D 评测 **38 例（26 正 / 12 负）RESULT: PASS**（Precision 0.8276、Recall 0.8571、False Positive Rate 0.0833、Line Localization 0.9167、Rule Match 0.9167、Duplicate Rate 0.0000）。
- [x] 2026-12-10 早前定向复跑 `tests/e2e/test_custom_rules_flow.py`、`tests/test_custom_rule_evaluation.py`、`tests/test_rule_prompt_injection.py`：**45 passed**；评测 CLI 输出 **RESULT: PASS**。

已知限制保持 §18 登记：`PATTERN` / Regex 留待 Phase 13.0；规则管理 / 查看页面 **OUT_OF_SCOPE**；真实 GitHub PR 全链路 E2E 尚未完成；仓库仍无 CI；12.5 / 12.6 无独立阶段验收报告。

### 2026-12-10

Phase 12.7-C 文档收尾：只更新/新增文档并修正四个 rules-flag SQL 文件的过期头注释；未修改 Java / Python 业务源码、测试、配置或数据库；未执行任何 SQL / DDL / DML；未执行 Git add / commit / push / merge / rebase / switch。

已完成：

- [x] 新增 `docs/reports/Phase12_INDEX.md`：汇总 Phase 12 目标、12.1–12.7 状态、真实设计/报告/迁移/测试资产入口，并明确区分历史记录与当前契约。
- [x] 新增 `docs/CUSTOM_RULES.md`：说明 Custom Rules 的职责边界、数据模型、版本与规则集、确定性解析、任务快照、PrContext、Python 执行、结果回传、安全、API、配置、迁移、测试与限制。
- [x] 更新本文件：当前阶段改为 Phase 12 进行中（12.1–12.6 已完成，12.7 文档收尾）；补充 Phase 12 状态表、已知限制、开发记录与下一步；保留 Phase 1–11 历史记录。
- [x] 四个 SQL 文件只改头注释：删除与事实冲突的 `This file has NOT been executed against any database`，记录 2026-12-09 已在 `codesentinel` 数据库执行且 30 VERIFY = PASS；保留新环境按 00 → 10 → 20 → 30 执行的说明。SQL 语句、顺序与逻辑未变。

Phase 12 事实与证据（2026-12-09 / 2026-12-10）：

- [x] REV 3.2 设计 **ACCEPTED**（2026-12-09）；D1–D8 全部 **IMPLEMENTED**。权威设计：`docs/reports/Phase12_1_B_Custom_Rules_Architecture_Design.md`（本轮只读，未修改）。
- [x] D4 数据库迁移已执行：MySQL 8.0.46，`rules_enabled_at_creation tinyint(1) NOT NULL DEFAULT 0`；`backfill_count=0`；30 VERIFY → `migration_status=PASS`；历史 8 条任务全部为 0（`enabled=0`、`disabled=8`、`null_count=0`）。
- [x] Java B/C 契约定向测试 **96 tests / 0 failures**（`RuleExecutionServiceTest` 33 + `RuleFindingValidatorTest` 13 + `RuleMigrationScriptTest` 6 + `RuleSharedFixtureTest` 34 + `ReviewResultServiceRuleC2Test` 10）。
- [x] D4 任务冻结与迁移脚本定向测试 **37 tests / 0 failures**（`ReviewTaskServiceTest` 18 + `PrContextServiceTest` 19）。
- [x] Python 定向契约测试 **174 passed**（gate hardening / result builder / attribution / execution vectors / gate / models / canonical）。
- [x] Phase 12.6-C E2E **12/12 passed**：正常执行、关闭规则、启用但无快照、UNAVAILABLE、DEGRADED、GLOBAL+PROJECT 合并、预算排除不变成 FAILED、不安全规则文本、伪造来源/版本/严重度、重复 Finding、篡改 canonical hash、最终 payload 契约。
- [x] Phase 12.6-D 评测 **38 例（26 正 / 12 负）RESULT: PASS**：Precision 0.8276（≥0.80）、Recall 0.8571（≥0.70）、False Positive Rate 0.0833（≤0.20）、Line Localization 0.9167（≥0.80）、Rule Match 0.9167（≥0.80）、Duplicate Rate 0.0000（≤0.00）；评测套件 27 tests passed。
- [x] Phase 12.6-C 安全审计（代码与测试复核）未发现新的阻断项：prompt injection 6 项测试通过（规则块只追加到 user message、system message 不含规则文本、恶意 PR 注释不能闭合规则块、伪造 schema 不能改变系统规则）；规则文本永不作为代码执行；伪造 CUSTOM 来源/版本/严重度会被快照归属覆盖；AI / STATIC / null 来源占用快照 key 会被 Java 拒绝；规则 API 鉴权失败先 401、功能关闭再 503。
- [x] 2026-12-10 复跑 `tests/e2e/test_custom_rules_flow.py`、`tests/test_custom_rule_evaluation.py`、`tests/test_rule_prompt_injection.py`：**45 passed**；评测 CLI 重新输出 **RESULT: PASS**，指标与上表一致。

遗留与下一步：

- 12.5 / 12.6 没有独立阶段验收报告；本轮按范围不创建，证据入口统一登记在 `docs/reports/Phase12_INDEX.md`。
- `PATTERN` / Regex 未实现，明确留待 Phase 13.0；当前规则创建 API 会拒绝 `PATTERN`。
- 规则管理 / 查看页面为 **OUT_OF_SCOPE**；Phase 12.7 不新增前端页面或相关 API。
- 仓库仍无 CI；跨语言 canonical / execution 契约依赖手工命令复验。
- Phase 12.7 仍需完成：分支/PR/合并收尾（需用户授权）；本轮未创建 PR、未合并 `main`。
- 工作区包含 Phase 12.1–12.6 的既有未提交/未跟踪文件；本轮未清理、未覆盖、未回滚任何既有改动。

### 2026-11-16

Phase 12.0-C 正式合并 PR #9（用户授权）：仅执行合并、合并结果核验、本地 `main` 同步与本文档状态更新；未修改业务代码、测试、配置或数据库；未修复任何 P3；未开始 Phase 12.2；未自动 commit / push 本次文档修改。

已完成：

- [x] 合并前复核：PR #9 为 **OPEN**、非 Draft、`merged=false`；head `57289fa341121403af8b322444be81e80d388db8` 与预期一致；base `main` @ `27e3a41`；`mergeable=true` / `mergeable_state=clean` / `rebaseable=true`；无冲突、无新增提交。
- [x] 使用 **Create a merge commit** 合并：`gh pr merge 9 --merge --match-head-commit 57289fa...`，退出码 0（2026-11-16 20:01:25–20:01:31 +08）。
- [x] GitHub 核验：PR #9 `state=closed`、`merged=true`、`merged_at=2026-11-16T12:01:29Z`；merge commit `8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2`；父提交为 `27e3a41`（旧 main）与 `57289fa`（PR head）。
- [x] `main` 包含性核验：`main` 头为 `8d984fb`；`compare 57289fa...main` 为 `ahead_by=1` / `behind_by=0`；本地 `git merge-base --is-ancestor 57289fa HEAD` 退出码 0。
- [x] 本地同步：`git fetch origin`（`27e3a41..8d984fb`）→ `git checkout main` → `git merge --ff-only origin/main` 快进到 `8d984fb`。
- [x] 更新本文档 PR / HEAD / 合并状态：当前阶段、进度表、Phase 8/9/10 当前任务、§16 第二阶段计划与 Phase 11 状态表、§23 当前唯一下一步均已同步为“Phase 11 已合并”。
- [x] Phase 12.0-A / 12.0-B / 12.0-C 报告仍为本地未跟踪文件，不在 PR #9 中，合并未带入 `main`。

测试与验证：

- 合并前测试证据来自 Phase 12.0-B（2026-11-16 实际执行）：Java 单元测试 538 passed / 0 failed / 0 errors / 0 skipped；MySQL Testcontainers IT 77 discovered / 65 passed / 12 skipped（Acceptance 按约束未启用）/ 0 failed / 0 errors；前端 type-check PASS、lint PASS（0 warnings / 0 errors）、test:unit 16 files / 150 tests PASS、build PASS。
- 本轮未重新运行测试、未执行数据库迁移；GitHub 无 CI、无 Review、无 commit status / check-run。
- 文档修改未提交，`git status` 仅显示 `docs/DEVELOPMENT_STATUS.md` 已修改与既有/新增报告未跟踪。

遗留与下一步：

- 18 项 P3 仍全部未修复 / 未验证；18 项之外的 P3 级遗留（状态文档过时除外）仍未处理。
- `phase11/dashboard` 分支尚未删除（用户未要求）。
- Phase 12.2 开工前仍需补齐：Phase 12.1-A 报告、`review_task` DDL 基线、PrContext 鉴权决策、12.1-B 设计验收。
- 待用户验收 `docs/reports/Phase12_0_C_Merge_Report.md` 后再决定是否提交/推送本次文档与报告变更。

### 2026-11-15

Phase 11 状态同步（Phase 11.4-B）：仅更新 `docs/DEVELOPMENT_STATUS.md`，不修改源码、配置、数据库、报告或其他文档；本次未运行测试、构建或数据库迁移。

已完成：

- [x] 确认 Phase 11 Dashboard 六项注册目标（Review History / Finding Statistics / Security Trend / Bug Trend / Performance Trend / Quality Trend）均已实现，Phase 11 验收状态为 **PASS WITH WARNINGS**。
- [x] 确认 Phase 11.3-D 文档收尾已完成；Phase 11.4-A 修正后的报告 `docs/reports/Phase11_3_D_Documentation_Closeout_Report.md` 已验收通过（840 行 / 38,935 bytes）。
- [x] 同步 P3 登记口径：A 类 2 项、B 类 7 项、C 类 3 项、D 类 6 项，合计 18 项；均未修复或仍为 NOT VERIFIED，未因本次文档更新而改变。
- [x] 记录 Git 状态：分支 `phase11/dashboard`；HEAD `27e3a41161cfa86ee2956ba0b3626a2bcc71eec7`；`main...HEAD` 为 `0 0`；暂存区为空；Phase 11 尚未 commit、创建 PR 或合并 `main`。
- [x] 确认 Phase 12 尚未开始；Phase 11 PR 准备尚未正式完成。

测试与验证：

- 本次仅执行文档同步与只读 Git 检查；未运行 Java / Python / 前端测试、构建、Lint 或数据库迁移。
- 文中的测试计数均为历史结果，不代表本次执行。

下一步：

- 完成 Phase 11 PR 准备并按用户授权提交/创建 PR；Phase 12 等待 Phase 11 合并后另行启动。

### 2026-11-10

Phase 10 合并后收尾：PR #8 已合并到 `main`，合并后本地同步与验证完成，状态更新为 Phase 10 已完成、下一阶段 Phase 11 Dashboard（尚未开始）。

已完成：

- [x] PR #8 合并：普通 Merge Commit `27e3a41161cfa86ee2956ba0b3626a2bcc71eec7`（2026-11-10 19:39:25 +0800）；Phase 10 原始提交 `5d93028b703a6a02034b6c1d9525c561c5a7fcb9` 已进入 `main` 历史。
- [x] 本地 `main` 快进同步至 `27e3a41`，与 `origin/main` 完全一致；未删除功能分支。
- [x] 合并后验证 PASS：
  - Java 编译：BUILD SUCCESS（85 个源文件）
  - Java 单元测试：445 passed / 0 failed / 0 errors / 0 skipped
  - MySQL 集成测试：50 passed / 0 failed / 0 errors / 0 skipped（Testcontainers `mysql:8.0.46`）
  - Python 单元测试：2715 passed / 8 skipped / 1 warning
- [x] 本地只读检查：`review_report` / `review_finding` / `review_comment` 三张表存在，InnoDB，当前 0 行。

未完成 / 已知限制：

- 本地 `.env` 尚未配置 `REVIEW_HISTORY_INTERNAL_TOKEN`；未配置时历史查询 API 返回 401。
- 真实 GitHub E2E 尚未执行。
- Publisher → History → Query 接缝 E2E 尚未覆盖。
- 仓库尚无 CI。
- M-1（服务级共享令牌，无仓库级/用户级授权）仍为已知 MVP 边界。
- 既有 3 条 `review_result_delivery` 无结构化历史回填，旧任务查询返回 404。

下一步：

```text
Phase 11：Dashboard（尚未开始）
```

### 2026-11-06

> 本记录是 2026-11-06 的阶段快照（当时 Phase 10 尚未提交/合并）。Phase 10 已于 2026-11-10 通过 PR #8 合并；当前状态以顶部状态和 2026-11-10 记录为准。

Phase 10.6.3 文档同步与最终核对：以当前代码、实际测试实现和重新执行的测试结果为准，确认 10.6.3 已完成，L-1 关闭；本轮只修改文档与 Java Javadoc，未修改业务逻辑、测试代码或配置文件。

核对结论：

- 唯一键冲突分类：`UniqueKeyViolationClassifier` 只接受 `DuplicateKeyException` 或 `SQLException(errorCode=1062, SQLState=23000)`（支持嵌套 cause、检测循环、不解析 message）。
- 四入口处理：`ReviewResultService.receiveResult`、`ReviewHistoryService.insertReportSafely` / `insertFindingSafely` / `insertCommentSafely` 均先分类；非唯一键异常原样重抛；唯一键冲突后重新读取目标行，finding 使用完整内容身份、comment 使用 ordinal + file/line 身份确认，未确认则重抛原异常。
- 真实 MySQL 覆盖：`ReviewHistoryMySqlConstraintIT` U1~U4（历史三表）与 U6（`review_result_delivery(task_id, commit_sha)`）断言真实 1062 / SQLState 23000；`ReviewResultDeliveryMySqlRaceIT` 两线程 `CyclicBarrier` + 真实 Repository 产生真实 1062，失败线程进入 Service catch 并重读，最终 1 条 delivery、1 次 publish；`ReviewHistoryMySqlL1IT` 四入口注入非唯一键 1048，验证不重读且原样重抛；`ReviewHistoryMySqlWriteIT` T5 验证中途失败后已提交 comment 保留、report 未更新，解除故障后重试收敛。
- 单元覆盖：`UniqueKeyViolationClassifierTest` 12 项；`ReviewResultServiceTest` 24 项；`ReviewHistoryServiceTest` 57 项，均包含非唯一键重抛与身份不匹配重抛分支。

实际执行（2026-11-06，`DOCKER_HOST=npipe:////./pipe/dockerDesktopLinuxEngine`）：

```text
mvn -Pmysql-it clean verify
EXIT=0 / BUILD SUCCESS
单元测试：39 个测试类，445 项，0 failed / 0 errors / 0 skipped
集成测试：7 个测试类，50 项，0 failed / 0 errors / 0 skipped
```

MySQL IT 分布：

```text
ReviewHistoryMySqlConcurrencyIT   3
ReviewHistoryMySqlConstraintIT    6
ReviewHistoryMySqlL1IT            4
ReviewHistoryMySqlMappingIT       7
ReviewHistoryMySqlQueryIT        12
ReviewHistoryMySqlWriteIT        17
ReviewResultDeliveryMySqlRaceIT   1
合计                              50
```

说明：测试日志中的 `SQL Error: 1062` 是并发/唯一键用例的预期数据库拒绝，不是测试失败；本次运行最终为 BUILD SUCCESS。

文档同步：

- `docs/DEVELOPMENT_STATUS.md`：将 10.6.3 从“待审查”更新为“已完成并通过实际测试报告核对”，关闭 L-1，统一当前测试数量为 445 单元 + 50 MySQL IT。
- `docs/PROJECT_DESIGN.md`：补充 Phase 10 实现/验证状态、唯一键分类与可靠性边界，保持与 DDL、Entity 和实际测试一致。
- `ReviewResultService` / `ReviewResultController` Javadoc：补充 L-1 分类/重抛规则与 best-effort 历史写入边界；未改业务逻辑。

本轮未修改：业务逻辑、测试代码、`pom.xml`、`application.yml`、DDL、`.env.example`；未执行 git commit/push/merge/reset/clean/checkout；未删除文件。`mvn -Pmysql-it clean verify` 中的 `clean` 仅为 Maven 构建清理，不是 Git 操作。

Git 状态（修改前基线，2026-11-06）：

```text
分支: feature/phase10-mysql-history
HEAD: ccfaecc23b5340d0a7a8d012f283b59020e345c0
已跟踪修改: 9
未跟踪文件: 42
```

Phase 10 可靠性边界保持不变：结构化历史仍是 best-effort；历史写入失败只记录 ERROR 日志，不改变接收/发布/delivery 更新语义；没有定时补偿、自动回填或独立重试；404/409 只是当前查询状态，不代表自动恢复；真实 GitHub E2E 未执行。

### 2026-11-05

> 本记录是 2026-11-05 的阶段快照。2026-11-06 已完成 10.6.3 最终核对，L-1 正式关闭；Phase 10 已于 2026-11-10 合并，当前状态以顶部状态和 2026-11-10 记录为准。

Phase 10（MySQL 历史记录）10.1~10.6.3 实施完成；Phase 9 已合并 `main`。当时 Phase 10 改动未提交，10.6.3 待最终核对。

已完成：

- [x] **Phase 9 合并**：PR #7 已合并至 `main`（merge commit `ccfaecc`）；9.5.3B1/B2/C 行为保持不变；真实 GitHub E2E 仍未执行
- [x] **10.1**：`db/review_history.sql` 手工 DDL；`review_report`（`task_id` 唯一）、`review_finding`（`(report_id, ordinal)` 唯一）、`review_comment`（`(report_id, finding_ordinal)` 唯一 + `github_comment_id` 非空唯一、多 NULL 允许）；InnoDB / utf8mb4；未修改 `review_task`、`review_result_delivery`
- [x] **10.2**：`ReviewReport` / `ReviewFinding` / `ReviewComment` 实体与三个 Repository；真实 JPA 映射测试覆盖 CHAR(40)、DATETIME(6)、TEXT、DOUBLE、EnumType.STRING、nullable
- [x] **10.3**：`ReviewHistoryService.ensureHistory` 接入首次接收成功路径；幂等创建 report/findings；写前长度校验；0-based ordinal；缺失 finding 自愈；异常被隔离并记录脱敏原因，不改变 Phase 9 发布流程
- [x] **10.4**：`ensurePublishHistory` 接入发布完成路径；仅 PUBLISHED 项写入 comment；回写 report 的发布状态、评论计数、summary id 与 `published_at`；失败隔离
- [x] **10.5**：`GET /api/reviews/{taskId}`、`/findings`、`/comments`；`X-Internal-Token` 独立服务级令牌 fail-closed；分页默认 20 / 上限 100；404 不区分资源不存在、400 非法分页、409 历史不完整、500 references 不可读；REPEATABLE_READ 只读事务 + report/finding/comment 计数一致性闸门
- [x] **10.6.2**：Testcontainers `mysql:8.0.46` 真实集成测试；44 项 IT（映射 7 / 约束 5 / 写入 17 / 查询 12 / 并发 3）；T5 中途失败与重试收敛；镜像固定；428 项单元测试通过
- [x] **10.6.3**：`UniqueKeyViolationClassifier`（仅接受 `DuplicateKeyException` 或 `SQLException(1062, "23000")`，支持嵌套 cause / 循环，不解析 message）接入四个 catch；非唯一键异常重抛原始对象；唯一键冲突重读目标行，finding 需完整内容身份一致；真实 1062 分类断言 + 四入口非唯一键故障注入；新增 delivery 真实 1062（U6）与真实并发竞争（RaceIT）

L-1 处理：

- `ReviewResultService.receiveResult`、`insertReportSafely`、`insertFindingSafely`、`insertCommentSafely` 四个 catch 均先分类；非唯一键不再触发幂等重读
- 唯一键冲突但目标行不存在，重抛原始异常（delivery 不再伪造 409）
- finding 身份校验从 ordinal 扩展为 ordinal + category + severity + confidence + ruleId + title + filePath + startLine + endLine + description + reason + suggestion + referencesJson，全部 null-safe
- 真实 MySQL 1062 由 `ReviewHistoryMySqlConstraintIT` 的 U1~U4（历史三表）与 U6（delivery `(task_id, commit_sha)`）验证，分类器断言通过；真实并发路径由 `ReviewResultDeliveryMySqlRaceIT` 验证：两线程先各自查到空结果，再同时 `saveAndFlush`，MySQL 产生 1 次真实 1062，失败线程进入 Service catch 后重读已提交行并返回 `duplicate=true`，获胜线程返回 `duplicate=false`；四入口非唯一键由 `ReviewHistoryMySqlL1IT` 的测试专用 Repository 代理注入 `SQLException(1048, "23000")` 验证
- RaceIT 额外约束：Repository 代理只控制时序并记录真实异常，不伪造异常；断言前两次查询均返回空、`lookupCount=3`（两次预查询 + 失败线程 catch 重读）、`duplicateFailures=1`、最终仅 1 条 delivery、`publishService.publish` 恰好 1 次；不断言两个响应的 `publish_status` 相同
- L-1 实现与测试已完成；2026-11-06 经实际代码与测试报告复核后正式关闭

验证结果：

```text
mvn -Pmysql-it clean verify
单元测试：445 passed / 0 failed / 0 errors / 0 skipped
集成测试：50 passed / 0 failed / 0 errors / 0 skipped
BUILD SUCCESS

mvn test
445 passed / 0 failed / 0 errors / 0 skipped
BUILD SUCCESS
```

MySQL IT 分布：

```text
ReviewHistoryMySqlConcurrencyIT   3
ReviewHistoryMySqlConstraintIT    6（U6 新增 delivery 真实 1062）
ReviewHistoryMySqlL1IT            4
ReviewHistoryMySqlMappingIT       7
ReviewHistoryMySqlQueryIT        12
ReviewHistoryMySqlWriteIT        17
ReviewResultDeliveryMySqlRaceIT   1（新增真实并发 1062 → catch → 重读）
合计                              50
```

数据隔离与当前库状态：

- 所有 MySQL IT 仅在 Testcontainers 临时库 `codesentinel_it` 中执行，镜像 `mysql:8.0.46`；
- 当前 `codesentinel` 仅执行只读 `SELECT COUNT(*)`，未写入：
  `review_task=8`、`review_result_delivery=3`、`review_report=0`、`review_finding=0`、`review_comment=0`；
- 未调用 GitHub API；测试容器与 Ryuk 已自动清理；
- `review_history.sql` SHA256 未变：`85DBD4AFAA6D2672EECD21E8B9FDC5C4C840EF3E93E9935DEB01B61EC62DA395`。

Git 状态（10.6.3 记录时点）：

```text
分支: feature/phase10-mysql-history
HEAD: ccfaecc23b5340d0a7a8d012f283b59020e345c0
已跟踪修改: 8
未跟踪文件: 42
```

> 上述 8/42 是 10.6.3 实施完成时的快照，不是本轮文档修复后的当前值；本轮新增 `docs/PROJECT_DESIGN.md` 修改后，当前为 9 个已跟踪修改 + 42 个未跟踪文件。

未提交、未推送、未合并；未执行 reset/clean/checkout；10.1~10.5 的既有改动保留。

10.6.3 实际修改范围：

- 生产代码：
  - 新增 `cn.codesentinel.persistence.UniqueKeyViolationClassifier`；
  - `ReviewResultService.receiveResult` 的 delivery 插入 catch 接入分类器：非唯一键原样重抛，唯一键冲突后重读；目标行不存在时重抛原异常，不再伪造 409；
  - `ReviewHistoryService` 的 `insertReportSafely` / `insertFindingSafely` / `insertCommentSafely` 接入分类器，非唯一键原样重抛；finding 以完整内容身份校验，comment 以 ordinal + file/line 身份校验。
- 测试代码与测试辅助代码：
  - 新增 `UniqueKeyViolationClassifierTest`、`ReviewHistoryMySqlL1IT`、`ReviewResultDeliveryMySqlRaceIT`；
  - 扩展 `ReviewHistoryMySqlConstraintIT`（U6：delivery `(task_id, commit_sha)` 真实 1062）、`ReviewHistoryServiceTest`、`ReviewResultServiceTest`、`CodeSentinelApplicationTests` 等；
  - 10.6.3 的验证结果为 445 单元 + 50 MySQL IT。
- 10.6.3 未修改：`review_history.sql` / `review_result_delivery.sql`、Entity、Repository 接口、Controller/API 行为、`application.yml`（2026-11-06 仅在 `ReviewResultController` / `ReviewResultService` 同步 Javadoc，无行为变更）。

说明：工作区中 `ReviewResultController` 的 token 比较抽取、`application.yml` 与 `.env.example` 的 `review.history.internal-token` 等改动来自 10.5；`pom.xml` 的 Testcontainers 依赖与 `mysql-it` profile 来自 10.6.2；均不是 10.6.3 新增。本轮只核对并保留，不将其归入 10.6.3。

当前状态：

```text
Phase 9：GitHub Summary + Inline Comment ✅ 已完成并合并 main（PR #7 / ccfaecc；真实 GitHub E2E 未执行）
Phase 10：MySQL 历史记录 🟡 进行中（10.1~10.6.3 完成并验证；445 单元 + 50 IT；L-1 已关闭；未提交）
```

下一步：

```text
按 §30.1 提交/推送/创建 PR（需用户决策）
  → 合并后进行 Phase 10 收尾
  → 再决策 Phase 11 Dashboard
```

### 2026-10-13 (4)

Phase 9 正式收尾：范围复核、全量回归、提交推送并创建 PR #7；Phase 10 调查与最小设计完成（未创建分支）。

已完成：

- [x] Phase 9 范围复核（以实际代码为准）：Java 结果接收（`POST /api/tasks/{taskId}/result`：内部令牌 fail-closed、`(task_id, commit_sha)` 唯一键幂等、202/200/409/422）、Python Worker 结果投递（`X-Internal-Token`、独立 `RESULT_SUBMIT_TIMEOUT`、409 语义）、PR Summary + Inline Comment 构建与发布（`ReviewCommentPublisher` / `ReviewResultPublishService`）、发布状态持久化（`publish_status` / `publish_outcome_json` / `published_at`）、`review_result_delivery` 手工 DDL
- [x] 提交并推送：`c3a21da`（后端：`feat(review): add review result reception and GitHub comment publishing (Phase 9)`，44 files / +4794）、`4e3e6d6`（Worker：`feat(agent): forward review results to the Java reception endpoint (Phase 9.5.3B2)`，6 files / +506）；分支 `feature/phase9-github-comments` 已推送 origin（tracking 建立）；**PR #7 已创建：https://github.com/zhangyu1108l/CodeSentinel/pull/7（OPEN，base `main`，待审查/合并，未合并）**
- [x] 回归（真实执行）：Java `mvn test` → **302 passed / 0 failures / 0 errors**（基线 289，+13）；Python `PYTHONDONTWRITEBYTECODE=1 python -m pytest -q -p no:cacheprovider` → **2715 passed / 8 skipped / 1 warning**（基线 2698，+17）；`git diff --check` 通过（无空白错误）
- [x] 安全复核：`.env`、`secrets/`、构建产物均未入库；提交文件无令牌/私钥（仅 `.env.example` 占位键名）；无新依赖、无迁移工具、无越界变更

未完成 / 已知限制（不得标记通过）：

- **真实 GitHub E2E 发布未执行**（需出网与用户授权）；发布失败无自动重试/调度/崩溃恢复；transport 不确定性无法自动核对（PARTIAL 不伪装）；无限流提前止损；PR 审查后前进时 diff 漂移表现为逐项 skip/fail
- 外部 GitHub 调用成功但"发布列更新"失败时以 500 暴露且不回滚外部副作用（已在 Javadoc 与本文档记录）

Phase 10（调查与最小设计结论，未创建分支）：

- 目标：结构化保存与查询历史（`review_report` 1:1 task / `review_finding` / `review_comment` 子表）+ `/api/reviews/**` 查询 API（AGENTS §23）；不重写既有数据模型
- 边界与关系：`review_result_delivery` 保持"接收/重放缓冲"（契约冻结、不改）；结构化表为查询模型；过渡期允许快照与结构化并存（发布流程同时更新两者），收敛留给后续阶段评估
- 现库事实：`review_task` 无 `(owner, repo, pr_number, commit_sha)` 唯一键、无查询索引（仅 PK）；治理项在 10.1 评估（新增索引 / 可选唯一键，需批准）
- 任务拆分：10.1 Schema + 手工 DDL → 10.2 实体/Repository → 10.3 接收流结构化写入（幂等、duplicate 自愈）→ 10.4 发布结果写入（comment 行 + 报告发布状态）→ 10.5 查询 API（单条 / Findings / 分页列表）→ 10.6 测试与真库验证

当前状态：

```text
Phase 9：GitHub Summary + Inline Comment 🟡 进行中（已实现并通过全量回归；PR #7 OPEN 待合并；真实 GitHub E2E 未执行）
Phase 10：MySQL 历史记录 ⬜ 未开始（调查与最小设计已完成，等待 Phase 9 合并后创建 feature/phase10-mysql-history）
```

下一步：

```text
Phase 9 PR #7 审查与合并（仓库所有者）→ 从最新 main 创建 feature/phase10-mysql-history → 按 10.1~10.6 实施
```

### 2026-10-13 (3)

Phase 9.5.3C（GitHub Review 发布接线）实现完成，全量 Java 测试通过（待验收）；B2 自动化测试验收通过（记录同步）。

已完成：

- [x] 新增 `task/ReviewResultPublishService`（同步发布编排）+ `task/ReviewResultPublishResult`：解析 `findings_json`（复用 `ReviewResultFinding`）→ 显式投影 `InlineCommentFinding` / `SummaryFinding` / `ReviewSummaryStatus`（degraded 由 ai_status 派生，notes 为空、不伪造诊断）；Inline 经 `ReviewCommentPublisher`、Summary 经 `GithubIssueCommentClient` + `ReviewSummaryMarkdownBuilder`
- [x] `ReviewResultService` 首次插入成功后同步发布并持久化最终状态；duplicate 不重复发布；唯一键为单飞守卫（发布调用在任何服务级事务之外）；`DataIntegrityViolationException` 捕获收窄到仅插库语句
- [x] `ReviewResultDelivery.recordPublishOutcome`（仅更新发布列：publish_status / publish_outcome_json / published_at；B1 冻结字段不变）；`GithubCommentClientConfig` 增加 `ReviewCommentPublisher` Bean
- [x] 状态判定：全成功→PUBLISHED；有成功项且存在失败/跳过/不确定→PARTIAL；无成功项且无外部副作用不确定性→FAILED；`transport_error` 项计为不确定（PARTIAL，不误报全失败，已知成功不丢弃）；setup 失败（token/files）→FAILED 且无评论 POST；`published_at` 仅当≥1 项确认发布时写入
- [x] outcome JSON（稳定、可解析）：`{status, summary:{status,reason,commentId}, comments:[{filePath,startLine,endLine,status,reason,commentId}]}`；setup 失败逐项记 `setup_failed`；快照不可解析记 `findings_parse_failed`
- [x] 测试：新增 `ReviewResultPublishServiceTest`（11 项，MockRestServiceServer 全 mock，无真实 GitHub 调用）；更新 `ReviewResultServiceTest`（16 项，含"duplicate 不发布""发布失败记录""B1 冻结字段"）与 `ReviewResultControllerTest`（+1：首收返回终态且 202/DTO 形状不变）
- [x] 回归：Java 全量 **302 passed / 0 failures / 0 errors**（基线 289，新增 13）；`git diff --check` 通过；无新依赖、无 DDL、未改 Python Worker / B1 契约 / 已验收 Builder

语义与限制（如实记录）：

- 首次接收响应语义：HTTP 状态码与 DTO 形状不变；`publish_status` 返回发布后的实际状态（PUBLISHED / PARTIAL / FAILED）
- 已知限制：无自动调度/自动重试/崩溃恢复；transport 失败的外部副作用（可能已创建评论）无法自动核对；无限流提前止损（逐项记录 `http_403/http_429` 后继续）；PR 在审查后前进时 diff 漂移表现为逐项 skip/fail
- **未执行真实 GitHub E2E 发布**（需出网与用户授权，另行安排）

当前状态：

```text
Phase 9：GitHub Summary + Inline Comment 🟡 进行中（9.5.3B1 ✅；9.5.3B2 ✅（自动化测试）；9.5.3C 已实现、测试通过（待验收）；未做真实 GitHub E2E）
```

下一步：

```text
9.5.3C 验收 → 真实 GitHub E2E 发布验证（需授权）→ Phase 9 收尾（按 §30.1 提交/PR，用户决策）
```

### 2026-10-13 (2)

Phase 9.5.3B2（Python Worker 结果回传接入）实现完成，测试与回归通过（待验收）。

已完成：

- [x] `agent/app/config/settings.py`：新增 `REVIEW_RESULT_INTERNAL_TOKEN`（默认空）与 `RESULT_SUBMIT_TIMEOUT`（默认 30 秒）
- [x] `agent/app/worker/java_client.py`：新增 `submit_result(task_id, commit_sha, result)`——POST `/api/tasks/{taskId}/result`、`X-Internal-Token` 头、独立 `RESULT_SUBMIT_TIMEOUT`；载荷仅 `commit_sha/status/findings`（findings 以 `model_dump(mode="json")` 序列化，不发送 `report`）
- [x] HTTP 语义：202/200 成功（返回接收响应，含 duplicate/publish_status）；409 返回 `{"status_code": 409, "conflict": True}`（已有结果保留、不覆盖；日志明确 "was not stored"）；401/422/其他/5xx/网络异常与超时抛出，进入既有有界重试；令牌未配置时 `ResultSubmitConfigurationError` 安全失败且不发出请求
- [x] `agent/app/worker/handler.py`：`_process` 返回 `ReviewTaskResult`（从 `TaskMessage` 注入 `commit_sha`）；`handle()` 顺序固定为 `mark_running → review → submit_result → mark_completed`；回传失败向上抛出（不 `mark_completed`），由 `consumer` 的 `report_failure`/重试接管；409 允许继续 `mark_completed`
- [x] 测试：新增 `agent/tests/test_worker_java_client.py`（202/200/409/401/422/500/意外 2xx/网络异常/超时/令牌缺失/超时参数/载荷与头部/日志安全）；更新 `agent/tests/test_worker_handler.py`（真实结构结果、调用顺序、失败不完成、409 继续）
- [x] `.env.example`（根目录与 `agent/`）同步 `REVIEW_RESULT_INTERNAL_TOKEN` / `RESULT_SUBMIT_TIMEOUT` 变量名（占位为空值，未写入真实密钥）
- [x] 回归：Python 全量 **2715 passed / 8 skipped / 1 warning**（基线 2698，新增 17）；`git diff --check` 通过

语义说明（防误读）：

- DEGRADED 经 B2 回传后写入 `review_result_delivery.ai_status`；Java `review_task.status` 仍为 COMPLETED，不新增 DEGRADED 状态
- B2 完成**不代表** GitHub 评论或 PR Summary 已发布；`publish_status` 仍为 `PENDING`；Phase 9.5.3C（发布接线）不属于本条目范围

当前状态：

```text
Phase 9：GitHub Summary + Inline Comment 🟡 进行中（9.5.3B1 ✅ 已验收；9.5.3B2 实现完成、测试通过（待验收）；C 未完成；评论发布未发生、publish_status 仍为 PENDING）
```

下一步：

```text
C：ReviewCommentPublisher 发布接线 + Summary 发布 + publish_status 推进（需用户授权启动）
```

### 2026-10-13

Phase 9.5.3B1（审查结果持久化接收端）完成实现、真库验证并通过验收。

工作分支：`feature/phase9-github-comments`（HEAD `87c8d318296c781f5950e8172caacb0357c93bd0`；B1 实现尚未提交）。

已完成：

- [x] B1 接收端、校验与幂等持久化实现已完成：`POST /api/tasks/{taskId}/result`（内部令牌认证 fail-closed；commit_sha / status / findings 全字段校验；`(task_id, commit_sha)` 唯一键幂等持久化；重复 200 / 冲突 409 / 并发唯一键竞争处理；初始 `publish_status=PENDING`）
- [x] `review_result_delivery` 已在 Docker MySQL 8.0.46（compose，宿主端口 3307）创建并核验：唯一键 `uk_review_result_delivery_task_commit (task_id, commit_sha)`、`ENGINE=InnoDB`、`utf8mb4`、9 列与 Entity/SQL 定义一致（`SHOW CREATE TABLE` + information_schema）
- [x] 真库接口验证通过（仅访问 localhost:8080；未调用 GitHub / DeepSeek / Worker）：首次接收 **202**、相同载荷重投 **200**（duplicate=true，received_at 与库内存储值一致）、同键不同载荷 **409**（原记录未被覆盖）
- [x] 并发首投（任务 5）：两请求并行 → **202 + 200**，最终**仅一行**；随后重投 **200**
- [x] 认证、任务绑定与字段校验：缺失/错误令牌 **401**（空响应体）；未知任务 **404**；SHA 不匹配 **409**；非法 status **422**；语法错误 JSON **400**
- [x] 未知字段兼容：载荷携带 `report` / `task_id` / 未知字段 → 首收 **202**、重投 **200**，存储快照不含额外字段（B2 契约兼容提前验证）
- [x] 测试记录保留：任务 4、5、7 下各 1 条（共 3 条），全部 `PENDING` 且 `published_at IS NULL`；`review_task` 状态与重试计数未改变（8 行 COMPLETED / retry_count=0）
- [x] Spring 验证进程已停止（8080 释放）；验证日志留档于系统临时目录（无令牌 / 密码）
- [x] **真库验证条件已关闭**：此前验收遗留的"真实 MySQL 唯一键 / 事务 / 并发语义未验证"条件项已由上述真库实测关闭
- [x] 边界说明（不得夸大）：B1 仅完成结果接收与持久化；**B2（Python Worker 结果回传）与 C（`ReviewCommentPublisher` 发布接线、Summary 发布、publish_status 推进）未完成**；**未发布任何 GitHub 评论**，发布状态仍为 `PENDING`

当前状态：

```text
Phase 9：GitHub Summary + Inline Comment 🟡 进行中（9.5.3B1 结果接收端 ✅ 已实现并通过真库验证；B2/C 未完成；评论发布未发生、publish_status 仍为 PENDING）
```

下一步：

```text
B2：Python Worker 结果回传接入 → C：ReviewCommentPublisher 发布接线（均需用户授权启动）
```

### 2026-10-12

Phase 8（LangGraph Multi-Agent）完成，用户确认验收通过。

- [x] 8.1~8.9 全部实现并提交推送至 `feature/phase8-langgraph-multi-agent`：最新提交 `071a2ff`（20 commits；本地与远端一致，工作区干净；`git diff --check` 通过）
- [x] 最终默认全量测试（离线安全：live DeepSeek/静态工具全部 opt-in 跳过、出站网络默认阻断）：`PYTHONDONTWRITEBYTECODE=1 python -m pytest -q -p no:cacheprovider` → **2698 passed / 8 skipped / 1 warning**；跳过明细 = 2 symlink（环境）+ 2 DeepSeek live + 4 静态工具 live
- [x] PR #6 状态：OPEN / MERGEABLE / `mergeStateStatus=CLEAN`，head `071a2ff`，base `main`，20 commits；仓库未配置 CI（无 `.github/workflows`，`gh pr checks` 无检查项）；无审查意见；**尚未合并**（`mergedAt=null`，`main` 仍为 `d305b47`）——合并由仓库所有者执行
- [x] 阶段完成判定说明：本阶段目标（多 Agent 分析链路 + 质量加固 + 状态/预算治理）实现与测试已完成并验收；**生产路由切换、真实静态工具/真实 DeepSeek 联调、评测集实测、Validator 语义闸门（§9.6）为明示的后续决策项**，不在本阶段完成判定内，也不得标记为已完成

当前状态：

```text
Phase 8：LangGraph Multi-Agent ✅ 已完成（2026-10-12；PR #6 待合并；生产切换为后续决策项）
```

下一步：

```text
合并 PR #6（仓库所有者）→ 从 main 创建新分支启动 Phase 9：GitHub Summary + Inline Comment
```

### 2026-10-11

PR #5 审查、测试并合并；Phase 8 基线分支建立。

已完成：

- [x] PR #5 全量审查：22 个文件 diff（执行框架 / 路径守卫 / Ruff / Bandit / Semgrep / PMD / Checkstyle 适配器 + 10 个测试文件 + 文档）逐文件复核；安全扫描无密钥 / 令牌模式；`git diff --check` 通过
- [x] 合并前测试（实际运行）：Python 全量 2170 passed / 2 skipped / 1 warning（15.77s）；Java 全量 202 tests / 0 failures / BUILD SUCCESS
- [x] 审查无阻塞问题：无代码修改、无新提交；远程分支已与本地一致，无需推送
- [x] PR #5 已合并至 `main`：merge commit `d305b47`（2026-10-11T04:59:33Z，merge commit 方式；未删除分支）
- [x] `git fetch origin` 验证：`origin/main` 已包含 `584a90e` / `1a6d3ee`，顶端为 `d305b47`
- [x] Phase 8 基线分支 `feature/phase8-langgraph-multi-agent` 已从 `origin/main`（`d305b47`）创建（`--no-track`；未推送远程）

当前状态：

```text
Phase 7：Static Analysis ✅ 已完成并合并 main（PR #5 / d305b47）
Phase 8：LangGraph Multi-Agent ⬜ 未开始（基线分支已创建，待启动）
```

下一步：

```text
Phase 8 按新阶段流程：先阅读 / 检查 / 提计划，确认后进入实现
```

### 2026-10-11 (2)

Review 超时预算治理（独立横向工程改进，非 Phase 8 Multi-Agent；未提交）。

已完成（本任务执行时本机实际运行，非独立复验；未提交、未推送、未切换分支）：

- [x] 新增 `agent/app/services/request_budget.py`：`RequestBudget`（单调截止时间、可注入时钟、`remaining()` / `expired()` / `limit()`）与 `ReviewBudgetExceededError`
- [x] 新增服务端总预算配置 `REVIEW_TOTAL_BUDGET`，默认 **100 秒**（= PR Context 局部 30s + DeepSeek 局部 60s + 10s 余量；小于 Worker `AI_SERVICE_TIMEOUT` 默认 120s），并同步 `agent/.env.example`
- [x] `ReviewService` 接入预算：Context 取码受「本地 `PR_CONTEXT_TIMEOUT` ∧ 剩余总预算」双重限制（超时仍按既有语义降级 `DEGRADED`）；LLM 调用仅使用剩余预算（`asyncio.timeout`，超时可取消在途 httpx）；预算在 LLM 前/中耗尽 → 抛 `ReviewBudgetExceededError`（失败路径，不伪装成功）
- [x] 静态分析调度（独立模块，未接入生产审查链路）：`run()` / `run_on_contents()` 支持可选 `budget_seconds`；预算耗尽后不启动后续工具，新增 `SchedulerOutcome.budget_exhausted_tools`；聚合器透出该字段且 `partial = 失败 ∨ 预算耗尽`
- [x] 新增/调整超时治理测试 35 项：`test_request_budget.py` 14、`test_review_service_budget.py` 10、`test_analyzer_scheduler.py` +7、`test_analyzer_aggregation.py` +4
- [x] Python 全量测试（本机实际运行）：**2322 passed / 2 skipped / 1 warning**（基线 2287 + 35）；`git diff --check` 通过
- [x] 取消与清理验证：LLM / Context 预算超时均可取消在途协程（测试断言捕获 `CancelledError`）；子进程超时终止（既有 execution 测试）与临时工作区清理（既有测试 + 预算耗尽路径新测试）均通过
- [x] 边界：Java 零 diff、未运行 Java 测试；未修改 API / Finding Schema / ReviewService 业务语义；未接入静态分析生产链路；未新增依赖

已知限制（尚未解决）：

- [已解决，见 2026-10-11 (3)] 原记录：`REVIEW_TOTAL_BUDGET` 未硬性限制为小于 `AI_SERVICE_TIMEOUT`（仅默认值与 `.env.example` 说明保证；配置不当可致客户端先放弃）—— 现已由启动期配置校验强制（两值必须为正有限数，且 `REVIEW_TOTAL_BUDGET` 严格小于 `AI_SERVICE_TIMEOUT`）
- Java → GitHub 的 HTTP 超时尚未配置（Python 侧取消不传播到 Java 侧工作）
- 静态分析批次预算仅在工具启动之间检查；进行中的单工具仍由其自身 ToolRunner 60s 本地超时控制
- Redis / Java 侧既有超时债务（BLPOP socket 超时日志、Java Redis 未配置超时）尚未处理

当前状态：

```text
Phase 8：LangGraph Multi-Agent ⬜ 未开始（本体未实现；本次为独立横向超时预算治理改进，尚未提交）
```

下一步：

```text
本改进待评审 / 后续安排（当前未提交）；Phase 8 Multi-Agent 本体仍按新阶段流程待启动
```

### 2026-10-11 (3)

超时预算治理加固：非有限预算拒绝、启动期配置校验、错误输入隐藏（仍未提交；不改变 Phase 8 状态）。

已完成（测试结果为 2026-10-11 复核运行；未提交、未推送、未切换分支）：

- [x] `RequestBudget`（`request_budget.py`）、`_positive_seconds`（`review_service.py`）与 scheduler `_deadline_for`（`scheduler.py`）统一拒绝 NaN / 正负 Infinity / 非正数（`math.isfinite`），错误信息明确，不静默转默认值
- [x] Settings 启动期配置校验（`model_validator`）：`REVIEW_TOTAL_BUDGET` 与 `AI_SERVICE_TIMEOUT` 必须均为**正有限数**，且 `REVIEW_TOTAL_BUDGET` **严格小于** `AI_SERVICE_TIMEOUT`；不满足时在配置初始化（`settings = Settings()` / 模块导入）阶段失败，错误信息包含字段关系
- [x] `SettingsConfigDict(hide_input_in_errors=True)`：启动校验失败的异常字符串不再携带输入值预览（以合成哨兵值断言）
- [x] 测试调整：`test_settings.py` 19 项（默认 / 关系 / 非有限 / 合法组合 / 错误隐藏）、`test_request_budget.py` 17 项、`test_review_service_budget.py` 19 项（含 `_positive_seconds` 直接覆盖）、`test_analyzer_scheduler.py` 非法预算用例含 NaN / ±Inf
- [x] 全量测试（2026-10-11 本次执行；范围：agent/ 全部 Python 用例）：**2353 passed / 2 skipped / 1 warning**；历史记录中的 2322、2170 等为各自执行时点的结果，保持不变

已知限制（本次新增，尚未解决）：

- pydantic `ValidationError.errors()` 与默认 `.json()` 仍可能包含原始输入值——`hide_input_in_errors` 只保护异常字符串（启动 traceback 路径）；若引入结构化错误输出 / 上报，需显式使用 `include_input=False`
- 环境变量 → 模块导入的启动失败路径目前仅人工探针验证，尚无自动化测试

当前状态：

```text
Phase 8：LangGraph Multi-Agent ⬜ 未开始（本次为预算治理加固，尚未提交）
```

下一步：

```text
加固改动随超时预算治理一并评审 / 提交（当前未提交）；Phase 8 Multi-Agent 本体仍待启动
```

### 2026-10-11 (4)

安全日志硬化提交并推送；PR #6 创建；Phase 8.1 最小 LangGraph 工作流完成。

已完成（测试为本次实际运行）：

- [x] 安全日志硬化（commit `c0fd25d`，`fix(agent): prevent validation input leakage in logs`）：新增 `app/schemas/validation.py`（`validation_error_summary` 仅输出错误数量 / 字段位置 / 错误类型）；`llm_service` / `pr_context_client` / `ai_client` 不再记录或外传可能包含输入预览的异常（LLM 侧 `from None`；Worker 侧改抛通用 `AiServiceResponseError`）；`review_service` 的 DEBUG 回溯对 `ValidationError` 改用安全摘要（其他异常保留 traceback）；`PrContext` / `ReviewTaskResult` / `LlmReviewOutput` 增加 `hide_input_in_errors` 纵深防御；新增/调整测试 8 项（哨兵值验证日志、异常链/回溯与对外消息）
- [x] 提交顺序保持 A → B+C → D → 安全修复（`d0a6142` → `8134b44` → `2bfd78b` → `c0fd25d`）；分支推送至 `origin/feature/phase8-langgraph-multi-agent`（无强制推送、无历史改写）；PR #6 已创建：https://github.com/zhangyu1108l/CodeSentinel/pull/6
- [x] Phase 8.1（commit `fb2e800`，`feat(agent): add minimal review graph workflow (Phase 8.1)`）：`langgraph==1.2.5` 写入 `agent/requirements.txt`；新增 `app/graph/`（`state.py`：`ReviewGraphState`（request / result / error，仅存异常类型名）；`workflow.py`：START→review→END 单节点图 + `ReviewWorkflow` 门面）；节点实际调用现有 `ReviewService.review()`，**沿用其请求预算**（无第二个 LLM 调用、无新超时/重试；多节点预算重新设计为后续任务）；失败路径可预测（状态记录类型名，门面抛 `WorkflowExecutionError`，不携带原始异常消息）
- [x] 测试：`test_review_workflow.py` 6 项（结果/状态传递、单次 ReviewService 调用、错误状态、失败可预测且不含原始消息、默认服务）；全量（2026-10-11 本次执行；范围：agent/ 全部 Python 用例）：**2374 passed / 2 skipped / 1 warning**；`git diff --check` 通过

已知风险 / 未完成：

- 多节点预算分摊未实现（当前单节点沿用 ReviewService 预算）
- 图未接入 `/api/reviews` 生产入口；静态分析工具未接入；Planner / Bug / Security / Performance / Quality / Validator / Reporter 均未实现
- 既有残余项不变：Ruff / Bandit / Semgrep 真实工具联调待完成；§10 清单两项语义待确认；Java → GitHub 超时等（见 2026-10-11 (2)/(3)）

当前状态：

```text
Phase 8：LangGraph Multi-Agent 🟡 进行中（8.1 最小工作流已完成并推送；其余子任务待做）
```

下一步：

```text
Phase 8.2 起：在 8.1 骨架上按计划小步实现 Planner / 各维度 Agent / Validator / Reporter（先阅读 / 检查 / 提计划）
```

### 2026-10-11 (5)

Phase 8.2（共享预算上下文）与 Phase 8.3（Planner 驱动分析工作流）完成并推送。

已完成（测试为本次实际运行）：

- [x] Phase 8.2（commit `cbe52cb`，`feat(agent): share review budget across graph nodes (Phase 8.2)`）：新增 `app/graph/budget.py`（`ReviewBudgetContext`：一次 Review 一个 `RequestBudget` 截止时间；`node_timeout` / `llm_timeout` 均为「本地 cap ∧ 剩余预算」；`start_node` 在预算耗尽时拒绝启动）；`app/graph/routing.py`（`select_next_node` / `route_next` 纯函数路由接口）；状态新增 `ReviewGraphStatus`（PENDING / COMPLETED / RECOVERABLE_ERROR / UNRECOVERABLE_ERROR / BUDGET_EXHAUSTED）与 `completed_nodes` / `planned_nodes`；`ReviewService.review()` 支持注入共享 `RequestBudget`（`None` 保持原行为）；单节点工作流改为每 run 一个预算上下文、节点共享剩余时间、显式状态映射，预算耗尽抛 `WorkflowBudgetExhaustedError`
- [x] Phase 8.2 测试：`test_review_budget_context.py` 17 项（预算传播 / 截止时间 / 耗尽 / 节点拒绝启动 / 路由接口）+ `test_review_workflow.py` 更新为 14 项（共享预算实例、状态映射、预算耗尽、缺失上下文、失败可预测）
- [x] Phase 8.3（commit `54bcd2a`，`feat(agent): add planner driven analysis workflow (Phase 8.3)`）：`app/schemas/plan.py`（`AnalysisPlan` / `AnalysisTask`：`extra="forbid"`、仅 `Category` 白名单、至少 1 项、禁止重复）；`app/prompts/planner.py` 与 `app/prompts/finding_agent.py`（白名单约束提示词）；`app/agents/planner.py`（`PlannerAgent`，经 `LLMService.generate_structured` 单次调用）；`app/agents/finding_agent.py`（`FindingAgent`，当前仅实现 BUG，过滤非本类别 findings）；`app/graph/analysis_workflow.py`（START → planner → 条件路由 → bug → 条件路由 → END；未实现类别记入 `skipped_agents`；节点与 LLM 双层预算来自共享上下文；LLM 调用有界：Planner 1 次 + 每个已实现 Agent ≤1 次，无重试）
- [x] `LLMService.generate_structured(messages, schema)` 新增（单次调用 + JSON 解析 + Schema 校验 + 安全错误摘要）；`generate_findings` 改为其薄封装（对外消息与行为不变）
- [x] Phase 8.3 测试 25 项（`test_planner_agent.py` 10：计划白名单 / 拒绝额外字段 / 未知类别 / 重复 / 空计划 / 消息约束 / 单次调用；`test_finding_agent.py` 6：仅 BUG 可实现、类别过滤、提示词 schema、异常传播；`test_analysis_workflow.py` 9：BUG 计划路由、未实现跳过、混合计划、Planner 失败不可恢复且消息净化、预算耗尽停止、Agent 失败可恢复、图状态终态）
- [x] 全量测试（2026-10-11 本次执行；范围：agent/ 全部 Python 用例）：**2424 passed / 2 skipped / 1 warning**（8.2 阶段为 2399）；`git diff --check` 通过；两次提交均已推送（远程与本地一致）

已知风险 / 未完成：

- 多节点 LLM 预算分摊未做：当前每个节点 1 次调用、共享同一剩余预算，多 Agent 串行时的调用次数与比例分摊策略仍待设计
- 静态分析工具与代码上下文未接入分析工作流；图未接入 `/api/reviews`；finding 合并 / 去重与行号定位校验未实现
- 仅实现 BUG Agent；Security / Performance / Quality / Validator / Reporter 未实现
- 既有残余项不变：Ruff / Bandit / Semgrep 真实工具联调、§10 两项语义、Java → GitHub 超时等（见 2026-10-11 (2)/(3)）

当前状态：

```text
Phase 8：LangGraph Multi-Agent 🟡 进行中（8.1~8.3 已完成并推送；其余子任务待做）
```

下一步：

```text
Phase 8.4 起：Security / Performance / Quality Agent、Validator、Reporter、静态分析与上下文接入（先计划确认后小步实施）
```

### 2026-10-11 (6)

Phase 8.4（有界上下文载荷与 Finding 验证）与 Phase 8.5（生产路径图工作流接线）完成并推送。

已完成（测试为本次实际运行）：

- [x] Phase 8.4（commit `b5e9faa`，`feat(agent): analyze finding agents on bounded PR context (Phase 8.4)`）：新增 `app/agents/context_payload.py`（`AgentContextPayload` + `build_agent_context`：复用 `render_code_context`；限制文件数 / 单条静态消息长度 / 总字符数；超限时按序从尾部丢弃文件并显式标记 `truncated`；保留 `paths` 与逐文件允许行区间映射；无内容文件的行区间来自 changed_ranges / methods / related；载荷仅记录数量，源码不写日志）
- [x] BUG Agent 真实上下文闭环（`app/agents/finding_agent.py`）：仅当存在可用 `AgentContextPayload` 时才调用 LLM；无上下文 / 不可用 / 无可报告行 → **不调用 LLM** 且返回空列表（安全降级、不伪造）；提示词包含代码载荷、静态证据与允许路径/行区间硬约束
- [x] Finding 验证与规范化：category 必须匹配；file_path 必须在载荷内；start/end 必须同时落在同一允许区间；title / rule_id / description / reason / suggestion 非空白；相同（路径 / 行号 / 规则 / 标题忽略大小写）去重保序；空结果合法
- [x] Phase 8.4 测试 31 项：`test_agent_context_payload.py` 15（限制 / 截断 / 行号映射 / 静态证据 / 日志无源码）与 `test_finding_agent.py` 16（无上下文跳过 LLM、上下文进提示词、越路径 / 越界 / 倒置行号 / 空白证据 / 重复过滤、单次调用、异常传播）
- [x] Phase 8.5（commit `91ddf7a`，`feat(agent): serve reviews through the graph workflow (Phase 8.5)`）：`/api/reviews` 最小切换点——路由依赖改为 `get_review_workflow`（其依赖仍为 `get_review_service`，测试覆盖点不变），请求经 `ReviewWorkflow` 图执行；每次请求仅 1 次 `ReviewService.review()` 调用并注入同一 `RequestBudget`（测试断言 `await_count == 1` 且 kwargs 含 `RequestBudget`）；请求/响应契约与 DEGRADED / 500 异常语义保持不变
- [x] Phase 8.5 测试 +3（单次调用与共享预算、DEGRADED 200、workflow 依赖构造）；`test_review_api.py` 既有用例全部通过
- [x] 全量测试（2026-10-11 本次执行；范围：agent/ 全部 Python 用例）：**2450 passed / 2 skipped / 1 warning**（8.4 阶段为 2447）；`git diff --check` 通过；两次提交均已推送

已知风险 / 未完成：

- **分析工作流（Planner + BUG Agent）尚未替换生产通用审查**：8.5 的生产切换为「图工作流包住现有 `ReviewService`」（保持覆盖面与契约、避免回退与重复 LLM 调用）；待其余 Agent / Validator / Reporter 就绪后再切换分析链路
- 静态分析工具未接入（载荷结构支持静态证据传入，但 Ruff / Bandit / Semgrep 真实工具联调仍未完成）
- 多节点 LLM 预算分摊未做；Security / Performance / Quality Agent、Validator、Reporter、finding 合并与行号定位校验未实现
- 既有残余项不变（§10 两项语义、Java → GitHub 超时等）

当前状态：

```text
Phase 8：LangGraph Multi-Agent 🟡 进行中（8.1~8.5 已完成并推送；其余子任务待做）
```

下一步：

```text
Phase 8.6 起：其余维度 Agent、Validator、Reporter 与静态分析接入；分析链路切换需待覆盖面对等后评估
```

### 2026-10-11 (7)

Phase 8.6（静态分析工具真实接入生产 Review 流程）完成并推送。

已完成（测试为本次实际运行）：

- [x] Phase 8.6（commit `2e789aa`，`feat(agent): run static analysis tools in the review pipeline (Phase 8.6)`）：新增 `app/services/static_analysis_service.py`（`StaticAnalysisService` / `StaticAnalysisOutcome`）——复用 Phase 7 适配器 / `MaterializedWorkspace` / 调度器 / 聚合器，仅物化本次 Review 已取得的内容文件（不读取仓库、不克隆、不执行仓库脚本）；Semgrep 仅在被审仓库之外存在可信配置时执行，配置缺失或无效 → `not_configured_tools`（绝不执行、绝不产生 finding）
- [x] 可配置工具检测与执行：`STATIC_ANALYSIS_ENABLED` / `STATIC_ANALYSIS_RUFF_EXECUTABLE` / `STATIC_ANALYSIS_BANDIT_EXECUTABLE` / `STATIC_ANALYSIS_SEMGREP_EXECUTABLE` / `STATIC_ANALYSIS_SEMGREP_CONFIG`（`agent/.env.example` 同步）；空白可执行名 = 显式禁用该工具并报告 `not_configured`；执行在 PATH 缺失时由执行层按契约返回 `UNAVAILABLE/TOOL_NOT_FOUND`
- [x] 共享预算：静态阶段复用单次 Review 的同一 `RequestBudget`；阶段最多使用剩余预算的 `stage_share`（默认 0.5，留足 LLM 阶段），阶段预算在已配置工具间均分且不超过执行框架默认 60s/工具；调度器以同一阶段预算门控每个工具启动；阶段整体超限有界（单项 ≤ 其份额或 60s 上限 + 执行层读线程回收上限）；预算在静态阶段耗尽时 LLM 不调用并抛既有 `ReviewBudgetExceededError`
- [x] 真实性契约：工具缺失 → `UNAVAILABLE`；超时 → `TIMEOUT`；输出截断 / 无效 JSON / 结构不符 → `PARSE_ERROR`；进程非零退出但输出有效仍为 `OK`（不只是否有 finding）；仅 OK 结果携带 findings；工具失败绝不呈现为“成功且零发现”
- [x] 统一 Finding 映射与调用链（不伪造、不改写既有阶段）：`ReviewService` 在上下文就绪后运行阶段，`outcome.findings`（统一 `StaticAnalysisFinding`，含工具 / 规则 / 类别 / 严重度 / 路径 / 行区间）注入 (a) 通用审查 Prompt（新增 `app/prompts/static_analysis.py` 共享渲染器；`build_messages(..., static_findings=...)` 向后兼容，None / 空列表时用户消息逐字节不变）与 (b) `build_agent_context(context, static_findings=outcome.findings)` 载荷调用链（`static_section` / `static_findings_included` / 路径与行区间保留，测试验证）
- [x] 报告与降级：`report.static_analysis`（available / degraded / reason / tools_run / status_counts / completed / failed / skipped / budget_exhausted / not_configured；仅工具名、状态、计数与有限错误码，无源码与原始输出）；阶段异常在 `ReviewService` 内降级（仅记异常类名）且不中断审查；未注入服务时报告形状与此前完全一致；跳过与已运行的报告键集合一致
- [x] 安全：命令仍由适配器构造为固定参数列表、`shell=False`；物化路径先校验后创建目录（绝对 / 盘符 / 穿越 / 保留名 / 结尾空格点拒绝），运行后工作区清理（含异常路径）；执行超时与输出上限沿用 Phase 7 框架；源码哨兵在 DEBUG 日志与报告序列化中均未出现；未在未经验证的情况下安装任何系统工具
- [x] 测试 +45：`test_static_analysis_service.py` 25（工具缺失、显式禁用、无适用文件、Semgrep 未配置 / 配置无效、零发现成功（不降级）、finding 映射与行号、非零退出、超时、截断、损坏输出、部分失败、调度异常、预算耗尽 / 门控 / 阶段分摊 / 60s 上限、路径穿越、工作区清理、日志无源码、载荷调用链）；`test_review_service_static_analysis.py` 11（Prompt / 报告注入、静态结果不并入 LLM findings、共享预算实例与秒数、无内容文件过滤、无服务时报告形状不变、异常降级、上下文不可用 / 无内容跳过、静态阶段耗尽预算则 LLM 不调用、跳过与已运行形状一致、真实服务 + 缺失工具组合不冒充成功）；`test_static_analysis_prompt.py` 7；`test_review_api.py` +2（依赖可配置与透传）
- [x] 全量测试（2026-10-11 本次执行；范围：agent/ 全部 Python 用例）：**2495 passed / 2 skipped / 1 warning**（8.5 阶段为 2450）；`git diff --check` 通过；实现与文档提交随后推送

已知风险 / 未完成：

- **本机未安装 ruff / bandit / semgrep（已实际确认）：真实工具联调未执行**。生产接线已就位并已用注入执行器验证全链路；工具缺失时报告 `UNAVAILABLE` + `degraded=True`，不会以零发现冒充成功。不在未经验证的情况下自动安装系统工具
- 静态 finding 仅作为**证据**进入 Prompt / 载荷，**不并入最终 findings**（无 Validator 合并与语义去重）；`report.total_findings` 仍只统计 LLM findings；默认未配置 Semgrep 时报告 `degraded=True`（阶段不完整，如实呈现）
- 证据进入 `build_agent_context` 的调用链已就绪，但分析工作流仍未替换生产通用审查（待其余 Agent / Validator / Reporter 覆盖面对等）
- 多节点 LLM 预算分摊未做；单工具相对阶段份额的超限上界依赖执行层（60s / 等分 + 读线程回收），未做硬性进程级时间片
- 既有残余项不变（§10 两项语义、Java → GitHub 超时等）

当前状态：

```text
Phase 8：LangGraph Multi-Agent 🟡 进行中（8.1~8.6 已完成并推送；其余子任务待做）
```

下一步：

```text
Phase 8 后续：Security / Performance / Quality Agent → Validator → Reporter；静态分析真实工具联调（需环境安装工具后验证）；分析链路切换需待覆盖面对等后评估
```

### 2026-10-11 (8)

Phase 8.7（完整多 Agent 审查闭环）完成并推送。

已完成（测试为本次实际运行）：

- [x] Phase 8.7（commit `809a930`，`feat(agent): complete the multi agent review pipeline (Phase 8.7)`）：实现 Security / Performance / Quality Agent（`app/agents/finding_agent.py` 类别白名单扩展为全部四个维度；`app/prompts/finding_agent.py` 增加逐维度检查指引），规划白名单（Category 枚举）与实际可执行 Agent 一致；无可用上下文时所有 Agent 不调用 LLM、返回空列表、不伪造发现
- [x] Validator（`app/agents/validator.py`）：对 Agent 与静态结果统一验证——允许路径、行号须落在同一允许区间、证据字段非空白、去重（路径/行号/规则/规范化标题/类别）；静态结果只做硬不变量校验（相对路径、行号合法、rule/message 非空），**绝不因缺少 LLM 风格字段（title/description/confidence）或载荷截断而误删有效工具 finding**（载荷未覆盖时计为 unverified 并保留）；过滤原因以计数 / 安全摘要记录（无源码、无模型原文）
- [x] 统一聚合（`app/agents/finding_aggregator.py`）：Agent 与静态结果合并为 `AnalysisFinding`（保留 sources 来源、tool 元数据；静态结果不虚构 confidence/title）；去重优先使用路径、行号区间、类别、规范化规则 ID 与规范化标题；跨来源合并在（路径/区间/类别/规则 ID）全部匹配时进行并忽略标题；不同规则、区间或类别绝不合并；静态去重键含工具，避免丢失来源元数据
- [x] Reporter（`app/agents/reporter.py` + `app/schemas/report.py`）：稳定报告结构——findings、五级 severity_counts（含零值）、source_counts、planned/executed/failed/skipped agents、recoverable_errors、context / static_analysis / validation 状态摘要、degraded 与 notes；任一阶段不完整（上下文不可用或降级、Agent 失败、可恢复错误、静态降级、Validator 失败）→ degraded=True；降级且零发现时附显式说明，绝不把失败伪装为零发现
- [x] 预算分配（`app/graph/allocation.py` 纯函数 + 工作流接线）：每次 Review 仍是唯一共享 `ReviewBudgetContext/RequestBudget`；Planner allowance = min(本地上限, 剩余/2)（为至少一个下游 Agent 预留）；Agent allowance = min(本地上限, 剩余/待运行 Agent 数)；上下文节点使用剩余时间且静态阶段沿用“剩余预算 ≤50%”份额策略（同一 RequestBudget 实例，已测试）；节点与 LLM timeout 均不超过 allowance/剩余预算；无重试、无并发、节点不重置预算；DEBUG 日志记录每节点 allowance（测试用固定时钟断言 50.0s / 60.0s）
- [x] AnalysisWorkflow 完整闭环（`app/graph/analysis_workflow.py` + `app/graph/analysis_context.py` + `app/graph/state.py`）：START → planner → context（PrContextClient → CodeContextBuilder → 上下文预算 → StaticAnalysisService → build_agent_context）→ 已实现 Agent（按计划顺序）→ validator → reporter → END；节点状态语义：Planner 失败不可恢复、上下文失败可恢复降级（Agent 随后因无载荷不调用 LLM）、Agent 失败可恢复并记入 failed_agents、Validator 失败可恢复且报告不携带未验证发现、Reporter 失败不可恢复、预算耗尽（含静态阶段耗尽）→ BUDGET_EXHAUSTED 且 run() 抛既有 `WorkflowBudgetExhaustedError`（绝不报成功）
- [x] 测试 +98：`test_validator.py` 18、`test_finding_aggregator.py` 12、`test_reporter.py` 12、`test_allocation.py` 11、`test_analysis_context_stage.py` 10、`test_analysis_pipeline.py` 10（四 Agent 各跑一次、部分失败、静态证据合并、静态-only 报告、上下文降级丢弃不可验证发现、Validator 失败显式记录、干净零发现不降级、生产未切换守卫）、`test_finding_agent_categories.py` 21（四维度指引 + 类别校验 + 无上下文跳过）、更新 `test_analysis_workflow.py`/`test_finding_agent.py` 适配完整闭环
- [x] 全量测试（2026-10-11 本次执行；范围：agent/ 全部 Python 用例）：**2593 passed / 2 skipped / 1 warning**（8.6 阶段为 2495）；`git diff --check` 通过；实现与文档提交随后推送

生产切换结论（本阶段**不切换**，保持 ReviewWorkflow/ReviewService 生产路径）：

- 覆盖面等价性未证明：项目尚未建立 §26 评测集并实测 Precision / Recall / 误报率，多 Agent（Planner + 每维度一次 LLM 调用）与现通用单次审查的覆盖差异无法量化
- 响应契约差异：生产 worker / Java 消费 `ReviewTaskResult`（findings: ReviewFinding），分析链路输出 `AnalysisReport`（AnalysisFinding 含来源/工具元数据）；切换需要映射层并确认 Java 侧无需变更或同步变更
- 异常与重试映射：分析链路抛 WorkflowBudgetExhaustedError / WorkflowExecutionError，生产路径当前将 ReviewBudgetExceededError 映射到既有的 worker 失败/重试语义；切换需保留该映射
- DEGRADED 契约：生产 `/api/reviews` 的 DEGRADED→200 语义需由 AnalysisReport.degraded 等值映射后方可切换
- 切换方式必须是替换而非叠加（避免双重 LLM 调用）；以上阻塞项消除前不切换（守卫测试：路由不引用 AnalysisWorkflow，见 `test_analysis_pipeline.py`）

已知风险 / 未完成：

- 各 Agent 与 Validator / Reporter 均使用 mock/fixture 验证；无真实 DeepSeek 联调（沿用既有边界，不依赖在线服务）
- 静态 finding 仍作为证据保留；跨来源合并仅在四字段全匹配时发生（保守策略），语义级合并与行号定位校验未做
- 上下文节点对不可取消的静态子进程仅能依赖其自身份额约束（已知上界），未做进程级硬时间片
- 既有残余项不变（Ruff / Bandit / Semgrep 真实工具联调、§10 两项语义、Java → GitHub 超时等）

当前状态：

```text
Phase 8：LangGraph Multi-Agent 🟡 进行中（8.1~8.7 已完成并推送；其余子任务待做）
```

下一步：

```text
Phase 8 后续：分析链路与生产契约的映射评估（评测集先行的覆盖面对等证明）、静态分析真实工具联调（需环境安装工具后验证）、finding 语义级合并与行号定位校验
```

### 2026-10-11 (9)

Phase 8.8（生产切换前的质量加固）完成（实施时按要求未提交 Git；**后续随 8.9 一并提交为 `a22505f` 与 `cedca1c` 并推送，PR #6 已更新**；未合并/未建 PR/未切路由）。

已完成（测试为本次实际运行）：

- [x] 测试安全（P0）：`agent/tests/conftest.py` 增加默认出站网络拦截（非回环 host 解析直接失败）+ `agent/tests/live_gates.py` 显式开关（`CODESENTINEL_DEEPSEEK_LIVE=1` / `CODESENTINEL_STATIC_TOOLS_LIVE=1`，默认关闭）；`test_deepseek_live.py` 改为**双条件 opt-in**（开关+密钥），默认即使存在 `DEEPSEEK_API_KEY` 也不再真实调用；新增 `test_static_tools_live.py`（真实 ruff/bandit/semgrep 联调用例，默认跳过）与 `test_live_gating.py`（证明默认运行下门关且出站被阻断）。证据：全量 **2674 passed / 8 skipped / 1 warning**，跳过明细 = 2 symlink（环境）+ 2 live DeepSeek（opt-in 关）+ 4 live 工具（opt-in 关；其中显示“工具不在 PATH”为次条件）
- [x] 契约兼容（P0，独立映射不切路由）：`app/agents/reporter.py::to_review_task_result` —— Agent finding 1:1 映射 `ReviewFinding`（缺失字段**不伪造**，记入 `report["mapping_issues"]`）；静态-only finding 保留为 `report["static_findings"]` 结构化证据（不静默丢弃）；`report["analysis"]` 保留整份 `AnalysisReport` JSON（无损）；`mapping_complete` 显式；状态仅复制报告自身状态（不发明新策略）。测试 `test_analysis_report_mapping.py`（14 项：字段齐全、空结果、降级、混合来源、缺失字段、JSON 往返、稳定键集合）
- [x] 状态语义表驱动：`test_status_semantics.py`（9 项）覆盖 HTTP COMPLETED/DEGRADED→200、LLM 异常/预算耗尽→500、缺字段→422 且零调用；Worker 侧 COMPLETED/DEGRADED→`mark_completed`、异常→`report_failure` 且按 Java `retry` 决定重入队/停止。**记录歧义（未改策略）**：生产 `ReviewService` 中静态阶段降级/超时**不改变** `ReviewTaskResult.status`（仅写 `report.static_analysis.degraded`），已用真实 ReviewService 用例锁定当前行为，待产品决策
- [x] Validator 加固（不伪装语义闸门）：新增 planned-category 校验（仅在工作流传入 `allowed_categories` 时生效）、diff 变更行锚定分类（`changed_line_anchored` / `not_on_changed_lines` / `anchor_unknown`，静态与 Agent 分别计数；只做度量不删 finding）、明确不改写 confidence/severity（无输出提升）；`analysis_context` 产出 `changed_ranges` 并经 state 传入 Validator；`reporter` 对 `static_unverified` 增补显式 note。与 `PROJECT_DESIGN §9.6` / `AGENTS §8` 的**差距仍在**：无规则引擎参与、无“重读代码判真实性”的语义结论 —— 已记录为未验证/未实现，不声称完整语义验证
- [x] 评测基础：仓库级 `test-cases/`（8 个样例：Java/Python × BUG/SECURITY/PERFORMANCE/QUALITY + `README.md` 格式与口径）+ `app/evaluation/{models,loader,metrics}.py`；设计并实现 TP/FP/FN、Precision、Recall、误报占比（FP/(TP+FP)）、rule match 单独统计与 `rule_match_rate`；匹配口径固定（类别+路径相等+行区间相交；规则不参与匹配）；**未设任何质量阈值、未运行 LLM**。测试 `test_eval_metrics.py`（25 项）
- [x] 生产切换守卫强化：OpenAPI 契约断言（`/api/reviews` 响应 `ReviewTaskResult`、请求 `ReviewTaskRequest`）；运行期拦截测试（`AnalysisWorkflow` 构造/运行、`PlannerAgent.plan`、`FindingAgent.analyze`、`AnalysisContextStage.prepare` 均被 monkeypatch 为抛错）下真实请求仍 200 且 `ReviewService.review` 恰好 1 次（无重复 LLM、无分析链路）
- [x] 静态/预算证据：真实 `SubprocessExecutor` + 不存在的可执行名 → `UNAVAILABLE`（不 spawn、零发现、degraded=true，`test_static_analysis_service.py`）；真实 ReviewService 静态超时后续行为锁定（LLM 继续、静态证据不注入）；执行层常量锁定（kill grace 1s + 2×reader join 5s = 单工具最坏 11s 拖尾，`test_documented_budget_bound`）。**预算余量分析（记录）**：`REVIEW_TOTAL_BUDGET=100 < AI_SERVICE_TIMEOUT=120` 为启动校验；静态工具串行 + 阶段份额（≤剩余 50%）+ 单工具超时上限 60s；但超时拖尾最坏每工具 +11s（2 工具 +22s），理论最坏墙钟可略超 120s → worker 先放弃（孤儿工作/重复重试）；默认配置下为**理论最坏、未实测**
- [x] Java 静态工具（PMD/Checkstyle）：**本阶段未接入**（避免扩大重构）；最小方案记录：settings 增加 pmd_home / checkstyle jar+config（默认空=not_configured），`StaticAnalysisService` 在存在 .java 目标时构造对应适配器并参与同一阶段份额，未配置一律 `not_configured` 不伪造；真实联调沿用 `CODESENTINEL_STATIC_TOOLS_LIVE=1` 扩展 live 用例；风险=部署需提供 java/pmd/checkstyle 发行包与可信规则集
- [x] 全量测试（2026-10-11 本次执行；范围：agent/ 全部 Python 用例）：**2674 passed / 8 skipped / 1 warning**（8.7 基线为 2593 passed / 2 skipped；本轮 +81 passed、+6 skipped，其中 2 项 DeepSeek live 从“默认真实执行”改为显式跳过）；`git diff --check` 通过；后续提交为 `a22505f` 并推送

mock 与真实证据边界（不夸大）：

- **仅 mock/fixture**：8.6/8.7 分析链路全部用例、映射与状态语义（假服务/假 Worker 客户端）、HTTP（TestClient + 依赖覆盖）、评测指标（纯函数）、预算分配（纯函数 + 固定时钟日志）
- **真实但本地无外网**：真实子进程层（仅 `sys.executable`，既有 `test_analyzer_execution.py`）、真实文件系统（workspace/path_guard）、真实执行器“缺工具”用例（不 spawn）
- **真实环境不可验证（本阶段未做）**：ruff/bandit/semgrep/PMD/Checkstyle 真实运行与耗时（工具未安装；live 用例已就绪待开关）、真实 DeepSeek 多 Agent 调用、生产到 Java/MySQL 的新链路 E2E（历史 E2E 仅覆盖旧链路）

未解决风险 / 生产切换阻塞项（本阶段处理后剩余）：

- P0：契约映射已实现且有测试，但**切换本身未做**（按要求）；切换仍需：用同一映射接入路由的替换式改造 + Java/Worker 侧对新 `report` 键的确认（worker 目前不读 report，仅 schema 校验）+ 评测集实测数据
- P0：Validator 语义闸门差距（§9.6/§8）：规则引擎未参与、真实性判定未实现；当前仅结构 + 锚定度量
- P1：状态语义决策——静态降级是否应影响 `ReviewTaskResult.status`（现不影响）；not_configured 上下文在生产=非降级、在分析链路=降级，两套语义待统一
- P1：预算余量最坏情况（静态超时拖尾 11s/工具；默认 100/120 理论最坏可超 120s）——需用户决策（收紧校验 / 执行层硬截止 / 接受重试）
- P1：真实工具与真实 LLM 联调未执行；分析链路覆盖率/准确率数据为空（评测集仅样例，未跑真实输出）
- P2：Java 静态工具未接入（方案已记录）；PMD/Checkstyle 生产价值需环境支持

当前状态：

```text
Phase 8：LangGraph Multi-Agent 🟡 进行中（8.1~8.8 完成；8.8 后续提交为 `a22505f` 并推送；生产路径未切换）
```

下一步：

```text
Phase 8 后续：真实工具联调（opt-in 开关已就绪）→ 评测集回放/实测 → 状态语义与预算策略决策 → 契约映射接入路由的替换式改造（需单独批准）
```

### 2026-10-11 (10)

Phase 8.9（状态语义与执行预算治理）实施完成（**已提交 `a22505f`/`cedca1c` 并推送（PR #6 已更新，18 commits，head `cedca1c`）**；未切换生产路由）。

已实现（用户已确认决策 A~E）：

- [x] 决策 A（映射不完整降级）：`app/agents/reporter.py` 新增 `resolve_mapping_status` —— 映射不完整且原状态 COMPLETED → DEGRADED；DEGRADED/FAILED 保持不变（绝不上调）；`report["degraded"]` 同步为 True；保留 `mapping_complete` / `mapping_issues` / `static_findings` / 完整 `analysis` 与 summary 明示；Worker 语义不变（仅异常/HTTP 错误进入失败重试）
- [x] 决策 B（静态执行降级）：`review_service.review` 最终状态改为 `context_degraded or static_degraded`，summary 增补 "static analysis degraded"；TIMEOUT/ERROR/UNAVAILABLE/部分失败 → 整体 DEGRADED，同时保留各工具 `status_counts`、`failed_tools` 与已有 findings（findings 继续注入 Prompt）
- [x] 决策 C（Semgrep 未配置不单独降级）：`StaticAnalysisOutcome.degraded` 收窄为“实际执行失败（failed_tools）或预算耗尽（budget_exhausted / 调度器跳过工具）”；`not_configured_tools`（缺可信配置、显式禁用可执行名）仅记录、不降级；已启用工具的真实失败（UNAVAILABLE/TIMEOUT/ERROR/PARSE_ERROR）仍降级
- [x] 决策 D（配置关闭显式形状）：新增 `DisabledStaticAnalysisService`（零结果、`notes=["disabled"]`、不降级）；router 在 `STATIC_ANALYSIS_ENABLED=false` 时注入 → 报告得到稳定 `static_analysis={available:false, degraded:false, reason:"disabled", ...零计数}`；`ReviewService` 直接构造且未注入服务时保持旧形状（无该键），不破坏既有调用方
- [x] 决策 E（完成/失败语义）：DEGRADED 仍为正常返回/完成；状态语义测试新增“映射不完整 → DEGRADED → worker `mark_completed`、不 `report_failure`”
- [x] 统一 deadline 与清理预留：`execution.py` 新增派生常量 `PROCESS_CLEANUP_RESERVE_SECONDS = 1s grace + 2×5s reader join = 11s`（推导，非实测）；`static_analysis_service.analyze` 以 `deadline_budget = remaining − reserve` 约束阶段，remaining ≤ reserve 时不启动任何工具并记 `budget_exhausted`；`stage_budget = min(剩余×50%, deadline_budget)`；新增 `DeadlineCappedExecutor`（执行时复核 `remaining−reserve` 并封顶单次等待；预留耗尽时返回显式 TIMEOUT 且不启动命令）
- [x] 配置校验：`settings` 在既有 `budget < timeout` 之上增加 `budget + 11 < AI_SERVICE_TIMEOUT`（默认 111<120 ✓；109/120 拒绝、108/120 通过）；未新增配置项；所有阶段继续共享同一单调 deadline，无重置
- [x] 定向测试（本次实际运行，全部离线：mock / 固定时钟 / TestClient / 本地可信 `sys.executable` 子进程）：15 个文件 → **309 passed / 0 failed**；覆盖映射状态 6 项、worker 不重试、静态 OK 零发现→COMPLETED、TIMEOUT/UNAVAILABLE/部分失败→DEGRADED 且保留 findings、Semgrep not_configured→COMPLETED、disabled 形状、固定时钟 reserve 边界（≤、=、>）、DeadlineCappedExecutor 封顶/耗尽不启动/参数校验、settings 边界、HTTP 200/422/500 表、生产守卫
- [x] `git diff --check` 通过；已提交 `a22505f`/`cedca1c` 并推送（PR #6 已更新）

已知限制 / 未验证：

- `AI_SERVICE_TIMEOUT − REVIEW_TOTAL_BUDGET = 20s` 仅为**配置差额**，未实测序列化/网络/worker 开销；`DeadlineCappedExecutor` 使子进程等待不超过 `deadline−reserve`，但 `asyncio.to_thread` 无线程级取消——超时后的进程终止与流清理由执行器在预留内完成（推导上界，未用真实工具实测）
- 11s 清理预留为常量推导（grace + 2×join），非墙钟实测；真实静态工具与真实 DeepSeek 均未运行（live 开关默认关闭，未改动）
- 分析链路（非生产）沿用同一 RequestBudget，其静态降级语义已同步收窄但未新增其测试范围

当前状态：

```text
Phase 8：LangGraph Multi-Agent 🟡 进行中（8.1~8.9 完成并已提交推送（`a22505f`/`cedca1c`）；生产路径未切换）
```

下一步：

```text
Phase 8 后续：提交前复核（需用户批准）→ 真实工具/LLM 联调（opt-in 已就绪）→ 评测集回放 → 契约映射接入路由的替换式改造（需单独批准）
```

### 2026-10-11 (11)

Phase 8.9 最终验证（commit `7838562`，已推送；PR #6 head 已更新）。

- [x] 默认全量测试（离线安全：live DeepSeek / 静态工具全部 opt-in 跳过，出站网络默认阻断）：`PYTHONDONTWRITEBYTECODE=1 python -m pytest -q -p no:cacheprovider`（agent/ 全量）→ **2698 passed / 8 skipped / 1 warning**（8.8 阶段基线 2674 passed / 8 skipped）；跳过明细 = 2 symlink（环境）+ 2 DeepSeek live（开关关）+ 4 静态工具 live（开关关/工具不在 PATH）
- [x] `7838562`（`test: verify deadline-capped subprocess execution`：T1 真实子进程测试 + 常量注释 + 文档状态同步）推送成功，远端分支 HEAD 与本地一致
- [x] PR #6 状态：OPEN / MERGEABLE / `mergeStateStatus=CLEAN`，head `7838562`，19 commits，base `main`；**仓库未配置 CI**（无 `.github/workflows`，`gh pr checks` 无检查项）；暂无审查意见
- [x] 未验证项不变（不夸大）：真实静态工具与真实 DeepSeek 未运行；11s/12s 病态边界、Windows 孤儿进程、"20s 仅为配置差额"均为已记录、未实测项

当前状态：

```text
Phase 8：LangGraph Multi-Agent 🟡 进行中（8.1~8.9 完成并已提交推送（HEAD `7838562`）；最终全量 2698 passed / 8 skipped；生产路径未切换）
```

下一步（需用户决策）：

```text
PR #6 评审 / 合并（需明确授权）→ Phase 9 按 AGENTS §30.1 从 main 创建新分支；或（单独授权后）运行评测回放（真实 LLM 调用，产生费用）取得 Precision / Recall
```

### 2026-10-10

Phase 7.1（统一静态分析数据结构）完成，待验收。

已完成：

- [x] 新增 `agent/app/schemas/static_analysis.py`：`StaticAnalysisTool` / `StaticAnalysisStatus` / `StaticAnalysisErrorCode` / `StaticAnalysisFinding` / `StaticAnalysisResult`
- [x] `category` / `severity` 复用 `app.schemas.review` 枚举；Finding 不含 confidence
- [x] 约束：非空且非空白的 `rule_id` / `message`；`start_line` ≥ 1；`end_line` ≥ `start_line`；仓库相对路径校验（绝对 / 盘符 / UNC / `..` 穿越 / 首尾空白全部拒绝）
- [x] Result 状态契约：OK ↔ 无 error_code（允许空 findings）；非 OK → 必须 error_code 且 findings 为空；非零退出码与失败状态解耦；错误码为有限安全枚举
- [x] 新增 `agent/tests/test_static_analysis_schemas.py` 126 项（合成数据，无网络 / 无外部工具）
- [x] Python 全量 1178/1178（基线 1052 + 126）；`git diff --check` 通过
- [x] 分支：`feature/phase7-static-analysis`（从 main 工作区创建，保留 `docs/DEVELOPMENT_STATUS.md` 原有未提交修改）

当前状态：

```text
Phase 7：Static Analysis 🟡 进行中（7.1 已完成，待验收）
```

下一步：

```text
Phase 7.2：工具执行框架（待验收后启动）
```

---

### 2026-10-10 (2)

Phase 7.2（工具执行框架）完成，待验收。

已完成：

- [x] 新增 `agent/app/analyzers/`：`execution.py`（`ExecutionStatus` / `CommandExecutionRequest` / `CommandExecutionResult` / `Executor` 协议 / `SubprocessExecutor`）、`json_output.py`（`JsonStatus` / `JsonParseResult` / `parse_json_output`）、`tool_runner.py`（`ToolRunner`）
- [x] 命令安全：仅参数列表、`shell=False`、拒绝字符串命令与 NUL 参数；可执行文件与 cwd 在启动前校验；不拼接任何 PR 内容
- [x] 失败语义：缺失工具 `UNAVAILABLE/TOOL_NOT_FOUND`；cwd 无效或启动失败 `ERROR/SPAWN_FAILED`；超时（杀进程 / POSIX 进程组）`TIMEOUT/TIMEOUT`；意外异常 `ERROR/UNKNOWN`；非零退出码保持 `COMPLETED`
- [x] 输出限制：每流默认 1 MiB、上限 16 MiB、超时上限 600s；daemon 线程并行排空、超额丢弃、显式截断标记；内存有界
- [x] JSON 边界：区分 VALID / EMPTY / INVALID，文本绝不自动成为 JSON；错误仅暴露安全枚举，不泄漏输出 / 异常文本
- [x] 新增测试 133 项（3 文件）；Python 全量 1311/1311（基线 1178 + 133）；`git diff --check` 通过
- [x] 分支 `feature/phase7-static-analysis`；保留 `docs/DEVELOPMENT_STATUS.md` 既有未提交修改；未安装工具、未改依赖 / 构建 / 既有 Schema 语义

当前状态：

```text
Phase 7：Static Analysis 🟡 进行中（7.1、7.2 已完成，7.2 待验收）
```

下一步：

```text
Phase 7.3：具体工具适配器（待验收后启动）
```

---

### 2026-10-10 (3)

Phase 7.3（Ruff 适配器）完成，待验收。

已完成：

- [x] 新增 `agent/app/analyzers/ruff_adapter.py`：命令 `ruff check --output-format json --isolated --no-cache <files...>`（参数列表，经 `ToolRunner` 执行）
- [x] 状态与解析策略：UNAVAILABLE / TIMEOUT / ERROR 透传；`COMPLETED` 且退出码 0/1 才解析 JSON（非零 ≠ 失败）；其他退出码 `PROCESS_FAILED`；截断 / 空 / 非法 JSON / 结构不符 → `PARSE_ERROR`，不输出部分 findings
- [x] 诊断映射：rule_id / message / 1-based 行号；file_path 归一为仓库相对正斜杠且必须在请求目标内；类别（前缀表 + `F811`/`F821`/`F822`/`F823` 覆盖）与严重度（SECURITY HIGH / BUG MEDIUM / PERFORMANCE LOW / QUALITY INFO）复用既有枚举
- [x] 路径与输入安全：仅显式目标、仓库内校验；拒绝绝对 / 盘符 / 穿越 / 非 `.py(.pyi)` / 不存在 / 字符串 targets；不扫描仓库、不拼接 PR 内容、不执行 PR 脚本
- [x] 错误只暴露 `StaticAnalysisErrorCode`；日志不含 stdout / stderr / 诊断消息 / 源码
- [x] 新增测试 126 项（fake executor + 合成 JSON，不依赖真实 Ruff）；Python 全量 1437/1437（基线 1311 + 126）；`git diff --check` 通过
- [x] 未安装 Ruff、未改依赖 / 构建 / 7.1 Schema / 7.2 框架；保留 `docs/DEVELOPMENT_STATUS.md` 既有未提交修改

当前状态：

```text
Phase 7：Static Analysis 🟡 进行中（7.1、7.2、7.3 已完成，7.3 待验收）
```

下一步：

```text
Phase 7.4：Bandit 适配器（待验收后启动）
```

---

### 2026-10-10 (4)

Phase 7.4（Bandit 适配器）完成，待验收。

已完成：

- [x] 新增 `agent/app/analyzers/bandit_adapter.py`：命令 `bandit -f json <files...>`（参数列表，经 `ToolRunner` 执行；无 `-r` / `--exit-zero`）
- [x] 状态与解析策略：UNAVAILABLE / TIMEOUT / ERROR 透传；退出码 0/1 才解析 JSON（非零 ≠ 失败）；其他退出码 `PROCESS_FAILED`；截断 / 空 / 非法 JSON / 结构不符 → `PARSE_ERROR`；`errors` 非空 → `PROCESS_FAILED`；不输出部分 findings
- [x] 诊断映射：test_id / issue_text / line_number / line_range（end = max，缺省为 start）；file_path 仓库相对正斜杠且在请求目标内；category 恒为 SECURITY；issue_severity 1:1 映射；issue_confidence 仅校验不入 Schema
- [x] 路径与输入安全复用 Ruff 适配器守卫；不扫描仓库、不读仓库配置、不拼接 PR 内容；错误只暴露 `StaticAnalysisErrorCode`
- [x] 新增测试 133 项（fake executor + 合成 JSON，不依赖真实 Bandit）；Python 全量 1570/1570（基线 1437 + 133）；`git diff --check` 通过
- [x] 未安装 Bandit、未改依赖 / 构建 / 7.1 Schema / 7.2 框架 / RuffAdapter；保留 `docs/DEVELOPMENT_STATUS.md` 既有未提交修改

当前状态：

```text
Phase 7：Static Analysis 🟡 进行中（7.1、7.2、7.3、7.4 已完成，7.4 待验收）
```

下一步：

```text
Phase 7.5：Semgrep 适配器（待验收后启动）
```

---

### 2026-10-10 (5)

Phase 7.5（Semgrep 适配器）完成，待验收。

已完成：

- [x] 新增 `agent/app/analyzers/semgrep_adapter.py`：命令 `semgrep scan --json --metrics=off --disable-version-check --no-git-ignore --config=<trusted> <files...>`（参数列表，经 `ToolRunner` 执行）
- [x] 可信配置：`config_path` 必填、必须存在且为文件、不得位于被审仓库内；不使用 `--config auto` / 注册表 / URL / 仓库配置；`--metrics=off` 与 `--disable-version-check` 避免隐式联网
- [x] 状态与解析：退出码 0/1 才解析 JSON（2/3/5/7 等 → `PROCESS_FAILED`）；截断 / 空 / 非法 JSON / 结构不符 → `PARSE_ERROR`；`errors` 非空或 `paths.scanned` 未覆盖全部目标 → `PROCESS_FAILED`；不输出部分 findings
- [x] 诊断映射：check_id / extra.message / start.line / end.line（缺省为 start）；file_path 仓库相对正斜杠且属于请求目标；severity ERROR/WARNING/INFO → HIGH/MEDIUM/LOW；category 优先 metadata 后 check_id 段回退，默认 QUALITY
- [x] 自带路径守卫（不新增跨模块私有依赖）；多语言目标（无后缀限制）；错误只暴露 `StaticAnalysisErrorCode`；日志不含输出 / 源码
- [x] 新增测试 159 项（fake executor + 合成 JSON，不依赖真实 Semgrep）；Python 全量 1729/1729（基线 1570 + 159）；`git diff --check` 通过
- [x] 未安装 Semgrep、未改依赖 / 构建 / 7.1 Schema / 7.2 框架 / RuffAdapter / BanditAdapter；保留 `docs/DEVELOPMENT_STATUS.md` 既有未提交修改

当前状态：

```text
Phase 7：Static Analysis 🟡 进行中（7.1~7.5 已完成，7.5 待验收）
```

下一步：

```text
Phase 7.5：Semgrep 适配器（待验收后启动）
```

---

### 2026-10-10 (6)

Phase 7.5.1（适配器公共路径校验重构）完成，待验收。

已完成：

- [x] 新增 `agent/app/analyzers/path_guard.py`：`validate_repo_dir` / `validate_targets`（后缀策略可选）/ `normalize_output_path` / `map_output_path`（`fold_case` 可选）/ `is_within`
- [x] Ruff / Bandit / Semgrep 三个适配器统一调用公共模块；Bandit 不再导入 RuffAdapter 私有路径函数
- [x] 行为保持：后缀策略、绝对 / 盘符 / UNC / 穿越 / 空路径 / 仓库外拒绝、正斜杠归一、重复去重、Windows 大小写策略全部不变；符号链接 / junction 逃逸基于 realpath + commonpath 拒绝（非字符串前缀）
- [x] 新增测试 76 项（`test_analyzer_path_guard.py`；目录级链接逃逸在本机经 junction 实际执行，文件级符号链接无权限 skip 2 项）
- [x] 三适配器既有测试 418/418；Python 全量 1805 passed / 2 skipped；`git diff --check` 通过
- [x] 未改公共 API / 状态与规则映射 / Schema / ToolRunner / 依赖；保留 `docs/DEVELOPMENT_STATUS.md` 既有未提交修改

当前状态：

```text
Phase 7：Static Analysis 🟡 进行中（7.1~7.5.1 已完成，7.5.1 待验收）
```

下一步：

```text
Phase 7.6：PMD 适配器（待验收后启动）
```

---

### 2026-10-10 (7)

Phase 7.6（PMD 适配器）完成，待验收。

已完成：

- [x] 新增 `agent/app/analyzers/pmd_adapter.py`：命令 `pmd check --no-cache --no-progress --format=json --rulesets=<ref>... --dir=<file>...`（参数列表，经 `ToolRunner` 执行；选项值全部 `=` 挂接）
- [x] 规则集可信边界：构造函数必填；classpath 引用（`category/`、`rulesets/`）或仓库外已存在文件；拒绝 URL；不联网、不下载
- [x] 状态与退出码：0（无问题）/ 4（发现问题）才解析 JSON；1 / 2 / 5 → `PROCESS_FAILED`；`processingErrors` / `configurationErrors` 非空 → `PROCESS_FAILED`；截断 / 空 / 非法 JSON / 结构不符 → `PARSE_ERROR`；不输出部分 findings
- [x] 字段映射：rule / description / beginline / endline（缺省 = beginline）；priority 1-5 → HIGH / MEDIUM / MEDIUM / LOW / INFO；ruleset → 类别（未知默认 QUALITY）；file_path 仓库相对且在请求目标内
- [x] 目标仅限 `.java`；错误只暴露 `StaticAnalysisErrorCode`；日志不含输出 / 源码
- [x] 新增测试 169 项（fake executor + 合成 JSON，不依赖真实 PMD）；Ruff / Bandit / Semgrep / PathGuard 回归 494 passed；Python 全量 1974 passed / 2 skipped；`git diff --check` 通过
- [x] 未安装 PMD、未改依赖 / 构建 / Schema / 框架 / 既有适配器；保留 `docs/DEVELOPMENT_STATUS.md` 既有未提交修改

当前状态：

```text
Phase 7：Static Analysis 🟡 进行中（7.1~7.6 已完成，7.6 待验收）
```

下一步：

```text
Phase 7.7：Checkstyle 适配器（待验收后启动）
```

---

### 2026-10-10 (8)

Phase 7.6.1（PMD 启动方式安全补丁）完成，待验收。

已完成：

- [x] 基于本地 PMD 7.28.0 发行包只读核对：入口类 `net.sourceforge.pmd.cli.PmdCli`（`pmd.bat` 实读 + `jar tf` 确认）、classpath `conf;lib/*`、直连 `--version` / `check --help` 实测通过
- [x] `pmd_adapter.py` 改为 `java -cp <pmd_home>/conf<pathsep><pmd_home>/lib/* net.sourceforge.pmd.cli.PmdCli check ...`（参数列表、无 shell、`os.pathsep`）
- [x] 新增 pmd_home（目录 / conf / lib / 至少 1 jar）与 Java 启动器解析校验（拒绝解析后的 `.bat` / `.cmd`，防 PATH 同名批处理绕过）
- [x] 行为保持：退出码、JSON 解析、错误映射、超时、输出限流、`path_guard`、finding 映射不变
- [x] 测试净增 35 项（共 204）：命令构造、空格 pmd_home、启动器校验、敌意文件名逐字传递、真实 `SubprocessExecutor` 不经 shell
- [x] 回归：适配器 698 passed / 2 skipped；Python 全量 2009 passed / 2 skipped；`git diff --check` 通过
- [x] 真实 PMD 文件扫描联调未执行；未改其他文件 / 依赖 / Schema；保留既有未提交修改

当前状态：

```text
Phase 7：Static Analysis 🟡 进行中（7.1~7.6.1 已完成，7.6.1 待验收）
```

下一步：

```text
真实 PMD 7.28.0 文件扫描联调（待确认）→ Phase 7.7 Checkstyle
```

---

### 2026-10-10 (9)

Phase 7.6.2（PMD 7.28.0 真实联调）完成，待验收。

已完成：

- [x] 真实联调（全部经 `PMDAdapter` + 真实 `SubprocessExecutor`；夹具仅在 `%TEMP%\pmd-it-7.6.2`，项目零改动）：
  - A 干净文件 exit_code=0 / findings=0 / files=[]
  - B 未使用 import exit_code=4 / findings=1（UnnecessaryImport，line 3，LOW / QUALITY）
  - C1 缺失外部规则集文件 → 构造即 `ValueError`；C2 内建不存在引用与 C3 无效外部 ruleset → PMD exit_code=1 → `ERROR` + `PROCESS_FAILED`，findings=0
  - D 含空格 PMD_HOME（`conf` + `lib` 复制到 `...\pmd home\`）真实扫描通过（干净 0 / 违规 1 finding）
  - E 六个特殊文件名（`&`、空格、`!`、`^`、括号、`%`）全部被扫描，findings=6，`file_path` 逐字一致
- [x] 实测退出码：0 = 无违规 / 4 = 有违规 / 1 = 配置异常，与适配器映射一致
- [x] 回归：PMD 204 passed；agent 全量 2009 passed / 2 skipped；`git diff --check` exit 0
- [x] 无代码改动、无 Git 操作；既有工作区（`M docs/DEVELOPMENT_STATUS.md` + 未跟踪文件）未被覆盖或清理

当前状态：

```text
Phase 7：Static Analysis 🟡 进行中（7.1~7.6.2 已完成，7.6.2 待验收）
```

下一步：

```text
Phase 7.7：Checkstyle 适配器（待验收后启动）
```

---

### 2026-10-10 (10)

Phase 7.7.1（Checkstyle 适配器）完成，待验收。

已完成：

- [x] 依据官方 CLI 文档（14.3.0）确认：Checkstyle 无 JSON 输出（xml / sarif / plain），选用 `-f xml` + 标准库 XML 解析；报告后附 `Checkstyle ends with N errors.`，做文档提取容错
- [x] 新增 `agent/app/analyzers/checkstyle_adapter.py`：`java -jar <all.jar> -c <config> -f xml <files...>`（无 shell、java 直连、拒绝 `.bat` / `.cmd` 启动器）
- [x] 配置 / jar 校验；picocli 的 `-` / `@` 前缀目标拒绝；复用 `path_guard` / `ToolRunner` / PMD 启动器解析 / Ruff `_OutputError`，未改既有适配器
- [x] 映射：`source`→`rule_id`、`line`→`start=end`、`error/warning/info`→HIGH/MEDIUM/LOW、`checks.coding`→BUG 其余 QUALITY；完整 XML→OK（记录退出码）、无报告 + 非零退出→PROCESS_FAILED、无报告 + 零退出→PARSE_ERROR
- [x] 新增测试 161 项；适配器回归 859 passed / 2 skipped；Python 全量 2170 passed / 2 skipped；`git diff --check` 通过
- [x] 真实 Checkstyle 联调未执行（本机无发行包）；无其他代码 / 依赖变更；保留既有未提交修改

当前状态：

```text
Phase 7：Static Analysis 🟡 进行中（7.1~7.7.1 已完成，7.7.1 待验收）
```

下一步：

```text
真实 Checkstyle 联调（需发行包）→ Phase 7 收尾评估
```

---

### 2026-10-10 (11)

Phase 7.7.2（Checkstyle 14.3.0 真实联调）记录补入 + Phase 7 收尾审查完成。

已完成：

- [x] 7.7.2 真实联调：A 干净（exit 0 / 0 findings）、B 违规（exit 1 / `UnusedImportsCheck` 字段映射正确）、C 无效配置（构造 `ValueError` / 运行期 exit 0xFFFFFFFE → `PROCESS_FAILED`）、D 含空格 JAR、E 六个特殊文件名逐字映射；内建 google / sun 四种引用形式全部可用
- [x] 实测修正：stdout 为纯 XML、`Checkstyle ends with N errors.` 在 stderr（本地化、不参与 findings）；退出码只计 error 级违例（warning 不计），异常退出 -2；报告输出绝对路径由适配器正确折叠
- [x] 修正 `checkstyle_adapter.py` docstring（summary 位置 + 退出码实测语义；纯文档、零行为变更，161 项适配器测试回归通过）
- [x] 本轮回归（实际运行）：Checkstyle 161 passed；Python 全量 2170 passed / 2 skipped；`git diff --check` 通过
- [x] 未跟踪文件与既有未提交修改全部保留；无 Git 变更操作
- [x] 已知边界：Ruff / Bandit / Semgrep 未做真实工具联调（环境未安装）；§10 清单 `Java analyzer adapter` / `Python analyzer adapter` 两项语义待确认

当前状态：

```text
Phase 7：Static Analysis 🟡 进行中（7.1~7.7.2 已完成；真实联调通过，待最终验收）
```

下一步：

```text
Phase 7 最终验收 → Phase 8（验收通过后）
```

---

### 2026-10-10 (12)

Phase 7（Static Analysis）正式验收通过（用户决定）。

已完成：

- [x] 状态同步：Phase 7 标记为正式验收通过；仅做状态记录，未开发新功能、未改分析器行为、未进入 Phase 8
- [x] 验收数据记录（保留真实数据与未验证项）：全量测试 2170 passed / 2 skipped / 1 warning；PMD 7.28.0 与 Checkstyle 14.3.0 真实联调通过；Ruff / Bandit / Semgrep 真实联调待完成
- [x] §10 清单 `Java analyzer adapter` / `Python analyzer adapter` 两项语义待确认记录保留，未擅自修改其含义
- [x] 未跟踪文件与既有未提交修改全部保留；无 Git 变更操作

当前状态：

```text
Phase 7：Static Analysis ✅ 已完成（正式验收通过）
```

下一步：

```text
Phase 8：LangGraph Multi-Agent（待启动）
```

---

### 2026-10-10 (13)

Phase 7 成果提交并创建 PR（待审查合并，未合并 main）。

已完成：

- [x] commit `584a90e`：`feat(static-analysis): finalize phase 7 analyzers`（22 个文件：Schema 1 + 执行框架 / 适配器 10 + 测试 10 + DEVELOPMENT_STATUS.md；+11187 / −36）
- [x] 推送分支 `feature/phase7-static-analysis`（新建远程分支，未强制推送）
- [x] PR #5 已创建：https://github.com/zhangyu1108l/CodeSentinel/pull/5（base `main`，等待审查合并）
- [x] 提交前验证（实际运行）：Python 全量 2170 passed / 2 skipped / 1 warning；`git diff --cached --check` / `git diff --check` 通过；暂存清单经复核无无关文件 / 密钥 / 临时夹具
- [x] Phase 7 未完成项保留：Ruff / Bandit / Semgrep 真实工具联调；§10 两项清单语义确认

当前状态：

```text
Phase 7：Static Analysis ✅ 已完成（正式验收通过；PR #5 待审查合并）
```

下一步：

```text
PR #5 审查与合并 → Phase 8（待启动）
```

---

### 2026-09-25

项目正式初始化。

已完成：

- [x] 确定项目名称：CodeSentinel
- [x] 确定 GitHub PR 自动审查
- [x] 确定 Java + Python
- [x] 确定 Bug / Security / Performance / Quality 四大检测方向
- [x] 确定 Spring Boot 3 + Python + LangChain + LangGraph
- [x] 确定 DeepSeek API
- [x] 确定 GitHub App + Webhook
- [x] 确定 MySQL + Redis
- [x] 确定 MVP 暂不使用 RAG / Milvus
- [x] 确定 GitHub PR Summary + Inline Comments
- [x] 确定 MVP 不执行用户 PR 代码
- [x] 创建项目级 `AGENTS.md`
- [x] 创建项目设计文档

当前状态：

```text
Phase 0：项目初始化
```

下一步：

```text
Phase 3：GitHub API
```

---

### 2026-09-27

Phase 2 最终验收：真实 GitHub Webhook 联调成功。

已完成：

- [x] 将 `feature/add-webhook-verification` 合并到 `webhook-test` 分支
- [x] 配置 Smee 代理（`https://smee.io/...` 转发到 `localhost:8080`）
- [x] 解决 Spring Boot 读取 `.env` 问题（`mvn spring-boot:run` 不自动加载 `.env`，需在启动前手动设置环境变量）
- [x] 修复 Webhook Secret 签名验证失败（Secret 值不一致导致 HMAC 不匹配）
- [x] 真实 Webhook 联调验证通过：
  - GitHub PR #1 `synchronize` 事件成功到达
  - Smee 转发 `POST /api/github/webhook` 返回 200
  - Spring Boot 日志输出：`Received pull_request event: action=synchronize, repo=zhangyu1108l/CodeSentinel, pr=1, sender=zhangyu1108l`
- [x] 全部 21 个测试通过（1 context + 9 controller + 11 verifier）

当前状态：

```text
Phase 2：GitHub App + Webhook ✅ 完成
```

已知问题：

- `.env` 不会被 `mvn spring-boot:run` 自动加载，后续可考虑引入 dotenv 依赖
- Webhook 幂等设计待 Phase 4 与 Task 系统一起实现

下一步：

```text
Phase 3：GitHub API

---

### 2026-09-25 (2)

Spring Boot 基础工程初始化。

已完成：

- [x] 创建 `.gitignore`（Java / Maven / Python / IntelliJ / VS Code / Windows / Docker / Secrets）
- [x] 创建 `backend/spring-service/` Maven 项目结构
- [x] Spring Boot 3.4.4 + Java 21
- [x] `spring-boot-starter-web`
- [x] `spring-boot-starter-actuator`（暴露 health, info 端点）
- [x] `pom.xml` 配置
- [x] `application.yml` 配置（应用名、端口、Actuator）
- [x] `CodeSentinelApplication.java` 启动类
- [x] `HealthController.java`（`GET /api/health` 返回服务状态）
- [x] `CodeSentinelApplicationTests.java`（Spring Context 启动测试）
- [x] Maven 编译通过
- [x] 测试通过（1/1, 0 failures）

当前状态：

```text
Phase 1：基础工程 🟡 进行中
Spring Boot ✅ / Python ⬜ / Docker Compose ⬜
```

下一步：

```text
Phase 3：GitHub API
```

### 2026-09-27 (Merge)

Phase 2 最终合并：PR #1 已合并到 `main`。

已完成：

- [x] PR #1 (`webhook-test` → `main`) 通过 GitHub CLI 合并
- [x] 合并无冲突，merge commit: `494ac5c`
- [x] `main` 分支已包含全部 Phase 2 Webhook 代码
- [x] `main` 分支运行 Maven 测试：21/21 通过，BUILD SUCCESS
- [x] 保留 `webhook-test` 和 `feature/add-webhook-verification` 分支供追溯
- [x] 更新 `DEVELOPMENT_STATUS.md` 至最终状态

当前状态：

```text
Phase 2：GitHub App + Webhook ✅ 完成（已合并至 main）
```

下一步：

```text
Phase 3：GitHub API

---

### 2026-09-25 (3)

Python FastAPI 基础工程初始化。

已完成：

- [x] 创建 `agent/` 目录结构（`app/`, `app/config/`, `tests/`）
- [x] Python 3.13 + FastAPI
- [x] `requirements.txt`（fastapi, uvicorn, pydantic-settings, httpx, pytest）
- [x] `app/config/settings.py`（Pydantic Settings，读取 .env）
- [x] `app/main.py`（FastAPI 入口，lifespan 事件，日志）
- [x] `GET /health` 接口（返回 `{"status":"UP","service":"codesentinel-ai"}`）
- [x] `.env.example`（环境变量示例，不含真实密钥）
- [x] `tests/test_health.py`（TestClient 测试 /health）
- [x] 测试通过（1/1, 0 failures）

当前状态：

```text
Phase 1：基础工程 🟡 进行中
Spring Boot ✅ / Python ✅ / Docker Compose ⬜
```

下一步：

```text
Docker Compose（MySQL 8 + Redis）
```

---

### 2026-09-25 (4)

Phase 1 基础设施建设完成：

- [x] 创建根目录 `.env.example`（13 项配置：MySQL / Redis / Spring Boot / FastAPI / DeepSeek / GitHub App）
- [x] 创建 `.env`（本地开发使用，Sensitive 留空，Git 已忽略）
- [x] 创建 `docker-compose.yml`（MySQL 8.0 + Redis 7-Alpine，volume 持久化 + healthcheck + 独立网络）
- [x] 更新 `application.yml`（MySQL/Redis 数据源配置使用环境变量引用）
- [x] 创建占位目录 `knowledge/`、`frontend/`、`action/`（含 `.gitkeep`）
- [x] MySQL 8.0.46 启动正常，`codesentinel` 数据库已创建
- [x] Redis 7 启动正常，`PING → PONG`
- [x] Spring Boot 测试：1/1 通过
- [x] FastAPI 测试：1/1 通过

MySQL 端口：3307（Docker），Redis 端口：6379

当前状态：

```text
Phase 1：基础工程 ✅ 完成
Spring Boot ✅ / Python ✅ / Docker Compose ✅
```

Git commit：`056c1de`，已推送至 `origin/main`。

下一步：

```text
Phase 2：GitHub App + Webhook
```

---

### 2026-09-26

Phase 2 第一小步：Webhook 接收 + 签名验证 + PR 事件解析。

已完成：

- [x] 新增 `GithubAppProperties` (`cn.codesentinel.config`) — `@ConfigurationProperties(prefix = "github.app")` record 类
- [x] 新增 `WebhookSignatureVerifier` (`cn.codesentinel.webhook`) — HMAC-SHA256 签名验证，使用 `MessageDigest.isEqual()` 常量时间比较
- [x] 新增 `WebhookController` (`cn.codesentinel.webhook`) — `POST /api/github/webhook`
- [x] 在 `application.yml` 中添加 `github.app.*` 配置（通过环境变量注入）
- [x] 在 `CodeSentinelApplication` 添加 `@EnableConfigurationProperties(GithubAppProperties.class)`
- [x] `WebhookSignatureVerifierTest`（11 个测试）
  - 合法签名接受、非法签名拒绝、空/null 签名处理、错误前缀、空 hex 值、非法 hex、篡改 payload、空 payload、未配置 secret
- [x] `WebhookControllerTest`（9 个测试，`@WebMvcTest` + `@TestPropertySource`）
  - 缺失签名 → 401、非法签名 → 401、缺失事件头 → 400
  - push 事件 → 200（忽略）、opened/synchronize/reopened → 200（记录日志）
  - closed 动作 → 200（忽略）、非法 JSON body → 400
- [x] Maven 编译 + 全部 21 个测试通过

Webhook 请求处理流程：

```text
POST /api/github/webhook
    ↓
1. 检查 X-Hub-Signature-256 header（缺失 → 401）
    ↓
2. HMAC-SHA256 验证原始 body（失败 → 401），使用 MessageDigest.isEqual 常量时间比较
    ↓
3. 检查 X-GitHub-Event header（缺失 → 400）
    ↓
4. 仅处理 pull_request 事件（其他 → 200 忽略）
    ↓
5. 解析 JSON payload，提取 action
    ↓
6. 仅处理 opened / synchronize / reopened（其他 → 200 忽略）
    ↓
7. 记录日志（repo、PR number、sender、action）
    ↓
8. 返回 200
```

当前状态：

```text
Phase 2：GitHub App + Webhook ✅ 已完成
Webhook 接收 ✅ / 签名验证 ✅ / PR 事件解析 ✅ / GitHub App 创建 ✅ / 真实联调 ✅
```

---

### 2026-09-28

Phase 3（GitHub API）全部 6 个子阶段完成。

已完成：

- [x] Phase 3.1：GithubJwtService（RS256 JWT）+ GithubAuthService（Installation Token）+ GithubApiException + InstallationToken
- [x] Phase 3.2：GithubApiClient（共享 RestClient，baseUrl + Accept + defaultStatusHandler → GithubApiException）
- [x] Phase 3.3：GithubRepositoryClient + Repository record（GET /repos/{owner}/{repo}）
- [x] Phase 3.4：GithubPullRequestClient + PullRequest record（GET /repos/{owner}/{repo}/pulls/{number}）
- [x] Phase 3.5：GithubCommitClient + Commit record（GET /repos/{owner}/{repo}/commits/{sha}，含 files + patch）
- [x] Phase 3.6：GithubFileContentClient + FileContent record（GET .../contents/{path}?ref={sha}，Base64 解码）
- [x] 新增 19 个文件（13 main + 6 test），约 2500 行代码
- [x] 全量测试：104/104 通过，BUILD SUCCESS
- [x] Git commit：`b379eba` — feat(github): complete phase 3 github api integration

Phase 3 实现了完整的 GitHub API 数据获取链路：

```text
Webhook → PR → Commit (files + patches) → File Content → AI Review
```

当前状态：

```text
Phase 3：GitHub API ✅ 完成
```

当前包结构：

```text
cn.codesentinel/
├── config/
│   └── GithubAppProperties.java        (6 字段配置)
├── github/
│   ├── GithubJwtService.java           (JWT 生成)
│   ├── GithubAuthService.java          (Token 获取)
│   ├── GithubApiClient.java            (共享 RestClient)
│   ├── GithubApiException.java         (统一异常)
│   ├── InstallationToken.java          (token 生命周期)
│   ├── Repository.java                 (仓库信息)
│   ├── PullRequest.java                (PR 元数据)
│   ├── Commit.java                     (提交 + 文件变更 + patch)
│   ├── FileContent.java                (文件完整内容)
│   ├── GithubRepositoryClient.java     (仓库 API)
│   ├── GithubPullRequestClient.java    (PR API)
│   ├── GithubCommitClient.java         (提交 API)
│   └── GithubFileContentClient.java    (文件内容 API)
├── webhook/
│   ├── WebhookController.java
│   └── WebhookSignatureVerifier.java
└── controller/
    └── HealthController.java
```

下一步：

```text
Phase 4：Review Task + Redis
```

---

### 2026-09-29

Phase 4（Review Task + Redis）全部 6 个子阶段完成。

已完成：

- [x] Phase 4.1：ReviewTask Entity + TaskStatus 枚举
- [x] Phase 4.2：ReviewTaskRepository + ReviewTaskService
- [x] Phase 4.3：Webhook → ReviewTaskService.createTask（幂等接入）
- [x] Phase 4.4：Redis Producer（RPUSH，Spring Data Redis）
- [x] Phase 4.5：Python Worker（BLPOP consumer + TaskHandler）
- [x] Phase 4.6：Retry + Idempotency（owner+repo+prNumber+commitSha）
- [x] 34 个文件变更，约 2000 行代码
- [x] Java 测试：152/152，BUILD SUCCESS
- [x] Python 测试：25/25，全部通过
- [x] Git commit：`74dadba` — feat: complete phase 4 review task and redis worker

Phase 4 实现了完整的异步任务链路：

```text
GitHub Webhook
    ↓
WebhookController
    ↓
ReviewTaskService.createTask()  ← 幂等
    ↓
ReviewTask(PENDING) → MySQL
    ↓
ReviewTaskProducer → Redis RPUSH
    ↓
Python Worker BLPOP → TaskHandler
    ↓
Java 状态 API (running/complete/failure)
    ↓
成功 → COMPLETED / 失败 → retryCount<3 → PENDING → Redis 重入队
                              retryCount>=3 → FAILED
```

当前包结构：

```text
cn.codesentinel/
├── config/
│   ├── GithubAppProperties.java
│   └── ReviewTaskProperties.java         (新增)
├── controller/
│   ├── HealthController.java
│   └── ReviewTaskController.java         (新增)
├── github/
│   └── ... (Phase 3, 无变更)
├── task/                                 (新增)
│   ├── ReviewTask.java
│   ├── ReviewTaskMessage.java
│   ├── ReviewTaskProducer.java
│   ├── ReviewTaskRepository.java
│   ├── ReviewTaskService.java
│   ├── TaskFailureResponse.java
│   ├── TaskNotFoundException.java
│   └── TaskStatus.java
└── webhook/
    ├── WebhookController.java            (修改)
    └── WebhookSignatureVerifier.java

agent/app/
├── worker/                               (新增)
│   ├── consumer.py
│   ├── handler.py
│   ├── java_client.py
│   ├── models.py
│   └── __main__.py
└── config/
    └── settings.py                       (修改)
```

下一步：

```text
Phase 5：Python AI Service + DeepSeek
```

---

### 2026-10-06

Phase 5（Python AI Service + DeepSeek）完成，含 5.1 / 5.2 两个子阶段。

Phase 5.1（commit `d9fa710`）：

- [x] Review DTO：`agent/app/schemas/review.py`（ReviewTaskRequest / ReviewTaskResult / ReviewFinding + Category/Severity 枚举，confidence 0~1）
- [x] Mock ReviewService + `POST /api/reviews` HTTP 边界（`agent/app/api/review_router.py`）
- [x] Worker 接线：`handler._process` → `AiServiceClient` → FastAPI（repository = owner/repo，files=[]）
- [x] Python 测试 54/54

Phase 5.2：

- [x] `agent/app/llm/`：DeepSeekClient（httpx.AsyncClient 直连 OpenAI-compatible API）+ LLMService（JSON 解析 + Pydantic 校验）+ exceptions（LLMConfigError / LLMException / LLMResponseError）
- [x] 结构化输出：DeepSeek json_object → json.loads → `LlmReviewOutput`（仅 findings）→ ReviewFinding[]
- [x] 基础 Review Prompt：`agent/app/prompts/review.py`（system 明确 JSON schema 与枚举约束；user 携带 PR 元数据并声明无代码内容）
- [x] 全链路 async：DeepSeekClient / LLMService / ReviewService；Worker 保持同步（AiServiceClient timeout 参数化为 AI_SERVICE_TIMEOUT=120）
- [x] 新增配置：DEEPSEEK_BASE_URL / DEEPSEEK_TIMEOUT(60) / DEEPSEEK_TEMPERATURE(0.1) / AI_SERVICE_TIMEOUT(120)
- [x] 移除 Mock Finding 生成，ReviewService 组装真实 LLM findings
- [x] Python 79/79（含 2 个 live 测试）、Java 152/152
- [x] 真实 DeepSeek 联调：files=[] → findings=[]；全链路 MySQL COMPLETED

Phase 5 最终链路（已在真实环境验证）：

```text
Redis → Python Worker → FastAPI /api/reviews
→ ReviewService → LLMService → DeepSeekClient → DeepSeek API
→ JSON → LlmReviewOutput → ReviewFinding[]
→ ReviewTaskResult → Worker → Java mark_completed → MySQL COMPLETED
```

当前 agent/app 包结构：

```text
agent/app/
├── api/review_router.py           (Phase 5.1)
├── llm/                           (Phase 5.2 新增)
│   ├── deepseek_client.py
│   ├── exceptions.py
│   └── llm_service.py
├── prompts/review.py              (Phase 5.2 新增)
├── schemas/
│   ├── llm_output.py              (Phase 5.2 新增)
│   └── review.py                  (Phase 5.1)
├── services/review_service.py     (Phase 5.2 改造：真实 LLM)
└── worker/                        (ai_client.py timeout 参数化)
```

已知问题 / 技术债：

- DEEPSEEK_API_KEY 来自系统环境变量，agent/.env 未持久化
- 本机 Redis 与 Docker Redis 端口并存（localhost:6379 解析到本机实例）
- redis-py 实装 8.1.0 与 requirements.txt 声明不符
- MySQL review_task 表为手动 DDL
- LLM 内部 retry/repair 未实现（按阶段边界，走外层 task retry）
- Java Review / Python Review 待 Phase 6 提供代码内容后生效（当前 files=[]，LLM 正确返回空 findings）

当前状态：

```text
Phase 5：Python AI Service + DeepSeek ✅ 完成
```

下一步：

```text
Phase 6：Code Context
```

---

### 2026-10-06 (2)

Phase 6（Code Context）6.1 ~ 6.5 完成。只做「纯 Python、可离线测试的上下文构建链」，**未接入真实 PR 数据**，未实现 Context Size Control / Token 控制。

已完成：

- [x] Phase 6.1：Diff Parser + Code Context 数据契约 — commit `5c8c703`
  - `schemas/code_context.py`（DiffLine / Hunk / ChangedRange / FileDiff / FileContext / CodeContext 等）
  - `context/diff_parser.py`：`detect_language` / `parse_file_status` / `parse_hunks` / `merge_changed_ranges` / `parse_patch`
  - 行号统一为 1-based + diff 新文件侧；替换只报新增侧、纯删除锚定最近新侧行、整文件删除不伪造行号；按 header 行数关闭 hunk；畸形 / 空 / `None` patch 全部降级为 `notes`
- [x] Phase 6.2：File Context — commit `f29190e`
  - `FileContent` 输入模型；`FileContext` 追加 `content` / `line_count`
  - `context/file_context_builder.py`：`split_lines` / `count_lines` / `build_file_context(s)`
  - 采用 Git 行模型（先归一 CRLF/CR，再 split + 只剥末尾空元素；**不用 `str.splitlines()`**，避免与 diff 行号错位）
  - 关联键 = 新路径，路径不符即拒绝；REMOVED 不需要内容；revision / 越界 / ADDED 行数不足 → 记 note
- [x] Phase 6.3：Method Context — commit `4cbdd6b`
  - `MethodContext`；`context/method_context_builder.py`：`find_methods` / `match_methods` / `build_method_contexts` / `attach_method_contexts`
  - Java：掩码 + 大括号深度 + 签名正则 + 关键字/前缀双重排除 + 大括号配对；无前缀构造方法用「参数列表形状」区分枚举常量
  - Python：`def` / `async def` + 括号平衡求 header + 缩进求 block 尾；`kind` 由最近外层块头判定
  - 注解 / 装饰器计入 `start_line`（含跨行）；关联用 **overlap** 而非 containment；置信度 0.9 / 0.7 / 0.6 / 0.85
- [x] Phase 6.4：Class Context — commit `c6b5391`
  - `TypeKind` + `ClassContext`；`MethodContext.enclosing_class`、`FileContext.classes`；`FileContext.enclosing_class` 首次真正填充
  - `context/class_context_builder.py`：`find_classes` / `find_anonymous_regions` / `innermost_scope` / `innermost_class` / `enclosing_class_name` / `attach_class_contexts`
  - 抽出 `context/source_scanner.py`：6.3/6.4/6.5 共用掩码、大括号、缩进、注解回溯、签名折叠、切片原语（**避免多套解析器**）
  - Java：class / interface / enum / record / `@interface` / abstract / static nested / inner / 多层嵌套 / local class；`depth` = 包含它的类型个数
  - Python：class / 多层 nested / 装饰器；docstring 与字符串内 `class X:` 被忽略
  - **anonymous class 不生成 ClassContext**（无名可报），其体区间作为"无名作用域"参与最近作用域竞争 → 内部方法不错误归属外层类
- [x] Phase 6.5：Related Code — commit `6c9bc48`
  - `RelatedKind` / `RelatedReason` + `RelatedCodeContext`；`FileContext.related_code`
  - `context/related_code_builder.py`：`build_related_code` / `attach_related_code`
  - 选择链路：`changed_ranges + changed methods → innermost_class 得 anchor → 直接成员（同类方法 / 字段 / 构造方法 / 嵌套类型）→ 去重 → 稳定排序`
  - 排序优先级：同类方法 > 字段 > 构造方法 > 嵌套类型；只取结构证据，不做名称相似度 / 语义 / 调用推断
  - 与 `changed_ranges` 重叠的候选一律丢弃（变更方法自身、被改字段、anchor 本身不重复出现，不复制整类源码）
  - Java 字段：类体大括号深度 + `java_declaration_end` 遇 `;` 才算字段；Python 类属性：赋值 / 仅注解，按语句级游标消费
  - 修复两处误报：多行初始化器续行被当独立字段、多行 `class` header 参数行被当字段（真实文件 `config/settings.py` 21 → 18 条，全仓复扫噪声文件 1 → 0）
  - 跨文件搜索 / symbol index / call graph / imports / 继承解析 **一律未实现**

测试结果：

- [x] Python 全量：**679 passed**（`test_diff_parser` 77 / `test_code_context_schemas` 122 / `test_file_context_builder` 76 / `test_method_context_builder` 120 / `test_class_context_builder` 116 / `test_related_code_builder` 89 / Phase 5 及更早 79）
- [x] Java 152/152（Phase 6 未改动 Java）
- [x] 真实源码自检：28 个 Python 文件方法识别与 `def` 行数全一致；Java 48 个类型 / 246 个方法 0 处范围或切片错误；36 个文件跑完整 6.1→6.5 产出 123 条 related code、0 问题

当前包结构（Phase 6 新增部分）：

```text
agent/app/
├── context/                        (Phase 6 新增)
│   ├── diff_parser.py              (6.1)
│   ├── file_context_builder.py     (6.2)
│   ├── method_context_builder.py   (6.3)
│   ├── class_context_builder.py    (6.4)
│   ├── related_code_builder.py     (6.5)
│   └── source_scanner.py           (6.4 抽出，6.3/6.4/6.5 共用)
└── schemas/
    └── code_context.py             (Phase 6 契约)
```

已知问题 / 技术债：

- Code Context 尚未接入真实 PR 数据（Java 接口 / Python client / 装配 / ReviewService 接线 / Prompt 渲染均未实现）
- 未实现 Context Size Control 与 Token 控制
- `_anchors` 只探测 changed range 首尾两行，跨 3 个及以上类型时中间类型可能漏成 anchor
- Python 多行字符串属性的 `end_line` 停在起始行
- Java 4 层以上嵌套泛型方法、含匿名类初始化的字段、类内部 interface/abstract 无 body 声明方法可能漏识别
- 全部定位为启发式，`source=HEURISTIC`，`confidence ≤ 0.9`

当前状态：

```text
Phase 6：Code Context 🟡 进行中（6.1 ~ 6.5 已完成，未接入真实数据）
```

下一步：

```text
Phase 6.6：Context Size Control + Token 控制
        ↓
Java PR Context 接口 → Python client → CodeContext 装配
        ↓
ReviewService / Prompt 接线 → 真实 PR 联调
```

---

### 2026-10-08

Phase 6.6.1 ~ 6.6.4（Context Size Control + Token 控制）与 Phase 6.7.1（Java 侧 PR Context 读取）完成。

已完成：

- [x] Phase 6.6.1：预算数据模型 — commit `ca97606`
  - `ContextBudget` / `ContextStats` / `Truncation`；`RelatedCodeContext.truncated`、`MethodContext.truncated`、`ClassContext.header_end_line`；`FileContext` / `CodeContext` 追加 `stats` / `truncation`（全部向后兼容）
  - `estimate_tokens(text) = ceil(other_chars/3) + cjk_chars`（确定性、无 tokenizer、无网络）
- [x] Phase 6.6.2：单文件 Context Size Control — commit `e3f0b3c`
  - `measure_context`（只测不裁，`content` / 未变更 classes 只进 `retained_source_chars`）
  - `apply_context_budget`：related 按优先级整条删；METHOD/CONSTRUCTOR/FIELD 超限即删、NESTED_TYPE 可降级声明头；changed code 与 diff 不动；输入不可变、幂等；保留条目保持输入顺序
  - `class_context_builder` 最小改动填充 `header_end_line`
- [x] Phase 6.6.3：多文件 Context Budget — commit `f4192dd`
  - `plan_file_budgets`（权重 `1 + changed_method_count`、floor 优先、确定性降级）、`apply_context_budget_to_files`（全局二次削减，changed 仍受保护）、`aggregate_stats`
- [x] Phase 6.6.4：Token 控制 — commit `d3ecb2f`
  - `tokens_for_chars` / `chars_for_tokens` / `budget_from_tokens`；未引入任何 Token SDK；未改 6.6.1~6.6.3 行为
- [x] Phase 6.7.1：Java 侧 PR Context 读取 — **尚未提交**
  - `ReviewContextProperties`（`review.context.*`，已登记 `@EnableConfigurationProperties` + `application.yml`）
  - `GithubPullRequestFilesClient`（`GET /pulls/{n}/files`、per_page=100、Link 分页、max-files 即停、max-fetch-pages、顺序保持）+ `PullRequestFile`
  - `PrContextFile` / `PrContextResponse` / `PrContextService` / `PrContextController`（`GET /api/tasks/{taskId}/pr-context`）
  - `GithubFileContentClient` 修复：URI 分段编码、encoding/size/二进制保护、合法空文件保留；`GithubPullRequestClient` 追加 Token overload；`FileContent` 追加 `contentReason`
  - Installation Token 单次复用（一次构建只取一次 Token，无全局缓存）
  - `content_reason`：`removed` / `unsupported_language` / `too_large` / `binary` / `fetch_failed:<status>`

6.7.1 设计决策（已确认）：

- `max-file-bytes` 无法在 `pulls/{n}/files` 阶段预知 → 采用 contents 响应后的 `size`/解码长度防护，不新增 Git Trees/Blobs API
- `TaskNotFoundException` 在控制器内局部返回 404；其他 GitHub/Token 异常沿用现有异常传播（容器 5xx），不新增全局错误响应体系
- `content_available` / `content_truncated` / `content_reason` 保持蛇形字段，作为 6.7.2 Python 契约

测试结果：

- [x] Python 全量：**904 passed**（`test_diff_parser` 77 / `test_code_context_schemas` 152 / `test_file_context_builder` 76 / `test_method_context_builder` 120 / `test_class_context_builder` 131 / `test_related_code_builder` 89 / `test_context_size_controller` 180 / Phase 5 及更早 79）
- [x] Java 全量：**202 passed**（基线 152 + 6.7.1 新增 50）
- [x] `git diff --check` 通过；本次 Python 零修改

当前状态：

```text
Phase 6：Code Context 🟡 进行中（6.1~6.7.1 已完成，Python 侧取码未接入；Phase 6 未完成）
```

下一步：

```text
Phase 6.7.2：Python PrContext DTO + PrContextClient
        ↓
CodeContextBuilder：PrContext → CodeContext 装配
        ↓
ReviewService 接线（取码失败降级 degraded）→ Prompt 渲染 → 真实 PR 联调
```

---

### 2026-10-08 (2)

Phase 6.7.2（Python PrContext DTO + PrContextClient）完成。

已完成：

- [x] `agent/app/schemas/pr_context.py`：`PrContext` + `PrContextFile`
  - 严格对应 Java `GET /api/tasks/{taskId}/pr-context`；普通字段沿用既有 camelCase 映射（与 `TaskMessage` 一致）
  - `content_available` / `content_truncated` / `content_reason` 固定蛇形（camelCase 变体被忽略/拒绝）；`content=null` 与合法空文件 `content=""` 区分保留
  - `content_reason` 原样保留 `removed` / `unsupported_language` / `too_large` / `binary` / `fetch_failed:*`
  - `path` / `status` 必需（缺失 → ValidationError），计数器与可选字段带容错默认值
- [x] `agent/app/context/pr_context_client.py`：`PrContextClient.fetch(task_id) -> PrContext`（async，httpx.AsyncClient）
  - base URL 复用 `settings.JAVA_SERVICE_URL`；新增 `settings.PR_CONTEXT_TIMEOUT`（30s）并同步 `.env.example`
  - 非 2xx / 非 JSON / Schema 不符：记录日志后原样抛出（与 `AiServiceClient` / `JavaServiceClient` 约定一致）
  - 纯传输层，不做装配 / Prompt / 业务判断；日志不输出文件内容
- [x] 测试 44 项（`test_pr_context_schemas.py` 29 + `test_pr_context_client.py` 15）
- [x] Python 全量 948/948（基线 904 + 新增 44）；`git diff --check` 通过

设计决策：

- DTO 普通字段用与 `TaskMessage` 相同的 camelCase 字段名直接反序列化；内容状态三字段用蛇形与 Java `@JsonProperty` 对齐
- 客户端采用 async（与未来消费者 `ReviewService`、现有 `DeepSeekClient` 一致），不新增 HTTP 依赖
- 失败降级（不得触发 Phase 4 无限重试）留到 6.7.3/6.7.4 接线实现，本阶段不提前加入

当前状态：

```text
Phase 6：Code Context 🟡 进行中（6.1~6.7.2 已完成；装配与 Prompt 未实现；Phase 6 未完成）
```

下一步：

```text
Phase 6.7.3：CodeContextBuilder：PrContext → CodeContext 装配
```

---

### 2026-10-08 (3)

Phase 6.7.3（CodeContextBuilder）完成。

已完成：

- [x] `agent/app/context/code_context_builder.py`：`CodeContextBuilder.build(pr_context) -> CodeContext`（纯装配：无 IO、无预算裁剪、无 Prompt）
- [x] 复用 Phase 6.1~6.5 全链路：`parse_patch → build_file_context → attach_method_contexts → attach_class_contexts → attach_related_code`（未新增第二套 Context 模型，未改任何既有模块）
- [x] 字段映射：
  - `repository = owner/repo`、`pr_number`、`head_sha = commitSha`；`base_sha = None`（Java 只给 base 分支名，不伪造 SHA）
  - `path/status/patch/previousPath → FileDiff`（patch=None → `patch_available=false`；renamed → `previous_path`）
  - `content → FileContent { path, revision, content, error=content_reason } → FileContext.content / line_count / content_available`
  - `content_reason` 保留在 `content.error` 与 `notes`；文件顺序与 Java 一致
- [x] 不可用内容安全语义：`content=null` 不伪造代码（methods/classes/changed_symbols/related_code 全空、line_count=0）；单文件不可用不影响整体；removed → `skipped_reason="file removed at head revision"`
- [x] 未应用预算（`stats/truncation` 保持 None），未把 title/state/refs 复制进 CodeContext，未做 schema 结构调整
- [x] 测试 30 项（`test_code_context_builder.py`）；Python 全量 978/978（基线 948 + 30）；6.1~6.6 零回归；`git diff --check` 通过

设计决策：

- `base_sha` 保持 None（不把 ref 名当 SHA）；不新增字段
- title / state / baseRef / headRef 留在 PrContext，不复制进 CodeContext（不提前为 Prompt 设计字段）
- 装配与预算解耦：预算由调用方在 6.7.4 显式调用 `apply_context_budget_to_files`（6.6.3）

当前状态：

```text
Phase 6：Code Context 🟡 进行中（6.1~6.7.3 已完成；ReviewService 接线与 Prompt 未实现；Phase 6 未完成）
```

下一步：

```text
Phase 6.7.4：ReviewService 接线（取码失败降级 degraded，不得触发 Phase 4 无限重试）
```

---

### 2026-10-08 (4)

Phase 6.7.4（ReviewService 接线）完成。

已完成：

- [x] `agent/app/services/review_service.py`：`ReviewService` 新增可选注入 `pr_context_client` / `context_builder` / `context_budget`；`review()` = `_load_context → build_messages → generate_findings → result`
- [x] `agent/app/api/review_router.py`：生产注入 `PrContextClient`（新增 `get_pr_context_client` 依赖）
- [x] 正常路径：`PrContextClient.fetch(task_id)` → `CodeContextBuilder.build` → **6.6 预算**（`apply_context_budget_to_files(context.files, budget)`，默认 `DEFAULT_BUDGET`）→ 回填 `CodeContext.stats/truncation`
- [x] `agent/app/context/context_size_controller.py` 最小追加 `aggregate_truncation(files) -> Truncation`（与 `aggregate_stats` 对称的汇总，未改 6.6 任何既有语义）
- [x] 失败降级：`_load_context` 捕获 fetch/build/budget 的全部异常，**不抛出** → `status=DEGRADED` + `report.context={available:false, degraded:true, reason:"http_error:404/500|ConnectError|ReadTimeout|ValidationError|ValueError|…"}`；日志 WARNING 明确 "PR context unavailable ... review degrades"；堆栈仅 DEBUG
- [x] CodeContext **未接入 Prompt / LLM**：`build_messages(request)` 与 `generate_findings(messages)` 与 Phase 5.2 完全一致（测试静态断言 `messages == build_messages(request)`）；context 仅写入 `report.context` 摘要（数量 / estimated_tokens / truncated）
- [x] Phase 4 重试策略未改动：LLM 失败依旧向上抛出触发既有 retry；context 失败被本地降级，不进入 retry
- [x] 未注入 client 时保持 Phase 5 行为（`COMPLETED` + `reason:"not_configured"`）
- [x] 测试 22 项（`test_review_service.py` +17、`test_context_size_controller.py` +5）；Python 全量 **1000/1000**；6.1~6.6 与 Phase 4/5 零回归；`git diff --check` 通过

设计决策：

- `status="DEGRADED"` 复用既有 `ReviewTaskResult.status` 字段表达降级（degraded ≠ failed，任务生命周期仍 COMPLETED），不新增状态机
- 降级边界只包住 context 获取/装配/预算；LLM 调用在边界之外，真实审查失败仍走 Phase 4 retry
- `report.context.reason` 只暴露失败类别，不写异常 message（validator 消息可能回显代码）
- budget 固定执行（未传时用 6.6 默认预算），可注入覆盖；不把 CodeContext 放入 Prompt（留 6.7.5）

当前状态：

```text
Phase 6：Code Context 🟡 进行中（6.1~6.7.4 已完成；Prompt 未实现；Phase 6 未完成）
```

下一步：

```text
Phase 6.7.5：Prompt 接线（CodeContext 渲染进 Prompt + file_path / 行号硬约束）
```

---

### 2026-10-08 (5)

Phase 6.7.5（Prompt 接线）完成。

已完成：

- [x] `agent/app/prompts/code_context.py`（新）：`render_code_context(context)` / `render_context_unavailable(reason)`；纯渲染，无 IO / 无预算逻辑 / 无 schema 变更
- [x] 渲染载荷对齐 6.6 预算口径：metadata（repository / PR / sha / stats）+ 每文件 status/language/changes + diff（由 hunks 重建 unified diff）+ changed methods（code + 行号 + changed_ranges + source/confidence）+ related code（kind/lines/reason/source/confidence + code）+ classes / changed_symbols 定位标签
- [x] 不可用内容：`content: unavailable (reason: removed | unsupported_language | too_large | binary | fetch_failed:<status>)`，无代码围栏、无 "None" 文本；removed 文件的删除 patch 仍可用作证据
- [x] 截断声明：budget 截断时输出 `Context truncation: THE CODE CONTEXT BELOW IS INCOMPLETE ...`（reasons / dropped / trimmed / removed_chars 全部来自 6.6 记录）；未截断时无声明
- [x] `agent/app/prompts/review.py`：`build_messages(request, context, context_report)` 三态（legacy / available / degraded）；`SYSTEM_PROMPT` 增加 file_path 与行号硬约束，原有 schema / 规则一字未删
- [x] `agent/app/services/review_service.py`：`_load_context` 返回 `(context, report)`；`build_messages` 收到渲染后的 CodeContext；只 DEBUG 记录 prompt 字符数（不含内容）
- [x] 测试 52 项（`test_code_context_prompt.py` 48 + `test_review_service.py` 净增 4）；Python 全量 **1052/1052**；6.1~6.7.4 与 Phase 4/5 零回归；`git diff --check` 通过

设计决策：

- Prompt 只携带 6.6 已度量并裁剪的载荷（diff + changed methods + related + metadata）；full content 与未变更 class 代码按既定契约留在 `retained_source_chars`，不发送，避免绕过预算
- classes / changed_symbols 仅渲染定位标签（不重复类体代码）；字段类变更由 related code 的 FIELD 项承载
- reason / truncation / stats 全部读现有字段，不在 Prompt 层重算；`estimated_tokens` 仍是预算载荷的度量（固定声明文本不计入，已知偏差很小）
- `build_messages` 向后兼容：无 context_report 时输出与 Phase 5.2 逐字节一致；`not_configured` 亦然；只有 degraded 才出现 "PR context unavailable"
- 渲染文本含不可信源码，禁止入日志（ReviewService 只记录字符数）

当前状态：

```text
Phase 6：Code Context 🟡 进行中（6.1~6.7.5 已完成；真实 PR 联调未做；Phase 6 未完成）
```

下一步：

```text
Phase 6.7.6：真实 PR 端到端联调（LLM 收到真实代码）
```

---

### 2026-10-08 (6)

Phase 6.7.6（真实 PR E2E 联调）完成并通过验收 —— **Phase 6 正式完成**。

环境修复（本机配置，未改业务代码）：

- [x] `.env` 修复：私钥路径改为实际 pem 文件名；补充 `GITHUB_INSTALLATION_ID=165170316`
- [x] Docker Desktop 启动 + `docker compose up -d mysql`（3307，既有 volume；未起 compose Redis）
- [x] Spring 用 `-Dspring-boot.run.workingDirectory=<repo root>` 启动（私钥相对路径按 CWD 解析；spring-boot:run 默认模块目录 → 曾致 /pr-context 500）
- [x] FastAPI / Worker 从 `.env` 显式导出环境变量启动；Smee 转发重建

真实 PR 联调（PR #3 `test/phase6-e2e`，GitHub API 创建，未合并）：

- [x] task 4：files=3, withContent=2, estimatedTokens=377 → COMPLETED, findings=2
- [x] task 5（modified 文件）：files=4, withContent=3, estimatedTokens=1188, related_kept=2 → COMPLETED, findings=2
- [x] task 6（受控 degraded）：坏私钥路径 → /pr-context 500 → DEGRADED, findings=0；Prompt 含 "PR context unavailable"；MySQL COMPLETED / retry_count=0（无 Phase 4 retry）
- [x] task 7（恢复后）：files=4, withContent=3, estimatedTokens=1203 → COMPLETED, findings=1
- [x] A~F 逐项核验通过（详见 §9 Phase 6.7.6 条目）：真实取码、预算口径、Prompt 含真实代码切片、findings 行号可溯源、degraded 语义
- [x] G 回归：Python 1052/1052；Java 202/202（BUILD SUCCESS）；`git diff --check` 通过
- [x] 安全检查：正常日志无 API Key / JWT / 私钥 / 密码泄漏

结论：

- **真实 E2E PASS**；未发现 6.7.x 业务代码缺陷；问题均为环境/启动配置类（已记入已知问题）
- **Phase 6 正式完成**，下一阶段只能是 **Phase 7（Static Analysis）**

---

### 2026-10-08 (7)

Phase 6 稳定版本提交、推送并合并至 main：

- [x] commit `16ac526`：`feat: complete phase 6 code context integration`（34 files, +4810/−70，含 6.7.1~6.7.6 全部改动与文档登记）
- [x] push 分支 `feature/phase6-code-context` → PR #4 → 已合并（merge commit `35ba7a67`，main `b9adf84 → 35ba7a6`）
- [x] 已合并分支清理：本地 + 远程 `feature/phase6-code-context` 均已删除（按 GitHub Flow §30.1）
- [x] PR #4 触发 CodeSentinel 自身审查（task 8）：48 文件、withContent=45、Java 构建 30.09s > Python `PR_CONTEXT_TIMEOUT` 30s → `ReadTimeout` → DEGRADED（findings=0，无 retry）——暴露多文件 PR 超时观察项，已记入已知问题
- [x] 保留：测试 PR #3 / 分支 `test/phase6-e2e`（未合并）；MySQL task 3~8 为联调记录

当前状态：

```text
Phase 6：Code Context ✅ 完成并已合并 main（PR #4，merge 35ba7a67）
```

下一步只能是 Phase 7（Static Analysis）。

---

### 2026-09-26 (2)

Phase 2 安全配置：PEM 文件路径方式 + GitHub App 凭证管理。

已完成：

- [x] 创建 `secrets/` 目录（`.gitignore` 已忽略 `secrets/`、`*.pem`、`*.key`）
- [x] `GithubAppProperties` 增加 `privateKeyPath` 字段（4 字段 record）
- [x] `application.yml` 增加 `github.app.private-key-path`（映射 `GITHUB_PRIVATE_KEY_PATH`）
- [x] `.env.example` 更新：添加 `GITHUB_PRIVATE_KEY_PATH`，推荐方式一（文件路径），保留方式二（直接粘贴内容）
- [x] `.env` 填写 `GITHUB_APP_ID=5086582`、`GITHUB_PRIVATE_KEY_PATH=secrets/codesentinel-lab.pem`
- [x] 测试适配（`GithubAppProperties` 4 字段构造器）
- [x] 全部 21 个测试通过

GitHub App 已真实创建并完成 Webhook 联调：

| 项目 | 值 |
|------|-----|
| App Name | CodeSentinel-Lab |
| App ID | 5086582 |
| 安装仓库 | zhangyu1108l/CodeSentinel |
| Webhook | Smee 代理已配置并验证通过 |
| 联调 PR | #1 (已合并至 main) |

已完成：

- [x] 将 .pem 文件放入 secrets/codesentinel-lab.pem
- [x] 在 .env 中填写 GITHUB_WEBHOOK_SECRET
- [x] Webhook 联调验证（Smee + Spring Boot，HTTP 200）

当前状态：

```text
Phase 2：GitHub App + Webhook ✅ 已完成
Webhook 接收 ✅ / 签名验证 ✅ / PR 事件解析 ✅ / GitHub App 创建 ✅ / 真实联调 ✅
```

下一步：

```text
Phase 3：GitHub API
```

---

# 20. OpenCode 使用说明

新的 OpenCode Session 进入项目后，建议首先读取：

```text
AGENTS.md
docs/PROJECT_DESIGN.md
docs/DEVELOPMENT_STATUS.md
```

推荐首次指令：

```text
请先阅读：

- AGENTS.md
- docs/PROJECT_DESIGN.md
- docs/DEVELOPMENT_STATUS.md

理解项目规则、整体方案和当前开发进度。

暂时不要修改代码。

告诉我：
1. 当前项目处于什么阶段
2. 当前阶段已经完成什么
3. 当前应该做什么
4. 你准备如何实现下一步
```

开始具体任务后：

```text
只实现 DEVELOPMENT_STATUS.md 中当前 Phase / Current Task，
严格遵守 AGENTS.md，
完成后更新 DEVELOPMENT_STATUS.md，
并运行与本次改动相关的测试和构建验证。
```

---

# 21. 状态符号

统一使用：

```text
⬜ 未开始
🟡 进行中
✅ 已完成
⚠️ 有问题
⏸️ 暂停
```

---

# 22. 维护原则

### 本文件只记录“实际进度”

不要把大量架构设计重复写到这里。

详细设计放：

```text
docs/PROJECT_DESIGN.md
```

开发规则放：

```text
AGENTS.md
```

当前执行状态放：

```text
docs/DEVELOPMENT_STATUS.md
```

### 每完成一个 Task 都更新

至少更新：

```text
Current Task
Completed
Known Issues
Next Step
```

### 不要虚报完成

只有经过实际实现和验证的功能才能标记：

```text
✅ 已完成
```

### 不要因为代码“看起来写完了”就标记完成

必须经过适当验证，例如：

```text
Build
Test
Static Check
API Verification
Integration Test
```

根据任务实际情况选择。

---

# 23. 当前唯一下一步

Phase 1–11 已完成并合并 `main`：Phase 10（MySQL 历史记录）通过 PR #8 合并（merge commit `27e3a41161cfa86ee2956ba0b3626a2bcc71eec7`，2026-11-10）；Phase 11 Dashboard 通过 PR #9 合并（merge commit `8d984fb9af6e81b5dcbf7fdc9ad75a8d60d9cab2`，2026-11-16 20:01 +08；原始提交 `57289fa`），11.3-C 结论 PASS WITH WARNINGS（6/6）。Phase 10 合并后本地验证（历史）为：

```text
Java 编译：BUILD SUCCESS
Java 单元测试：445 passed / 0 failed / 0 errors / 0 skipped
MySQL 集成测试：50 passed / 0 failed / 0 errors / 0 skipped
Python 单元测试：2715 passed / 8 skipped / 1 warning
```

Phase 12.1–12.7 已完成并合并 `main`（PR #10）；REV 3.2 于 2026-12-09 ACCEPTED，D1–D8 全部 IMPLEMENTED；D4 迁移已执行且 30 VERIFY = PASS。当前阶段：

```text
Phase 13.0-A–J：PATTERN / Regex 已实现并合并 main（默认关闭）
分支：feature/phase13-0-pattern-rules（PR 已合并）
PR：https://github.com/zhangyu1108l/CodeSentinel/pull/11（MERGED）
合并提交：3e51d4c0058369961c179e7380ae01935cee83b9
基线：origin/main @ beb12595bdfbd82208ff6af0f632d6be24a9f16e
```

下一步：

```text
1. 合并后 main 工作区与阶段状态文档已同步
2. 生产放量前单独评估真实 DeepSeek 质量与受控 PR canary
3. 后续阶段按需推进，当前不默认打开 PATTERN
```

仍需保留的后续项：

```text
本地配置 REVIEW_HISTORY_INTERNAL_TOKEN
Phase 9 真实 GitHub E2E 发布验证（需出网与用户授权）
Publisher → History → Query 接缝 E2E
仓库 CI 流水线
Phase 10 既有 3 条 delivery 的历史回填（如需要，单独设计）
M-1 服务级共享令牌边界（Dashboard 阶段再评估用户级鉴权）
Phase 11 P3 技术债（见 §16；不阻断验收，尚未修复）
Phase 13.0 PATTERN 真实模型质量与真实 PR canary（当前为 Fake LLM / 本地 canary）
Phase 12 规则管理 / 查看页面（OUT_OF_SCOPE）
```

不要提前实现（当前阶段之外）：

```text
RAG
Milvus
生产环境默认打开 PATTERN（需单独放量评审）
规则管理 / 查看页面（OUT_OF_SCOPE）
GitHub Action（Phase 14）
VS Code（Phase 15）
Auto Fix / Sandbox（Phase 16）
多租户 / SSO / 计费
```
