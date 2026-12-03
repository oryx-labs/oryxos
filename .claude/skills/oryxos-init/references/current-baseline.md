# OryxOS 当前工程基线

本参考描述当前仓库的工程地基。它用于 Skill 的 `audit`、`plan`、`apply` 与 `verify` 模式；实施前仍应读取目标分支的实际配置，不能把本文件当作版本锁定来源。

## 事实来源与技术基线

- 根 `pom.xml` 是 Maven 版本、模块和插件配置的唯一事实来源。
- 当前基线：Java 21、Spring Boot 4.1.1、Spring AI 2.0.1。
- 当前 reactor 有 29 个模块；模块清单只从根 POM 的 `<modules>` 读取，不能复用早期九模块或十四模块描述。
- 持久化使用 Flyway，迁移目录为 `db/migration/{vendor}`，覆盖 SQLite 与 PostgreSQL；不得恢复手工建表或单一数据库假设。
- `constitution.md` 规定业务架构约束；本 Skill 只维护这些约束所需的工程支撑，不替代业务特性规格。

## 已有运行时地基

| 领域 | 当前口径 | 核对位置 |
| --- | --- | --- |
| HTTP | Spring MVC、Java 21 虚拟线程、8080、优雅停机、反向代理头 | `oryxos-web/pom.xml`；`oryxos-boot/src/main/resources/application.yml` |
| 日志 | SLF4J；开发彩色控制台，`prod` 单行 JSON；`traceId` 写入 MDC | `oryxos-boot/src/main/resources/logback-spring.xml`；`oryxos-core/.../TraceContext.java` |
| 监控 | Actuator、Prometheus、liveness/readiness、数据库和工作区 readiness；OTLP metrics 默认关闭 | `oryxos-boot/pom.xml`；`application.yml` |
| API | Springdoc 已接入；`/v3/api-docs` 和 `/swagger-ui.html` 默认关闭；REST 使用 `/api/v1`、`ApiResponse`、`GlobalExceptionHandler` | `oryxos-web`；`application.yml` |
| 追踪与审计 | Agent 处理的 trace 关联日志、LLM/Tool 审计与响应/SSE；审计表是业务硬约束 | `oryxos-core`、`oryxos-storage`、`oryxos-web` |

审计时应区分“某个 Agent 调用链已有 trace”与“每一个 HTTP 请求都有统一 correlation header”。如果产品要求后者，作为独立补缺项设计，不要误称为当前全局行为。

## 代码质量与安全门禁

| 类别 | 当前机制 | 执行位置 |
| --- | --- | --- |
| 格式 | Spotless + google-java-format；移除未使用 import | Maven validate；本地 pre-commit 配置 |
| 风格 | Checkstyle 的 Google checks，覆盖测试源码 | Maven validate |
| 静态分析 | PMD 7 自定义规则集 | Maven verify |
| 缺陷/安全 | SpotBugs + FindSecBugs | Maven verify |
| 测试/覆盖率 | JUnit、JaCoCo；聚合行覆盖率下限由 POM 定义 | Maven verify / CI |
| 依赖漏洞 | OWASP Dependency-Check；本地默认跳过，CI 单独聚合扫描并设 CVSS 门槛 | CI `dependency-check` 作业 |
| 密钥 | Gitleaks 全 Git 历史扫描 | CI `gitleaks.yml` |
| SAST | CodeQL Java/Kotlin，推送、PR 和定时执行 | CI `codeql.yml` |
| 容器 | Trivy；CRITICAL 阻断，HIGH 报告 | CI `trivy-image` 作业 |
| 供应链 | CycloneDX aggregate SBOM、Dependabot | CI / `.github/dependabot.yml` |

当前 PMD 7 基线不兼容旧 `p3c-pmd` 规则包。不要为了让文档出现“阿里 P3C”而重新加入 PMD 6 依赖。需要吸收的阿里规范，应通过 PMD 7 自定义规则、测试或工程文档表达。

## 文档与开发者工作流

- `.editorconfig` 统一 UTF-8、LF、缩进和尾随空白的基础约束。
- `.pre-commit-config.yaml` 当前提供 Spotless 格式化与检查；安装属于开发者本地动作。
- `.githooks/pre-push` 当前保护与上游的 OWASP/POM 基线同步，不应被质量 Hook 覆盖。
- `CLAUDE.md`、贡献指南和本 Skill 中若出现旧版本、旧模块数或 P3C 描述，审计报告应列为“文档漂移”，并在经授权后同步修正。

建议把人可读的细则收敛到 `docs/EngineeringStandards.md`：Java 规则、API 版本/错误码/分页、日志脱敏、trace、幂等、超时、测试与安全例外流程。POM 和 CI 仍是机器可执行的最终门禁。

## 验证阶梯

按风险与时间从低到高执行，不把耗时的网络扫描塞进每次本地编辑：

1. `mvn -B clean verify`：格式、静态分析、测试与覆盖率等常规门禁。
2. 需要验证依赖安全时，使用与 CI 相同的 Dependency-Check 聚合方式；明确网络源与缓存可能带来的耗时。
3. 需要运行时验证时，启动 boot 模块，检查 health/readiness、受控 Prometheus 与本地临时开启的 OpenAPI 页面。
4. 涉及发布或镜像时，依赖现有 CI 的 Docker、Trivy、SBOM、Helm 和集成测试作业；除非用户明确要求，不要把发布动作包含在本 Skill 的初始化流程中。
