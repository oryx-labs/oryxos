# Quickstart: Tool 验收与结构化文件处理

状态：这是实施后的验证指南，**本轮未执行以下 Maven 命令，也未实现新增工具**。

## 1. 前置

- 在 `D:/OryxOs` 仓库运行命令；先保护未提交修改并建立独立实现分支。
- JDK 21 与 Maven 可调用；当前终端尚不满足。定位已有安装或取得安装授权，不私自改全局环境。
- 先通过任务确认及一致性分析；核实 002 的取消/超时契约，缺失则不放行。
- 工具定义与 API 以根 POM 解析到的依赖为准；单测使用临时目录、替身和无凭证的假服务。

```powershell
Set-Location -LiteralPath 'D:\OryxOs'
java -version
mvn -version
```

预期：Java 为 21，Maven 正确识别该 JDK。未找到命令、依赖解析失败均应记录为环境失败，不是测试通过。

## 2. 基线与定向验证

```powershell
mvn -B -pl oryxos-tool,oryxos-memory,oryxos-knowledge,oryxos-cli -am verify
```

实施前执行一次保留原始基线，实施后重复。使用 verify 使上游 core 的 test-jar 在 reactor 生命周期内生成，不以只跑单个下游 test 假定本地已有安装产物。

预期：工具、记忆、知识及真实装配相关测试和模块门禁通过；默认排除的 integration 标签不是已通过。

## 3. 本地样本验收

由自动化测试在临时目录生成样本，不读取用户真实文件，不调用实际模型或渠道：

1. CSV 含中文、`00123`、逗号、双引号、字段内换行和空值；read_csv 正确返回二维字符串。
2. offset/limit 分页拼接应与完整测试表一致；结果不得漏行或重复行。
3. 多表 xlsx、空单元格与公式文本；read_excel 不计算公式、不发网络请求；不支持类型明确失败。
4. 普通文本经 write_csv 再 read_csv，值完全一致；公式风险文本被转义且计数正确。
5. export_excel 后用 read_excel 验证表名、内容及字符串单元格；不依赖用户安装 Excel。
6. 拒绝路径、保留文件、超限、压缩炸弹、二次权限拒绝、取消及 IO 失败：受保护文件零读写，预提交时旧内容不变。
7. 同一失败经适配器和 ToolExecutor 后必须 success=false，并产生失败审计；不能只断言输出文字。
8. 最终固定定义为 33，条件 A2A 与动态 MCP 单独检查；未绑定工具的 Agent 仍被拒绝。

精确输入输出与阈值见 [契约](contracts/tabular-tools.md)。

## 4. 完整质量与独立检查

```powershell
mvn -B clean verify
```

预期：POM 当前绑定的格式、静态分析、测试和覆盖率门禁实际通过。OWASP 默认跳过，此命令不代表漏洞扫描通过。

在具备对应环境时，按 CI 顺序执行并分别记录：

```powershell
mvn -B clean install -DskipTests
mvn -B -pl oryxos-boot test '-Dtest=*IT' -DexcludedGroups=integration
mvn -B -Dowasp.skip=false org.owasp:dependency-check-maven:aggregate
```

安装阶段的 skipTests 不计作测试成功。PostgreSQL、Docker、Linux 软链接、CodeQL、Gitleaks、Trivy/SBOM 等需按适用 CI 作业补证据；不具备条件时明确未运行。不得为获取 CI 结果自动提交或推送。

## 5. 实测报告与停止规则

实施时创建 `acceptance-report.md`，逐项记录日期、版本、命令、通过/失败/跳过/未运行及原因；保留兼容调整、外部服务和平台账号人工项。

任何必需检查失败或未运行时不宣布整体完成。基线已存在的问题单列，不能通过修改无关代码、降低规则或删除断言掩盖。

## 6. Windows 下运行 Spec-Kit 的说明

本机 Git Bash 的 python3 指向 WindowsApps 占位入口，直接运行脚本时读取 feature.json 曾失败。已通过**仅当前子进程**的 python3 函数指向已安装 Python 3.14.3 验证 setup-plan/setup-tasks；没有安装 Python、修改 PATH、编辑脚本或系统关联。

这只解决 Spec-Kit 文档路径解析，不解决缺少 Java/Maven，也不等于 Maven 测试已经运行。
