# 实施前一致性检查

2026-11-17。检查对象为本特性 spec.md、plan.md、tasks.md 与已读取的后端 Controller/DTO；不是全项目 analyze 通过声明。

结论：本特性范围内可实施。用户已明确只读范围，八类查询路径均已有后端实现；不新增模型或工具执行，不依赖 002 生命周期增强，不改变 `.specify/feature.json` 指向的 052。

- 字段语义：会话状态不等同执行结果；配置 Provider 不等同连通；Memory 的 load 不等同完整归档。
- 只读副作用：避开会创建管理台会话的 GET `/agents/{name}/session`。
- 前端采用实际 ApiResponse，不采用 UI Skill 中已过时的 errorCode 示例。
- 发布采用独立 admin-readonly 路径；保留现有管理台和已授权的权限边界。
- 工程验证前置：终端未配置 Java/Maven；已发现 IDE 内 JBR 25，可进一步定位合适工具。前端实施不依赖 JVM，真实后端验收必须单独留证。
