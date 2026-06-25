# 三 realm 权限体系 · 阶段 D：登录分流

> 📌 **文档性质**：可执行开发步骤文档（规则1「文档先行」）。**用户批准后才能改代码**。
>
> **所属**：三 realm 后续落地第四阶段。**前置 = A-2 + B 已执行**（`sys_user`/`sys_role` 等已分池，`SysUser`/`SysRole`/`SysRoleService` 就位，`User`→`TenantUser` 改名完成，`UserDetailsServiceImpl` 已按 realm 路由）。
>
> **设计依据**：`三realm权限体系-设计.md` §3.5（UserDetailsServiceImpl 按 realm 路由）、§8（登录分流 + tenantCode）。
>
> 本步**非停服窗口**：纯接口新增 + 登录链路改造，不动表结构，可灰度（旧 `/v1/auth/login` 保留为租户登录，body 加 `tenantCode`）。

---

## 0. 定位

A-2 的 `UserDetailsServiceImpl` 是「先查 `sys_user` 后查 `tenant_user`」的**最小分流**（单入口 `/v1/auth/login`），有三个限制：

1. **跨租户重名风险**：`tenant_user` 唯一键是 `(tenant_id, username)`，但 `TenantUserCriteria.username` 是 `LIKE_RIGHT`（前缀搜索），单 `username` 查不仅跨租户命中多条，连"admin/administrator"同前缀也会 `selectOne` 报错。
2. **平台/租户入口未分**：admin 和租户用户走同一 `/v1/auth/login`，前端无法按域区分登录页。
3. **平台/租户重名歧义**：平台 `sys_user` 和租户 `tenant_user` 各有 `admin` 时，"先查 sys_user"会把租户 admin 误判成平台用户。

**D 做完整登录分流**：

```
POST /v1/auth/platform/login   → realm=PLATFORM，查 sys_user（username 全局唯一，EQ 精确匹配）
POST /v1/auth/login            → realm=TENANT，body 带 tenantCode → 查 sys_tenant 得 tenantId → 精确查 tenant_user(tenantId, username)
POST /v1/auth/c/login          → realm=USER，Phase 7（c_user 占位表已建，本步留 switch 分支抛"未开放"）
```

### 0.1 方案选型：username 拼接（不引入自定义 Provider/Token）

设计文档 §3.5 提到"登录分流接口传入 `realm::username`"。D 用**最简方案**：

- `TenantUserServiceImpl` 按入口拼 `principal = "realm::[tenantCode::]username"`，传给 `authenticationManager.authenticate(UsernamePasswordAuthenticationToken(principal, password))`
- `UserDetailsServiceImpl.loadUserByUsername(String principal)` 解析前缀 → realm/tenantCode/username → 路由查询

**复用 Spring Security 默认 `DaoAuthenticationProvider` + `loadUserByUsername(String)`**，不建自定义 `AuthenticationProvider`/`RealmAuthenticationToken`（避免重改造，规则2 渐进）。现状 `TenantUserServiceImpl.login` 已走 `authenticationManager.authenticate(UsernamePasswordAuthenticationToken(...))`，本方案与现状完全吻合，只把 principal 从"裸 username"换成"带 realm 前缀"。

> 备选方案（未来若需更丰富 token）：自定义 `RealmAuthenticationProvider` + `RealmAuthenticationToken`（带 realm/tenantCode 字段）。D 第一版不引入，跑通后若有需要再升级。

### 0.2 相对旧草案的校正说明（本次重写修正点）

旧草案（本文档前一版本）已存在但与 B 改名后代码不同步，直接执行会引入 bug。本次重写校正 4 处：

| # | 旧草案 | 校正为 | 原因 |
|---|--------|--------|------|
| 1 | `UserService`/`UserServiceImpl` | `TenantUserService`/`TenantUserServiceImpl` | B 已把 `User`→`TenantUser` 改名，Service 同步改名 |
| 2 | `SecurityUtils` 加 `setTenantId`/`clear`（用 `CONTEXT` 字段） | **不改 `SecurityUtils`/`common-security`** | 现状 `SecurityUtils` 无 `CONTEXT` 字段（纯从 `SecurityContextHolder` 取）；且"往 SecurityContextHolder 塞临时 Authentication"会与 `DaoAuthenticationProvider` 认证成功后的 `setAuthentication` 冲突。改用「criteria 加内部字段」方案（§0.3），彻底绕开 ThreadLocal |
| 3 | `loadTenant` 用 `c.setUsername(username)` | `c.setTenantId(tenantId)` + `c.setUsernameExact(username)` | `TenantUserCriteria.username` 是 `LIKE_RIGHT`（前缀匹配），登录需 EQ 精确匹配（`SysUserCriteria` 早已是 EQ，租户侧 A-2 漏改）。旧草案没解决 §0 限制1 的跨租户重名 bug |
| 4 | §1 前置"B 已执行" | 补"B 的 SQL 未应用到 DB"提示 | 记忆记录：B 的 `migration-three-realm-B.sql`+`seed-superadmin.sql` 代码已改但 SQL 未跑；D 运行时验证前必须先跑 B 的 SQL，否则 auth 启动查 `tenant_role` 立即崩 |

