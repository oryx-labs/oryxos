# 管理员白名单接口

这三个接口属于现有 `oryxos-web`，管理实例的全局沙箱白名单。修改立即影响后续工具调用，
通过现有 `SandboxWhitelistStore` 保存到 SQLite / PostgreSQL。无需手改数据库，也不增加新表。

## 接口

| 功能 | 方法 | 地址 | 参数 |
| --- | --- | --- | --- |
| 查询全部 | GET | `/api/v1/sandbox/whitelist` | 无 |
| 增加条目 | POST | `/api/v1/sandbox/whitelist/{category}` | JSON：`{"value":"api.example.com"}` |
| 删除条目 | DELETE | `/api/v1/sandbox/whitelist/{category}` | 查询参数：`value=api.example.com` |

`category` 不区分大小写，可用 `file`（目录）、`shell`（命令）、`http`（域名）、
`smtp`（邮件端点）。`value` 的实际匹配规则沿用沙箱实现；HTTP 域名不要填完整 URL。
路径或包含特殊字符的删除参数必须 URL 编码。

新增/删除的成功响应示例：

```json
{
  "code": 0,
  "message": "success",
  "data": {
    "category": "http",
    "value": "api.example.com",
    "changed": true,
    "entries": ["api.example.com"]
  },
  "timestamp": 1794355200000
}
```

重复增加、删除不存在的值均为 HTTP 200，`changed=false`；`entries` 返回该类最新全部条目。
查询的 `data` 为 `{"file":[],"shell":[],"http":[],"smtp":[]}`。

## 管理员身份与配置

三个接口都需要管理台管理员会话，按现有 `MANAGE_POLICIES` 权限裁决。
VIEWER / EDITOR 不可查询、增加或删除；API Key 即使配置 ADMIN 也不可管理策略。
账号身份和角色来自服务端会话与用户存储，不能通过自报请求头指定管理员。

将以下键合并进服务使用的 `config/application.yml`，保留已有其他配置：

```yaml
oryxos:
  web:
    auth:
      enabled: true
    apikey:
      enabled: true
    rbac:
      enabled: true
```

`apikey.enabled` 是现有 REST 认证 Filter 的开关，该 Filter 同时接受管理台会话；
本功能使用管理员会话，不需要额外创建 API Key。配置后重启服务。
三个开关并不用于关闭本功能的保护：缺少可信主体返回 401，权限不足或已认证但 RBAC 未启用返回 403。
原有启动校验仍会阻止 RBAC 开启但 REST 认证关闭、或没有 ADMIN 账号的配置。

使用现有 CLI 在同一工作区和数据库创建账号、赋予角色（账号已存在时只执行授权）：

```text
oryxos user add admin
oryxos user role admin ADMIN
```

第一条交互输入密码；不要把密码写进源码或提交配置。服务应使用这些账号所在的工作区与数据库。

## PowerShell 调用示例

以下示例假设服务已经在本机 8080 端口运行。通过交互输入密码登录后，三次调用共用会话 Cookie。
管理台登录的 Cookie 沿用 HttpOnly / SameSite=Strict；HTTPS 下加 Secure。

```powershell
$baseUrl = 'http://localhost:8080'
$credential = Get-Credential -UserName 'admin' -Message '输入 OryxOS 管理员密码'
$loginBody = @{
  username = $credential.UserName
  password = $credential.GetNetworkCredential().Password
} | ConvertTo-Json
try {
  Invoke-RestMethod -Method Post -Uri "$baseUrl/api/v1/auth/login" `
    -ContentType 'application/json' -Body $loginBody -SessionVariable oryxosSession
} finally {
  Remove-Variable loginBody, credential
}

# 增加
Invoke-RestMethod -Method Post -Uri "$baseUrl/api/v1/sandbox/whitelist/http" `
  -WebSession $oryxosSession -ContentType 'application/json' `
  -Body (@{ value = 'api.example.com' } | ConvertTo-Json)

# 查询
Invoke-RestMethod -Method Get -Uri "$baseUrl/api/v1/sandbox/whitelist" `
  -WebSession $oryxosSession

# 删除
$encodedValue = [Uri]::EscapeDataString('api.example.com')
Invoke-RestMethod -Method Delete `
  -Uri "$baseUrl/api/v1/sandbox/whitelist/http?value=$encodedValue" `
  -WebSession $oryxosSession
```

## 状态码与持久化边界

| HTTP 状态 | 含义 |
| --- | --- |
| 200 | 查询或变更成功；重复操作也返回 200 |
| 400 | 未知类别、缺少/空 value、缺少请求体或 JSON 非法 |
| 401 | 未登录、会话失效或认证链路未提供可信主体 |
| 403 | 非管理员、API Key 或强制授权拒绝 |

关闭或缺少认证组件时，合法形状的请求由 Controller 再次拦截，不会读写白名单。
权限不足的请求通常由既有 RBAC Filter 先返回 403；客户端应以 HTTP 状态判断，不能假设所有拒绝都有 JSON 正文。

现有启动过程会把数据库条目、YAML 白名单和工作区根合并起来。
因此，经接口新增的条目会持久化；经接口删除的条目如果仍在 YAML 中，重启时会被重新加入。
要永久移除这类配置条目，还需同步移除 YAML 来源。工作区根由启动逻辑自动加入。
本次没有改变这项规则，也没有新建管理员账号或修改当前运行配置。

## 开发验证

规格与实施记录见 `specs/053-admin-sandbox-whitelist/`。在项目根目录执行：

```text
mvn -B -ntp -pl oryxos-web -am -Dfrontend.skip=true -Dtest=SandboxWhitelistControllerTest,SandboxWhitelistWebMvcTest,PolicyManagementAuthorizationTest,RbacEnforcerTest,ApiKeyAuthFilterTest,RequestActionResolverTest -Dsurefire.failIfNoSpecifiedTests=false test
mvn -B -ntp -pl oryxos-web -am -Dfrontend.skip=true -DskipTests verify
```

这些测试涵盖管理员增查删、幂等、输入错误、伪造身份、失效会话、角色撤销、API Key 拒绝、
认证/授权关闭后的保护，以及拒绝请求无白名单读写。实际执行结果见特性的 `tasks.md`。
2026-11-11：72 项针对性测试全部通过；Web 及依赖模块的格式、PMD 和 SpotBugs / FindSecBugs 检查通过。
OWASP 依赖漏洞扫描按项目默认跳过；本轮未进行真实运行服务和数据库的端到端验收。
