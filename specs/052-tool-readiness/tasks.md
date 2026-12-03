# Tasks: Tool 验收与结构化文件处理

**Input**: [spec.md](spec.md)、[plan.md](plan.md)、[research.md](research.md)、[data-model.md](data-model.md)、[工具契约](contracts/tabular-tools.md)。

**Status**: 待用户确认。以下 **26 项全部未执行**；文档完成不计作实现任务完成。先进行只读一致性分析，不能跳过任务确认直接写代码。

**Tests**: 规格明确要求自动化测试与安全验证，测试先于或伴随实现；不删断言、不改阈值来绕过失败。路径均为仓库相对路径。

## Phase 1: Setup

- [ ] T001 确认本任务清单，保护工作树已有修改，创建独立实现分支；定位或经授权配置 JDK 21/Maven，按 `specs/052-tool-readiness/quickstart.md` 记录版本与未修改代码的基线结果到 `specs/052-tool-readiness/acceptance-report.md`。（FR-003）
- [ ] T002 核对 `specs/002-react-loop/contracts/react-loop.md` 与 `oryxos-core/src/main/java/io/oryxos/core/agent/ToolExecutor.java` 的取消/超时依赖；将不一致写入 `specs/052-tool-readiness/acceptance-report.md`，存在未实现的前置契约则停下，不改核心或覆盖 002。（FR-010、FR-011）
- [ ] T003 在 `pom.xml` 和 `oryxos-tool/pom.xml` 锁定已确认的 Commons CSV 1.14.1；用解析后的依赖核实 CSV/POI 读取 API、传递版本与安全检查，证据写入 `specs/052-tool-readiness/research.md`；无法验证时停下。（FR-004、FR-005、FR-007）

## Phase 2: Foundational

- [ ] T004 为 `oryxos-tool/src/test/java/io/oryxos/tool/builtin/TabularFileAccessTest.java` 编写读写拒绝、保留文件、符号链接、存储提供方、输入增长、预提交取消、原子写失败保全测试；用临时目录与可控替身，不碰真实工作区。（FR-007、FR-009、FR-010）
- [ ] T005 实现 `oryxos-tool/src/main/java/io/oryxos/tool/builtin/TabularFileAccess.java` 与 `TabularLimits.java`，复用已有守卫、WorkspaceStorage 与 AtomicFiles；不改 core 公共契约，不声称消除全部 TOCTOU 风险。（FR-007、FR-009、FR-010）

## Phase 3: US1 — 现有工具验收 (P1)

**独立验收**：全部现有工具的定义/装配条件可以对账；不连接真实 MCP、模型或渠道；Excel 导出安全拒绝和 IO 失败在执行链中记录为失败。

- [ ] T006 [P] [US1] 扩充 `oryxos-tool/src/test/java/io/oryxos/tool/OryxToolContractTest.java`，覆盖本模块全部内置工具定义；验证 Schema 可解析、字段/required 正确、工具名唯一，保留既有断言。（FR-001、FR-002）
- [ ] T007 [P] [US1] 新增 `oryxos-cli/src/test/java/io/oryxos/cli/ToolRegistryAssemblyTest.java`，调用真实注册方法并替换外部依赖，核对 Memory/Knowledge、A2A 有/无客户端分支和 MCP 增删；禁止真实 connectAll 出网。（FR-001、FR-002、FR-012）
- [ ] T008 [US1] 扩充 `oryxos-tool/src/test/java/io/oryxos/tool/builtin/FormatToolsTest.java`：成功文件重读、默认/指定表名、所有字符串单元格、非法表结构、资源上限、保留文件、二次拒绝及故障保全；旧失败文字断言替换为更严格的异常＋零写入断言。（FR-007、FR-008、FR-009、FR-010、FR-011）
- [ ] T009 [US1] 按兼容约定修复 `oryxos-tool/src/main/java/io/oryxos/tool/builtin/FormatTools.java` 的 export_excel，并在 `oryxos-cli/src/main/java/io/oryxos/cli/OryxOsRuntime.java` 传入存储依赖；保留旧构造入口所需兼容，修复错误字符串假成功。（FR-008、FR-009、FR-010、FR-011、FR-012）
- [ ] T010 [US1] 运行已有文件、HTTP、搜索、Shell、代码执行、通知、记忆、知识、交互、协作和策略测试，更新 `docs/ToolInventoryAndRoadmap.md` 与 `specs/052-tool-readiness/acceptance-report.md` 的逐组证据；发现其它工具缺陷单列，不暗改范围。（FR-001、FR-003）

