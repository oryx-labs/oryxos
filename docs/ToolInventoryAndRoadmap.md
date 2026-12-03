# OryxOS Tool 清单与完善路线图

更新：2026-10-16。状态：静态核对完成，运行验收未完成。本轮依照 Spec-Kit 先整理规格和任务；新功能尚未实现。

## 一页结论

- 源码中有 **30 个内置工具定义**；`a2a_send` 条件注册，外部 MCP 工具动态注册，不计入固定 30 个。
- 工具存在、注册、启用、实际可用与测试通过是不同状态，不能混为“全部已完成”。
- 当前优先级：**补齐现有工具验收 → CSV/Excel 结构化处理 → Web 人工确认 → 平台 API／浏览器能力**。
- 当前活动特性：[052-tool-readiness](../specs/052-tool-readiness/spec.md)。这次只推进第一阶段；不修改旧特性规格、不操作真实平台账号。

## 1. 已有工具清单

下表每项均已核对源码和运行时装配；“本轮运行结果”统一为 **未执行**，不是通过或实现缺失。

| 类别 | 工具名称（合计 30） | 关键条件 / 边界 | 实现与对应测试 |
| --- | --- | --- | --- |
| 文件（11） | read_file、write_file、list_dir、edit_file、grep、glob、make_dir、append_file、delete_file、move_file、copy_file | 路径授权、真实路径、保留文件；read_file 支持文本型 PDF，不含 OCR | [FileTools](../oryxos-tool/src/main/java/io/oryxos/tool/builtin/FileTools.java) / [FileToolsTest](../oryxos-tool/src/test/java/io/oryxos/tool/builtin/FileToolsTest.java) |
| HTTP（5） | http_get、http_post、http_request、fetch_webpage、download_file | 读写分级、SSRF/重定向检查；抓网页不等于操作浏览器 | [HttpTools](../oryxos-tool/src/main/java/io/oryxos/tool/builtin/HttpTools.java) / [HttpToolsTest](../oryxos-tool/src/test/java/io/oryxos/tool/builtin/HttpToolsTest.java) |
| 搜索（1） | web_search | DuckDuckGo 搜索实现；网络可用性和真实结果未验证 | [WebSearchTools](../oryxos-tool/src/main/java/io/oryxos/tool/builtin/WebSearchTools.java) / [WebSearchToolsTest](../oryxos-tool/src/test/java/io/oryxos/tool/builtin/WebSearchToolsTest.java) |
| 进程（1） | shell | 可执行文件白名单＋独立 argv；不是任意 Shell 语法，也不自动拥有系统权限 | [ShellTools](../oryxos-tool/src/main/java/io/oryxos/tool/builtin/ShellTools.java) / [ShellToolsTest](../oryxos-tool/src/test/java/io/oryxos/tool/builtin/ShellToolsTest.java) |
| 代码执行（1） | execute_code | 默认关闭；需要 Docker 后端、镜像和命令授权，目前仅 Python | [ExecuteCodeTools](../oryxos-tool/src/main/java/io/oryxos/tool/builtin/ExecuteCodeTools.java) / [ExecuteCodeToolsTest](../oryxos-tool/src/test/java/io/oryxos/tool/builtin/ExecuteCodeToolsTest.java) |
| 基础计算（2） | current_time、json_extract | 时间/时区、JSON 路径提取 | [UtilTools](../oryxos-tool/src/main/java/io/oryxos/tool/builtin/UtilTools.java) / [UtilToolsTest](../oryxos-tool/src/test/java/io/oryxos/tool/builtin/UtilToolsTest.java) |
| 格式输出（2） | format_sql、export_excel | format_sql 不执行 SQL；Excel 导出保护与失败语义需加强 | [FormatTools](../oryxos-tool/src/main/java/io/oryxos/tool/builtin/FormatTools.java) / [FormatToolsTest](../oryxos-tool/src/test/java/io/oryxos/tool/builtin/FormatToolsTest.java) |
| 人机提问（1） | ask_user | CLI 有交互；Servlet Web 当前装配 UnsupportedUserInteraction | [InteractionTools](../oryxos-tool/src/main/java/io/oryxos/tool/builtin/InteractionTools.java) / [InteractionToolsTest](../oryxos-tool/src/test/java/io/oryxos/tool/builtin/InteractionToolsTest.java) |
| 通知（1） | notify | 依赖已配置的通知渠道、凭证及出站权限；不是完整账号运营 API | [NotifyTools](../oryxos-tool/src/main/java/io/oryxos/tool/builtin/NotifyTools.java) / [NotifyToolsTest](../oryxos-tool/src/test/java/io/oryxos/tool/builtin/NotifyToolsTest.java) |
| 记忆（2） | save_memory、recall_memory | 依赖记忆服务和 Agent 上下文 | [MemoryTools](../oryxos-memory/src/main/java/io/oryxos/memory/builtin/MemoryTools.java) / [MemoryToolsTest](../oryxos-memory/src/test/java/io/oryxos/memory/builtin/MemoryToolsTest.java) |
| 知识（1） | retrieve_knowledge | 依赖当前 Agent 绑定的知识库与索引 | [KnowledgeTools](../oryxos-knowledge/src/main/java/io/oryxos/knowledge/builtin/KnowledgeTools.java) / [KnowledgeToolsTest](../oryxos-knowledge/src/test/java/io/oryxos/knowledge/builtin/KnowledgeToolsTest.java) |
| 本机协作（1） | delegate_agent | 进程内无状态委派；有开关和嵌套深度限制，不是 A2A | [DelegateAgentTools](../oryxos-tool/src/main/java/io/oryxos/tool/builtin/DelegateAgentTools.java) / [DelegateAgentToolsTest](../oryxos-tool/src/test/java/io/oryxos/tool/builtin/DelegateAgentToolsTest.java) |
| 远程协作（1） | a2a_send | A2A 客户端存在时注册；启用开关、远程主机白名单和网络条件 | [A2aSendTools](../oryxos-tool/src/main/java/io/oryxos/tool/builtin/A2aSendTools.java) / [A2aSendToolsTest](../oryxos-tool/src/test/java/io/oryxos/tool/builtin/A2aSendToolsTest.java) |

