# 任务与验证记录

- [x] T001 核对已有接口、持久化和统一权限矩阵，形成 spec / plan 与实现前一致性检查。
- [x] T002 实现不可由全局开关绕过的策略管理授权，接入三个 Controller 方法和异常映射。
- [x] T003 更新 Controller 与 HTTP 测试，覆盖管理员、拒绝场景、幂等及无副作用（执行结果待 T005）。
- [x] T004 编写管理员配置和 HTTP 调用说明，注明启动合并规则：`docs/SandboxWhitelistApi.md`。
- [x] T005 运行针对性测试与格式/静态检查，记录实际结果和验证范围。

## 已执行验证（2026-11-11）

- Maven 3.9.9；本机 JBR 25.0.2 执行构建，编译参数为 `--release 21`。
- `mvn -pl oryxos-web -am -Dfrontend.skip=true -Dtest=SandboxWhitelistControllerTest,SandboxWhitelistWebMvcTest,PolicyManagementAuthorizationTest,RbacEnforcerTest,ApiKeyAuthFilterTest,RequestActionResolverTest -Dsurefire.failIfNoSpecifiedTests=false test`：通过。
- 6 个测试类合计 72 项，失败 0、错误 0、跳过 0。包含 Controller 7、HTTP 链路 25、强制授权 6，以及既有认证/授权回归 34。
- Web 及其依赖模块的编译、Spotless、Checkstyle 均已通过；`git diff --check` 通过。
- HTTP 测试采用 MockMvc、实际认证 Filter / RBAC 决策点和存储替身，不等同于启动真实服务后的数据库端到端验收。
- `mvn -pl oryxos-web -am -Dfrontend.skip=true -DskipTests verify`：7 个模块全部成功。
  PMD、SpotBugs / FindSecBugs 通过，Web 模块 BugInstance=0、Error=0。
  该命令不重复执行上一条已通过的 72 项测试；OWASP 依赖漏洞扫描按项目默认 `owasp.skip=true` 跳过。
- 本次构建使用临时 Maven Central 镜像配置避免 Spring milestone 仓库的下载等待，未改项目依赖版本或仓库配置。

没有修改实际运行配置或创建账号。前端无改动；本轮不运行前端构建。