### 0.3 方案选型：租户登录精确查的实现方式（已定：criteria 加内部字段）

租户登录要精确按 `(tenantId, username)` 查 `tenant_user`，但**认证阶段 `SecurityUtils.getTenantId()` 返回 null** → `TenantLineHandlerImpl.ignoreTable()` 走 null 放行分支（不拼 `WHERE tenant_id`）。`tenantId` 怎么传给这次查询？

- **方案 X（ThreadLocal）**：`SecurityUtils` 加独立 ThreadLocal `setTenantId`/`clear`，登录临时设让拦截器拼 `WHERE tenant_id`，查完 clear。——不改 criteria 惯例，但要改 `common-security`，ThreadLocal 有线程池泄漏风险，时序需小心（`loadRolesAndPermissions` 必须在 clear 前）。
- **方案 Y（criteria 加内部字段）✅ 本文档采用**：`TenantUserCriteria` 加 `tenantId`（EQ）+ `usernameExact`（EQ column=username）两个"内部用"字段，登录直接 `set` + `selectOne`，由 criteria 自拼 `WHERE tenant_id=? AND username=?`，**不依赖拦截器、无 ThreadLocal、不改 common-security**。

**选 Y 的理由**：无泄漏风险、无时序问题、改动面最小（只动 auth 一个 criteria 类 + `UserDetailsServiceImpl`）。代价是 `TenantUserCriteria` 多了 `tenantId` 字段，违背"criteria 不放 tenantId"惯例——但该惯例的理由是"前端不传、拦截器自动加"，登录是认证内部场景（拦截器放行），需自己拼，属合理特例；且**登录后查询拦截器兜底**：前端若恶意传 `?tenantId=999`，拦截器会拼 `WHERE tenant_id=当前租户`，与 criteria 的 `tenant_id=999` AND 在一起 → 冲突查不到，**不泄漏**其他租户数据。

> 已与用户确认采用方案 Y。`usernameExact` 两个方案都要加（`TenantUserCriteria.username` 是 LIKE_RIGHT，登录需 EQ）。

---

## 1. 前置条件

- ✅ A-2 已执行：`sys_user` 拆分，`SysUser`/`SysUserMapper`/`SysUserCriteria`（username 是 **EQ**）就位
- ✅ B 代码已执行：`sys_role` 等分池，`SysRoleService` 就位，`User`→`TenantUser` 改名完成，`UserDetailsServiceImpl` 已按 realm 路由（先 sys_user 后 tenant_user），`TenantUserServiceImpl` 已注入 `AuthenticationManager`/`SysUserMapper`/`SysRoleService`
- ⚠️ **B 的 SQL 必须先应用到 DB**：`sql/migration-three-realm-B.sql`（sys_role/sys_user_role/sys_role_menu 分池）+ `sql/seed-superadmin.sql`（重写版，建平台超管角色/关联）。记忆记录这两个 SQL 代码已写但**未跑**。D 代码指向 `tenant_role`/`tenant_user_role`/`tenant_role_menu` + 无 tenant_id 的 `sys_role` 等，**未迁移的库 auth 启动立即崩**。D 运行时验证（§5）前必须先停服跑这两个 SQL。
- ✅ 现状 `LoginDTO`：`username` + `password`（无 tenantCode）
- ✅ 现状 `TenantUserServiceImpl.login(LoginDTO)`：走 `authenticationManager.authenticate(UsernamePasswordAuthenticationToken(dto.getUsername(), dto.getPassword()))`，principal 是裸 username → D 改为带 realm 前缀
- ✅ 现状 `UserDetailsServiceImpl.loadUserByUsername(String)`：A-2/B 后"先查 sys_user 后查 tenant_user"→ D 改为解析 principal 前缀路由
- ✅ `AuthController` 注入 `TenantUserService tenantUserService`，现有 `register`/`login` 两方法
- ✅ `JwtUtil.generateToken(realm, userId, userName, tenantId, userType, permissions)` 已支持 realm，token 带全部 claim（无需改）
- ✅ `LoginVO` 已有 `realm` 字段（现状 `login` 已 `vo.setRealm(...)`）
- ✅ auth `SecurityConfig` 白名单含 `/v1/auth/login`、`/v1/auth/register`；`AuthenticationManager` 用默认 `config.getAuthenticationManager()`
- ✅ 网关 `GatewayConstant.WHITELIST` 含 `/auth/v1/auth/login` 等（精确匹配）

---

## 2. 本步骤做什么