统一装配入口：[OryxOsRuntime.toolRegistry](../oryxos-cli/src/main/java/io/oryxos/cli/OryxOsRuntime.java)；实际服务启动后的注册列表由 [ToolApiController](../oryxos-web/src/main/java/io/oryxos/web/controller/ToolApiController.java) 提供。列表存在仍不能代替 Agent 权限和外部服务验证。

## 2. 本次核实的缺口

| 编号 | 证据 | 影响 | 本轮处理方式 |
| --- | --- | --- | --- |
| G01 | [OryxToolContractTest](../oryxos-tool/src/test/java/io/oryxos/tool/OryxToolContractTest.java) 的手工注册夹具只覆盖部分运行时注册类 | 新工具可能绕过契约检查 | 052 中安排全量定义检查＋真实装配清单测试 |
| G02 | FormatTools.export_excel 使用 Path.of / Files.newOutputStream，没有复用完整的工作区提供方解析、保留文件守卫与原子写 | 与普通文件工具的保护边界不一致，写入失败可能损坏旧文件 | 052 中明确列为兼容性修复，保留工具名和输入结构 |
| G03 | FormatTools 捕获异常并返回“导出失败”字符串；[AnnotatedToolAdapter](../oryxos-tool/src/main/java/io/oryxos/tool/AnnotatedToolAdapter.java) 将字符串包装为成功 | 审计可能把真实失败记为成功 | 052 拟改为执行链明确失败；这是行为修复，需在任务确认时一并认可 |
| G04 | 未发现 read_csv、write_csv、read_excel 内置工具 | 文本读取无法保证表格字段、类型和分页正确 | 052 拟新增三个工具，默认不自动绑定给全部 Agent |
| G05 | 当前终端 PATH 无 java/mvn，常见 JDK 目录及仓库 Maven Wrapper 未找到 | 本轮不能运行 Maven 测试或核实实际解析依赖 | 记录为环境前置；不等于证明整台电脑没有安装 |
| G06 | ask_user 在 Web 不可用，但 [044 规格](../specs/044-approval-interaction/spec.md) 与审批页面/API 已存在 | “工具审批”和“自由文本澄清”不能混成一个已完成能力 | 后续复用现有审批/检查点，单独规格化问答恢复 |

