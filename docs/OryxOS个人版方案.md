# OryxOS 个人局域网版方案

> 本方案以《IndustryResearch》《DemandAnalysis》《TechnicalSolution》《AiProgrammingGuide》为基础，针对当前两台电脑、本地模型和个人文件处理任务进行收敛。它定义个人版 OryxOS 的范围，不代表立即开始开发。

## 1. 定位

OryxOS 个人局域网版是一个**可私有部署的 Java Agent OS**：统一管理 Agent、模型 Provider、记忆、工具、任务和审计，并将任务调度到局域网内已配置本地模型的电脑执行。

它同时具备两层能力：

```text
控制面：Agent OS
  Agent 配置、Provider、Memory、Tool、任务、审计、结果管理
        ↓
执行面：本地模型 Worker 集群
  多台电脑上已配置的 Ollama 与 Agent Worker，领取任务并执行
```

这不是模型训练或模型下载平台。模型由每台电脑自行通过本地运行时管理；OryxOS 负责识别可用模型、选择执行节点、管理任务过程和产物。

## 2. 当前硬件与角色

| 设备 | 当前角色 | OryxOS 角色 |
| --- | --- | --- |
| Mac mini M4，16GB 统一内存 | 常开设备 | 控制面主机；可兼任低并发 Worker |
| 联想 ThinkBook 16 G7+ IAH，Core Ultra 9 285H，32GB 内存 | 可移动电脑 | Worker 节点；在线时执行任务，离线时不接收新任务 |

两台设备在同一局域网内。显卡加速、可运行模型和并发上限不预设，以安装 Ollama 后的实际压测数据作为节点能力来源。

## 3. 个人版的核心目标

1. 配置多个 Agent，每个 Agent 有独立的任务指令、模型要求和受限工具集；
2. 对接两台电脑上已配置的本地模型，v1 仅支持 Ollama；
3. 将批量文件任务拆分后调度到空闲节点；
4. 让节点本机执行 Agent、调用本机模型和受限文件工具；
5. 实时查看任务、节点、日志、文件产物、失败原因和重试记录；
6. 所有数据、文件和模型调用只在个人局域网内流转。

## 4. v1 的首个真实场景

### 批量本地文件处理

输入是指定目录中的 Markdown、CSV 和纯文本文件。系统扫描目录后，将每个文件拆成独立任务，交由空闲 Worker 处理。

每个任务允许完成：

- 读取并解析源文件；
- 通过本地模型总结文档；
- 提取预先定义的结构化字段；
- 在输出目录生成单文件结果；
- 在批次结束后生成汇总 Markdown 报告与 CSV。

### v1 不做的场景

- 不接企业微信、飞书、钉钉等 IM Channel；
- 不接云端模型和外部业务系统；
- 不做 SSO、多租户、RBAC、团队协作；
- 不做自由 Shell 或全盘文件访问；
- 不做拖拽式工作流画布；
- 不做 Kubernetes、高可用和复杂 GPU 调度。

## 5. 总体架构

```text
┌────────────────────────────────────────────────────────┐
│ Mac mini：OryxOS Controller                             │
│                                                        │
│ Spring Boot API / Web 管理台 / 调度器 / SQLite          │
│ Agent 定义 / Memory / Tool Policy / 审计 / 批次结果     │
└────────────────────────┬───────────────────────────────┘
                         │ 局域网 WebSocket：注册、心跳、领取、日志
          ┌──────────────┴──────────────┐
          │                             │
┌─────────▼──────────┐       ┌──────────▼─────────────┐
│ Mac Worker          │       │ Lenovo Worker           │
│ OryxOS Worker       │       │ OryxOS Worker           │
│ Ollama + 本地模型   │       │ Ollama + 本地模型       │
│ 受限工作目录        │       │ 受限工作目录            │
└────────────────────┘       └────────────────────────┘
```

### 控制面职责

- 保存 Agent、批次、任务、节点、模型端点与审计数据；
- 提供 REST API、CLI 和后续 Web 管理台；
- 根据任务要求和节点能力维护任务队列；
- 显示实时进度、日志和输出产物；
- 处理节点掉线、任务超时、取消和重试。

### Worker 职责

