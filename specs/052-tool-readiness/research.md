# Research: Tool 验收与结构化文件处理

日期：2026-10-16。范围：源码、注册、测试、项目规范与依赖声明的只读核对；没有运行 Java 构建。

## D1. 在现有工具链内增量补缺

- **Decision**: 新工具进入 `oryxos-tool`，仍经 ToolRegistry / ToolExecutor 执行；默认不追加到所有 Agent 的工具列表。
- **Rationale**: 保留现有授权、沙箱、审计和模型工具调用机制；符合 TechnicalSolution §6。
- **Alternatives considered**: 重建工具框架、独立模块、Spring AI 自动执行，均不符合本次范围或宪法。
- **Evidence**: [运行时装配](../../oryxos-cli/src/main/java/io/oryxos/cli/OryxOsRuntime.java)、[注册表](../../oryxos-tool/src/main/java/io/oryxos/tool/ToolRegistry.java)。

## D2. CSV 复用成熟解析库；Excel 复用已有 POI

- **Decision**: 提议 Commons CSV 1.14.1，锁定版本；Excel 复用根 POM 的 POI 5.5.1。
- **Rationale**: CSV 的引号、内嵌换行、尾随空字段不能用 split(",") 正确处理；不重复编写通用格式解析器。
- **Alternatives considered**: 让模型拆 CSV、手写完整解析器、外部 Python 服务。前两者正确性/维护成本高，后者增加执行权限与部署依赖。
- **Evidence**: 模块已声明 poi-ooxml；全仓未发现 CSV 解析库或 read_csv/write_csv/read_excel。2026-10-16 读取 [Maven Central 的 1.14.1 POM](https://repo.maven.apache.org/maven2/org/apache/commons/commons-csv/1.14.1/commons-csv-1.14.1.pom) 返回 HTTP 200，artifact/version 相符。
- **Not verified**: 本地编译 API、传递依赖收敛、漏洞结果；必须在任务 T003 核实，不能把 POM 存在等同于可编译或安全。

## D3. 表格使用有界二维文本，不自动猜类型

- **Decision**: 首条记录/首行固定为表头；空或重复表头拒绝；数据用二维字符串数组；支持 offset/limit。CSV 只接受 UTF-8；Excel 只接受无宏、未加密的 xlsx。
- **Rationale**: 保留前导零、空值和列顺序，避免对象键覆盖；分页结果有明确终点。
- **Alternatives considered**: 允许无表头、自动识别分隔符/编码/类型、支持 xls/xlsm。均作为后续显式需求，不扩大第一阶段矩阵。

## D4. 资源限额分为输入、解析与输出三层

- **Decision**: 字节、行列、单元格、ZIP 展开与结果 JSON 分别限额；公式只返回文本，不求值、不访问外部链接。单次返回结果超限明确报错，不截断成无法解析的 JSON。
- **Rationale**: 小体积 xlsx 可能高度压缩，限制返回行数不能防解析内存耗尽。
- **Alternatives considered**: 仅检查文件后缀、仅检查 Files.size、修改 POI 全局静态安全参数来适配每次调用，均不足或存在并发影响。
- **Implementation gate**: 契约阈值须经炸弹、稀疏坐标和超长字符串测试；不能仅相信 ZIP 元数据。API 在实现前查本地版本。

## D5. Excel 导出安全与错误语义是显式兼容性修复

- **Decision**: 保留输入及成功文案，接入 WorkspaceStorage、保留文件守卫、原子写与资源限制；失败经执行器记录为失败。
- **Evidence**: [FormatTools](../../oryxos-tool/src/main/java/io/oryxos/tool/builtin/FormatTools.java) 现用 Path.of 和 Files.newOutputStream，并捕获异常返回文字；[AnnotatedToolAdapter](../../oryxos-tool/src/main/java/io/oryxos/tool/AnnotatedToolAdapter.java) 将返回文字包装为 ok。现有 [FormatToolsTest](../../oryxos-tool/src/test/java/io/oryxos/tool/builtin/FormatToolsTest.java) 仅有基础格式与第一次 sandbox 拒绝测试。
- **Rationale**: 避免新表格工具使用不同的保护边界，也不能让审计把真实失败视作成功。
- **Alternatives considered**: 保持假成功兼容；本方案拒绝，并在任务确认处披露行为变化。其它工具同类缺陷另报，不自动扩大修改。

## D6. 验收必须覆盖真实注册面且不触发外部动作

- **Decision**: tool 模块检查全部本模块工具定义；cli 模块检查真实 toolRegistry 装配，覆盖 Memory/Knowledge 和 A2A 条件分支，MCP 与服务全部使用替身。
- **Rationale**: 现有 OryxToolContractTest 手工夹具遗漏部分工具，schema 非空不等于合法或参数正确。不能为检查清单就启动连接真实 MCP/账号的完整应用。
- **Evidence**: [现有契约测试](../../oryxos-tool/src/test/java/io/oryxos/tool/OryxToolContractTest.java)、[真实注册入口](../../oryxos-cli/src/main/java/io/oryxos/cli/OryxOsRuntime.java)。

## D7. Web 与浏览器后续单独规格化

- **Decision**: Web 复用已有审批/检查点，不把 ask_user 的 CLI 交互直接套在 HTTP 请求上；平台集成优先官方 API，缺少 API 时评估隔离的浏览器 MCP。
- **Evidence**: Web 当前使用 UnsupportedUserInteraction；[044 规格](../044-approval-interaction/spec.md) 已有审批页面/API，但明确不含中途 ReAct 自动续跑、生产 IM 验签。两者必须区分。
- **Rationale**: 用户尚未选择首个平台；现在不能决定账号权限、Cookie 管理、发布动作或自动审批规则。
- **Alternatives considered**: 新建第二套审批、默认开浏览器所有权限、用 UI 自动化绕过验证，均不采用。

## Environment evidence

- 当前 PATH 未找到 java/javap/mvn；默认 Maven POI 缓存和所查项目 JAR 不存在。
- 已查常见 JDK 目录与仓库 mvnw.cmd，未发现；这不是全盘安装扫描结论。
- Specify CLI 与 Git Bash 可用，模板解析成功，项目无 extensions.yml hooks。
- 因此本轮只做规格和静态检查；构建、运行、外部集成与安全扫描结果统一为“未执行”。
