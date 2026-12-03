# Implementation Plan: ReAct 循环——Agent 的大脑

**Branch**: `class-17`（用户指定） | **Date**: 2026-07-10 | **Last Updated**: 2026-10-10 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/002-react-loop/spec.md`

## Summary

自实现 ReAct 主循环（宪法 I）：`ReActLoop` 只做调度（转圈/判停/累积），`PromptBuilder` 拼四段上下文（`ContextLoader` 供给 system 部分），`ToolExecutor` 独占工具执行并写 `tool_invocations` 审计，`AgentService` 作统一处理入口并管理 `ProfileContext`（ThreadLocal）生命周期。模型调用复用第 16 节 `ProviderService`。关键架构决策（research D1）：Provider 调用契约（接口 + 值对象 + 审计接口）上移 oryxos-core，打破 core→provider 的依赖环，并顺带解除 16 节遗留的 storage→provider 反向依赖。

## Technical Context

**Language/Version**: Java 21（virtual thread 场景，全程同步阻塞——宪法 VII）

**Primary Dependencies**: Spring Boot 4.1.1、Spring AI 2.0.1（仅 Provider 协议适配与 Tool Schema；core 不依赖 Spring AI）、SLF4J/Logback；版本以根 `pom.xml` 为唯一实施基线。

**Storage**: SQLite（默认）/ PostgreSQL（企业部署）+ Spring Data JPA；所有结构变更均走 Flyway 的双数据库迁移目录，禁止 `ddl-auto` 自动迁移。

**Testing**: JUnit 5 + Mockito；核心循环测试全替身不碰网络；存储测试覆盖 Flyway 在 SQLite 与 PostgreSQL 两条迁移链上的表与索引契约。

**Target Platform**: JVM 21（企业内网服务器 / K8s）

**Project Type**: 29 模块 Maven 工程；本增量触及 oryxos-core、oryxos-provider、oryxos-tool、oryxos-storage、oryxos-web、oryxos-channel-cli / oryxos-cli。

**Performance Goals**: 单请求同步链路；循环上限 max_iterations（默认 10）硬兜底，无额外性能目标

**Constraints**: 不引入 Reactor/CompletableFuture/自建线程池；测试方法名英文 + `@DisplayName` 保课件中文原名（本节起新规）；避开 P3C/ASM 解析不了的 Java 18+ 语法形态；日志参数一律 `replace('\r','_').replace('\n','_')` 字符形态消毒（FindSecBugs CRLF 门禁）

**Scale/Scope**: 6 个 core 新类型 + 3 个前向最小类型（Session/Message/SessionManager）+ 契约上移 5 个文件 + 1 张审计表 + 6 个测试类

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| # | 原则 | 本节符合性 |
|---|---|---|
| I | 自实现 ReAct Loop | ✅ 本节主体即自实现循环，不用任何框架 Agent 封装；`ReActLoop` 手写 for 循环约几十行 |
| II | Spring AI 只做协议转换 + schema 生成 | ✅ 本节 core 代码不 import Spring AI；工具执行只发生在 `ToolExecutor`（16 节已用 proxyToolCalls=TRUE 关自动执行） |
| III | Provider 显式映射 | ✅ 不触碰映射逻辑，经由 16 节 `ProviderService` 调用 |
| IV | Skill 渐进披露 | ✅ `ContextLoader` 只注入受控绑定的 Skill 名称、描述和 Agent 本地读取路径；`SKILL.md` 正文、参考和脚本均由 Agent 通过现有工具按需读取，不进 ToolRegistry。 |
| V | 审计表 Day One 写入 | ✅ `tool_invocations` 本节建表并在 `ToolExecutor` 成败双路径写入；`llm_calls` 复用 16 节 |
| VI | 不用 SecurityManager | ✅ 沙箱检查位留在 `ToolExecutor`（注释注明 24 节接线），不造空壳不碰 SecurityManager |
| VII | 同步执行模型 | ✅ 循环同步阻塞；无异步原语 |
| VIII | 状态外置 + Flyway | ✅ `tool_invocations`、`agent_executions` 及其索引通过 SQLite/PostgreSQL 双轨 Flyway 迁移管理；运行实例不保存会话或执行状态。 |

**Post-design 复查**：D1 契约上移不改变任何运行时行为与方法签名，仅移动包位置与引入接口——8 条原则均不受影响；触发软门禁条款 2/4（改前序交付物位置），已列入 tasks 停点确认项。

## Project Structure

### Documentation (this feature)

```text
specs/002-react-loop/
├── plan.md              # 本文件
├── research.md          # Phase 0：D1~D7 决策
├── data-model.md        # Phase 1：Session/Message/ToolInvocation/上下文组装产物
├── quickstart.md        # Phase 1：验证指引
├── contracts/           # Phase 1：react-loop.md（六个契约面）
└── tasks.md             # /speckit-tasks 产出（本命令不生成）
```

### Source Code (repository root)

```text
oryxos-core/
├── src/main/java/io/oryxos/core/
│   ├── provider/                    # 【D1 契约上移，自 io.oryxos.provider 移入】
│   │   ├── ProviderService.java     #   接口化：chat(String, Profile, ProviderRequest) 签名逐字保真
│   │   ├── ProviderRequest.java     #   值对象（原样移动）
│   │   ├── ProviderResponse.java    #   值对象（原样移动）
│   │   ├── ToolCallRequest.java     #   值对象（原样移动）
│   │   ├── Usage.java               #   值对象（原样移动）
│   │   └── LlmCallAuditor.java      #   审计接口（原样移动）
│   ├── session/                     # 【前向最小，18 节补全——停点确认项②】
│   │   ├── Session.java             #   领域对象：id/profileName/按序消息累积
│   │   ├── Message.java             #   值对象：role + content（+toolName 供工具结果）
│   │   └── SessionManager.java      #   最小接口：仅 save(Session)
│   ├── agent/                       # 【本节交付物】
│   │   ├── ReActLoop.java           #   run(Session, String, Profile) → String
│   │   ├── PromptBuilder.java       #   build(Session, Profile) → ProviderRequest
│   │   ├── ToolExecutor.java        #   execute(sessionId, ToolCallRequest) → ToolResult
│   │   ├── ToolInvocationAuditor.java #  tool_invocations 审计接口（交付物"表"的写入口）
│   │   ├── AgentService.java        #   process(Session, String) → String
│   │   └── ProfileContext.java      #   ThreadLocal set/current/clear
│   └── context/
│       └── ContextLoader.java       # 【本节交付物】Bootstrap + Skill 元数据渐进披露，无缓存
└── src/test/java/io/oryxos/core/
    ├── agent/  ReActLoopTest / PromptBuilderTest / ToolExecutorTest / AgentServiceTest
    └── context/ ContextLoaderTest

