# Contracts: ReAct 循环契约面

**Date**: 2026-07-10 | 消费方：17 节内部互联 + 18 节 Channel/CLI（AgentService）+ 20 节 Tool（ProfileContext/Map 注入）+ 24 节 Sandbox（ToolExecutor 检查位）

## 1. ReActLoop（io.oryxos.core.agent）

```java
public class ReActLoop {
    public ReActLoop(PromptBuilder promptBuilder, ProviderService providerService, ToolExecutor toolExecutor);
    /** 课件字面量签名。返回最终答复文本；转满 maxIterations 返回 "达到最大轮数，已停止"。 */
    public String run(Session session, String userMessage, Profile profile);
}
```

行为契约：只调度不执行；每轮先 append 响应再判停；无 toolCalls 即收尾（text null → 空串）；toolCalls 逐个顺序执行、结果全部回填后进下一轮；恰好 maxIterations 轮后强制停（一轮不多）。在 Provider 返回后、每个工具返回后及下一轮开始前必须检查取消；取消已被接受时不得 append 迟到 assistant/tool 消息、解析迟到 Tool Call 或开始下一轮。

## 2. PromptBuilder（io.oryxos.core.agent）

```java
public class PromptBuilder {
    public PromptBuilder(ContextLoader contextLoader, Map<String, OryxTool> tools);          // 默认系统时钟
    public PromptBuilder(ContextLoader contextLoader, Map<String, OryxTool> tools, Clock clock); // 测试注入
    /** 四段按序拼接为单段文本；工具经 availableTools 传递（Profile.tools 里点名的那些）。 */
    public ProviderRequest build(Session session, Profile profile);
}
```

行为契约：system 段末尾含当前日期时间行；记忆段本节恒空跳过；历史段只留最近 maxHistoryTurns 轮（一轮=一条 user 消息及其后全部消息，恰好 N 轮不截断）；每次 build 重新经 ContextLoader 读文件。

## 3. ToolExecutor（io.oryxos.core.agent）

```java
public class ToolExecutor {
    public ToolExecutor(Map<String, OryxTool> tools, ToolInvocationAuditor auditor);
    /** 唯一工具执行路径。执行前过沙箱检查位（24 节接线）；成败都落审计后返回。 */
    public ToolResult execute(String sessionId, ToolCallRequest call);
}

public interface ToolInvocationAuditor {
    void record(String sessionId, String profileName, String toolName, String inputJson,
                String resultJson, boolean success, String errorMessage,
                String failureCode, long durationMs, Long timeoutLimitMs);
}
```

行为契约：工具未注册 → 失败 ToolResult + success=false 审计；工具抛 RuntimeException → 转失败 ToolResult（errorMessage 带原因）+ success=false 审计，不上抛；成功 → success=true 审计。审计先落、结果后还。普通调用的 `failureCode` / `timeoutLimitMs` 可为空；每次执行先按“平台上限 > Tool 策略 > Agent 配置 > 默认 60 秒”解析 deadline；超时转 `ToolResult.error`，审计必须写入 `timeoutLimitMs`、实际 `durationMs` 与 `failureCode=TIMEOUT`。

## 4. AgentService + ProfileContext（io.oryxos.core.agent）

```java
public class AgentService {
    public AgentService(ProfileRegistry profileRegistry, ReActLoop reActLoop, SessionManager sessionManager);
    /** 课件字面量签名。统一处理入口（CLI/Web/定时共用）。 */
    public String process(Session session, String userMessage);
}

public final class ProfileContext {
    public static void set(Profile profile);
    public static Profile current();   // 未设置时 null
    public static void clear();        // ThreadLocal.remove()
}
```

行为契约：process 入口 set、finally 必 clear（异常路径也清）；Profile 不存在 → 点名报错；仅正常返回前 save(session)。

## 5. ContextLoader（io.oryxos.core.context）

```java
public class ContextLoader {
    public ContextLoader(Path oryxosRoot);   // .oryxos 目录
    /** identity.prompt、Agent 正文、bootstrap 与受控 Skill 元数据按序组装；每次调用重读，无缓存。 */
    public String load(Profile profile);
}
```

行为契约：每轮只注入有效绑定 Skill 的名称、描述和 Agent 本地 `SKILL.md` 读取路径；不得预载 Skill 正文、参考或脚本，它们只能由 Agent 通过既有 `read_file` / `shell` 按需读取。绑定异常必须显式诊断；Bootstrap 文件缺失 → WARN + 跳过；改文件后下一次 load 立即读到新内容。

## 6. 契约上移与前向最小（D1/D2）

```java
// io.oryxos.core.provider —— 自 io.oryxos.provider 移入，签名逐字保真
public interface ProviderService {
    ProviderResponse chat(String sessionId, Profile profile, ProviderRequest request);
}
// ProviderRequest / ProviderResponse / ToolCallRequest / Usage / LlmCallAuditor 原样移动

// io.oryxos.core.session —— 前向最小，18 节补全
public interface SessionManager {
    void save(Session session);
}
```

oryxos-provider：`SpringAiProviderService implements ProviderService`（原实现体零改动）；oryxos-storage：pom 去掉 provider 依赖，`JpaLlmCallAuditor` 改 import。

## 7. AgentExecution 与 Web 取消

```text
POST /api/v1/runs/{runId}/cancel
```

调用方必须先完成身份认证与授权。仅以下主体可以取消：①该 Run 的 `initiator_principal_id` 对应发起人；②拥有该 Agent 管理权限的 Agent 管理员；③系统管理员。无权返回 403，不存在返回 404。

幂等行为：首次对 `QUEUED`、`RUNNING` 或 `WAITING_APPROVAL` 的有效取消使 Run 进入取消流程（排队项可直接 `CANCELLED`）；`CANCELLING` 的重复请求只返回最新视图；`SUCCESS`、`FAILED`、`CANCELLED` 的重复请求返回 200 与原终态视图，不更新取消时间、不重复发布事件。正常异步取消返回 202 与最新 Run 视图；最终 `CANCELLED` 由执行生命周期服务写入。

状态机：`QUEUED → RUNNING → SUCCESS | FAILED | CANCELLED`；`RUNNING | WAITING_APPROVAL → CANCELLING → CANCELLED`。终态不可改写，`cancel_requested_at` 仅首次接受取消时赋值，`stop_reason` 在终态时固定。

## 8. Session 串行执行

同一个 `sessionId` 的新消息必须先形成 `QUEUED` AgentExecution，再通过 `SessionTurnCoordinator` 按 FIFO 取得执行权。`RUNNING`、`WAITING_APPROVAL`、`CANCELLING` 均阻止后续队列项开始。当前执行进入终态、释放持久化执行租约并完成上下文清理后，才可启动队首下一项；取消请求本身不能释放租约。本阶段明确不实现乐观锁并发写入。
