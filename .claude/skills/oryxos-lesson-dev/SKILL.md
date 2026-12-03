---
name: oryxos-lesson-dev
description: >-
  按课件驱动开发 OryxOS 的一节课模块：输入节号（16~31），自动完成备料 → speckit-specify →
  clarify → plan → tasks（停等确认）→ implement → 节级验收报告，全程施加硬/软两类门禁，
  结合根 pom.xml 的当前技术基线与宪法，按 docs/TechnicalSolution.md 的 OryxOS 设计交付。当用户说「开发第 N 节 /
  实现第 N 节课的模块 / 用 spec kit 做第 N 节」时使用。
argument-hint: "节号（16~31），如：16"
user-invocable: true
---

# OryxOS 逐节开发 Skill

## User Input

```text
$ARGUMENTS
```

节号来自上面的输入。设计依据见 `docs/class/Harness 设计：用门禁保证每个功能符合预期.md`，流程原理见 `docs/class/Spec-Kit 执行指导：从课件到代码（以第16节为例）.md`——本 skill 是它们的可执行版本，条款以本文为准执行，不需要复读那两份文档给用户。

## 当前技术基线（贯穿所有步骤）

版本、依赖和模块清单以根 `pom.xml` 为准；架构约束遵守 `.specify/memory/constitution.md` 与用户已确认的特性规格。课件和技术方案提供功能目标与验收语义，其中历史技术写法按下表对齐。执行前重新读取实际配置，不因课件较旧而降级依赖，也不自行升级到所谓“最新版本”。

| 领域 | 当前实施口径 |
| --- | --- |
| Java / HTTP | Java 21；Spring MVC + 虚拟线程，核心循环保持同步阻塞 |
| Spring Boot | 根 POM parent 当前为 **4.1.1** |
| Spring AI | 根 POM 的 `spring-ai.version` 当前为 **2.0.1**，导入 `org.springframework.ai:spring-ai-bom`；不照搬旧的 Alibaba BOM 或自动装配示例 |
| 持久化 | SQLite（默认）/ PostgreSQL（部署选项）+ Spring Data JPA；表结构由 **Flyway 双数据库迁移**管理，保持 `spring.jpa.hibernate.ddl-auto=none` |
| 模块 | 读取根 POM 的 `<modules>`（当前 29 个），在既有模块内增量实现；不重建早期模块骨架 |
| 本地质量门禁 | Spotless / google-java-format、Checkstyle、**PMD 7**、SpotBugs + FindSecBugs、单元测试与 JaCoCo；以 POM 实际绑定为准 |
| 安全与集成门禁 | 以 `.github/workflows/` 为准；OWASP 本地默认跳过、CI 单独扫描，另有 Gitleaks、CodeQL、Trivy、SBOM 和集成测试作业 |

- Spring AI 仍只用于 Provider 协议适配和 `@Tool` Schema 生成；保留自实现 ReAct、显式 Provider 映射与审计落库，禁止框架自动执行工具。实际方法、包名和禁用选项须从当前依赖核实。
- 结构变更新增到 `oryxos-storage/src/main/resources/db/migration/sqlite/` 与 `postgresql/`，两份迁移版本一致、语义对应；不修改已应用迁移，不恢复独立 `schema.sql` / 手工升级类或 Hibernate 自动建表流程。
- 当前 PMD 7 已替代旧 P3C 规则包；不重新引入 `p3c-pmd`，也不沿用“Java 18+ 语法一律禁用”的旧限制。使用 Java 21 正式语法，并通过当前编译器和分析插件验证。
- Agent 由 `.oryxos/agents/<name>/AGENT.md` 定义，`Profile` 由现有加载器派生；公共 Skill 放 `.oryxos/skills/`，以 Agent 本地相对软连接绑定。Prompt 只注入名称、描述和读取路径，正文按需工具读取。
- 本节列明的技术替换已经确认：在 plan 中记录“旧写法 → 当前实现 / 测试”的映射即可。涉及功能范围、公共契约或验收语义的变化仍走软门禁，不能以技术对齐为由悄悄重设计。

## 总纪律（贯穿全程）

> **能机器判的绝不留给人，机器判不了的绝不自行发挥。**

