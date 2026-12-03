# Implementation Plan: Tool 验收与结构化文件处理

**Branch**: 当前 `main`，仅文档；实现前创建独立分支。**Date**: 2026-10-16。**Spec**: [spec.md](spec.md)。

**Status**: 设计与任务待确认；无实现放行。当前缺少可调用的 Java/Maven，本地依赖 API、编译、测试和安全扫描均未验证。

## Summary

先对 30 个已有工具定义及真实注册条件做自动化对账，修复 Excel 导出的保护边界与失败语义，再增量加入 `read_csv`、`write_csv`、`read_excel`。全部通过原有 ToolRegistry / ToolExecutor 链路执行；不新增模块、不重写 ReAct、不新增数据库表或 REST 接口。

Web 人工确认与平台 API／浏览器接入只写入 [路线图](../../docs/ToolInventoryAndRoadmap.md)，本特性不实现、不配置账号。

## Technical Context

| 项目 | 方案 |
| --- | --- |
| Language / runtime | Java 21；同步执行＋既有虚拟线程模型 |
| Framework | 根 POM：Spring Boot 4.1.1、Spring AI 2.0.1；Spring AI 只做协议转换与 Tool Schema |
| Excel | 复用已声明的 Apache POI 5.5.1；读取 API 签名在实现前以本地解析依赖核实 |
| CSV | 拟新增 Apache Commons CSV 1.14.1；已确认 Maven Central POM 存在，尚未解析/审计依赖。不得自行升级或另换库 |
| Storage | 既有 WorkspaceStorage＋NIO Path＋AtomicFiles；保留 SQLite/PostgreSQL/Flyway，当前无迁移 |
| Testing | JUnit 5、Mockito、临时目录/本地替身；工具、核心、记忆、知识、装配、审计回归；真实外部服务单列 |
| Target | Windows / Linux；软链接权限不足的测试明确标记跳过，并要求 Linux CI 覆盖 |
| Quality | 按根 POM 和 CI 的 Spotless、Checkstyle、PMD 7、SpotBugs/FindSecBugs、JaCoCo 与单测执行；OWASP 单独运行，不能以默认 verify 代替 |
| Scope | 当前 30 定义；完成后计划为 33 定义，其中 a2a_send 仍为条件注册；外部 MCP 单独计数 |
| Resource bounds | 文件 10 MiB；表 10,000 数据行、256 列、100,000 数据单元格；分页默认 200、最多 1,000 行；JSON 结果 1 MiB；详见契约 |

## Constitution Check

| 原则 | 设计前/后检查 |
| --- | --- |
| I–III 自有循环、Spring AI 边界、Provider 映射 | 不增加模型调用路径；工具只由既有执行器调度 |
| IV Skill 渐进披露 | 不新增 use_skill，不把技能正文注册为 Tool |
| V 审计 | 新工具与 Excel 导出错误经现有失败通道记录；禁止错误字符串被标成功 |
| VI 安全 | 真实路径、保留文件、工作区提供方、文件限额；不启用任意进程或浏览器权限 |
| VII 同步执行 | 不引入 Reactor、CompletableFuture 或自建后台任务模型 |
| VIII 状态外置 | 输出写既有工作区；无新增进程内持久状态或数据库表 |
| IX 企业范围 | Web 审批、平台集成、隔离与分布式演进保留在路线图 |
| 开发流程 | 一次一个特性；tasks 后确认；只读 analyze 无阻塞后才允许实现 |

技术文档中旧 Boot 3.x／Alibaba／P3C 名称与当前 POM 存在历史漂移。依用户已经确认的技术基线对齐决定，采用当前 POM/CI；不删除既有门禁，也不改动用户尚未提交的宪法或 002 文档。文档门禁不代替代码验收。

## Project Structure

### Documentation

- `docs/ToolInventoryAndRoadmap.md`：总清单、现状、后续阶段与来源。
- `specs/052-tool-readiness/`：spec、plan、research、data-model、contracts/tabular-tools、quickstart、tasks、checklists/requirements。
- `specs/052-tool-readiness/acceptance-report.md`：实现阶段才生成，记录实测证据；本轮不生成“已验收”报告。

### Planned source changes

