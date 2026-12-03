# Data Model: Tool 验收与结构化文件处理

日期：2026-10-16。新增结构仅为 Tool 输入/输出及验收记录，不建数据表、不改 OryxTool/ToolResult 公共接口。

## ToolEvidence

| 字段 | 含义 |
| --- | --- |
| name / source | 工具名与实现来源；builtin 与 MCP 分开 |
| implemented | 是否确认存在实现，不代表可用 |
| registrationCondition | 常规注册或条件注册依据 |
| availabilityCondition | 开关、后端、渠道、Agent 权限等前提 |
| testEntry / checkedAt | 测试路径与证据日期 |
| verificationStatus | NOT_RUN / PASSED / FAILED / SKIPPED / ENVIRONMENT_BLOCKED |
| evidence | 命令、实际结果及失败/跳过原因；不得填凭空的通过计数 |

状态不以“有测试源码”自动推进；PASSED 只代表明确列出的检查通过，不能代替真实服务验证。

## TablePage

| 字段 | 类型 / 约束 |
| --- | --- |
| source | 字符串，获准读取的路径 |
| format | csv 或 xlsx |
| sheet | xlsx 的实际工作表名；csv 为 null |
| headers | 非空且不重复的字符串数组；保持原顺序 |
| rows | 字符串二维数组；每行长度等于 headers；缺失 Excel 单元格为 "" |
| offset | 跳过的数据行数，不含表头，从 0 开始 |
| returnedRows | 本次 rows 数量 |
| hasMore | 还有未返回数据时为 true |
| nextOffset | hasMore=true 时 offset+returnedRows，否则 null |
| formulaCellCount | 本页以文字返回的公式单元格数量 |
| warnings | 短警告列表，例如“公式仅作文本，未计算”；无凭证或文件全文 |

空文件或无表头失败；只有合法表头时返回空 rows。CSV 的一条逻辑记录可能跨多个物理行。Excel 使用首行为表头，后续空行仍保留；选中表含合并单元格时明确拒绝，不自行展开。

## CsvWriteResult

| 字段 | 类型 / 约束 |
| --- | --- |
| path | 已发布的输出路径 |
| rowCount / columnCount | 数据行数（不含表头）和列数 |
| bytesWritten | 完整 UTF-8 文件字节数，含 BOM |
| escapedCellCount | 对表头和数据做防公式转义的数量 |

write_csv 成功返回此结构的 JSON 文本；失败抛给既有执行链生成失败 ToolResult。export_excel 成功保持原字符串文案，不强制更换为新结构。

## Write lifecycle

校验输入与权限 → 有界生成临时内容 → 关闭输出并复检权限/中断 → 原子发布 → 返回成功。

发布前任意失败：清理本次临时内容，保留旧文件，记录失败。发布后收到取消不能回滚已提交的文件；停止后续动作并按已有执行契约丢弃迟到结果。不能宣称取消等于撤销。