oryxos-provider/
└── src/main/java/io/oryxos/provider/
    └── SpringAiProviderService.java # 原 ProviderService 具体类改名，implements core 接口；行为零变化

oryxos-storage/
├── pom.xml                          # 移除对 oryxos-provider 的依赖（D1 副产品）
└── src/main/
    ├── java/io/oryxos/storage/
    │   ├── ToolInvocation.java          # 【本节交付物】JPA 实体
    │   ├── ToolInvocationRepository.java# 【本节交付物】
    │   └── JpaToolInvocationAuditor.java# ToolInvocationAuditor 实现（自吞异常记 ERROR，口径同 16 节）
    └── resources/db/migration/
        ├── sqlite/                       # Flyway SQLite 迁移
        └── postgresql/                   # Flyway PostgreSQL 迁移
```

**Structure Decision**: Maven 多模块既有布局；本节新代码按包分层进 oryxos-core（agent/session/context/provider 四包），存储侧与 16 节 `LlmCall` 完全同构。

## Complexity Tracking

| Violation | Why Needed | Simpler Alternative Rejected Because |
|-----------|------------|-------------------------------------|
| 修改前序节交付物位置（契约上移 core，软门禁 2/4） | core 的 `ReActLoop` 必须调用 Provider，而 provider→core 依赖已存在，直接调用成 Maven 循环依赖，无法编译 | 方案 B（core 另立文档外窄接口）违 H5"不建文档外抽象层"且造成两套值对象；方案 C（ReActLoop 挪出 core）违 TechSol §10 落位表。详见 research D1，**动手前经 tasks 停点用户确认** |
| 前向最小类型 Session/Message/SessionManager（清单外，软门禁 1） | 循环签名 `run(Session, ...)`、入口 `process(Session, ...)`、持久化 `sessionManager.save(session)` 均为课件已定字面量，没有 Session 本节无法成立 | 出处充分：TechSol §10 明文 oryxos-core 含 `Session`；18 节交付 JPA 实体/Repository/getOrCreate 完整签名。本节只立最小面（save），不预支 18 节内容。**tasks 停点确认** |

---

## 2026-10-09 增量计划：取消、工具超时与失败结果回传

**Status**: Ready for implementation — 本节是对原 28 项已完成任务的增量，不重写或抹除历史验收证据；2026-10-10 静态一致性分析已通过。

### 目标

落实本次 clarify 后新增的运行时契约：未注册、策略拒绝、参数非法、异常和超时的工具调用均以可审计的失败结果交回模型；单次工具默认 60 秒；取消阻止所有后续模型/工具调用；不可中断底层操作的迟到结果必须被丢弃；取消状态落在 `AgentExecution`，不会永久关闭可持续的 `Session`。

### 现状核对与设计决议

1. **已有能力复用**：当前 `AgentExecutionService`、`AgentRunExecutionContext`、`POST /api/v1/runs/{runId}/cancel`、`CANCELLING` / `CANCELLED` 状态和 `InterruptManager` 已覆盖部分取消路径。本增量以它们为唯一执行生命周期来源，不新增第二套“取消会话”状态机。
2. **模型迟到结果丢弃**：`ReActLoop` 已在模型调用前和工具间隙检查取消。需在 Provider 调用返回后、`appendAssistant` 前再检查一次；已取消则抛 `RunCancelledException` 或返回统一中断结果，绝不把迟到模型文本或 Tool Call 写进下一轮上下文。
3. **尽力取消而非伪造强杀**：`AgentExecutionService.cancel` 已中断本地执行虚拟线程。Provider/Tool 适配器必须尊重中断和截止时间；第三方模型服务或任意进程内 Java `@Tool` 无法保证被 JVM 安全强杀时，结果只能被丢弃。不得为满足“立刻停止”而使用不安全的 `Thread.stop()`。
4. **60 秒工具超时**：新增统一的 `ToolExecutionLimits` 配置/契约，默认 60 秒；有效值固定按“平台上限 > Tool 策略 > Agent 配置 > 默认 60 秒”计算。HTTP、MCP、Shell、容器 Runner 必须把该期限映射到各自可取消的底层 API；进程内 Java Tool 采用协作式 deadline 检查。超时必须产出 `ToolResult.error(...)`，并在 `tool_invocations` 写入生效阈值、实际耗时和 `TIMEOUT` 原因，而不是抛出未处理异常；LLM 超时不适用该 60 秒规则。
5. **Session 串行执行**：同一 Session 只允许一个执行持有执行权。后续消息先落为 `QUEUED` AgentExecution，按 FIFO 等待；仅当前执行到达终态、完成清理并释放执行权后才启动下一项。取消请求不提前释放执行权，本阶段不使用乐观锁并发。
6. **取消权限和幂等**：Web 取消只允许运行发起人、Agent 管理员、系统管理员。发起人 Principal 必须随 AgentExecution 持久化；重复取消返回最新 Run 视图且不产生重复状态转换或事件，已终态 Run 保持不变。

### 影响范围

| 模块 | 计划改动 |
|---|---|
| `oryxos-core` | `ReActLoop` 的 Provider 返回后取消闸门；取消/截止时间契约；`ToolExecutor` 的统一失败回传与审计；Session FIFO 执行权与 Execution 边界测试。 |
| `oryxos-provider` | Provider 调用识别线程中断或取消，并保证迟到结果不会回流到 ReAct。 |
| `oryxos-tool` | HTTP、MCP、Shell、容器执行器统一接收 60 秒默认 deadline；原生超时映射为失败 `ToolResult`。 |
| `oryxos-storage` | 经 Flyway SQLite/PostgreSQL 双轨迁移补齐执行发起人、取消状态/原因、Session 队列索引与超时审计字段；只新增前向迁移。 |
| `oryxos-web` | 复用既有取消 Run API，并补发起人/Agent 管理员/系统管理员授权、幂等 HTTP 语义与迟到结果不可见的回归测试。 |
| `oryxos-channel-cli` / `oryxos-cli` | 将 Ctrl+C 绑定到当前活动执行的取消请求；确保终端不会把取消误报为普通失败。 |
| `oryxos-core` 调度模块 | 管理台终止或停用定时任务时，对已启动的 Run 走同一取消链路。 |

### 实施阶段

1. **契约与回归测试先行**
   - 为 Provider 返回后取消、两个工具之间取消、不可中断操作迟到返回、未注册/策略拒绝/参数错误、60 秒超时分别补回归测试。
   - 明确取消态只落 `AgentExecution`；补齐状态机、Run 发起人、HTTP 幂等语义和 Session FIFO 队列，Session 历史可查但不存在 `sessions.status = canceled` 的第二状态机。

2. **ReAct 取消闸门**
   - 在 Provider 返回后、工具执行后及下一轮开始前三处检查取消标记。
   - 取消后不追加迟到 assistant/tool 消息、不产生新的工具调用；由现有 `AgentExecutionService` 统一收敛为 `CANCELLED` 并写运行事件。

3. **工具 deadline 与失败回传**
   - 配置默认 60 秒及“平台上限 > Tool 策略 > Agent 配置 > 默认值”的受治理覆盖规则，并把生效阈值、实际耗时和 `TIMEOUT` 原因写入审计。
   - 对可中断适配器实施真实超时；对不可强制中断的进程内 Java Tool 明确协作式边界并阻止其结果推进循环。
   - 保证所有失败类型写入 `tool_invocations`，包含失败原因和耗时，并作为 ToolResult 返回模型。

4. **入口收口**
   - Web 取消接口做发起人/Agent 管理员/系统管理员授权和重复调用幂等校验。
   - CLI Ctrl+C 与定时任务终止复用同一 `AgentExecutionService.cancel` 路径，不各自维护取消标记。

5. **验收与文档**
   - 覆盖正常、超时、Provider 不支持取消、可中断工具、不可中断工具、Web/CLI/定时三种入口。
   - 执行相关 Maven 模块测试及 `mvn verify`；更新 `acceptance-report.md`，记录真实可中断边界和不安全强杀被明确禁止的原因。

### 不在本增量内

- 强制终止任意进程内 Java Bean；这需要未来容器或 microVM 隔离才能安全保证。
- 改变 Provider 的远端执行语义；OryxOS 只能尽力撤销本地请求并保证迟到结果不会影响系统状态。
- 新建第二套 Session 取消状态；执行生命周期已由 `AgentExecution` 统一管理。
- 以乐观锁或并行执行替代本期的同 Session FIFO 队列；此能力留待后续迭代。