- **硬门禁**：测试、`mvn clean verify`、存在性核对——不过不放行，不许绕。
- **软门禁**：遇到下列任一情况，**立即停下、向用户报告、等确认后继续**，不得自行决定：
  1. 需要创建"本节交付物"清单之外的任何对外概念（public 类型、配置键、数据表、REST 路径、Profile 字段）；
  2. 需要修改任何已定字面量（类名、方法签名、配置键、表列名、端点路径）；
  3. 课件与 `docs/TechnicalSolution.md`、宪法或已确认规格存在本节技术基线未解决的冲突；
  4. 需要修改前序节交付的公共接口（当节课件明确列为"改造点"的除外）；
  5. 第三方 API 在本地依赖中核实不到；
  6. 需要新增 plan 未列明的第三方依赖。
- **反作弊**：不得删断言、`@Disabled`、放宽阈值让测试变绿。实现错修实现；认为测试错，停下报告。未全绿不得宣称完成。
- 全程**不自动 commit / push / 运行 package.sh**，同步时机由用户决定。

---

## 第 0 步：输入校验与课型分流

解析节号 N，按下表分流；表外输入直接报错退出。

| N | 课型 | 处理 |
|---|---|---|
| 16,17,18,19,20,22,24,25,26,29,30 | 代码课 | 走完整流程（第 1~7 步） |
| 21,23 | 评审课 | 拒绝并说明：这节不产码，是下一节（22/24）的 specify 素材 |
| 27,28 | 串联课 | 特殊模式：不开新 feature，逐条执行该节课件的对账清单，并把对账固化成课件建议的 `@Tag("integration")` 测试类（27→`HumanTriggerFlowIT`；28→`SchedulerFlowIT`/`RestartRecoveryIT`），然后出报告 |
| 31 | Demo 课 | 特殊模式：按课件定义 `weather-daily`（走 30 节 API）与 `daily-tech-digest`（走手写文件）两个 Agent，完成调试对账与发布清单，不做常规模块开发 |
| 其他 | — | 报错：仅支持 16~31 |

## 第 1 步：H0 开工纪律——必读与依赖检查

1. **先读实施基线**：根 `pom.xml`、涉及模块的 POM、`.specify/memory/constitution.md`、`oryxos-boot/src/main/resources/application.yml` 及相关 CI 作业；确认当前版本、模块和门禁。读取 Git 状态，保护已有未提交改动。
2. **再读课件与契约**（用 Read 完整读所需章节，不凭记忆）：
   - 当节课件：`docs/class/第{N}节*.md`（glob 匹配）；
   - `docs/TechnicalSolution.md` 对应章节（映射表见下）；
   - 前序各代码课课件的"本节交付物"小节。
3. **依赖存在性检查**：对前序每节交付物清单里的核心类，在代码库里 grep/Glob 确认存在。已通过规格确认的改名或迁移须按映射核对；任何真实缺失 → 停下报告"先做第 X 节"，不得跳节自造或因旧名称不存在而重建已有能力。
4. **分支**：确认当前在该节的 feature 分支上（speckit-specify 的 before_specify hook 会建分支；若 hook 未配置，手动 `git checkout -b {NNN}-lesson{N}-<slug>`），不在 main/主干上直接开发。

**技术方案章节映射表：**

| 节 | TechnicalSolution 章节 |
|---|---|
| 16 | §3（Provider）、§8.2（Profile）、§9.2（llm_calls） |
| 17 | §4（ReAct/AgentService/ProfileContext）、§8.3（ContextLoader）、§9.2（tool_invocations） |
| 18 | §8.4、§8.6（CLI）、§9.2（sessions） |
| 19 | §6.8（Notify） |
| 20 | §6.1~6.6（Tool/MCP） |
| 22 | §5（Memory） |
| 24 | §6.7（Sandbox） |
| 25 | §8.5（定时/会话身份） |
| 26 | §7（Web Service） |
| 29 | §11.1~11.2（Skill+Profile、运行时注册） |
| 30 | §11.3~11.4（AgentLifecycleService、/api/v1/agents） |
| 27/28/31 | §12（关键流程/两个 Demo） |

## 第 2 步：组装并执行 /speckit-specify

用 Skill 工具调用 `speckit-specify`，参数按此骨架从**当节课件的一、二部分**提炼（只写 WHAT/WHY，不带类名和技术栈）：

