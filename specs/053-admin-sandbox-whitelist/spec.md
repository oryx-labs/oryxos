# 053 管理员白名单 Web Service

## 目标与范围

管理员通过现有 `oryxos-web` HTTP 接口增加、查询、删除沙箱白名单。沿用
`SandboxWhitelist`、数据库存储和四种类别（file / shell / http / smtp），不新增模块或表。

## 功能契约

- FR-001：GET `/api/v1/sandbox/whitelist` 返回四类当前条目。
- FR-002：POST `/api/v1/sandbox/whitelist/{category}` 接收 `{"value":"..."}`；重复新增成功且 `changed=false`。
- FR-003：DELETE 同一路径，查询参数 `value`；不存在的条目返回成功且 `changed=false`。
- FR-004：三个接口均要求已认证的管理员，复用 `MANAGE_POLICIES` 权限裁决。
  VIEWER、EDITOR 和 API Key（即使配置为 ADMIN）不得访问。
- FR-005：关闭全局认证或 RBAC 不能使这三个接口匿名可用。缺少可信主体返回 401；
  主体存在但授权未启用或权限不足返回 403。在任何白名单读写前完成授权。
- FR-006：类别大小写不敏感；未知类别、空值、缺失参数、畸形 JSON 返回 400。
- FR-007：沿用现有即时生效与写穿持久化逻辑；启动时 YAML 条目和工作区根仍会合并回来。
  HTTP 删除不修改 YAML；运维文档必须说明这个边界。

## 验收

管理员有效会话可完成增查删；角色降为 VIEWER 后下一次请求即被拒绝。
无会话、过期会话、伪造角色请求头、非管理员、API Key、关闭认证/RBAC 均不能读取或修改白名单。
错误请求不产生写入；新增与删除幂等。测试覆盖真实认证 Filter 到 Controller 的链路。