| 文件 | 动作 |
|------|------|
| `LoginDTO.java` | 改名 `TenantLoginDTO` + 加 `tenantCode` 字段（@NotBlank） |
| `PlatformLoginDTO.java` | 新建（username/password） |
| `TenantUserCriteria.java` | 加 `tenantId`（EQ）+ `usernameExact`（EQ column=username）两个"内部用"字段 |
| `TenantLookupMapper.java` | 新建（auth 侧，`@Select` 查 sys_tenant by tenant_code → tenantId） |
| `AuthController.java` | `/v1/auth/login` 改用 `TenantLoginDTO`；新增 `POST /v1/auth/platform/login` |
| `TenantUserService.java` | `login(TenantLoginDTO)`（替换 `login(LoginDTO)`）+ 新增 `loginPlatform(PlatformLoginDTO)` |
| `TenantUserServiceImpl.java` | 抽 `doLogin(principal, password)` 公共流程；`login` 拼 `tenant::tenantCode::username`；`loginPlatform` 拼 `platform::username`；failKey 用 principal（防跨租户计数串台） |
| `UserDetailsServiceImpl.java` | `loadUserByUsername` 解析 principal 前缀路由（`loadPlatform` 直查 sys_user；`loadTenant` 先查 sys_tenant 得 tenantId 再 criteria 精确查 tenant_user） |
| auth `SecurityConfig.java` | 白名单加 `/v1/auth/platform/login` |
| 网关 `GatewayConstant.java` | `WHITELIST` 加 `/auth/v1/auth/platform/login` |

**不改**：表结构、`JwtUtil`、`@perm`、`LoginVO`、`LoginUser`、`SecurityUtils`、`common-security`、`JwtAuthenticationFilter`、`SecurityConfig` 的 `AuthenticationManager`/`accessDeniedHandler`、`buildLoginUser`/`loadRolesAndPermissions`（B 已就位）。

---

## 3. 为什么这么做（设计原因）

### 3.1 为什么租户登录要带 tenantCode

`tenant_user` 唯一键是 `(tenant_id, username)` —— 同一 `username` 在不同租户可重复（A 校的 admin 和 B 校的 admin 是两条记录）。单 `username` 查 `tenant_user` 跨租户会命中多条 → `selectOne` 报错。必须带 `tenantCode` → 查 `sys_tenant` 得 `tenantId` → 按 `(tenantId, username)` 精确查。

> 完整方案（域名识别租户）留后续：`tsinghua.kunlun.com` → tenantCode=TSINGHUA。第一版 body 传 `tenantCode`。

### 3.2 为什么用 username 拼接而非自定义 Provider

`authenticationManager.authenticate(token)` 默认调 `loadUserByUsername(token.getPrincipal())`，`principal` 是 Object（通常是 String）。把 realm/tenantCode 编码进 principal 字符串，`loadUserByUsername` 解析 —— 零新增组件，复用默认 `DaoAuthenticationProvider`（含 BCrypt 校验、防暴力破解兼容）。

自定义 `RealmAuthenticationToken`/`Provider` 要重写 `supports`/`authenticate` + 注册 Provider，改造重。第一版不值（规则2）。

### 3.3 为什么 platform 登录不用 tenantCode

`sys_user`（平台表）`username` 全局唯一，无 tenant_id → 直接按 username EQ 精确查（`SysUserCriteria.username` 已是 EQ），无需 tenantCode。且 `sys_user` 在 `IGNORE_TENANT_TABLES`，平台 `tenantId=null` 走拦截器放行分支，不需拼 tenant_id。

### 3.4 为什么 auth 侧直连 sys_tenant（不 Feign 调 base）

auth 和 base 同库（`USE kunlun`）。登录流程查 `sys_tenant` by tenant_code 是高频操作，走 Feign 跨服务调用有网络开销。auth 侧建轻量 `TenantLookupMapper`（`@Select` 查 id，`sys_tenant` 在 `IGNORE_TENANT_TABLES` 跳过租户拦截）直连同库，最简。若未来 auth/base 分库，再改 Feign。

### 3.5 为什么用 criteria 加字段（方案 Y）而非 ThreadLocal（方案 X）

见 §0.3。核心：方案 Y 无 ThreadLocal 线程池泄漏风险、无"set→查→loadRoles→clear"时序约束、不改 `common-security`。`loadRolesAndPermissions` 按 `userId`/`roleId` 精确查（id 全局唯一），本就不依赖 tenantId 上下文，所以 `loadTenant` 里 criteria 精确查 user 后直接调 `loadRolesAndPermissions`，无任何上下文传递问题。

### 3.6 为什么 failKey 用 principal 而非纯 username

旧草案租户 failKey 用纯 `username` → 跨租户同名 admin 失败计数会串台（A 租户 admin 锁了，B 租户 admin 也被锁）。用 `principal`（`tenant::tenantCode::username` / `platform::username`）作 failKey，带域+租户+用户名，天然区分，不串台。`redisUtil.getWithTenant` 在认证阶段无 SecurityContext → `buildTenantKey` 返回 global 段（与现状一致），principal 自带的区分保证不串。

---

## 4. 改动清单（完整代码 + 逐段解释）

### 4.1 `TenantLoginDTO.java`（LoginDTO 改名 + 加 tenantCode）

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\model\dto\TenantLoginDTO.java`（原 `LoginDTO.java` 重命名）

```java
package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 租户登录入参 — username + password + tenantCode
 *
 * ⚠️ tenantCode 必填：tenant_user 是 (tenant_id, username) 唯一，
 *    单 username 跨租户重名 → 必须带 tenantCode 定位租户 → (tenantId, username) 精确查
 */
