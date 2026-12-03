# 实现计划

1. 使用项目内 oryxos-admin-ui 的样式规范，沿用 preview 的 Vue 3 / Vite 工程。
2. 新增独立只读 API 客户端，固定八类查询路径；按实际 DTO 解包与验证，使用 AbortController 管理超时。
3. 新增可取消、拒绝迟到响应的资源状态封装；页面和详情各自显示加载/错误/空值。
4. 用 Profile、SessionSummaryView、ToolView、InfoView 等真实字段替换演示数据，取消模拟任务及虚构统计。
5. 开发和预览通过同源 `/api/v1` 代理，默认后端 `127.0.0.1:8080`；无需改变后端 CORS 或权限配置。
6. 普通构建保留 preview/dist；增加可选 Spring 构建到 static/admin-readonly，使用 hash 导航，保留已有 static/admin。该产物路径是本特性对 UI Skill 默认发布路径的范围适配，避免覆盖现有正式管理台。
7. 分别执行客户端契约、竞态、构建和浏览器检查；尝试现有后端验证，实际限制如实记录。

接口适配说明：UI Skill 的旧 ErrorBody、全局 `/memory` 描述，以当前 ApiResponse 和按 Agent 的记忆接口为准，不修改原 Skill。没有 Java 业务代码变更需求，不新建第二套后端、引擎或异常处理器。
