# 011 验收报告：动态管理 Agent（第 30 节）

**验收日期**：2026-11-30
**验收方式**：方案 A —— 以现有实现为准，只做验收收尾，不改业务代码
**结论**：**PASS（通过）**。课件 §5 的最终交付物已全部存在并可运行；全量 `mvn clean verify`（全量构建校验）与真实 8080 读写闭环均通过。剩余项仅为需要真实模型 / 真实回调的人工冒烟，见文末。

---

## 1. 验收环境

| 项 | 值 |
|---|---|
| 构建 / 运行机 | 局域网 Mac mini（`zixufu@192.168.1.70`，`~/oryxos`） |
| 操作系统 / 架构 | macOS（Apple Silicon） |
| JDK | 21.0.2 |
| Maven | 3.9.x（Mac 本地 `mvn`） |
| 服务端 | `oryxos-boot-0.1.6-RELEASE.jar serve`，监听 `:8080` |
| Windows 角色 | 只做代码阅读、规格与报告编辑；不参与构建和运行（原生 `serve` 被 `WorkspaceCapabilityProbe.requireNativePosix`（POSIX 工作区检查）拒绝） |

---

## 2. 课件 §5 交付物对账

课件第 30 节 §5“实现回写”是最终口径：**取消** `POST /agents/generate`，创建改为脚手架，生成改为 `generate-files` 两段式。