@Data
public class TenantLoginDTO {

    @NotBlank(message = "租户编码不能为空")
    private String tenantCode;

    @NotBlank(message = "用户名不能为空")
    private String username;

    @NotBlank(message = "密码不能为空")
    @Size(min = 5, max = 20, message = "密码长度必须在5-20之间")
    private String password;
}
```

> `LoginDTO.java` 重命名后，全项目引用 `LoginDTO` 的点（`AuthController`/`TenantUserService`/`TenantUserServiceImpl`）同步改 `TenantLoginDTO`。`RegisterDTO`/`UserUpdateDTO` 等不改名（不绑登录）。

### 4.2 `PlatformLoginDTO.java`（新建）

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\model\dto\PlatformLoginDTO.java`

```java
package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 平台登录入参 — sys_user.username 全局唯一，无需 tenantCode */
@Data
public class PlatformLoginDTO {

    @NotBlank(message = "用户名不能为空")
    private String username;

    @NotBlank(message = "密码不能为空")
    @Size(min = 5, max = 20, message = "密码长度必须在5-20之间")
    private String password;
}
```

### 4.3 `TenantUserCriteria.java`（加两个内部用字段）

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\model\criteria\TenantUserCriteria.java`

在现有 criteria 末尾加两个字段（不改现有 `username` LIKE_RIGHT 字段——列表搜索仍用它）：

```java
    // ===== 以下两个字段为登录认证内部用（D 阶段新增），前端列表搜索不传 =====
    // ⚠️ 前端若恶意传 tenantId：登录后查询拦截器会拼 WHERE tenant_id=当前租户，
    //    与 criteria 的 tenant_id AND 在一起 → 冲突查不到，不泄漏其他租户数据

    /** 内部用：登录按 (tenantId, username) 精确查（认证阶段拦截器放行，criteria 自拼 tenant_id） */
    @Query(type = QueryType.EQ)
    private Long tenantId;

    /** 内部用：登录精确匹配 username（username 字段是 LIKE_RIGHT 列表搜索用，登录需 EQ） */
    @Query(type = QueryType.EQ, column = "username")
    private String usernameExact;
```

**逐段解释**：
- `tenantId`（EQ）：登录 `loadTenant` 设值，QueryBuilder 拼 `WHERE tenant_id=?`。列表查询前端不传 → null → QueryBuilder 跳过，不影响。
- `usernameExact`（EQ，`column="username"`）：登录精确匹配。与 `username`（LIKE_RIGHT）是两个字段，互不干扰——登录只 set `usernameExact`，列表只 set `username`。`column="username"` 显式指明映射到 `username` 列（字段名不同需声明）。
- 两个字段都标"内部用"，注释说明拦截器兜底防泄漏。

> **规则6 合规**：仍走 `QueryBuilder.build(criteria)` 单一入口，条件由 `@Query` 注解声明，无裸 `QueryWrapper`/`.eq()`。新增查询条件 = 加字段 + 注解，符合规则6"需要新查询条件 → 在 Criteria 加字段 + @Query"。

### 4.4 `TenantLookupMapper.java`（新建，auth 侧查 sys_tenant）

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\mapper\TenantLookupMapper.java`

```java
package com.kunlun.auth.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/**
 * 租户查询（登录用）— auth 侧直连 sys_tenant（同库）
 *
 * ⚠️ @Select 裸 SQL，只查 id 一列 + 按 tenant_code 全局唯一查 → 不走规则6 QueryBuilder
 *    规则6 管"业务 Entity 条件查询"（Criteria → QueryWrapper）；此处是认证前置的轻量 id 查询，
 *    且 sys_tenant 在 IGNORE_TENANT_TABLES + 认证前无 SecurityContext（拦截器放行），直接 SQL 最简。
 *    若团队要求严格规则6，可改为建轻量 TenantLookupCriteria（仅 tenantCode 字段）+ QueryBuilder，
 *    但 auth 不依赖 base 的 Tenant Entity，@Select 更解耦（只返 id，不返 Entity）。
 * ⚠️ 只返回 id（不返回完整 Tenant Entity，避免 auth 依赖 base 的 Tenant 类）
 */
@Mapper
public interface TenantLookupMapper {

    /** 按 tenant_code 查租户ID（sys_tenant.tenant_code 全局唯一） */
    @Select("SELECT id FROM sys_tenant WHERE tenant_code = #{tenantCode} AND is_deleted = 0 LIMIT 1")
    Long selectIdByCode(String tenantCode);
}
```

> **规则6 边界**：本文档标注此为"QueryBuilder 不支持的场景"边界（认证前置轻量 id 查询，非业务 Entity 条件查询）。执行时若团队要求严格规则6，改为 `TenantLookupCriteria`（仅 `tenantCode` 字段，`@Query(EQ)`）+ `QueryBuilder`——但需 auth 侧建轻量 Tenant Entity 或 Map 映射，解耦性不如 `@Select` 只返 id。默认采用 `@Select`。

