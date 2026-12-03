# 实现方案

基线保持 Java 21、Spring Boot 4.1.1、Spring AI 2.0.1；不变更依赖版本或模块结构。

1. Controller 继续依赖 core 的 `SandboxWhitelist`，调用前要求 `RbacEnforcer` 强制执行策略管理授权。
2. `RbacEnforcer.requirePolicyManagement` 不接受匿名、不沿用全局关闭时的放行路径，
   只在 RBAC 启用时调用现有 `AuthorizationService.decide`。权限矩阵保持唯一来源。
3. 复用现有拒绝审计；专用异常由 `GlobalExceptionHandler` 翻译成 401/403 JSON。
   不修改其他接口的默认开关行为、不更改认证 Filter 的凭证优先级。
4. 管理员通过既有登录接口获得 `oryxos_session`；角色每请求由 `WebUserService` 从存储读取。
   沿用 HttpOnly / SameSite=Strict cookie；不新增跨域配置。POST 发送 application/json。
5. 对既有 Controller 单测加入真实权限对象，HTTP 测试加入实际认证 Filter，存储以替身隔离。

## 宪法与一致性检查（实现前）

- 无新模块、无新表、无新 Provider/Agent 行为；不影响 ReAct、Skill 或双数据库迁移。
- 治理授权复用统一决策点；拒绝审计复用 `AuthzEventRecorder`。
- FR-001～003 对应现有 CRUD；FR-004～005 对应强制授权和 Filter 链路测试；
  FR-006 对应参数边界测试；FR-007 对应保留存储实现和使用文档。
- 未发现本特性规格/方案冲突；052-tool-readiness 保持原状。
