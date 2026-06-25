# 三 realm 权限体系 · 阶段 H：端到端验证

> 📌 **文档性质**：验证清单（规则1 允许的文档）。realm 落地收尾——三 realm 准入全链路验证（**北极星**）。
>
> **所属**：三 realm 后续落地第六阶段（终）。**前置 = A-1/A-2/B/D/G 代码已执行 + `三realm-SQL迁移执行清单.md` 已跑 + 服务启动**。
>
> **设计依据**：`三realm权限体系-设计.md` §12（验证清单）。
>
> **北极星**：三 realm 准入落地（平台/租户/C 端用户按域隔离，权限码带前缀，接口支持单/双准入，Admin 全权限通配）。

---

## 0. 验证目标

确认 realm 体系各环节端到端打通：

| 环节 | 落地阶段 | H 验证点 |
|------|----------|----------|
| 三表分池 | A-2+B | 平台查 `sys_*`、租户查 `tenant_*`，互不串 |
| 登录分流 | D | 平台/租户各一入口，token 带 realm |
| 权限码带前缀 | 地基+B | `platform:*`/`tenant:*` 码生效 |
| 单/双准入 | G | `@perm.has` 单准入、`@perm.hasAny` 双准入 |
| 超管通配 | 地基 | `realm=PLATFORM + super_admin` 访问任意接口 200 |
| 数据隔离 | A-1+拦截器 | 平台跨租户、租户限本租户 |
| realm 大小写 | G | LoginVO.realm 小写，与 token 一致 |

---

## 1. 前置条件

- ✅ 代码：A-1/A-2/B/D/G 全部编译通过
- ✅ DB：`三realm-SQL迁移执行清单.md` §2 已执行（B+G SQL 落地），§3 校验全绿
- ✅ 服务：gateway(8010)+auth(8081)+base(8082) 启动正常，§4 冒烟（两个登录 200）通过

---

## 2. 测试数据准备

| 角色 | 来源 | 用途 |
|------|------|------|
| 平台超管 admin | `sys_user`（`seed-superadmin.sql` 建的 `super_admin` 角色） | 平台域验证 + 超管通配 |
| 租户 A 的管理员 | `POST /base/v1/tenants/register`（tenantCode=A，初始化管理员） | 租户域验证（`tenant_admin`，有双准入码） |
| 租户 A 的普通用户 | 租户管理员登录后 `POST /auth/v1/users` 建用户 + 分配非 admin 角色 | 无双准入码的租户用户（验证 403） |
| 租户 B 的管理员 | 同上（tenantCode=B，同 username=admin 验证跨租户重名不串） | 跨租户重名 + 数据隔离 |

> 若已有租户数据，直接用；没有则先注册两个租户（A、B，都用 username=admin 的管理员）验证跨租户重名。

---

## 3. 验证矩阵（设计文档 §12）

> 路径走网关 8010（含模块前缀 `/auth`、`/base`）。token 放 `Authorization: Bearer <token>`。

### 3.1 平台超管链路

| # | 操作 | 预期 | 验证点 |
|---|------|------|--------|
| 1 | `POST /auth/v1/auth/platform/login` {admin/密码} | 200，body `realm:"platform"`，`tenantId:null` | 平台登录分流（D） |
| 2 | `GET /base/v1/tenants/list`（admin token） | 200，返回**所有**租户 | 双准入 + 超管通配（G） |
| 3 | `POST /base/v1/plans`（platform:plan:create，admin token） | 200 | 平台单准入 |
| 4 | `GET /base/v1/plans/list`（admin token） | 200，全部套餐 | 双准入 + 超管通配 |
| 5 | `POST /base/v1/tenants/{id}/suspend`（admin token） | 200 | 平台单准入（停租户） |

### 3.2 租户用户链路

| # | 操作 | 预期 | 验证点 |
|---|------|------|--------|
| 6 | `POST /auth/v1/auth/login` {tenantCode=A, username=admin, 密码} | 200，body `realm:"tenant"`，`tenantId:<A>` | 租户登录分流（D） |
| 7 | `GET /auth/v1/users/list`（租户A admin token） | 200，只返回租户 A 的用户 | tenant:user:list + 数据隔离 |
| 8 | `GET /base/v1/tenants/list`（租户A admin token） | 200，只返回租户 A 自己 | 双准入租户分支（G） |
| 9 | `GET /base/v1/tenants/{A的id}`（租户A admin token） | 200，返回自己租户详情 | 双准入租户 read |
| 10 | `POST /base/v1/plans/subscribe`（租户A admin token） | 200 | tenant:plan:subscribe |
| 11 | `GET /base/v1/plans/list`（租户A admin token） | 200，可订阅套餐 | 双准入 plan:list |

### 3.3 越权 / 隔离 / 边界

| # | 操作 | 预期 | 验证点 |
|---|------|------|--------|
| 12 | 租户A 用户 `POST /base/v1/tenants/{id}/suspend` | **403** | 仅平台码（platform:tenant:suspend） |
| 13 | 租户A 用户 `POST /base/v1/plans`（创建套餐） | **403** | 仅平台码 |
| 14 | 租户A 普通用户（无 tenant:tenant:list）`GET /base/v1/tenants/list` | **403** | 双准入租户分支无码 |
| 15 | 跨租户重名：租户B admin 同 username=admin 登录（tenantCode=B） | 200，`tenantId:<B>`，不串 A | 跨租户重名定位（D） |
| 16 | 跨租户数据隔离：租户A token `GET /base/v1/tenants/{B的id}` | 200 但返回的是 A 自己（或 403/空，看实现） | tenant_id 拦截隔离 |
| 17 | 未登录 `GET /base/v1/tenants/list` | **401** | 认证拦截 |
| 18 | `/rpc/v1/**` 服务间 Feign（不带 token，内部调用） | 不受 @PreAuthorize | RPC 隔离（网关拒外部） |