### 4.5 `AuthController.java`（加 platform/login + login 改 TenantLoginDTO）

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\controller\v1\AuthController.java`

```java
@Operation(summary = "租户用户登录")
@AuditLog(module = "认证", value = "租户登录", type = OperationType.LOGIN, recordParam = false)
@PostMapping("/v1/auth/login")
public Result<LoginVO> login(@Valid @RequestBody TenantLoginDTO dto) {
    return Result.success(tenantUserService.login(dto));
}

@Operation(summary = "平台用户登录")
@AuditLog(module = "认证", value = "平台登录", type = OperationType.LOGIN, recordParam = false)
@PostMapping("/v1/auth/platform/login")
public Result<LoginVO> platformLogin(@Valid @RequestBody PlatformLoginDTO dto) {
    return Result.success(tenantUserService.loginPlatform(dto));
}
```

> 现有 `register` 接口不变。`/v1/auth/login` 的语义从"通用登录"收敛为"租户登录"（body 加 tenantCode）—— 前端登录页要同步改（租户登录带 tenantCode 字段，平台后台用 `/v1/auth/platform/login`）。import 把 `LoginDTO` 改 `TenantLoginDTO` + 加 `PlatformLoginDTO`。规则8：方法写全路径含 `/v1` 前缀，类上不抽 `@RequestMapping`（现状已合规）。

### 4.6 `TenantUserService.java`（接口）

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\service\TenantUserService.java`

```java
    /** 租户用户登录 — 返回 Token + 用户信息 */
    LoginVO login(TenantLoginDTO dto);

    /** 平台用户登录 — 返回 Token + 用户信息 */
    LoginVO loginPlatform(PlatformLoginDTO dto);
```

（删原 `LoginVO login(LoginDTO dto)`，import `LoginDTO` 改 `TenantLoginDTO` + 加 `PlatformLoginDTO`）

### 4.7 `TenantUserServiceImpl.java`（抽 doLogin + 拼 principal）

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\service\impl\TenantUserServiceImpl.java`

把现有 `login(LoginDTO)` 改造为 `login(TenantLoginDTO)` + `loginPlatform(PlatformLoginDTO)`，公共流程抽 `doLogin(principal, password)`：

```java
    @Override
    public LoginVO login(TenantLoginDTO dto) {
        // 拼 principal：tenant::{tenantCode}::{username} → loadUserByUsername 解析
        String principal = "tenant::" + dto.getTenantCode() + "::" + dto.getUsername();
        return doLogin(principal, dto.getPassword());
    }

    @Override
    public LoginVO loginPlatform(PlatformLoginDTO dto) {
        // 拼 principal：platform::{username}
        String principal = "platform::" + dto.getUsername();
        return doLogin(principal, dto.getPassword());
    }

    /**
     * 公共登录流程：防暴力破解 → authenticate → 签 token → LoginVO
     *
     * ⚠️ failKey 用 principal（带 realm+tenantCode+username）→ 跨租户同名不串台
     * ⚠️ 认证失败统一抛 USERNAME_OR_PASSWORD_WRONG（不区分租户不存在/用户不存在/密码错，防信息泄露）
     */
    private LoginVO doLogin(String principal, String password) {
        // ===== 1. 防暴力破解：检查是否被锁定 =====
        String failKey = AuthConstant.LOGIN_FAIL_KEY_PREFIX + principal;
        Object failCountObj = redisUtil.getWithTenant(failKey);
        long failCount = ObjectUtil.isNull(failCountObj) ? 0 : Long.parseLong(failCountObj.toString());
        BizAssert.isTrue(failCount < AuthConstant.LOGIN_FAIL_MAX_COUNT, AuthErrorCode.ACCOUNT_LOCKED);

        // ===== 2. Spring Security 认证（principal 带 realm 前缀，loadUserByUsername 解析路由）=====
        try {
            UsernamePasswordAuthenticationToken authToken =
                    new UsernamePasswordAuthenticationToken(principal, password);
            Authentication authentication = authenticationManager.authenticate(authToken);

            LoginUser loginUser = (LoginUser) authentication.getPrincipal();
            redisUtil.deleteWithTenant(failKey);

            // ===== 3. 签发 JWT（token 携带 realm/userType/permissions，请求级 @perm.has 直接生效）=====
            String token = jwtUtil.generateToken(loginUser.getRealm(), loginUser.getUserId(),
                    loginUser.getRealName(), loginUser.getTenantId(),
                    loginUser.getUserType(), loginUser.getPermissions());
            return buildLoginVO(token, loginUser);
        } catch (AuthenticationException e) {
            recordLoginFail(failKey);
            throw new AuthException(AuthErrorCode.USERNAME_OR_PASSWORD_WRONG);
        }
    }

    /** LoginVO 构造（从 LoginUser，login/loginPlatform 共用） */
    private LoginVO buildLoginVO(String token, LoginUser loginUser) {
        LoginVO vo = new LoginVO();
        vo.setToken(token);
        vo.setUserId(loginUser.getUserId());
        vo.setUserName(loginUser.getRealName());
        vo.setTenantId(loginUser.getTenantId());
        vo.setRealm(loginUser.getRealm());
        return vo;
    }