| 路径 | 职责 / 变更 |
| --- | --- |
| `pom.xml`、`oryxos-tool/pom.xml` | 声明并锁定 Commons CSV；其它既有依赖不升级 |
| `oryxos-tool/src/main/java/io/oryxos/tool/builtin/TabularFileAccess.java`（新增） | 模块内表格 IO 守卫：复用既有路径解析、保留文件保护、大小限制、预提交检查；不另造存储或权限模型 |
| `oryxos-tool/src/main/java/io/oryxos/tool/builtin/TabularLimits.java`（新增） | 契约限制常量；首版不新增配置键 |
| `oryxos-tool/src/main/java/io/oryxos/tool/builtin/CsvTools.java`（新增） | read_csv / write_csv，固定 CSV 方言与公式安全转义 |
| `oryxos-tool/src/main/java/io/oryxos/tool/builtin/ExcelTools.java`（新增） | read_excel，有界 OOXML 检查与不执行公式的读取 |
| `oryxos-tool/src/main/java/io/oryxos/tool/builtin/FormatTools.java` | export_excel 接入工作区/原子写/限额；错误抛给执行器，成功结果兼容 |
| `oryxos-cli/src/main/java/io/oryxos/cli/OryxOsRuntime.java` | 只增加两个注解工具容器并向 FormatTools 传入存储；不改变已有 Agent 工具绑定 |
| `oryxos-tool/src/test/java/io/oryxos/tool/` | 既有工具契约补强；新增表格与路径/失败安全测试 |
| `oryxos-cli/src/test/java/io/oryxos/cli/ToolRegistryAssemblyTest.java`（新增） | 真实注册方法测试，MCP connectAll 和所有外部服务使用替身；不启动真实账号服务 |
| `oryxos-tool/src/test/java/io/oryxos/tool/builtin/TabularExecutionTest.java`（新增） | 通过适配器＋ToolExecutor 验证状态、策略与审计，不只直调 Java 方法 |

结构遵守 TechnicalSolution §6 的工具模块合并设计；工具抽象、执行器与存储契约保持不变。辅助类限制在 builtin 包内，避免扩大公共契约。

## Delivery sequence

1. 确认任务；准备独立分支与可用 JDK 21/Maven；记录未修改代码的基线结果。
2. 记录所有工具及测试状态；补足全量契约/真实装配测试；修复 export_excel 保护及失败语义。
3. 核实 Commons CSV / POI API 后，先写测试，再实现 CSV 与 Excel 读取。
4. 实现 CSV 输出、公式安全、失败原子性；接入真实注册面与执行审计。
5. 跑定向测试、完整 verify、CI 专项检查；更新清单和真实验收报告。

## Compatibility and stop conditions

- 保留现有 30 个工具名、输入结构；`export_excel` 保留 `paramsJson` 与其 `file_path/sheet_name/headers/rows` 字段、默认 `Sheet1`、字符串单元格及成功文案。
- **明确行为修复**：export_excel 非法输入/拒绝/IO 失败不再以成功字符串返回，而是走失败 ToolResult/审计。旧的“直接调用返回失败文字”测试将改为验证异常与执行链失败，并保留/加强“零写入”断言；不能仅删断言让检查变绿。
- 原子写拒绝不支持的文件系统；不得声称消除所有并发软链接替换风险。每个真实 IO 前复检，威胁边界仍是项目现有沙箱与工作区管理约束。
- 取消/超时不另定默认：沿用已确认的“平台上限 > Tool 策略 > Agent 配置 > 60 秒”；在本工具可控循环和发布前检查中断。实际 deadline/取消传播必须用集成测试验证；若 002 契约尚未落地，标记依赖失败并停下，不暗改核心或给出通过结论。
- 不改 `format_sql` 等其它工具的公共失败语义；基线测试发现同类问题要列为独立缺陷，整体验收不得据此标绿。
- 第三方 API 无法从本地解析依赖核实、需要额外依赖或公共契约变化时停下报告。
- 无 hooks 配置；Spec-Kit 使用现有模板。`update-agent-context` 脚本当前不在仓库，不伪称运行过；本轮只在 plan 记录上下文，不自动覆盖 CLAUDE.md。

## Complexity Tracking

无新增模块、数据库、REST 或框架；新增一个 CSV 库与三项工具契约。新增依赖及 export_excel 失败语义调整均列入任务确认范围，不作为已经批准实现的事实。