- 主动连接控制面并定期发送心跳；
- 上报本机模型端点、模型列表、并发上限和工具能力；
- 空闲时领取匹配的任务；
- 在本机运行 Agent 与受限 Tool，调用本机 Ollama；
- 持续回传步骤、日志、结果和产物元数据。

## 6. 技术路线

沿用四份文档已确定的 Java 路线：

| 模块 | 个人版选择 |
| --- | --- |
| 主语言与运行时 | JDK 21 + Spring Boot 3.x |
| Agent 引擎 | 自实现 ReAct Loop；Spring AI 只负责模型协议和 Tool Schema |
| 本地模型适配 | Ollama；使用本地 OpenAI 兼容或 Ollama API 接口 |
| 控制面存储 | SQLite + Flyway |
| 长期记忆 | `MEMORY.md`，仅保存个人项目偏好与可确认的长期事实 |
| Worker 通信 | WebSocket 长连接；由 Worker 主动注册、心跳和领取任务 |
| 工具扩展 | v1 内置受限文件 Tool；后续再接 MCP Client |
| 接口 | Spring MVC REST API；CLI 用 Picocli |
| 前端 | 先以 API/CLI 验证，稳定后补轻量 Web 管理台 |

## 7. 本地模型 Provider

### v1：Ollama 优先

每个 Worker 连接本机 Ollama，启动时调用其模型列表接口，上报：

- 节点名称、操作系统与架构；
- 模型名称和标签；
- 上下文长度、流式能力、工具调用能力；
- 建议并发上限；
- 当前运行任务数与最后心跳。

初始可以在两台电脑都尝试同一个模型，例如 `qwen2.5:7b`；最终是否采用及并发上限必须以实测为准。

### 后续扩展

Provider 抽象预留 vLLM、LM Studio、llama.cpp 和 OpenAI 兼容端点。加入新运行时不应改 Agent 或调度器，只新增模型适配器。

## 8. Agent、批次与任务

### Agent

沿用文档中的目录定义：一个目录代表一个 Agent。

```text
.oryxos/agents/document-summarizer/
├── AGENT.md                 # 任务指令与运行配置
├── skills/                  # 可选的受控 Skill 绑定
└── templates/               # 可选的结构化输出模板
```

`AGENT.md` 至少包含：模型要求、允许的 Tool、输出格式、最大迭代次数和文件处理规则。

### Batch

Batch 表示一次批量处理请求，记录输入目录、输出目录、使用的 Agent、任务总数、成功/失败数和汇总产物。

### Task

每个文件形成一个 Task。Task 使用相对路径而非绝对路径，以便在多个节点的同一工作区映射下执行。

```text
pending → leased → running → succeeded
                   └──────→ failed
pending / leased / running → canceled
running → pending（Worker 心跳失效且租约到期后）
```

## 9. 调度与节点能力

任务创建时声明：

- 指定 Agent；
- 所需模型或最低模型能力；
- 所需 Tool；
- 最大执行时长；
- 输入文件相对路径与输出路径。

调度器只把任务提供给同时满足下列条件的节点：

1. 在线且心跳正常；
2. 上报了符合要求的本地模型；
3. 有空闲并发槽位；
4. 可访问该任务工作区；
5. 拥有所需的受限工具能力。

Worker 采用拉取式调度：空闲后主动领取一个合适任务。快节点自然处理更多任务；离线节点不再领取新任务；租约到期的任务由控制面重新排队。

## 10. 文件工作区与安全边界

个人版的安全原则是“只读输入、受限写输出、默认无 Shell”。

```text
任务工作区
├── input/       # 仅允许读取
├── output/      # 仅允许写入
├── templates/   # 仅允许读取
└── logs/        # 控制面或 Worker 写入执行日志
```

- 任何文件路径先规范化并解析真实路径；
- 解析后的真实路径必须仍位于工作区根目录之下，防止软链接逃逸；
- `input/` 和 `templates/` 禁止写入；
- `output/` 禁止覆盖原文件，按批次 ID 建立子目录；
- v1 禁止 Shell、任意网络请求和任意 MCP Server；
- 文件解析失败只标记当前 Task 失败，其他 Task 继续执行。

### 多节点文件访问策略

批量任务跨电脑执行需要两台机器看见同一份输入。个人版推荐将 Mac mini 的一个工作目录通过局域网共享给联想电脑，并在两台机器上配置为同一个逻辑工作区。