```

**逐段解释**：
- `login`（租户）拼 `"tenant::tenantCode::username"`，`loginPlatform` 拼 `"platform::username"`，都委托 `doLogin`。
- `doLogin` 是现状 `login` 的逻辑迁出，principal 换成带前缀的。`recordLoginFail`/`redisUtil`/`BizAssert`/`AuthException` 全部沿用现状（不改）。
- failKey 用 `principal`（§3.6），跨租户同名不串台。
- `buildLoginVO` 抽公共（现状 login 末尾的内联构造迁出）。
- import：`LoginDTO`→`TenantLoginDTO` + 加 `PlatformLoginDTO`。其余 import 不变。

> 现状 `getUserInfo`/`register`/`listUsers`/`updateUser`/`assignRoles`/`resetPassword` 不改。

### 4.8 `UserDetailsServiceImpl.java`（loadUserByUsername 解析 principal + loadPlatform/loadTenant）

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\service\UserDetailsServiceImpl.java`

只改 `loadUserByUsername`（从"先查 sys_user 后查 tenant_user"→ 解析 principal 前缀路由）+ 新增 `loadPlatform`/`loadTenant` 私有方法。`buildLoginUser`/`loadRolesAndPermissions`（B 已就位）**不改**。

注入加 `TenantLookupMapper`：

```java
    private final TenantUserMapper tenantUserMapper;
    private final SysUserMapper sysUserMapper;
    private final TenantLookupMapper tenantLookupMapper;   // D 新增
    private final TenantRoleService tenantRoleService;
    private final MenuService menuService;
    private final SysRoleService sysRoleService;
```

`loadUserByUsername` 改为解析 principal：

```java
    @Override
    public UserDetails loadUserByUsername(String principal) throws UsernameNotFoundException {
        // principal 格式：platform::{username} 或 tenant::{tenantCode}::{username}
        String[] parts = principal.split("::", 3);
        if (parts.length < 2) {
            throw new UsernameNotFoundException("无效的登录凭证格式");
        }
        Realm realm;
        try {
            realm = Realm.valueOf(parts[0].toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new UsernameNotFoundException("无效的登录凭证格式");
        }

        return switch (realm) {
            case PLATFORM -> loadPlatform(parts[1]);                       // username
            case TENANT   -> loadTenant(parts[1], parts[2]);               // tenantCode, username
            case USER     -> throw new UsernameNotFoundException("C端登录未开放（Phase 7）");
        };
    }

    /** 平台登录：查 sys_user（SysUserCriteria.username 是 EQ 精确匹配；sys_user 在 IGNORE_TENANT_TABLES） */
    private LoginUser loadPlatform(String username) {
        SysUserCriteria c = new SysUserCriteria();
        c.setUsername(username);
        SysUser u = sysUserMapper.selectOne(QueryBuilder.build(c));
        if (u == null) {
            throw new UsernameNotFoundException("用户不存在");
        }
        return buildLoginUser(u, Realm.PLATFORM, null);   // 平台 tenantId=null
    }

    /**
     * 租户登录：tenantCode → tenantId → 精确查 tenant_user(tenantId, username)
     *
     * ⚠️ 方案 Y（criteria 加内部字段）：criteria 自拼 WHERE tenant_id=? AND username=?
     *   认证阶段 SecurityUtils.getTenantId()=null → 拦截器 ignoreTable 放行（不拼 tenant_id）
     *   → 由 criteria 的 tenantId + usernameExact 自拼，精确查 (tenantId, username)
     *   不依赖拦截器、无 ThreadLocal、无时序约束
     */
    private LoginUser loadTenant(String tenantCode, String username) {
        Long tenantId = tenantLookupMapper.selectIdByCode(tenantCode);
        if (tenantId == null) {
            throw new UsernameNotFoundException("租户不存在");
        }

        TenantUserCriteria c = new TenantUserCriteria();
        c.setTenantId(tenantId);
        c.setUsernameExact(username);
        TenantUser u = tenantUserMapper.selectOne(QueryBuilder.build(c));
        if (u == null) {
            throw new UsernameNotFoundException("用户不存在");
        }
        return buildLoginUser(u, Realm.TENANT, tenantId);
    }
```

**逐段解释**：
- `split("::", 3)`：limit=3 保证 `tenant::CODE::user` 拆成 `["tenant","CODE","user"]`（CODE/user 里即使有 `::` 也不影响 realm 段）。`platform::user` 拆成 `["platform","user"]`（length=2）。
- `Realm.valueOf` 失败（非法 realm 串）→ 转 `UsernameNotFoundException`（被 DaoAuthenticationProvider 包成 `AuthenticationException` → `doLogin` catch → `USERNAME_OR_PASSWORD_WRONG`）。
- `loadPlatform`：`SysUserCriteria.username` 已是 EQ（A-2 设），`sys_user` 在 IGNORE → 精确查、不拼 tenant_id。复用现有 `buildLoginUser(SysUser, Realm, Long)`。
- `loadTenant`：`tenantLookupMapper.selectIdByCode` 得 tenantId → `TenantUserCriteria` 设 `tenantId`+`usernameExact` → QueryBuilder 拼 `WHERE tenant_id=? AND username=?`（EQ）→ 精确查。复用现有 `buildLoginUser(TenantUser, Realm, Long)`。
- `buildLoginUser` 内部调 `loadRolesAndPermissions`（B 已就位，按 realm 走 SysRoleService/TenantRoleService，按 userId/roleId 精确查，不依赖 tenantId 上下文）——**不改**。

