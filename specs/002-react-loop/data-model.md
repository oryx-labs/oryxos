# Data Model: ReAct 循环——Agent 的大脑

**Date**: 2026-07-10 | **Feature**: [spec.md](./spec.md)

## 领域对象（oryxos-core，非持久化）

### Session（io.oryxos.core.session.Session）——前向最小，18 节补全持久化

| 字段 | 类型 | 说明 |
|---|---|---|
| sessionId | String | 会话标识；本节只透传（拼接规则归 18 节 SessionManager，H4④） |
| profileName | String | 所属 Agent；AgentService 据此查 ProfileRegistry |
| messages | List\<Message\> | 按序累积；对外 `List.copyOf` 只读视图 |

行为：`appendUser(String)` / `appendAssistant(ProviderResponse)`（存 text，text 为 null 时按空串）/ `appendToolResult(String toolName, ToolResult)`（存 content 或 errorMessage）。**顺序不变量**：messages 严格按发生序追加，事后可完整回放（FR-003）。

**串行执行不变量**：Session 本身不承担取消状态；`SessionTurnCoordinator`（复用持久化协调/租约能力）保证同一 `sessionId` 同时只有一个 AgentExecution 持有执行权。后续请求先创建 `QUEUED` 执行，按创建顺序等待；当前执行进入终态并完成清理后才移交执行权。取消请求不得提前移交执行权。

### Message（record）

| 字段 | 类型 | 说明 |
|---|---|---|
| role | String | `user` / `assistant` / `tool` 三值 |
| content | String | 文本内容（工具结果为 result 或错误描述） |
| toolName | String | 仅 role=tool 非空 |

### 上下文组装产物（ProviderRequest，16 节已有，非持久化、轮轮重建）

`content` = ①system 段（ContextLoader 产出 + 日期时间行）②记忆段（本节恒空）③历史段（最近 N 轮，一轮 = 一条 user 消息及其后全部消息）按序拼接；`availableTools` = Profile.tools 对应的 OryxTool 列表。

## 契约上移（D1，包移动无字段变化）

`io.oryxos.provider` → `io.oryxos.core.provider`：`ProviderRequest`、`ProviderResponse`、`ToolCallRequest`、`Usage`（四个 record 原样）+ `LlmCallAuditor`（接口原样）+ `ProviderService`（具体类抽为接口，唯一方法 `chat(String sessionId, Profile profile, ProviderRequest request)` 签名逐字保真）。

## 持久化实体（oryxos-storage）

### tool_invocations（Flyway SQLite/PostgreSQL 双轨迁移，宪法 V/VIII）

| 列 | 类型 | 约束 | 说明 |
|---|---|---|---|
| id | INTEGER | PK AUTOINCREMENT | 主键 |
| session_id | VARCHAR | NOT NULL, 索引 idx_tool_invocations_session | 关联会话 |
| tool_name | VARCHAR | NOT NULL | 工具名 |
| input_json | TEXT | | 调用参数 |
| result_json | TEXT | | 执行结果 |
| success | BOOLEAN | NOT NULL | 成败标识——失败也必须有记录 |
| error_message | TEXT | 可空 | 失败原因 |
| duration_ms | BIGINT | | 执行耗时 |
| timeout_limit_ms | BIGINT | 可空 | 此次调用实际生效的工具超时阈值；未配置或非超时工具可为空 |
| failure_code | VARCHAR | 可空 | 失败分类；超时固定为 `TIMEOUT`，供审计而非依赖自然语言错误文本 |
| created_at | TIMESTAMP | NOT NULL | 调用时间（@PrePersist） |

`ToolInvocation` 实体字段与列一一对应；`ToolInvocationRepository.findBySessionId(String)`。所有结构变更只允许新增 SQLite / PostgreSQL 对应的 Flyway 前向迁移，禁止 Hibernate 自动建表或修改既有迁移历史。

### agent_executions（取消、授权与队列生命周期）

| 字段 | 类型 | 约束 | 说明 |
|---|---|---|---|
| id | BIGINT | PK | Run 标识 |
| session_id | VARCHAR | NOT NULL, 索引 | 所属 Session；同 Session 的执行按 FIFO 串行 |
| agent_name | VARCHAR | NOT NULL | 所属 Agent |
| initiator_principal_id | VARCHAR | NOT NULL | 运行发起人的稳定 Principal 标识；取消授权与重启恢复使用 |
| initiator_principal_kind | VARCHAR | NOT NULL | 发起人类型；人工 Web/CLI 与系统调度均显式记录 |
| status | VARCHAR | NOT NULL, 索引 | `QUEUED` / `RUNNING` / `WAITING_APPROVAL` / `CANCELLING` / `SUCCESS` / `FAILED` / `CANCELLED` |
| cancel_requested_at | TIMESTAMP | 可空 | 首次接受取消请求的时间；重复取消不得覆盖 |
| stop_reason | VARCHAR | 可空 | 终态原因，例如 `USER_CANCELLED`、`SCHEDULER_STOPPED`、`MAX_ITERATIONS` |
| started_at / ended_at | TIMESTAMP | started NOT NULL | 执行时间；`QUEUED` 可尚未开始，终态必须有 ended_at |

状态转换：`QUEUED → RUNNING → SUCCESS | FAILED | CANCELLED`；`RUNNING | WAITING_APPROVAL → CANCELLING → CANCELLED`；未开始的 `QUEUED` 取消可直接 `CANCELLED`。`SUCCESS`、`FAILED`、`CANCELLED` 均为不可改写的终态。`CANCELLING` 仍持有 Session 执行权，只有进入终态并完成 finally 清理后才允许队首下一项转为 `RUNNING`。

## 审计接口（oryxos-core → oryxos-storage 实现）

- `ToolInvocationAuditor` 的审计载荷除既有调用信息外，必须携带 `timeoutLimitMs` 和 `failureCode`；超时时分别记录有效阈值与 `TIMEOUT`。`JpaToolInvocationAuditor` 写入失败记 ERROR，但不得改变已经发生的工具结果。
- `LlmCallAuditor`（D1 移入 core）→ `JpaLlmCallAuditor`（storage，仅改 import）。

## 状态与生命周期

- `ProfileContext`：ThreadLocal\<Profile\>；set（process 入口）→ current（工具执行期间可读）→ clear（finally，必达，用 remove()）。
- Session 生命周期（本节视角）：外部构造 → run 期间累积 → 正常结束 `SessionManager.save`；异常路径不 save、不清空已累积消息。
- 工具 deadline 解析顺序：平台上限 → Tool 策略 → Agent 配置 → 默认 60 秒；上层存在时覆盖下层，非正值和超过平台上限的配置在加载时拒绝。