控制面仅保存相对路径；Worker 在本机把相对路径映射到自己的工作区根目录。若共享目录尚未配置，v1 可以先只让拥有文件的节点执行该批次，不能假设任意节点都能读取任意本地路径。

## 11. v1 必须保留的 Agent OS 能力

虽然个人版范围收紧，以下能力保留，因为它们是后续扩展到企业版的地基：

- `AGENT.md` 定义 Agent；
- Provider 抽象，模型不写死；
- 自实现 ReAct Loop，限制最大步骤；
- ToolRegistry 与 Tool Policy；
- Session、LLM Call、Tool Invocation 的结构化审计；
- 任务、节点、批次、产物的 SQLite 持久化；
- REST API 与健康检查；
- Agent 配置和业务文件分离。

## 12. 分阶段路线

### 阶段 0：能力验证

- 在两台电脑安装并验证 Ollama；
- 记录各节点可用模型、单任务速度、内存占用和可承受并发；
- 确认局域网互通与共享工作区方案。

### 阶段 1：单机 Agent Runtime

- `oryxos init` 与 `AGENT.md`；
- 一个 Ollama Provider；
- 单个文档总结 Agent；
- 受限的 `read_file`、`write_file`、`list_dir` Tool；
- SQLite 保存 Session、LLM 调用和 Tool 调用；
- CLI 或 REST API 跑通单文件任务。

### 阶段 2：批处理控制面

- Batch、Task、Artifact 数据模型；
- 扫描输入目录并拆分任务；
- 任务状态机、超时、取消与失败重试；
- 生成单文件结果、汇总 CSV 和 Markdown 报告。

### 阶段 3：多节点 Worker

- Worker 注册、心跳和模型能力上报；
- 任务租约与拉取式领取；
- 本地 Agent 执行、日志/步骤回传；
- 节点掉线回收与重新排队；
- Mac mini 与联想电脑协同完成同一批次。

### 阶段 4：个人管理台

- 节点状态、队列与批次进度；
- Task 详情、日志、结果预览与失败重试；
- Agent 与本地模型配置浏览；
- 只在个人局域网开放，不加入账号体系。

### 阶段 5：按需要演进

- MCP Client 与可信外部工具；
- vLLM、LM Studio、llama.cpp 适配；
- 向量检索和结构化长期记忆；
- 飞书/企业微信 Channel；
- SSO、RBAC、多租户、容器沙箱和企业部署。

## 13. v1 验收标准

个人版 v1 完成的标志：

1. 两台电脑均可注册为 Worker，并上报本机 Ollama 模型；
2. 创建一个“文档总结员” Agent；
3. 选择共享或节点本地工作目录，创建一个包含多个文本文件的 Batch；
4. 两个节点按空闲情况领取 Task；
5. 每个任务仅能读取 `input/`、写入对应批次的 `output/`；
6. 控制面能显示节点、任务状态、日志、模型、耗时与错误；
7. Worker 离线时，未完成任务在租约超时后可重新排队；
8. 批次完成后得到逐文件结果、汇总 CSV 与 Markdown 报告；
9. 任何 Agent 都不能默认执行 Shell 或访问工作区外文件。

## 14. 与四份基础文档的关系

| 基础文档能力 | 个人版如何使用 |
| --- | --- |
| Agent OS 定位 | 保留为控制面与长期方向 |
| Java/Spring/ReAct/Provider | 原样作为核心技术路线 |
| AGENT.md、Skill、Memory、Tool | 保留，但先只服务文件处理 Agent |
| MCP、Channel、SSO、多租户 | 后置，不进入个人版 v1 |
| 企业审计与可观测性 | 保留精简版：任务、模型、Tool、文件产物均有记录 |
| 单机 Agent Runtime | 作为阶段 1；阶段 3 扩展为多节点 Worker 执行面 |

## 15. 当前结论

OryxOS 个人版不需要复刻完整企业 Agent OS，也不需要放弃企业版设计。它应先把四份文档中最有价值的“Agent Runtime 内核”跑在个人局域网中，再增加适合现有设备的 Worker 集群执行层。

一句话定义：

> OryxOS 是运行在个人局域网内的 Java Agent OS，通过管理多个本地模型 Worker，让 Agent 安全、可追踪地批量完成文件处理任务。