## Phase 4: US2 — 结构化读取 (P1)

**独立验收**：CsvToolsTest 与 ExcelToolsTest 的本地样本通过；不依赖 CSV 输出已完成或真实大模型调用。

- [ ] T011 [P] [US2] 在 `oryxos-tool/src/test/java/io/oryxos/tool/builtin/CsvToolsTest.java` 先写 CSV 读取测试：中文/BOM/引号/内嵌换行/前导零/空值、分页、非法编码、空或重复表头、列数错误、超限与页外错误。（FR-004、FR-006、FR-007）
- [ ] T012 [P] [US2] 在 `oryxos-tool/src/test/java/io/oryxos/tool/builtin/ExcelToolsTest.java` 先写 xlsx 测试：多表、空/稀疏单元格、固定格式、公式只读、合并单元格拒绝、伪装/宏/加密/损坏文件、ZIP 炸弹/实际展开限额/重复条目/外部实体、分页与超限。（FR-005、FR-006、FR-007）
- [ ] T013 [US2] 实现 `oryxos-tool/src/main/java/io/oryxos/tool/builtin/CsvTools.java` 的 read_csv，按有界契约验证整表结构后返回 TablePage；失败抛入既有通道。（FR-004、FR-006、FR-007、FR-009）
- [ ] T014 [US2] 实现 `oryxos-tool/src/main/java/io/oryxos/tool/builtin/ExcelTools.java` 的 read_excel；核实版本 API、不执行公式、不给请求修改全局安全参数，遵守输入/解压/结果限制。（FR-005、FR-006、FR-007、FR-009）
- [ ] T015 [US2] 在 `oryxos-cli/src/main/java/io/oryxos/cli/OryxOsRuntime.java` 注册 CSV/Excel 容器，补充 `oryxos-cli/src/test/java/io/oryxos/cli/ToolRegistryAssemblyTest.java` 和 tool 模块契约样本；阶段定义数为 32，不改任何真实 AGENT.md。（FR-002、FR-012）

## Phase 5: US3 — 安全输出 (P2)

**独立验收**：仅安全文本的 CSV 往返数据一致，危险公式转义有计数，导出失败保留原文件；先用本地样本，不发外部消息。

- [ ] T016 [US3] 扩充 `oryxos-tool/src/test/java/io/oryxos/tool/builtin/CsvToolsTest.java`，先验证写入 BOM/CRLF/引号、矩形表、普通文本往返、危险公式及前导空白、转义计数、取消/失败保全和输出大小上限。（FR-007、FR-008、FR-010）
- [ ] T017 [US3] 在 `oryxos-tool/src/main/java/io/oryxos/tool/builtin/CsvTools.java` 实现 write_csv 与 CsvWriteResult，明确覆盖写、默认公式防护和原子发布，不提供绕过防护的输入项。（FR-007、FR-008、FR-009、FR-010）
- [ ] T018 [US3] 在 `oryxos-tool/src/test/java/io/oryxos/tool/builtin/ExcelToolsTest.java` 补充已有 export_excel → read_excel 兼容回归，验证字符串公式不被计算、数据与默认工作表一致。（FR-005、FR-008、FR-012）
- [ ] T019 [US3] 更新 `oryxos-cli/src/test/java/io/oryxos/cli/ToolRegistryAssemblyTest.java` 的最终 33 定义和逐项 Schema 样本；写出 `specs/052-tool-readiness/quickstart.md` 的样本任务步骤，不自动给 Agent 开权限。（FR-002、FR-008、FR-012）

## Phase 6: Polish & Cross-Cutting

