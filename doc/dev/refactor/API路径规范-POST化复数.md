# refactor — API 路径规范（POST 化 + 复数 + 动作 {id} + RPC /rpc/v1）

> 类型：全栈重构。所有 Controller + 前端 + SecurityConfig + 网关 + RPC 契约一次性改

> 📌 **文档状态（2026-06-24 核对）**：✅ 核心改动已全量落地（6 Controller 复数+POST化、RPC `/rpc/v1/`、前端/网关/SecurityConfig 同步）。⚠️ 尾巴：`AssignRoleDTO` 未按 §4.2 删除；4 处文件注释仍残留旧 `/internal/` 字样（TenantInitController / auth SecurityConfig / AuthFeignClient / TenantInitService）——不影响运行，待清理。

## 1. 规范（10 条）
1. 返回体统一 application/json
2. 查询统一 GET
3. 写入（增/改/删）统一 POST
4. 版本控制：对外路径 /v1 开头，参数/返回结构变化才升 v2/v3
5. RPC 路径 /rpc/v1 开头，不对外，网关拒外部 /rpc/v1/**
6. 禁用 PUT/DELETE（防火墙可能屏蔽）；更新路径 /update 结尾，删除 /delete 结尾
7. 批量：/batch-create、/batch-delete、/batch-update 结尾
8. 资源名复数（users/roles/menus/tenants/plans）
9. 多单词横杠分隔（assign-menus）
10. 单资源操作用唯一标识（{id}）

## 2. 设计决策
- **auth 不复数**：auth 是认证动作非资源集合，/v1/auth/login、/v1/auth/register 保留
- **动作接口用 {id}**：assign-menus/assign-user 等用 /v1/roles/{id}/assign-menus（id 在路径，DTO 去 id）
- **user/info → /v1/users/me**：当前登录用户用 /me（规范10 唯一标识）
- **subscribe/change 无 {id}**：当前租户从上下文取，无路径 id（动作型）

## 3. 新旧路径对照

### auth (8081)

| 接口 | 旧 | 新 |
|---|---|---|
| 登录 | POST /v1/auth/login | POST /v1/auth/login（不变） |
| 注册 | POST /v1/auth/register | POST /v1/auth/register（不变） |
| 用户列表 | GET /v1/user/list | GET /v1/users/list |
| 当前用户 | GET /v1/user/info | GET /v1/users/me |
| 创建角色 | POST /v1/role | POST /v1/roles |
| 更新角色 | PUT /v1/role/{id} | POST /v1/roles/{id}/update |
| 删除角色 | DELETE /v1/role/{id} | POST /v1/roles/{id}/delete |
| 角色详情 | GET /v1/role/{id} | GET /v1/roles/{id} |
| 角色列表 | GET /v1/role/list | GET /v1/roles/list |
| 角色菜单ID | GET /v1/role/{id}/menus | GET /v1/roles/{id}/menus |
| 分配菜单 | POST /v1/role/assignMenus | POST /v1/roles/{id}/assign-menus（body 去 roleId） |
| 分配角色给用户 | POST /v1/role/assignUser | POST /v1/users/{userId}/roles/{roleId}（path 取两 id） |
| 创建菜单 | POST /v1/menu | POST /v1/menus |
| 更新菜单 | PUT /v1/menu/{id} | POST /v1/menus/{id}/update |
| 删除菜单 | DELETE /v1/menu/{id} | POST /v1/menus/{id}/delete |
| 菜单详情 | GET /v1/menu/{id} | GET /v1/menus/{id} |
| 菜单列表 | GET /v1/menu/list | GET /v1/menus/list |
| 菜单树 | GET /v1/menu/tree | GET /v1/menus/tree |

### base (8082)

| 接口 | 旧 | 新 |
|---|---|---|
| 创建租户 | POST /v1/tenant | POST /v1/tenants |
| 租户注册 | POST /v1/tenant/register | POST /v1/tenants/register |
| 更新租户 | PUT /v1/tenant | POST /v1/tenants/{id}/update |
| 暂停租户 | POST /v1/tenant/{id}/suspend | POST /v1/tenants/{id}/suspend |
| 恢复租户 | POST /v1/tenant/{id}/resume | POST /v1/tenants/{id}/resume |
| 租户详情 | GET /v1/tenant/{id} | GET /v1/tenants/{id} |
| 租户列表 | GET /v1/tenant/list | GET /v1/tenants/list |
| 创建套餐 | POST /v1/plan | POST /v1/plans |
| 更新套餐 | PUT /v1/plan | POST /v1/plans/{id}/update |
| 删除套餐 | DELETE /v1/plan/{id} | POST /v1/plans/{id}/delete |
| 套餐详情 | GET /v1/plan/{id} | GET /v1/plans/{id} |
| 套餐列表 | GET /v1/plan/list | GET /v1/plans/list |
| 分配模块 | PUT /v1/plan/{id}/modules | POST /v1/plans/{id}/assign-modules |
| 订阅套餐 | POST /v1/plan/subscribe | POST /v1/plans/subscribe |
| 切换套餐 | PUT /v1/plan/change | POST /v1/plans/change |

### RPC（auth 提供/base 调用）

| 接口 | 旧 | 新 |
|---|---|---|
| 初始化租户 | POST /internal/tenant/init | POST /rpc/v1/tenants/init |

## 4. 改动清单

### 4.1 后端 Controller（6 个，改注解 + 路径 + 部分 method 改 POST）
- **AuthController**：路径不变（/v1/auth/login、register）
- **UserController**：/v1/user/list→/v1/users/list；/v1/user/info→/v1/users/me
- **RoleController**：role→roles；PUT/DELETE→POST+update/delete；assignMenus→/v1/roles/{id}/assign-menus（@PathVariable id）；assignUser→/v1/users/{userId}/roles/{roleId}（@PathVariable 两 id）
- **MenuController**：menu→menus；PUT/DELETE→POST+update/delete
- **TenantController**：tenant→tenants；PUT→POST+update；suspend/resume 不变（已 POST）
- **PlanController**：plan→plans；PUT/DELETE→POST+update/delete；assignModules→/v1/plans/{id}/assign-modules；change PUT→POST

### 4.2 DTO 改（动作 {id} 化）
- **AssignMenuDTO**：删 roleId 字段（id 改路径传），只留 menuIds
- **AssignRoleDTO**：废弃不用（userId/roleId 都在路径）—— 或保留空壳，建议删
- RoleService.assignMenus 签名：`assignMenus(Long roleId, AssignMenuDTO dto)`（加 roleId 参数）
- RoleService.assignRoleToUser 签名不变（已 userId, roleId）

### 4.3 SecurityConfig（auth + base）
- auth 白名单：`/v1/auth/login`、`/v1/auth/register`、`/rpc/v1/**`（RPC 内部 Feign 调，不鉴权）、swagger
- base 白名单：`/v1/tenants/register`（注册公开）、`/rpc/v1/**`？base 不提供 RPC（base 调 auth 的 RPC），base 无 /rpc/v1 接口。base 白名单保留 /v1/tenants/register + swagger，其余 authenticated
- 删旧的 `/internal/**` 白名单（改 /rpc/v1/**）

### 4.4 RPC 契约 + Feign
- `TenantInitApi`（kunlun-auth-api）：@PostMapping("/internal/tenant/init") → @PostMapping("/rpc/v1/tenants/init")
- `AuthFeignClient`（base）：继承 TenantInitApi，路径自动同步
- `TenantInitController`（auth）：implements TenantInitApi，路径同步

### 4.5 网关（kunlun-gateway）
- 路由保持 /auth/**→8081、/base/**→8082（StripPrefix=1，下游收 /v1/...）
- **新增拒外部**：/rpc/v1/** 不路由到下游（或 AuthGlobalFilter 拒 /rpc/v1 外部请求）
- AuthGlobalFilter 白名单同步：/v1/auth/login、/v1/auth/register、/v1/tenants/register

### 4.6 前端（D:\my\Kunlun\frontend）
- `src/api/auth.ts`：/v1/user/info → /v1/users/me
- `src/api/system-manage.ts`（全部 url）：
  - user→users（list、{id}/update、{id}/delete 改 POST）
  - assignUser → /v1/users/{userId}/roles/{roleId}（POST，body 空）
  - role→roles（list、创建、{id}/update、{id}/delete、{id}/menus、{id}/assign-menus）
  - menu→menus（tree、list、创建、{id}/update、{id}/delete）
- 前端 request 方法：fetchUpdateUser/fetchUpdateRole/fetchUpdateMenu 从 .put 改 .post；fetchDelete* 从 .del 改 .post

## 5. 验证
1. 后端全量 Rebuild（auth + base + gateway + auth-api，MapStruct 不涉及，普通编译）
2. 启动 auth + base + gateway
3. 前端 pnpm dev（改了 vite？不改，只改 api url + 网关前缀）
4. 走通：登录（/v1/auth/login）→ 用户信息（/v1/users/me）→ 菜单树（/v1/menus/tree）→ 编辑菜单（/v1/menus/{id}/update，POST）
5. RPC：注册租户（/v1/tenants/register）→ base Feign 调 auth /rpc/v1/tenants/init → 网关拒外部 /rpc/v1（curl 直接打 8010/rpc/v1 应 403）

## 6. 风险
- 中间状态不可用（一次全改，前后端必须同步部署）
- 前端 .put/.del → .post 改方法（http 封装 api.post/put/del，delete 用 post）
- AssignMenuDTO 删 roleId 影响前端 fetchAssignMenusToRole（body 改只 menuIds）
- 网关拒 /rpc/v1 要确保不误伤内部 Feign（Feign 直连 8081 不经网关，所以网关拒 /rpc/v1 只挡外部，内部 Feign 不受影响）