> **删旧逻辑**：现状 `loadUserByUsername` 体的"先查 sys_user 后查 tenant_user"两段查询删除，换成上面的 principal 解析 + `loadPlatform`/`loadTenant`。

### 4.9 auth `SecurityConfig` 白名单加 platform/login

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\config\SecurityConfig.java`

```java
.requestMatchers(
    "/v1/auth/login",
    "/v1/auth/platform/login",      // D 新增
    "/v1/auth/register",
    "/rpc/v1/**",
    "/doc.html", "/swagger-ui/**", "/v3/api-docs/**", "/webjars/**", "/favicon.ico"
).permitAll()
```

> 白名单是**剥离网关前缀后**的下游路径（`/v1/...`，不含 `/auth/` 模块前缀，网关 StripPrefix 剥掉）。

### 4.10 网关 `GatewayConstant.WHITELIST` 加 platform/login

**文件**：`kunlun-gateway\src\main\java\com\kunlun\gateway\constant\GatewayConstant.java`

```java
public static final String[] WHITELIST = {
    "/auth/v1/auth/login",
    "/auth/v1/auth/platform/login",   // D 新增
    "/auth/v1/auth/register",
    "/base/v1/tenants/register"
};
```

> 网关白名单是**含模块前缀**的路径（`/auth/...`），精确匹配（`path.equals(white)`），与下游 SecurityConfig 的 `/v1/...` 对应（网关 StripPrefix 后匹配）。网关不鉴权直接放行到 auth 服务。

> 前端 `.env` / api 调用：平台后台登录改走 `/auth/v1/auth/platform/login`，租户登录走 `/auth/v1/auth/login`（body 加 tenantCode）。前端 `auth.ts` 的 `login` 方法适配（body 加 tenantCode）+ 新增 `platformLogin` 方法。前端改动属联调范畴，本文档只列后端，前端同步另行处理。

---

## 5. 验证

### 5.1 前置（B 的 SQL 必须先跑）

```
⚠️ D 运行时验证前，必须先停服跑 B 的两个 SQL（代码已改、DB 未迁）：
  1. mysql -u... -p... < sql/migration-three-realm-B.sql   # sys_role/sys_user_role/sys_role_menu 分池
  2. mysql -u... -p... < sql/seed-superadmin.sql            # 重写版，建平台超管角色/关联
