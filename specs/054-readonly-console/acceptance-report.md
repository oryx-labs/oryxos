# 054 只读管理台验收记录

日期：2026-11-17。仅本特性验收，不代表其余规格或全项目安全检查全部通过。

## 已完成

| 检查 | 结果 | 证据与边界 |
| --- | --- | --- |
| 客户端协议与竞态 | 18/18 通过 | `preview/tests/api.test.js`、`resource.test.js`；八类 GET、编码、响应格式、400/401/403/404/503、非 JSON、超时、取消、重试与迟到结果隔离 |
| Vite 生产构建 | 通过 | 普通构建 `preview/dist/`；Spring 构建 `resources/static/admin-readonly/` |
| 既有后端接口测试 | 33/33 通过 | SessionApiControllerTest、AgentApiControllerTest、ToolApiControllerTest、GlobalExceptionHandlerTest；MockMvc 控制器级测试，不等同完整 serve |
| 只读接口冒烟 | 1/1 通过 | WebSmokeIT：health/info/profiles/tools/memory 路由和 ApiResponse 信封；同样为 standalone MockMvc，不是整机启动 |
| 浏览器查询展示 | 通过，协议夹具 | 概览、会话分页/筛选/搜索、消息与工具调用详情、Profile 模型/工具信息、工具详情、记忆切换、状态页 |
| 文本显示 | 通过 | 消息 `<img ...>` 和记忆 `<script>` 显示为文本，没有执行或加载远程媒体 |
| 加载/空/错误 | 通过 | 延迟时显示加载；空列表、空记忆有占位；503 显示后端 message；重试恢复；真实后端未启动时出现代理连接错误 |
| 快速切换与关闭 | 通过 | 浏览器连续切换记忆后显示最后所选 Agent；单测验证迟到结果/迟到错误不能回写、关闭请求被取消 |
| 桌面/窄屏 | 通过 | 浏览器默认桌面尺寸与 390×844；手机导航可开关，表格容器横向滚动，未撑宽整页；测试后已恢复 viewport |
| 键盘与浏览器错误 | 通过 | Ctrl+K 搜索、Escape 关闭；协议测试浏览器无捕获到的 JS error/warn |
| 查询边界 | 通过 | 测试服务器收到 28 条请求，全部 GET；没有 `/agents/{name}/session`，没有模型或工具执行 |

测试机器使用 Node 24.19.0、Maven 3.9.9、JetBrains Runtime 25.0.3（编译目标仍为 Java 21）。没有更改项目 Java / Boot / AI 技术基线。Maven 的工具与仓库镜像配置仅在临时目录使用，没有修改用户全局设置。

## 真实服务验证

**整包构建通过；原生 Windows serve 启动失败，完整前后端联调未完成。**

执行 `mvn -pl oryxos-boot -am -Dfrontend.skip=true -DskipTests package`，30 个 reactor 项全部成功，生成 `oryxos-boot/target/oryxos-boot-0.1.6-RELEASE.jar`。此命令只证明编译/打包，不计为全仓测试通过。

随后从临时隔离工作区启动 JAR 的 `serve --port 8080`，使用独立 SQLite 路径、mock Provider 与无渠道/无定时任务的测试 Agent 配置。启动在既有工作区能力检查处失败：

```text
Built-in workspace providers require a native POSIX filesystem
WorkspaceCapabilityProbe.requireNativePosix
LocalWorkspaceStorageProvider.open
WorkspaceStorageConfiguration.workspaceStorage
```

根因在 `oryxos-core/src/main/java/io/oryxos/core/workspace/WorkspaceCapabilityProbe.java:17`：内置工作区要求默认文件系统支持 POSIX 属性；原生 Windows 不满足。`local` 和 `shared-posix` 内置实现均要求该能力，不能仅改一个配置就绕过。

本机 `wsl --list --quiet` 未列出发行版；`wsl --status` 明确报告 WSL2 因未启用虚拟化无法启动，WSL1 组件也未启用。没有改动系统虚拟化、安装 Linux 发行版、关闭能力检查或修改工作区安全约束。

临时验证文件位于 `%TEMP%/oryxos-readonly-integration`，启动日志位于 `%TEMP%/oryxos-readonly-tools/serve.log`。没有导入测试会话、调用模型或运行工具；临时会话种子脚本未执行。当前没有 Spring 服务监听 8080。已交付页面默认仍代理真实地址，不自动接入协议替身。

下一项前置工作：在符合现有 POSIX 要求的后端环境启动服务，或者另立 Windows 工作区兼容规格并实现/验证后再联调。该问题在后端启动阶段，和这次前端查询接线分开处理。

## 可复现命令

在 `oryxos-web/src/main/frontend/preview`：

```powershell
npm.cmd test
npm.cmd run build
npm.cmd run build:spring
```

在仓库根目录（需 Maven 3.8+、JDK 21+）：

```powershell
mvn -pl oryxos-web -am -Dfrontend.skip=true -Dtest=SessionApiControllerTest,AgentApiControllerTest,ToolApiControllerTest,GlobalExceptionHandlerTest -Dsurefire.failIfNoSpecifiedTests=false test
mvn -pl oryxos-web -am -Dfrontend.skip=true -Dtest=WebSmokeIT -Dgroups=integration -DexcludedGroups= -Dsurefire.failIfNoSpecifiedTests=false test
```

`frontend.skip` 只跳过既有正式管理台的 Maven 前端流程；本次只读工程的测试/构建已单独执行。

## 截图与发布路径

- `preview/screenshots/readonly-desktop-fixture.jpg`：桌面协议测试数据。
- `preview/screenshots/readonly-mobile-fixture.jpg`：窄屏记忆页协议测试数据。
- 旧 `overview.jpg` 是之前的模拟演示截图，不作为本次验收证据。
- Spring 入口 `/admin-readonly/index.html#overview`；hash 导航无需新增 Controller。
- 正常开发/预览代理默认指向真实服务 `127.0.0.1:8080`；协议夹具与测试 Vite 进程已停止，不作为交付运行服务。
- 本次保留的开发预览为 `http://127.0.0.1:5180/admin/`（5179 已由之前的预览占用）；后端未运行时展示连接错误。

## 本次范围外

发送任务、模型推理、取消/FIFO、工具执行、写记忆、认证界面、RBAC、SSE、WebSocket 产品功能、完整全仓测试与真实外部 Provider 探活。不修改既有引擎、业务 Controller 或统一异常出口。