- [ ] T020 新增 `oryxos-tool/src/test/java/io/oryxos/tool/builtin/TabularExecutionTest.java`，经注解适配器与 ToolExecutor 验证新增工具和 export_excel 的成功、非法输入、策略拒绝、沙箱拒绝、IO 失败与审计状态/次数。（FR-002、FR-011）
- [ ] T021 使用 `oryxos-core/src/test/java/io/oryxos/core/agent/ToolExecutorTest.java` 及新表格测试验证当前取消/超时传播、预提交停止和迟到结果规则；记录结果到 `specs/052-tool-readiness/acceptance-report.md`，依赖未落地则停止放行。（FR-010、FR-011）
- [ ] T022 更新 `docs/ToolInventoryAndRoadmap.md` 与 `specs/052-tool-readiness/quickstart.md`，将新增定义、启用前提、样本、兼容修复和仍未验证的外部项逐条说明；不得把后续 Web/浏览器阶段标为完成。（FR-001、FR-003、FR-012）
- [ ] T023 按 `specs/052-tool-readiness/quickstart.md` 运行定向 reactor verify 与全量 clean verify，保留实际结果到 `specs/052-tool-readiness/acceptance-report.md`；失败不放宽规则、不删测试。（FR-003、SC-002、SC-003、SC-004）
- [ ] T024 对照 `.github/workflows/ci.yml` 跑适用的 boot 集成测试和存储/权限回归，结果写入 `specs/052-tool-readiness/acceptance-report.md`；SQLite/PostgreSQL 有差异时分别记录，未运行者不标通过。（FR-003、FR-011、SC-004）
- [ ] T025 对照 `.github/workflows/` 的 OWASP、Gitleaks、CodeQL、Trivy/SBOM 门禁收集当前变更的适用结果到 `specs/052-tool-readiness/acceptance-report.md`；OWASP 显式开启，其它无法本地运行的 CI 项列为待验证，不自动 commit/push 触发。（FR-003、SC-004）
- [ ] T026 汇总 `specs/052-tool-readiness/acceptance-report.md`：需求映射、失败/跳过/未运行原因、版本、命令、变更范围与外部人工项；所有必需门禁真实通过才标本特性完成，否则保留未完成状态。（FR-003、SC-001、SC-002、SC-003、SC-004）

## Dependencies & Execution Order

1. T001–T003 → T004–T005 → US1 → US2 → US3 → T020–T026。
2. US2 的读 CSV/读 Excel 在公共守卫通过后可并行；首次实现仍先完成 US1 的基线与安全修复。
3. US3 的 Excel 回归依赖 T009/T014；CSV 输出依赖公共守卫及 CSV 读取供往返验收。
4. 注册计数按阶段 30 → 32 → 33；a2a_send 是否实际注册独立断言，MCP 名称不固定。
5. 未授权的系统安装、真实外部服务/账号操作、未声明契约变化，均须另行确认。

## Parallel Examples

- US1：T006（tool 契约测试）与 T007（cli 装配测试）可独立编写，不运行真实连接。
- US2：T011（CSV 测试）与 T012（Excel 测试）可独立编写；T013/T014 各依赖对应测试和公共守卫。
- US3：本阶段修改共享 CSV 源码/测试，按 T016→T017 串行；不为并行而同时编辑同一文件。

## Coverage

| 需求 | 任务 |
| --- | --- |
| FR-001 | T006、T007、T010、T022 |
| FR-002 | T006、T007、T015、T019、T020 |
| FR-003 | T001、T010、T022、T023、T024、T025、T026 |
| FR-004 | T003、T011、T013 |
| FR-005 | T003、T012、T014、T018 |
| FR-006 | T011、T012、T013、T014 |
| FR-007 | T003、T004、T005、T008、T011、T012、T013、T014、T016、T017 |
| FR-008 | T008、T009、T016、T017、T018、T019 |
| FR-009 | T004、T005、T008、T009、T013、T014、T017 |
| FR-010 | T002、T004、T005、T008、T009、T016、T017、T021 |
| FR-011 | T002、T008、T009、T020、T021、T024 |
| FR-012 | T007、T009、T015、T018、T019、T022 |
| SC-001 | T006、T007、T010、T022、T026 |
| SC-002 | T011–T020、T023、T026 |
| SC-003 | T004、T008、T012、T016–T018、T020、T021、T023、T026 |
| SC-004 | T001、T023、T024、T025、T026 |

## Task confirmation checkpoint

本次需要确认的方案内容：新增三个工具及上述资源限额；采用 Commons CSV 1.14.1；修复 export_excel 的路径保护与失败语义；Web/浏览器留在后续阶段。确认不等于所有门禁已通过：实现前仍须解决构建环境和 002 取消/超时依赖。

当前没有执行任务、运行真实 Tool、安装依赖或自动提交代码。
