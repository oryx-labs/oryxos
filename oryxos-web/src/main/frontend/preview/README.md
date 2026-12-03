# OryxOS 只读工作空间

原独立 Vue 3 + Vite 预览已接入既有 REST 查询，复用上一级工程的 tokens.css 与 Logo。功能范围见 `specs/054-readonly-console`。原有正式管理台源码不变。

## 本地运行

先按项目已有部署步骤启动 OryxOS `serve`，默认 HTTP 端口 8080。在本目录执行：

当前仓库的后端工作区要求原生 POSIX 文件系统，本次在 Windows 启动 serve 时被该检查拒绝。前端可在 Windows 使用；后端需在满足该约束的环境运行，或先完成 Windows 工作区兼容。具体启动证据见本特性验收记录。

```powershell
npm.cmd ci
npm.cmd run dev
```

打开 http://127.0.0.1:5179/admin/ 。只绑定本机地址；端口占用时使用 `npm.cmd run dev -- --port 5180`。

API 通过同源 `/api` 代理到 `http://127.0.0.1:8080`。其他服务地址可以在启动 Vite 前设置：

```powershell
$env:ORYXOS_API_TARGET = 'http://127.0.0.1:8081'
npm.cmd run dev
```

`npm.cmd run build` 产物在本目录 `dist/`；`npm.cmd run preview` 也使用相同代理配置。环境变量改变后需重启 Vite。后端未启动时显示连接错误，不回退到示例数据。页面请求默认 12 秒超时，仅影响查询等待，不改变 Agent/Tool 的执行超时。

## 数据来源与含义

所有接口使用 `GET /api/v1`，解包 `{code:0,message,data,timestamp}`。

| 页面 | 接口 | 显示范围 |
| --- | --- | --- |
| 概览、Agent | `/profiles` | 已加载 Profile 的名称、描述、Provider、模型与工具绑定 |
| 概览、会话 | `/sessions`、`/sessions/stats` | 最近最多 100 个会话摘要、全部会话统计 |
| 会话详情 | `/sessions/{id}` | 最近最多 100 条消息及工具调用记录 |
| 工具 | `/tools` | 工具注册表的名称、描述 |
| 记忆 | `/agents/{name}/memory` | 后端 readAll 返回的长期记忆上下文 |
| 运行状态 | `/info`、`/health` | Profile 引用的 Provider 名单、HTTP 服务状态 |

会话 `active/archived` 表示活跃/归档，不是任务的运行/成功/失败。Provider 已配置不表示模型连通；健康检查也不调用模型。记忆接口可能裁剪归档内容，不将其称为完整 MEMORY.md 文件导出，显示的是读取时间而非文件修改时间。

页面没有发送任务、执行工具、创建会话、修改记忆或配置的入口。特意不调用会隐式建会话的 `GET /agents/{name}/session`。所有服务文本以纯文本呈现，不执行 HTML 或加载消息中的远程媒体。支持页面与 Agent 搜索、会话本地筛选分页、详情、刷新和窄屏导航。

查询失败会展示后端 message 或可读连接提示，可重试；切换 Agent、关闭详情或卸载组件会取消请求并丢弃迟到结果。401/403 如实显示，不绕过现有服务权限；此版本不增加登录流程。开发服务器热更新使用的 WebSocket 属于 Vite，不是产品的流式功能。

## 打入 Spring 静态资源

```powershell
npm.cmd run build:spring
```

产物落 `oryxos-web/src/main/resources/static/admin-readonly/`，可随后端资源打包。入口为 `/admin-readonly/index.html#overview`，页面使用 hash 导航，刷新无需新增 SPA 回落 Controller。这个目录与原 `static/admin` 分开，防止覆盖现有正式管理台。此命令需在后端打包前执行，现有 Maven 前端任务仍构建原正式管理台。

## 验证

`npm.cmd test` 使用 Node 内置测试运行器验证八类 GET 路径、编码、响应契约、异常、超时、取消及迟到结果隔离；不需要额外测试依赖。`npm.cmd run build` / `build:spring` 检查生产构建。

实际浏览器、后端验证结果与环境限制记录在 `specs/054-readonly-console/acceptance-report.md`。协议测试夹具与隔离测试数据只用于验证，不是用户的业务数据。

可单独用 `node tests/fixture-server.mjs` 在本机 8181 端口启动协议夹具，并让专用测试 Vite 进程的 `ORYXOS_API_TARGET` 指向它。可选参数是场景 JSON 文件路径，支持 `mode: normal/empty/error` 和 `delayMs`。测试结束需停止夹具与专用 Vite；正常页面始终使用真实服务地址。