| 交付物 | 实现位置 | 状态 |
|---|---|---|
| `POST /api/v1/agents` 创建（`{name, description}` 脚手架） | [AgentApiController.java:242](../../oryxos-web/src/main/java/io/oryxos/web/controller/AgentApiController.java#L242) | ✅ |
| `GET /api/v1/agents` 列表 | [AgentApiController.java:267](../../oryxos-web/src/main/java/io/oryxos/web/controller/AgentApiController.java#L267) | ✅ |
| `GET /api/v1/agents/{name}` 详情 | [AgentApiController.java:276](../../oryxos-web/src/main/java/io/oryxos/web/controller/AgentApiController.java#L276) | ✅ |
| `PUT /api/v1/agents/{name}` 更新 | [AgentApiController.java:285](../../oryxos-web/src/main/java/io/oryxos/web/controller/AgentApiController.java#L285) | ✅ |
| `DELETE /api/v1/agents/{name}` 删除（归档） | [AgentApiController.java:294](../../oryxos-web/src/main/java/io/oryxos/web/controller/AgentApiController.java#L294) | ✅ |
| `POST /api/v1/agents/{name}/generate-files` 生成预览 | [AgentApiController.java:474](../../oryxos-web/src/main/java/io/oryxos/web/controller/AgentApiController.java#L474) | ✅ |
| `POST /api/v1/agents/{name}/files` 确认落盘 | [AgentApiController.java:498](../../oryxos-web/src/main/java/io/oryxos/web/controller/AgentApiController.java#L498) | ✅ |
| `GET /api/v1/agents/{name}/memory`（记忆跟 Agent 走） | [AgentApiController.java:376](../../oryxos-web/src/main/java/io/oryxos/web/controller/AgentApiController.java#L376) | ✅ |
| `GET /api/v1/agents/{name}/session`（固定管理台会话） | [AgentApiController.java:383](../../oryxos-web/src/main/java/io/oryxos/web/controller/AgentApiController.java#L383) | ✅ |
| `POST /api/v1/agents/{name}/session/messages` | [AgentApiController.java:395](../../oryxos-web/src/main/java/io/oryxos/web/controller/AgentApiController.java#L395) | ✅ |
| `POST /api/v1/workspace/file` 受控写 | [WorkspaceApiController.java:188](../../oryxos-web/src/main/java/io/oryxos/web/controller/WorkspaceApiController.java#L188) | ✅ |
| 配置键 `oryxos.author.provider` / `oryxos.author.model` | [OryxOsRuntime.java:453](../../oryxos-cli/src/main/java/io/oryxos/cli/OryxOsRuntime.java#L453) | ✅（课件 §5 口径；原 tasks 的 `oryxos.generate.*` 已废止） |
| `AgentLifecycleService` 生命周期 | [AgentLifecycleService.java](../../oryxos-core/src/main/java/io/oryxos/core/agent/AgentLifecycleService.java) | ✅ |
| `WorkspaceWatcher` 实时监听（免重启） | [WorkspaceWatcher.java](../../oryxos-core/src/main/java/io/oryxos/core/agent/WorkspaceWatcher.java) | ✅ |
| 管理台前端（Agent 管理 + 工作区浏览器） | [App.vue](../../oryxos-web/src/main/frontend/src/App.vue) | ✅ |

**已取消**：`POST /api/v1/agents/generate`（课件 §5 明确取消，代码中不存在该映射，符合预期）。

---

## 3. Harness（测试套件）映射

全量日志中逐类统计（`~/verify30.log`）：

| 测试类 | 用例数 | 结果 | 对应守点 |
|---|---:|---|---|
| `AgentLifecycleServiceTest` | 14 | 0 失败 | create 先写后注册、冲突先拒、注册失败回滚；delete 恒序 `unregister→remove→archive`；update 定时先注销后注册 |
| `AgentStoreTest` | 11 | 0 失败 | 写入/读回、archive、delete 回滚 |
| `WorkspaceWatcherTest` | 7 | 0 失败 | CREATE 注册、DELETE 注销、坏目录跳过不拖垮、重复编辑先取消旧定时 |
| `AgentLifecycleCreateScaffoldTest` | 2 | 0 失败 | 多行 description/model 不破坏 frontmatter |
| `AgentLifecycleSkillBindingTest` | 5 | 0 失败 | `generateDraft` 技能可见性、非法草稿/越界引用抛 400 |
| `AgentApiControllerTest` | 19 | 0 失败 | create 200、delete/get 不存在 404、统一 `ApiResponse` |
| `WorkspaceApiControllerTest` | 27 | 0 失败 | tree 结构、合法文件读取、`../../etc/passwd` 400、软链逃逸拒绝、`MEMORY.md` 拒写 |

**定向 harness（Web 控制器两件套）**：`AgentApiControllerTest` + `WorkspaceApiControllerTest` = **46 个用例，0 失败 / 0 错误 / 0 跳过，BUILD SUCCESS（12.34s）**。

### 关键回归点对照

- 创建即上线：`create_scaffoldsThenRegisters` ✅
- 失败回滚不留半个目录：`create_registerFails_rollsBackWrittenDir` ✅
- 删除时序：`delete_unregistersThenRemovesThenArchives`（`InOrder`）✅
- watcher 坏目录不拖垮：`handleChange_badDir_isSkipped_watcherSurvives` ✅
- 目录穿越：`file_pathTraversal_returns400` / `symlinkEscapeIsRejectedAndTreeDoesNotFollow` ✅
- 记忆文件不可直写：`writeMemoryMdIsRejected` / `writeViaSymlinkToMemoryMdIsRejected` ✅

---

## 4. 真实 8080 验收（Mac 运行中服务）

### 4.1 读路径

| 请求 | 结果 |
|---|---|
| `GET /api/v1/agents` | 200，返回 `mock-agent`、`senior-developer`、`weather-agent` |
| `GET /api/v1/agents/weather-agent` | 200 |
| `GET /api/v1/agents/weather-agent/memory` | 200 |
| `GET /api/v1/agents/weather-agent/session` | 200，`sessionId=admin:console:weather-agent` |
| `GET /api/v1/workspace/file?path=agents/weather-agent/AGENT.md` | 200，返回文件内容 |
| `GET /api/v1/workspace/file?path=../../etc/passwd` | 400，路径越界 |
| `GET /api/v1/agents/no-such-agent` | 404 |

### 4.2 写路径闭环（无需重启）

| 步骤 | 请求 | 结果 |
|---|---|---|
| 1 | `POST /api/v1/agents`（`tmp-verify-30`） | 200，返回 `AgentView` |
| 2 | `GET /api/v1/agents/tmp-verify-30` | 200，立即可见（免重启） |
| 3 | `PUT /api/v1/agents/tmp-verify-30`（provider `mock` / model `mock-model` / tools `save_memory`） | 200 |
| 4 | `DELETE /api/v1/agents/tmp-verify-30` | 200 |
| 5 | `GET /api/v1/agents/tmp-verify-30` | 404 |
| 6 | `GET /api/v1/workspace/tree` | `archive/tmp-verify-30` 出现（归档而非物理删除） |

> 注：首次 `POST` 因 Windows 终端以 GBK 发送中文 description 导致服务端 JSON UTF-8 解析失败（400）；改用 ASCII 描述及 Python `urllib` 以 UTF-8 发送后通过。这是终端编码问题，不是服务缺陷。

---

## 5. 全量门禁

**命令**：`mvn clean verify`（Mac，`~/oryxos`）

**结果**：

```
[INFO] BUILD SUCCESS
[INFO] Total time: 08:38 min
[INFO] Finished at: 2026-11-30T21:48:55+08:00
```

- **Reactor（聚合模块）**：30 / 30 模块 `SUCCESS`（core、persona、provider、storage、memory、knowledge、tool、14 个 channel、web、cli、boot 等）。
- **测试**：全量 **2482 个用例，Failures 0 / Errors 0 / Skipped 0**。
- **静态检查**：
  - Spotless（`3.10.2:check`）通过；
  - Checkstyle（`3.6.0:check`）`0 Checkstyle violations`；
  - PMD（`3.28.0:check`）通过；
  - SpotBugs + FindSecBugs（`4.10.4.1:check`）通过；
  - JaCoCo（`0.8.15:check`）通过。
- **WARN 说明**：日志中 `DependencyConvergence failed with message` 属 release profile（发布档）的 enforcer（依赖收敛检查）告警，非阻断；本次构建 `BUILD SUCCESS`，不影响验收。
- **OWASP dependency-check**：本地默认跳过，未在本次 `verify` 中执行；需由 CI 的 `mvn -B -Dowasp.skip=false org.owasp:dependency-check-maven:aggregate` 验证，**标为待 CI 验证**。

---

## 6. H4 六条不变量自查（本特性相关）

| # | 不变量 | 自查结果 |
|---|---|---|
| ① | 涉外 IO 首行过 `Sandbox.enforce` | 本特性未新增工具；工作区读写走 `WorkspaceApiController` + `AtomicFiles`，越界/保留路径/符号链接逃逸均被拒绝（有测试与真实 400 证据） |
| ② | LLM 成败落 `llm_calls`、工具成败落 `tool_invocations` | 生成调用走 `providerService.chat(...)`（`AgentLifecycleService.java:871`），审计在 Provider 层统一落库；未新增绕过路径 |
| ③ | 无明文 key | 本特性新增文件扫描无明文 key；生成 provider/model 走 `oryxos.author.*` 配置 |
| ④ | `session_id` 只在 `SessionManager` 拼接 | 管理台会话统一 `sessionManager.getOrCreate(CONSOLE_CHANNEL, CONSOLE_USER, name)`，控制器内无手工拼接 |
| ⑤ | 无 Reactor / `CompletableFuture` / 自建线程池 | 四个核心文件 grep 为空；`WorkspaceWatcher` 使用受管守护线程执行器，属基础设施 |
| ⑥ | 无 Spring AI 自动工具执行路径 | 本特性未引入 `ChatClient` 自动工具链；ReAct 循环未改动 |

---

## 7. 剩余人工项（harness 无法判卷）

1. **真实模型生成冒烟**：配置真实 `oryxos.author.provider` / `oryxos.author.model` 后，走一遍 `generate-files → files`，确认生成内容质量与 `llm_calls` 落库。本次使用 mock provider，未调用真实模型。
2. **真实渠道回调**：`notify_channels` 当前为本地 `local-webhook`（接收器是手工进程）；生产需换真实飞书 / 企微 / 钉钉 webhook 验证回调链路。
3. **管理台人工点检**：浏览器实际点击创建向导、生成预览、六个详情标签、工作区文件树与只读查看。
4. **OWASP 依赖漏洞扫描**：按 CI 命令执行后回填结果。
5. **集群档（多副本）**：本特性验收在单机档完成；`workspace_versions` 轮询重载与多副本行为未在本节单独压测。

---

## 8. 测试残留与现场清理

- Mac 工作区残留 `archive/tmp-verify-30`（本次写路径验收的归档产物，非业务数据），可按需删除。
- Mac 上保留了构建前运行 jar 的备份：`~/oryxos-boot-0.1.6-RELEASE.jar.bak`。
- 全量构建日志：`~/verify30.log`。

**未执行**：commit / push / `package.sh`（按纪律由用户决定）。