```text
第{N}节需求：<模块名>——<一句话定位>
背景与价值。<为什么需要，从课件"是什么"部分提炼>
用户场景。<2~3 个具体场景>
功能需求。FR1~FRn <从课件"想清楚"部分提炼，每条可测试>
明确不做（边界）。<课件"有几样先别做"逐项照搬>
验收标准。可自动化部分由课件"验收 harness"测试套件承载（mvn test 全绿即通过），
  关键回归点：<列出课件 harness 里写出代码的那几个测试的守点>；
  人工项见课件"五、做完怎么验"。
依赖与假设。<指向前序节交付物；外部依赖如 BOM/MCP server>
```

## 第 3 步：/speckit-clarify

调用 `speckit-clarify`。有问题答问题（答案只从课件和技术方案找，找不到 → 软门禁停下问用户）；无问题继续。

## 第 4 步：组装并执行 /speckit-plan

参数 = 当前技术栈句 + 本节模块落位 + 测试策略句 + 兼容性要求：

**当前技术栈句**（用本轮读取的 POM 版本填入，不照抄历史课件）：`Java 21 + Spring Boot 4.1.1 + Spring AI 2.0.1（org.springframework.ai:spring-ai-bom；动手前用 mvn dependency:tree 及本地依赖核实目标 API）。Spring MVC + 虚拟线程；自实现 ReAct，仅使用 Spring AI 的协议适配与 Tool Schema，关闭自动工具执行。SQLite（默认）/ PostgreSQL + Spring Data JPA，表结构由 Flyway 双轨迁移管理，ddl-auto=none。凭证走环境变量或既有密钥管理机制，不落明文。`

**模块落位表**（按本节职责选取；结合当前模块清单与已确认规格核对旧类名，细节参考 TechnicalSolution §10）：

| 节 | 落位 |
|---|---|
| 16 | `Profile`/`AgentLoader`/`ProfileRegistry` 与 `ProviderService` 接口→oryxos-core；Provider 适配实现→oryxos-provider；`LlmCall`+Repository→oryxos-storage；复用当前加载路径，不恢复独立 Profile 配置源 |
| 17 | `ReActLoop`/`PromptBuilder`/`ToolExecutor`/`AgentService`/`ProfileContext`/`ContextLoader`→oryxos-core；`ToolInvocation`+Repository→oryxos-storage |
| 18 | `OryxOsCli` 与课件对应命令→oryxos-cli（保留当前已注册命令）；`CliChannel`→oryxos-channel-cli；`SessionManager` 接口→oryxos-core，持久化实体与 Repository→oryxos-storage |
| 19 | notify 包（Adapter/Target/Webhook 实现/`NotifyTools`）→oryxos-tool |
| 20 | `OryxTool`/`ToolResult`→oryxos-core；其余（Registry/内置 Tool/MCP）→oryxos-tool |
| 22 | 全部→oryxos-memory |
| 24 | sandbox 包→oryxos-tool |
| 25 | `AgentScheduler`/`ScheduleConfig`→oryxos-core |
| 26 | Controller/异常处理/static-admin→oryxos-web |
| 29 | 运行时注册方法→oryxos-core 既有类；示例 Agent→`.oryxos/agents/`，公共 Skill→`.oryxos/skills/`，按宪法使用本地相对软连接绑定、按需读取正文 |
| 30 | `AgentApiController`→oryxos-web；`AgentLifecycleService`→oryxos-core |

**测试策略句**（从课件提取验收语义，再适配当前基线）：`测试策略覆盖课件验收 harness 的 <测试类清单> 与 <关键回归点>；单元测试默认运行。涉及表结构变更时验证 SQLite 与 PostgreSQL 的 Flyway 迁移和存储契约。真实模型 / 外部服务冒烟按现有 @Tag("integration") 规则显式选择；当前 CI 另有 boot *IT 集成测试作业，不能把所有集成测试一概视为已跑或已跳过。mvn clean verify 与本节相关专项检查均需通过，报告实际执行、跳过和待人工验证的项目。`

**兼容性要求**：`使用当前 Java 21 与 Maven 插件支持的正式语法；Google 格式、Checkstyle、PMD 7、SpotBugs/FindSecBugs 均须通过。课件的旧依赖、方法签名或建表测试不能直接照抄：在 plan 中列出适配映射，保留验收断言语义，不通过降低门禁或增加不兼容依赖解决问题。`

## 第 5 步：/speckit-tasks + 固定软停点