### 3.4 403 响应码

| 越权接口所在服务 | 403 响应 code | 说明 |
|------------------|--------------|------|
| auth 接口越权 | `1043`（AuthErrorCode.PERMISSION_DENIED） | auth SecurityConfig accessDeniedHandler |
| base 接口越权 | `403`（ResultCode.FORBIDDEN） | base SecurityConfig accessDeniedHandler（base 不依赖 auth） |

> 前端兼容两种 403 code（§12/#12-14 越权走 base → 403；auth 接口越权 → 1043）。

---

## 4. 专项验证

### 4.1 双准入数据隔离（G 核心）

- 平台 admin `GET /base/v1/tenants/list` → 返回**全部**租户（`tenantId=null` → `TenantLineHandlerImpl` 放行 `sys_tenant`）
- 租户用户 `GET /base/v1/tenants/list` → 只返回**自己**租户（`tenant_id=N` 拦截）
- 同一接口、不同 realm、不同数据范围 → 双准入 + 拦截器协作生效

### 4.2 realm 大小写一致（G）

- `POST /auth/v1/auth/platform/login` 响应 body `realm` 字段 → **小写** `"platform"`（`Realm @JsonValue`）
- 解析 token 的 `realm` claim → **小写** `"platform"`（JwtUtil 用 `realm.value()` 存）
- 前端 `store.realm = realm.toUpperCase()` → `PLATFORM`（前端容错不变）
- → LoginVO 与 token 的 realm 大小写一致，不再依赖前端 toUpperCase 容错

### 4.3 超管通配（地基）

- admin（`realm=PLATFORM + userType=super_admin`）访问任意 `tenant:*` 接口 → 200（`@perm.has`/`hasAny` 内超管通配 true，不依赖具体权限码）
- admin 的 token `permissions` 含全部 `tenant:*` 码（`SysRoleService.getPermissionCodesByRoleIds` 查 `sys_role_menu`+`sys_menu` 命中）→ 即便不通配也命中

### 4.4 防暴力破解（D 保留）

- 连续 5 次错密码登录（平台/租户）→ `ACCOUNT_LOCKED`(1007)，30 分钟后解锁
- failKey 用 principal（`platform::username` / `tenant::tenantCode::username`）→ 跨租户同名不串台（租户A admin 锁定不影响租户B admin）

---

## 5. 北极星确认

全部验证项（§3 + §4）通过 → 三 realm 准入落地达成：

```
✅ 三类用户按域隔离（平台 sys_user / 租户 tenant_user / C 端 c_user 占位）
✅ 权限码带前缀（platform:* / tenant:* / user:* 预留）
✅ 接口支持单准入（@perm.has）+ 双准入（@perm.hasAny）
✅ Admin 全权限通配（realm=PLATFORM + super_admin）
✅ 登录分流（platform/login + 租户 login 带 tenantCode）
✅ 数据隔离（平台跨租户、租户限本租户）
✅ realm 大小写后端统一
```

> C 端（`c_user`/`/v1/auth/c/login`）留 Phase 7（表已建占位，`loadUserByUsername` 的 USER 分支抛"未开放"）。本北极星覆盖平台 + 租户两域端到端。

---

## 6. 失败排查指引

| 现象 | 排查 |
|------|------|
| 平台登录 401 用户不存在 | `sys_user` 无 admin → A-2 迁移漏；查 SQL 清单 §6.2 |
| admin 登录 200 但访问接口 403 | token permissions 空 → `seed-superadmin.sql` 没跑；查 SQL 清单 §6.3 |
| 租户登录 401 | tenantCode 不存在 / tenant_user 无此用户 / 密码错 → 统一 `USERNAME_OR_PASSWORD_WRONG`，查 `sys_tenant`+`tenant_user` |
| 租户用户 `/v1/tenants/list` 403 | `tenant_admin` 无 `tenant:tenant:list` → G SQL 没跑；查 SQL 清单 §6.4 |
| realm 大写 | `Realm @JsonValue` 没生效 → 重新编译 + 重启 |
| 跨租户重名串 | failKey 或 tenant_user 查询没带 tenantId → 查 D 的 `loadTenant`（criteria tenantId+usernameExact） |
| 双准入平台分支 false（admin 看不到全部） | `@perm.hasAny` 超管通配没生效 → 查 `PermissionChecker.hasAny`（realm==PLATFORM && super_admin） |

---

## 7. 后续

H 通过 → realm 权限体系**全部落地**（A1/A2/B/D/G/H 完整闭环）。后续：
- **全量裸码替换常量**（G 留后续）：统一 `BasePermission`/`AuthPermission` 动词（`add/edit/del` → `create/update/delete` 对齐 Controller），再全量替换
- **C 端落地**（Phase 7）：`c_user` 业务 + `/v1/auth/c/login` + 手机号/微信登录
- **`AbstractRbacService` 抽象**：两域 RBAC 跑通后上提共性（B §3.4 留）
- **域名识别租户**：替代 body 传 tenantCode（D §3.1 留）