## 3. 分阶段路线图

| 阶段 | 交付内容 | 放行条件 | 当前状态 |
| --- | --- | --- | --- |
| A：现有工具验收 | 全部工具定义与装配对账；按类别跑测试；修正 Excel 输出保护和失败审计 | 本地测试与相关质量门禁实际通过，外部依赖项另列 | 已做静态核对；测试未运行 |
| B：结构化文件处理 | read_csv、write_csv、read_excel，复用已有 export_excel | 分页、格式、限额、公式安全、路径和失败原子性用例通过 | 已纳入 052 设计；尚未实现 |
| C：Web 人工确认 | 分开处理自由文本提问与危险动作审批；复用现有审批页面、身份鉴权和 durable checkpoint | 发起人/审批人权限、超时、取消、重复提交、重启恢复、继续执行均有契约与验收 | 后续独立特性，不在本轮改代码 |
| D：平台 API／浏览器 | 优先官方业务 API；必要时接受控 Playwright MCP，支持导航、定位、填写、上传等 | 先选定首个平台与授权范围；凭证隔离、域名限制、出站审批、审计、幂等和故障停止 | 待后续确定平台；不安装、登录、发布或绕过验证码 |
| E：场景扩展 | SQL 只读查询、Git、OCR、音视频等 | 有真实业务需求与单独权限/验收 | 保留演进方向，不一次性全开放 |

C 阶段不得把当前 044 的薄 IM 回调视为生产验签实现；不得仅开一个配置开关就声称已完成 Web 问答。D 阶段的 MCP 子进程拥有自己的文件和网络能力，不能假设 OryxOS 的 Java 路径白名单会自动约束它；必须单独隔离浏览器会话、凭证、文件挂载及网络。

## 4. 推荐按场景绑定

| 场景 | 建议工具集合 | 特别限制 |
| --- | --- | --- |
| 文档分析 | list_dir、glob、grep、read_file、json_extract、retrieve_knowledge；新增表格读取工具完成后再加入 | 限定输入目录；默认不允许删除或执行命令 |
| 报告生成 | 上述只读集合＋write_file、edit_file、make_dir、export_excel；write_csv 完成后再加入 | 输出放 Agent/run 隔离目录；覆盖写明确提示 |
| 联网调研 | web_search、fetch_webpage、download_file、current_time | 不带用户凭证访问未知站点；下载必须受路径和大小限制 |
| 系统对接 | http_request、json_extract、notify＋平台专用工具 | 写请求、发消息和发布都按目标系统授权；重试必须防重复副作用 |

这里是建议清单，不会自动改动任何 Agent 配置。

## 5. 统一验收规则

- 工具必须有明确名称、用途、输入结构、成功/失败语义和结果大小上限。
- 工具权限、资源沙箱、身份鉴权、审批互相独立；其中一项通过不豁免其它项。
- 取消/超时沿用已确认规则：同 Session 串行；平台上限 > Tool 策略 > Agent 配置 > 默认 60 秒；不能把现有 shell/execute_code 的局部 30 秒常量当作全平台默认值。
- 已发生的外部副作用不能靠取消“撤销”；只承诺停止后续操作、丢弃迟到结果，并按具体工具契约标记已提交状态。
- 审计失败不可伪装成功；敏感文件和凭证不得出现在工具输出、日志或示例中。
- 本地 verify、OWASP 扫描、集成测试和真实服务冒烟必须分别报告。源码测试存在不是测试通过。

## 6. 业界参考及边界

- [LangChain 工具目录](https://docs.langchain.com/oss/python/integrations/tools/index)：搜索、代码执行、生产力、浏览器、数据库等类别。
- [MCP 官方参考服务器](https://github.com/modelcontextprotocol/servers)：Filesystem、Fetch、Git、Memory、Time 等；官方注明它们是参考实现，不保证生产级防护。
- [Microsoft Playwright MCP](https://github.com/microsoft/playwright-mcp)：浏览器导航、点击、填写、上传等；它本身不是安全隔离边界。

这些是能力类别参考，不是市场占有率排名，也不是所有 Agent 必须加载的工具全集。