1. 调用 `speckit-tasks`。
2. **自动比对**：任务清单 ↔ 课件"本节交付物"（代码/测试/配置/表逐项），并确认测试任务先于或伴随对应实现任务（harness 先行）。
3. 输出比对结果（齐 / 缺什么 / 多什么），**停下等用户确认**后才进入下一步。这是流程中唯一的固定停点，不许跳过。

## 第 6 步：/speckit-analyze + /speckit-implement

先执行 `speckit-analyze`，确认 spec / plan / tasks 与上述技术基线、宪法和已确认决议一致；阻塞问题修复并重新分析通过后才能进入 implement。已有有效分析记录且相关输入未变时可复用，不能把旧版本规格的通过记录当作本次实现放行。

implement 期间逐任务执行，附加门禁：

- **写前**（H3）：涉及第三方 API 的任务，先在本地依赖核实方法存在；核实不到 → 软门禁。
- **写中**（H1/H5）：只创建交付物点名的对外概念；已定字面量逐字保真；异常不吞（catch 必落审计/日志或上抛）；不建文档外抽象层；注释只写"为什么"。**测试方法名必须是英文**（驼峰或 snake_case，如 `callWithToolSchema_disablesAutoExecution`），不得用中文方法名；课件 harness 里若给出中文方法名，翻译成语义等价的英文名落地，并用 `@DisplayName` 保留课件原文以便对号。
- **写后**（任务级 DoD）：实现与测试一起落地，跑该模块测试，红了当场修，不攒到最后。
- 课件"验收 harness"里**写出代码的关键回归测试必须逐项落地，断言语义保真**（方法名按上条规则译成英文，课件原文进 `@DisplayName`）。旧包名、第三方 API 与手工建表夹具按 plan 中已列明的适配更新；数据库夹具走现有 Flyway 迁移链，不用测试专属旧 schema 掩盖迁移问题。需要改变验收行为时仍走软门禁。

## 第 7 步：节级收尾——六项证据 DoD

全部满足才可宣布本节完成，逐项把证据写进验收报告：

1. `mvn clean verify` 全绿（Spotless、Checkstyle、PMD 7、SpotBugs/FindSecBugs、单测与 JaCoCo，按当前 POM 执行），贴关键输出；同时列明本节专项测试与相关 CI 安全作业的实际结果。OWASP 本地默认跳过，不能凭 `verify` 成功声称漏洞扫描通过；CI 使用 `mvn -B -Dowasp.skip=false org.owasp:dependency-check-maven:aggregate`（包含其前置 reactor 构建），无结果则标为待验证；
2. 课件 harness 映射表的每个测试类存在且非空，关键回归测试逐个对号；
3. "本节交付物"逐项 ls/grep 存在性核对；
4. **前序节全部测试回归绿**（跨节契约证据）；
5. **H4 六条全局不变量逐条自查**：①涉外 IO 首行过 `Sandbox.enforce`（Sandbox 未就位的节：留调用位注明 24 节接线）②LLM 调用成败都落 `llm_calls`、工具执行成败都落 `tool_invocations` ③grep 无明文 key ④`session_id` 只在 `SessionManager` 内拼接 ⑤无 Reactor/`CompletableFuture`/自建线程池 ⑥无 Spring AI 自动工具执行路径；
6. 验收报告收尾：以上证据 + 课件"做完怎么验"的**剩余人工项清单**（真模型/真 webhook/冒烟等），明确告知用户"harness 已判卷，这几项等你人工过"。
7. **变更总结（给 reviewer 的导读，直接输出在对话里，不另开文件）**——以 `git status --short` / `git diff --stat` 实测为准，三段固定结构：
   - **改动点**：按模块分组列新增 / 移动（改名）/ 修改 / 删除的文件，每处一句话说明动机；前序节文件被本节触碰的（哪怕只改 import）单独标出；
   - **重点 review 清单**：按风险排序 3~6 条——架构决策（依赖方向、契约变化）优先，其次课件到当前基线的适配映射、跨节契约兼容性、双数据库迁移与静态检查例外的依据；每条给出文件行级定位；
   - **如何验证**：可直接复制执行的命令块（全量门禁、只跑本节测试、关键回归单测、依赖方向 grep 等），每条命令注明预期结果；最后重复剩余人工项。

报告完停止——commit/push/package.sh 由用户决定。