否则 auth 启动后查 tenant_role/sys_role 立即崩（Java 已指向新表名，库还是旧表）。
```

### 5.2 编译

```bash
mvn -f D:/my/Kunlun/backend/pom.xml compile -q
```

### 5.3 运行时回归

启动 gateway + auth + base，回归：

| 验证项 | 操作 | 预期 |
|--------|------|------|
| 平台登录 | `POST /auth/v1/auth/platform/login` {admin/admin} | 200，token realm=platform，tenantId=null |
| 旧入口租户登录 | `POST /auth/v1/auth/login` {tenantCode/username/password} | 200，token realm=tenant，tenantId=N |
| 跨租户重名 | 两个租户都有 username=admin，分别带各自 tenantCode 登录 | 各自 200，不串 |
| 同租户同前缀 | 租户内 admin + administrator，登录 administrator | 精确命中 administrator（EQ，非 LIKE_RIGHT） |
| 租户不存在 | tenantCode=不存在的 | 401 USERNAME_OR_PASSWORD_WRONG |
| 用户不存在 | 正确 tenantCode + 不存在 username | 401 USERNAME_OR_PASSWORD_WRONG |
| 密码错 | 正确 tenantCode/username + 错密码 | 401 + Redis 失败计数+1 |
| 防暴力破解 | 连续错 5 次 | ACCOUNT_LOCKED |
| failKey 不串台 | A 租户 admin 锁定后，B 租户 admin 仍能登录 | B 不受影响（principal 区分） |
| admin 登录后访问 | `/base/v1/tenants/list` | 200（@perm 通配） |
| 租户用户登录后 | `/auth/v1/users/list` | 200（tenantId=N 拦截） |
| 越权 | 租户用户访问 platform-only 接口 | 403（G 阶段补双准入后更完善） |

### 5.4 验证清单

```
✅ B 的两个 SQL 已应用到 DB（前置）
✅ mvn compile BUILD SUCCESS
✅ /v1/auth/platform/login（admin）→ realm=platform，tenantId=null
✅ /v1/auth/login（tenantCode+username+password）→ realm=tenant，tenantId 正确
✅ 跨租户重名 username 不串（tenantCode 定位）
✅ 同租户同前缀（admin/administrator）精确命中（EQ usernameExact）
✅ 租户不存在 / 用户不存在 / 密码错 → 统一 401 USERNAME_OR_PASSWORD_WRONG
✅ 防暴力破解 Redis 计数（principal 作 failKey，平台/租户/跨租户分离）
```

---

## 6. 风险

1. **前端登录页要改**：租户登录加 `tenantCode` 字段，平台后台用 `/v1/auth/platform/login`。前端 `auth.ts` + 登录页组件同步。若前端未改，旧 `/v1/auth/login` 不带 tenantCode 会校验失败（`@NotBlank tenantCode`）。属联调范畴，后端就绪后前端跟进。
2. **`TenantUserCriteria` 加 `tenantId` 字段的安全性**：该字段可被前端 Spring 绑定，但**登录后查询拦截器兜底**——拦截器拼 `WHERE tenant_id=当前租户`，前端传的 `tenantId` 若与之不同会 AND 冲突 → 查不到，**不泄漏**。**审查点**：项目内所有**无 SecurityContext 的内部查询**若复用 `TenantUserCriteria`（如定时任务/系统初始化），前端不可控的 `tenantId` 会生效——需审查此类用法（现状仅 `listUsers` 登录后用，安全；`register` 用 `criteria.setUsername` 不设 tenantId，安全）。
3. **`TenantLookupMapper` 裸 @Select 与规则6**：§4.4 标注了边界。若团队要求严格规则6，改为 `TenantLookupCriteria` + QueryBuilder（需 auth 侧轻量 Tenant Entity 或 Map 映射）。默认采用 `@Select`（解耦，只返 id）。
4. **`/v1/auth/login` 语义变更**：从"通用登录"收敛为"租户登录"。若有第三方调用旧 `/v1/auth/login` 不带 tenantCode，会 400。需通知调用方。
5. **C 端登录 `/v1/auth/c/login` 未实现**：D 留 `loadUserByUsername` 的 USER 分支抛"未开放"，Phase 7 补 c_user 查询 + 手机号/微信登录。本步不建 `/v1/auth/c/login` Controller 接口（避免暴露未实现入口）。
6. **username 含 `::`**：拼 principal 用 `::` 分隔，若 username 本身含 `::` 会解析错乱。约束 username 不含 `::`——注册时 `RegisterDTO.username` 已有 `@Pattern("^[a-zA-Z0-9_]+$")`（步骤15），天然禁 `:`，安全。平台用户注册入口未建，若后续建同样加 `@Pattern` 禁 `:`。
7. **principal 解析异常兜底**：`Realm.valueOf` 失败（非法 realm 串）已 try-catch 转 `UsernameNotFoundException`（§4.8），不会抛 `IllegalArgumentException` 到外层。

---

## 7. 下一步预告：G 双准入 + realm 错误码 + AccessDenied handler

D 后登录完整分流（平台/租户各一入口 + tenantCode 精确定位），但：
- base 接口仍是单准入（`@perm.has('platform:tenant:list')` 或 `tenant:tenant:list` 单一），未支持"平台 OR 租户"双准入（如 `/v1/tenants/list` 平台看全部、租户看自己）
- `AuthErrorCode` 无 realm 段错误码（1060+）
- 现有 Controller 裸权限码字符串未替换为 `BasePermission`/`AuthPermission` 常量（B 已建常量类，未替换）

**G** 做：
- `@perm` 加 `hasAny(...)` 方法（base 接口改双准入：`@perm.hasAny('platform:tenant:list','tenant:tenant:list')`）
- `AuthErrorCode` 加 realm 段 1060-1065（REALM_REQUIRED/REALM_MISMATCH/PLATFORM_REQUIRED/TENANT_REQUIRED/PERMISSION_DENIED/TENANT_CODE_REQUIRED）
- base `SecurityConfig` 补 `accessDeniedHandler`（返回 403 Result，auth 已有 1043/base 待核对）
- 现有 Controller 裸权限码字符串替换为 `BasePermission`/`AuthPermission` 常量
- 补授双准入租户码给 tenant_admin（seed）

> G 之后：H 端到端验证（三 realm 准入落地，北极星）。

---

## 8. 执行批准

本文件为**开发步骤文档**（规则1）。**用户批准后**方可按 §4 改/建 10 处（DTO 改名+新建、TenantUserCriteria 加字段、TenantLookupMapper 新建、AuthController/TenantUserService/TenantUserServiceImpl/UserDetailsServiceImpl/SecurityConfig/网关白名单）。

**执行顺序建议**（非停服，可灰度）：
1. §4.1-4.4 DTO + criteria + mapper（基础类，先就位）
2. §4.8 `UserDetailsServiceImpl`（核心路由，依赖 4.3/4.4）
3. §4.6-4.7 `TenantUserService`/`Impl`（依赖 4.1/4.2）
4. §4.5 `AuthController`（依赖 4.6/4.7）
5. §4.9-4.10 白名单（最后，接口就位后放行）
6. `mvn compile` 兜底
7. §5.1 跑 B 的 SQL（前置）→ §5.3 运行时回归

**未批准前不改任何代码/SQL**。本步规模小（纯接口新增 + 登录链路改造，无表结构变更、无 common-security 改动），执行风险低。
