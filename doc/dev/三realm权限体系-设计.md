# 三 realm 权限体系设计（平台 / 租户 / C 端）

> 📌 **文档性质**：架构设计 + 实施规划。**分阶段落地**：本次已执行「权限地基」（见下方「§0 落地节奏」），后续拆表/平台域/登录分流等阶段待后续会话推进。每步 `mvn compile`/接口验证。
>
> **起因**：系统需区分 3 类用户（平台级 / 租户级 / 真实业务用户），权限编码要体现"哪类用户能访问"，接口可能同时要求"平台 + 租户"都能访问，且 Admin 账号要有全部权限。
>
> **依据**：`架构总览.md` §1 北极星 + `多租户应用市场架构设计.md` §2-3（三 realm 用户模型 + RBAC 按 realm 分池）。
>
> **决策（已与用户确认）**：
> - Admin = **平台超管**（迁移前在现 `sys_user` 标 `tenant_id=0`；拆表后入 `sys_user` 平台表**无 `tenant_id` 列**、`realm=platform`、`super_admin` 角色、全权限通配放行——通配靠 `realm+userType` 判定，**不靠 `tenant_id`**）
> - 三类用户区分 = **现在就拆三表**（`sys_user` / `tenant_user` / `c_user`）
> - 类型准入 = **权限码带 realm 前缀**（`platform:` / `tenant:` / `user:`）
> - 范围 = **完整过渡方案**（一次到位：拆表 + 分池 + token realm + 通配 + 登录分流 + 接口标注）

---

## 0. 落地节奏（分阶段 · 本次已执行「权限地基」）

### 本次（地基阶段，2026-06-24）
**不动表结构、不拆表、不复制平台域、不动 BaseEntity**。只做让 `@PreAuthorize` 真正跑通的最小闭环：

1. `Realm` 枚举 + `LoginUser` 加 `realm`/`userType`（见 §3.1/3.2）
2. **token 带 permissions**（补漏）— 登录把权限码列表写入 JWT，`JwtAuthenticationFilter` 解析即得非空 permissions
3. **`@Component("perm")` 自定义 Bean 取代 §4 的 PermissionEvaluator**（补漏/化解矛盾）— 接口统一 `@PreAuthorize("@perm.has('xxx')")`，超管（realm=PLATFORM + userType=super_admin）通配放行
4. `base` 的 `SecurityConfig` 补 `@EnableMethodSecurity`（补漏）— 否则 base 接口 `@PreAuthorize` 不生效
5. auth/base 现有接口打权限码（先 `tenant:` / `platform:` 单准入）
6. 菜单模板 `permission` 改 `sys:`→`tenant:` 前缀 + 二级菜单补菜单级 list 码

> **3 项补漏（执行核对中发现，设计原文未覆盖）**：
> - **请求级权限加载**：原文 `JwtAuthenticationFilter` 重建的 `LoginUser.permissions` 永远为空（token 不存权限码），导致 `hasAuthority` 全空转 → token 带 permissions 修复。
> - **超管通配入口**：§4 `PermissionEvaluator(hasPermission)` 与 §5 `hasAuthority` 入口不同、自相矛盾 → 统一改 `@perm.has(...)`。
> - **base 方法级权限**：`base/SecurityConfig` 缺 `@EnableMethodSecurity` → 补上。

### 后续阶段（实际重排为 A1→A2→B→D→G→H，各阶段文档已生成）

> ⚠️ **实际执行重排**（不同于下方原列 A/B/C/D 顺序，详见各阶段文档 + `00-阅读指南.md`「三 realm 后续落地」分区）：
> - **A-1** BaseEntity 拆分（原 C 提前，A-2 硬前置）→ `三realm权限体系-A1-BaseEntity拆分.md` ✅ 已执行
> - **A-2** 拆 sys_user + 数据迁移（原 A 收敛：只拆 sys_user，不拆 sys_role 等）→ `三realm权限体系-A2-拆表与数据迁移.md` ✅ 已执行
> - **B** 平台域 Sys* Service+Controller+权限分池（原 B）→ `三realm权限体系-B-平台域RBAC与分池.md` ⬜ 待执行
> - **D** 登录分流（原 D+F 合并）→ `三realm权限体系-D-登录分流.md` ⬜ 待执行
> - **G** base 双准入 + realm 错误码（原 G）→ `三realm权限体系-G-双准入与错误码.md` ⬜ 待执行
> - **H** 端到端验证（原 H）⬜ 待执行
> - **取消 E**（PermissionEvaluator）→ 地基阶段已用 `@perm` Bean 取代（§4）
> - **C 并入 A-1**、**F 并入 D**（见上）

原列（保留作设计参考，实际以上方重排为准）：
- A 拆三表 + 数据迁移（sys_user→tenant_user 等）
- B 平台域 Sys* 实体/Service/Controller
- C BaseEntity 拆分（TenantEntity）
- D 登录分流（/v1/auth/platform/login、租户登录带 tenantCode）
- 顺带：base 接口 platform+tenant 双准入、realm 段错误码（1060+）

> 本阶段 `realm` 靠 `tenantId == SUPER_TENANT_ID(0)` 判定（Admin 仍是 sys_user 中 tenant_id=0 的记录），完全在现有表结构内。
> ⚠️ A-2 拆表后平台用户迁入新 `sys_user`（无 tenant_id 列），`LoginUser.tenantId=null`，改靠 `null` 放行（不再靠 0），见 A-2 文档。

---

## 1. 三 realm 用户模型

### 1.1 三类用户边界

| 维度 | platform（平台用户） | tenant（租户用户） | user（C 端真实用户） |
|---|---|---|---|
| 归属 | 平台，**无 tenant_id** | 属于某个 tenant | 属于某个 tenant |
| 认证 | 账号密码（后台） | 账号密码 | 手机号 / 微信（Phase 7） |
| 权限边界 | 全平台（跨所有租户） | 限本租户内 | 限本租户 + 仅本人数据 |
| 数据隔离 | 可跨租户（需审计） | `tenant_id = 自己` | `tenant_id = 自己 AND user_id = 自己` |
| 表 | `sys_user` | `tenant_user` | `c_user` |
| token realm | `platform` | `tenant` | `user` |

### 1.2 三张身份表（各自独立）

```sql
-- 平台用户（平台运营方，无 tenant_id）
sys_user(
  id, username, password_hash, real_name, phone, status, last_login_at,
  -- 无 tenant_id 列
  UNIQUE(username)                       -- 平台全局唯一
)

-- 租户用户（商户员工 / 操作员，带 tenant_id）
tenant_user(
  id, tenant_id NOT NULL, username, password_hash, real_name, phone, status, last_login_at,
  UNIQUE(tenant_id, username)            -- 租户内唯一
)

-- C 端用户（真实消费者/客户，Phase 7 落地，先建表占位）
c_user(
  id, tenant_id NOT NULL, phone, openid, unionid, nickname, status,
  UNIQUE(tenant_id, phone)               -- 租户内手机号唯一（跨租户可重复，见下）
)
```

**C 端用户 = 每租户一份**（已定，消除架构设计 §11 待确认项）：c_user 必属于某租户（`tenant_id NOT NULL`），**租户内手机号唯一、跨租户可重复**——同一手机号在 A、B 租户是两条独立 c_user 记录，不共享账号/数据。适合"租户即独立商户、客户不跨商户共享"的场景。数据隔离走双过滤 `tenant_id=自己 AND user_id=自己`（架构设计 §7.2 C 端双隔离）。

**分开建表的理由**（同架构设计 §2.2）：字段结构不同（`sys_user` 无 `tenant_id`、`c_user` 走 `openid`）、规模差数量级、生命周期不同；统一表用 `user_type` 区分会产生大量可空字段与鉴权分支。

### 1.3 与现状的关系（迁移要点）

- 现有 `sys_user`（`kunlun-auth`，步骤 14-22 在用）**实际承担 `tenant_user` 职责**（带 `tenant_id`、租户内唯一）→ **整表改名为 `tenant_user`**，字段基本不变。
- 现有 `Admin` 账号（`tenant_id=0`）→ 迁入新 `sys_user`（平台域，`tenant_id` 列不存在，去掉该列值）。
- `c_user` 新建空表（Phase 7 C 端业务前用不到，先建表占位对齐架构）。

> ⚠️ **平台用户没有 `tenant_id`**：拆表后 `sys_user` 无 `tenant_id` 列，`LoginUser.tenantId` 对平台域为 `null`。租户拦截器 `TenantLineHandlerImpl` 见 `tenantId==null` 即放行（不拼 `WHERE tenant_id`，平台可跨租户查）——**平台域放行靠 `null`，不靠魔数 0**。
>
> `MybatisConstant.SUPER_TENANT_ID=0` 是**迁移前现状**用 0 标记平台账号的遗留常量；迁移后新代码**不依赖 0 判平台**（改用 `realm==PLATFORM` 或 `tenantId==null`），该常量保留作兼容/语义标记，逐步淡出。

---

## 2. 权限模型（RBAC 按 realm 分池 + 权限码带前缀）

### 2.1 三套角色 / 权限（分池）

```sql
-- 平台域
sys_role(id, code, name)                 -- super_admin, platform_ops, platform_finance
sys_permission(id, code)                 -- platform:tenant:create, platform:tenant:suspend, platform:plan:manage
sys_role_permission(role_id, permission_id)
sys_user_role(user_id, role_id)

-- 租户域
tenant_role(id, tenant_id, code, name)   -- tenant_admin, tenant_manager, tenant_staff（带 tenant_id，租户可自定义）
tenant_permission(id, code)              -- tenant:user:add, tenant:role:assign, tenant:plan:subscribe
tenant_role_permission(role_id, permission_id)   -- 若租户可自定义角色，此表带 tenant_id
tenant_user_role(tenant_id, user_id, role_id)

-- C 端域（Phase 7，简单系统可暂不建，c_user 直接挂 role_code）
c_role(id, code)                         -- member, vip
c_permission(id, code)                   -- user:order:place, user:profile:edit_self
```

**分池目的**（架构设计 §3.1）：`sys_role` 只能引用 `sys_permission`，`tenant_role` 只能引用 `tenant_permission`——从结构上杜绝"给租户用户授予平台权限"的致命误配。

### 2.2 权限码规范（带 realm 前缀）

格式：`{realm}:{resource}:{action}`

| 域 | 示例权限码 | 含义 |
|---|---|---|
| platform | `platform:tenant:create` | 平台用户创建租户 |
| platform | `platform:tenant:suspend` | 平台用户停用租户 |
| platform | `platform:plan:manage` | 平台用户管理套餐 |
| tenant | `tenant:user:add` | 租户用户管理-新增用户 |
| tenant | `tenant:role:assign` | 租户用户分配角色 |
| tenant | `tenant:plan:subscribe` | 租户用户订阅套餐 |
| user | `user:order:place` | C 端用户下单 |
| user | `user:profile:edit_self` | C 端用户改自己资料 |

**为什么带前缀**（贴合"编码体现哪类用户能访问"诉求）：
- 一眼看出权限归属哪个 realm → 接口上 `hasAuthority('platform:tenant:create')` 自带类型校验。
- 单池现状下用编码前缀**替代分表**做类型隔离（分池是更强隔离，前缀是编码层约束，二者叠加更稳）。
- 与现有 `sys:user:add`（无 realm 前缀）不兼容 → 现有菜单模板权限码需改写（§7 清单）。

### 2.3 菜单与权限码的关系

现有 `sys_menu.permission` 字段存按钮权限码（如 `sys:user:add`）。改造后：
- `sys_menu`（菜单树）仍按 realm 分三套：`sys_menu`（平台菜单模板）、`tenant_menu`（租户菜单模板）、`c_menu`（C 端，Phase 7）。
- 菜单的 `permission` 字段值统一带前缀（`tenant:user:add` 等）。
- 租户注册时复制 `tenant_menu` 模板（现步骤 22 `copyTemplateMenus` 的逻辑保留，改操作表名）。

> 简化路径（推荐）：第一版不拆 `sys_menu`/`tenant_menu`，仍用单表 `sys_menu` + `tenant_id` 区分（`tenant_id=0` 是平台菜单模板，`tenant_id=N` 是租户复制的菜单），仅把 `permission` 字段值改带前缀。菜单分表留到 C 端菜单出现时再做。**权限分池（role/permission）仍按 §2.1 拆**，菜单暂不拆。

---

### 2.4 RBAC 代码公用策略（分表 ≠ 分代码）

平台域和租户域都要 RBAC（用户/角色/菜单/权限码），**不能写两遍**。原则：**数据层分（物理隔离防误配），逻辑层公用（泛型基类写一遍），接口层分流（平台/租户各一套薄 Controller）**。

#### 四层分工

| 层 | 分还是公用 | 说明 |
|---|---|---|
| Entity / Mapper | **分** | 各域各表各 Entity（`SysRole`/`TenantRole`、`SysUser`/`TenantUser`），物理隔离，结构上杜绝跨域误配 |
| Service 逻辑 | **公用** | 抽泛型基类 `AbstractRbacService`（角色 CRUD / 分配权限 / 分配用户 / 菜单树 / 权限码加载），逻辑写一遍，归 `kunlun-common-security` |
| Controller | **分流** | 平台 `/v1/platform/users|roles|menus`（权限码 `platform:*`）+ 租户 `/v1/users|roles|menus`（权限码 `tenant:*`），都薄委托各自 Service |
| 登录/权限加载 | **分流+公用** | `UserDetailsServiceImpl` 按 realm 路由不同身份表（§3.5），但"加载角色→算权限码"逻辑共用 |

#### 连带改造：BaseEntity 拆分（关键）

现状 `BaseEntity`（步骤06）带 `tenantId`。但平台域 `sys_user`/`sys_role` **无 `tenant_id` 列**，不能直接 `extends` 现有 `BaseEntity`（MyBatis-Plus 会按 `tenant_id` 列映射，表无此列报错）。拆分：

```
BaseEntity（无 tenant_id）              ← id/createTime/updateTime/isDeleted/createBy/updateBy，所有 Entity 基类
  └── TenantEntity extends BaseEntity   ← 加 tenantId，租户域 Entity 基类
```

- 平台域：`SysUser`/`SysRole`/`SysPermission` `extends BaseEntity`（无 tenant_id）
- 租户域：`TenantUser`/`TenantRole`/`TenantPermission`/`CUser` `extends TenantEntity`（有 tenant_id）
- `TenantLineHandlerImpl` 只对 `extends TenantEntity` 的表注入 `WHERE tenant_id`——平台域表天然不拦截（与 §1.3 "平台域放行靠 null" 一致，靠 Entity 基类区分而非魔数 0）

#### 泛型 RBAC 基类示意

```java
// kunlun-common-security：RBAC 逻辑基类（写一遍）
public abstract class AbstractRoleService<R, M extends BaseMapper<R>>
        extends BaseServiceImpl<M, R> {
    /** 分配权限给角色 — 子类提供各自关联表 Mapper */
    public abstract void assignPermissions(Long roleId, List<Long> permissionIds);
    /** 查角色权限码 */
    public abstract List<String> getPermissionCodes(Long roleId);
    // 角色 CRUD 走基类 BaseServiceImpl（toEntity/QueryBuilder/updateById 全复用）
}

// 租户域（kunlun-auth）
@Service class TenantRoleServiceImpl
        extends AbstractRoleService<TenantRole, TenantRoleMapper> { ... }

// 平台域（kunlun-auth 平台后台包，或 kunlun-base）
@Service class SysRoleServiceImpl
        extends AbstractRoleService<SysRole, SysRoleMapper> { ... }
```

> 关联表（`sys_role_permission`/`tenant_role_permission`、`sys_user_role`/`tenant_user_role`）表名不同 → 泛型基类用抽象方法让子类各提供关联 Mapper。第一版可让子类各实现这两个方法（差异小），两域跑通后再上提共性，**避免一开始过度抽象**（规则2 渐进式）。

#### Controller 分流

```java
// 租户域（现有，路径不变，补权限码）
@RestController
public class RoleController {                              // com.kunlun.auth.controller.v1
    @PreAuthorize("hasAuthority('tenant:role:list')")
    @GetMapping("/v1/roles/list")                          // 委托 TenantRoleService
    public Result<PageResult<RoleVO>> list(RoleCriteria c) { ... }
}

// 平台域（新增）
@RestController
public class PlatformRoleController {                      // com.kunlun.auth.controller.v1
    @PreAuthorize("hasAuthority('platform:role:list')")
    @GetMapping("/v1/platform/roles/list")                 // 委托 SysRoleService
    public Result<PageResult<SysRoleVO>> list(SysRoleCriteria c) { ... }
}
```

#### 简化路径（第一版推荐，符合规则2 渐进式）

1. **租户域 RBAC 先做透**：现状 `RoleService`/`MenuService`/`UserService`（操作 `sys_role`/`sys_menu`/`sys_user`）→ 迁移为 `TenantRoleService`/`TenantMenuService`/`TenantUserService`（操作 `tenant_*` 表），逻辑基本不动（改表名/Entity/Mapper 引用）。
2. **平台域 RBAC 复制一套**：新建 `SysRoleService`/`SysMenuService`/`SysUserService`（操作 `sys_*` 表），先复制租户域逻辑 + 改权限码前缀 + 放开 tenant_id，**先不强行抽泛型基类**。
3. **渐进抽基类**：两域跑通后，把重复的"角色 CRUD/分配/菜单树/权限码加载"逐步上提到 `AbstractRbacService`。

> 与「RBAC补全-用户角色分配与权限码.md」协调：那份是**单池现状下**补全用户角色分配 + 权限码覆盖（恢复联调），**先做**；三 realm 拆表后，那份的 RBAC 逻辑直接迁到 `TenantXxxService`，平台域复制一份——两份文档不冲突，先后执行。

---

## 3. token + LoginUser 改造

### 3.1 Realm 枚举（归 kunlun-common-security）

```java
package com.kunlun.common.security.context;

/**
 * 用户域 — 三 realm：平台 / 租户 / C 端
 * 对齐「多租户应用市场架构设计」§2 三 realm 用户模型。
 */
public enum Realm {
    PLATFORM,   // 平台用户（sys_user，无 tenant_id，跨租户）
    TENANT,     // 租户用户（tenant_user，限本租户）
    USER;       // C 端用户（c_user，限本人）

    /** token realm 字符串值（JWT claim + 权限码前缀） */
    public String value() {
        return name().toLowerCase();   // platform / tenant / user
    }
}
```

> 放 `kunlun-common-security` 的 `context` 包（与 `LoginUser`/`SecurityUtils` 同包），因为 realm 是认证域概念，auth/base 都要用。常量前缀字符串也归此（§3.3）。

### 3.2 LoginUser 加 realm

```java
@Data
public class LoginUser implements UserDetails {
    private Realm realm;          // 新增：用户域（决定走哪套身份表/权限池/数据范围）
    private Long userId;
    private String realName;
    private Long tenantId;        // platform 域为 null
    private String userType;      // 角色码（如 super_admin / tenant_admin），通配放行用
    @JsonIgnore private String password;
    private List<String> permissions;
    private Integer status;
    // ... UserDetails 方法不变
}
```

> `userType` 存"主角色码"（登录时取用户第一个角色的 code），用于 `super_admin` 通配判定。也可不存 `userType`、改在权限列表里塞一个 `*` 通配码——见 §4 两种实现选一。

### 3.3 SecurityConstant 补 realm 键名

```java
// JWT Claims 键名（新增）
/** 用户域在 JWT 中的键名 → token.claims.get("realm") */
public static final String CLAIM_REALM = "realm";
```

### 3.4 JwtUtil 签发/解析加 realm

```java
public String generateToken(Realm realm, Long userId, String userName, Long tenantId) {
    // ... 原有 claims +
    .claim(SecurityConstant.CLAIM_REALM, realm.value())
    // tenantId 为 null 时（platform）不写或写 null
}

public LoginUser parseToLoginUser(String token) {
    Claims claims = parseToken(token);
    LoginUser u = new LoginUser();
    u.setRealm(Realm.valueOf(claims.get(SecurityConstant.CLAIM_REALM, String.class).toUpperCase()));
    u.setUserId(claims.get(CLAIM_USER_ID, Long.class));
    u.setRealName(claims.get(CLAIM_USER_NAME, String.class));
    u.setTenantId(claims.get(CLAIM_TENANT_ID, Long.class));   // platform 时为 null
    return u;
}
```

### 3.5 UserDetailsServiceImpl 按 realm 路由

登录时按 `realm` 走不同身份表 + 不同权限池（§8 登录分流决定 realm）：

```java
@Override
public UserDetails loadUserByUsername(String realmAndUsername) {
    // 登录分流接口传入 "realm::username"（见 §8），或用单独的 loadByRealm(realm, username)
    Realm realm = ...; String username = ...;
    return switch (realm) {
        case PLATFORM -> platformUserDetailsService.load(username);   // 查 sys_user + sys_role_permission
        case TENANT   -> tenantUserDetailsService.load(username);     // 查 tenant_user + tenant_role_permission
        case USER     -> cUserDetailsService.load(username);          // Phase 7
    };
}
```

> 实施时建议拆三个 `XxxUserDetailsServiceImpl`（或一个类内三方法），各自注入对应 Mapper，避免一个类塞三套依赖。

---

## 4. super_admin 全权限通配

> ⚠️ **本次落地改用 `@Component("perm")` Bean（见「§0 落地节奏 补漏③」）**：接口统一 `@PreAuthorize("@perm.has('xxx')")`，超管在 `PermissionChecker.has()` 内通配返回 true。下方 A/B 方案为原始设计备选，A 方案的 PermissionEvaluator 思路已被 @perm Bean 取代（更直观、超管不依赖 hasPermission/hasAuthority 入口差异）。

平台超管（`realm=PLATFORM` + `userType=super_admin`）要有全部权限。两种实现（选一，推荐 A）：

### 方案 A：自定义 `PermissionEvaluator`，super_admin 命中通配（推荐）

```java
@Component
public class KunlunPermissionEvaluator implements PermissionEvaluator {

    @Override
    public boolean hasPermission(Authentication auth, Object target, Object permission) {
        LoginUser u = SecurityUtils.getLoginUser();
        if (u == null) return false;
        // 平台超管通配放行
        if (u.getRealm() == Realm.PLATFORM && "super_admin".equals(u.getUserType())) {
            return true;
        }
        // 其余按权限码命中
        Collection<? extends GrantedAuthority> authorities = auth.getAuthorities();
        return authorities.stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(p -> Objects.equals(p, permission));
    }
    // hasPermission(auth, targetId, targetType, permission) 同理
}
```

注册到 `SecurityConfig` 的 `MethodSecurityConfig`（`@EnableMethodSecurity` 下用 `DefaultMethodSecurityExpressionHandler` 注入自定义 evaluator），之后 `@PreAuthorize("hasPermission(#xxx,'platform:tenant:create')")` 走此逻辑。

### 方案 B：登录时给 super_admin 塞通配权限码 `*`

`UserDetailsServiceImpl` 平台分支里，若用户是 `super_admin`，`permissions = List.of("*")`，并在权限比对处把 `*` 视为通配。改动小但散落在比对处，不如 A 集中。

> 选 A：通配逻辑集中在 evaluator，权限码列表保持真实授予的码（审计清晰）。

---

## 5. 接口准入规范

### 5.1 单类型准入

> ⚠️ **本次落地统一用 `@perm.has(...)`**（见「§0 落地节奏」）：`@PreAuthorize("@perm.has('platform:tenant:create')")`。请求级 authorities 来自 token permissions（本次已带），超管通配由 @perm 处理。下方 `hasAuthority` 为原始设计写法，保留作语义参考。

```java
// 仅平台用户
@PreAuthorize("hasAuthority('platform:tenant:create')")
@PostMapping("/v1/tenants")
public Result<Long> createTenant(@Valid @RequestBody TenantCreateDTO dto) { ... }
```

### 5.2 多类型准入（平台 或 租户）

用 `hasAnyAuthority` 表达 OR：

```java
// 平台或租户都能查租户列表（平台看全部、租户看自己——数据范围由 tenant_id 隔离）
@PreAuthorize("hasAnyAuthority('platform:tenant:list', 'tenant:tenant:list')")
@GetMapping("/v1/tenants/list")
public Result<PageResult<TenantVO>> list(TenantCriteria criteria) { ... }
```

### 5.3 仅登录（不限类型）

```java
// 任何登录用户都能查自己信息
@PreAuthorize("isAuthenticated()")
@GetMapping("/v1/users/me")
public Result<UserInfoVO> me() { ... }
```

### 5.4 命名约定

- 权限码一律 `realm:resource:action` 三段，全小写，`resource` 用单数资源名（`tenant`/`user`/`role`/`plan`/`order`）。
- `action` 统一动词：`list` / `create` / `read` / `update` / `delete` / `suspend` / `resume` / `assign` / `subscribe` / `change`。
- 权限码作为字符串常量集中定义（§6），接口注解里引用常量而非裸字符串（规则3零魔法值的延伸）。

---

## 6. 权限码常量集中定义

按"常量跟着模块走"（规则5）：每个域的权限码常量归对应服务模块。

```java
// kunlun-base：平台域权限码（管租户/套餐）
public final class BasePermission {
    public static final String TENANT_CREATE   = "platform:tenant:create";
    public static final String TENANT_LIST     = "platform:tenant:list";
    public static final String TENANT_SUSPEND  = "platform:tenant:suspend";
    public static final String TENANT_RESUME   = "platform:tenant:resume";
    public static final String PLAN_MANAGE     = "platform:plan:manage";
    public static final String PLAN_SUBSCRIBE  = "tenant:plan:subscribe";   // 租户域
    public static final String PLAN_CHANGE     = "tenant:plan:change";
    private BasePermission() {}
}

// kunlun-auth：租户域权限码（管用户/角色/菜单）
public final class AuthPermission {
    public static final String USER_ADD    = "tenant:user:add";
    public static final String USER_LIST   = "tenant:user:list";
    public static final String ROLE_ASSIGN = "tenant:role:assign";
    public static final String MENU_MANAGE = "tenant:menu:manage";
    private AuthPermission() {}
}
```

接口注解引用常量：

```java
@PreAuthorize("hasAuthority(@basePermission.TENANT_LIST)")   // 或 T(BasePermission).TENANT_LIST
```

> SpEL 引用常量两种写法：`T(com.kunlun.base.constant.BasePermission).TENANT_LIST`（全限定名）或把常量类注册成 Bean `@basePermission.TENANT_LIST`。推荐前者，无需改常量类为 Bean。

---

## 7. 现有接口标注清单

### 7.1 kunlun-auth（`controller.v1`）

| 接口 | 权限码 | 标注 |
|------|--------|------|
| `POST /v1/auth/login` | — | `permitAll`（登录） |
| `POST /v1/auth/register` | — | `permitAll`（租户注册） |
| `GET /v1/users/me` | — | `@PreAuthorize("isAuthenticated()")` |
| `GET /v1/users/list` | `tenant:user:list` | `hasAuthority` |
| `POST /v1/users` | `tenant:user:add` | `hasAuthority` |
| `PUT /v1/users/{id}/update` | `tenant:user:update` | `hasAuthority` |
| `DELETE /v1/users/{id}/delete` | `tenant:user:delete` | `hasAuthority` |
| `GET /v1/roles/list` | `tenant:role:list` | `hasAuthority` |
| `POST /v1/roles` | `tenant:role:create` | `hasAuthority` |
| `PUT /v1/roles/{id}/update` | `tenant:role:update` | `hasAuthority` |
| `DELETE /v1/roles/{id}/delete` | `tenant:role:delete` | `hasAuthority` |
| `PUT /v1/roles/{id}/assign-menus` | `tenant:role:assign` | `hasAuthority` |
| `GET /v1/menus/tree` | `tenant:menu:list` | `hasAuthority` |
| `POST /v1/menus` | `tenant:menu:create` | `hasAuthority` |
| `PUT /v1/menus/{id}/update` | `tenant:menu:update` | `hasAuthority` |
| `DELETE /v1/menus/{id}/delete` | `tenant:menu:delete` | `hasAuthority` |

### 7.2 kunlun-base（`controller.v1`）

| 接口 | 权限码 | 标注 |
|------|--------|------|
| `POST /v1/tenants/register` | — | `permitAll` |
| `GET /v1/tenants/list` | `platform:tenant:list` + `tenant:tenant:list` | `hasAnyAuthority`（平台看全部/租户看自己） |
| `GET /v1/tenants/{id}` | `platform:tenant:read` + `tenant:tenant:read` | `hasAnyAuthority` |
| `PUT /v1/tenants/{id}/update` | `platform:tenant:update` | `hasAuthority`（仅平台） |
| `PUT /v1/tenants/{id}/suspend` | `platform:tenant:suspend` | `hasAuthority`（仅平台） |
| `PUT /v1/tenants/{id}/resume` | `platform:tenant:resume` | `hasAuthority`（仅平台） |
| `GET /v1/plans/list` | `platform:plan:list` + `tenant:plan:list` | `hasAnyAuthority` |
| `POST /v1/plans` | `platform:plan:create` | `hasAuthority`（仅平台） |
| `PUT /v1/plans/{id}/update` | `platform:plan:update` | `hasAuthority`（仅平台） |
| `DELETE /v1/plans/{id}/delete` | `platform:plan:delete` | `hasAuthority`（仅平台） |
| `PUT /v1/plans/{id}/assign-modules` | `platform:plan:assign` | `hasAuthority`（仅平台） |
| `POST /v1/plans/subscribe` | `tenant:plan:subscribe` | `hasAuthority`（租户） |
| `POST /v1/plans/change` | `tenant:plan:change` | `hasAuthority`（租户） |

### 7.3 RPC 接口（`/rpc/v1/**`）

服务间 Feign 调用（如 `TenantInitApi`）不走用户权限，靠网关 `AuthGlobalFilter` 拒外部访问 + 内部服务名白名单（现状已实现），**不加 `@PreAuthorize`**。

---

## 8. 登录分流

三 realm 各一个登录入口（token 里写对应 realm）：

| 入口 | realm | 查表 | 备注 |
|------|-------|------|------|
| `POST /v1/auth/login` | `tenant` | `tenant_user` | 租户用户登录（默认入口，兼容现状） |
| `POST /v1/auth/platform/login` | `platform` | `sys_user` | 平台后台登录（Admin 走这里） |
| `POST /v1/auth/c/login` | `user` | `c_user` | C 端登录（Phase 7） |

登录 DTO 加 `realm` 字段（或直接由路径决定 realm，不在 body 传）。`UserDetailsServiceImpl` 按 realm 路由（§3.5）。

> **多租户登录待解问题**（架构设计 §2.3）：`tenant_user` 是 `(tenant_id, username)` 唯一，登录须带租户标识。第一版简化：租户用户登录 body 带 `tenantCode` → 查租户 → 带租户查 `tenant_user`。完整方案（域名识别租户）留后续。

### Admin 登录

Admin 是平台超管 → 走 `/v1/auth/platform/login`，查 `sys_user`，`realm=platform`，`userType=super_admin`，token 带 `realm=platform`。之后访问任何接口，`KunlunPermissionEvaluator` 命中 super_admin 通配放行（§4）。

---

## 9. 数据迁移

### 9.1 现有 `sys_user` → `tenant_user`

```sql
-- 1. 建 sys_user（新，平台域，无 tenant_id）
CREATE TABLE sys_user ( ... 无 tenant_id ... );

-- 2. 现 sys_user 改名为 tenant_user
RENAME TABLE sys_user TO tenant_user;

-- 3. 把原 tenant_id=0 的"平台管理员"迁到新 sys_user
INSERT INTO sys_user (id, username, password_hash, real_name, phone, status, last_login_at)
SELECT id, username, password, real_name, phone, status, last_login_at
FROM tenant_user WHERE tenant_id = 0;
DELETE FROM tenant_user WHERE tenant_id = 0;
```

> 字段名以 `User` 实体为准（实施时核对 `User.java` 字段：`username`/`password`/`real_name`/`phone`/`status` 等；`password` 列名迁移时确认是 `password` 还是 `password_hash`）。

### 9.2 角色 / 权限分池

- 现有 `sys_role`（带 `tenant_id`）→ 改名 `tenant_role`；`tenant_id=0` 的平台角色（如 `super_admin`）→ 迁新 `sys_role`。
- 现有 `sys_menu.permission` 值改带前缀：`sys:user:add` → `tenant:user:add`（菜单模板 `tenant_id=0` 的也改，因模板复制给租户后是租户域权限）。
- `sys_role_menu` → `tenant_role_permission`（或新建 `tenant_role_menu` 保留菜单-角色映射，权限码从菜单 `permission` 字段取）。

> 第一版简化（§2.3）：菜单表不拆，仅 `permission` 字段值改前缀；role/permission 按 realm 分池。

### 9.3 迁移脚本

落 `sql/migration-three-realm.sql`，按 §9.1-9.2 顺序执行，执行后 `mvn compile` + 登录验证。

---

## 10. 错误码补充（AuthErrorCode，1000-1099 段）

```java
// 三 realm 权限相关（接在现有 RBAC 段 1030-1051 之后）
REALM_REQUIRED(1060, "登录需指定用户域"),
REALM_MISMATCH(1061, "用户域与接口要求不匹配"),
PLATFORM_REQUIRED(1062, "该操作仅限平台用户"),
TENANT_REQUIRED(1063, "该操作仅限租户用户"),
PERMISSION_DENIED(1064, "无此操作权限"),
TENANT_CODE_REQUIRED(1065, "租户用户登录需提供租户标识"),
```

> 错误码用 `AuthErrorCode` 枚举（规则3零魔法值），不裸字符串。`@PreAuthorize` 不通过时 Spring Security 抛 `AccessDeniedException`，由 `GlobalExceptionHandler` 转 `Result.fail(AuthErrorCode.PERMISSION_DENIED)`（§11 步骤 F 配套加 handler）。

---

## 11. 渐进实施步骤（批准后逐步执行）

> 遵守规则2（渐进式，建一块验证一块）。每步前置 = 上一步完成。

| 步骤 | 做什么 | 涉及模块 | 验证 |
|------|--------|---------|------|
| **A** | 建三表 + 数据迁移（§9）：`sys_user`/`tenant_user`/`c_user`，现有 `sys_user` 改名迁数据；`sys_role`→`tenant_role` + `sys_role` 新建；`sys_menu.permission` 改带前缀 | sql 脚本 + auth Entity | SQL 执行 + `mvn compile` |
| **B** | 权限分池实体 + Mapper：`SysUser`/`TenantUser`/`CUser` Entity + Mapper；`SysRole`/`TenantRole` + 对应 RolePermission；权限码常量类 `BasePermission`/`AuthPermission` | kunlun-auth/base | `mvn compile` |
| **C** | `Realm` 枚举 + `LoginUser` 加 `realm`/`userType` + `SecurityConstant.CLAIM_REALM` + `JwtUtil` 签发/解析加 realm | kunlun-common-security | `mvn compile` |
| **D** | `UserDetailsServiceImpl` 按 realm 路由（拆三分支）+ `loadUserByUsername` 适配 | kunlun-auth | 登录返回 token 含 realm |
| **E** | `KunlunPermissionEvaluator`（super_admin 通配，§4）+ `SecurityConfig` 注册 + `AccessDeniedException` handler | kunlun-common-security + auth/base | super_admin 访问任意接口通过 |
| **F** | 登录分流（§8）：`/v1/auth/platform/login` + 租户登录带 `tenantCode`；网关白名单同步 | kunlun-auth + gateway | 平台/租户分别登录 |
| **G** | 现有接口补 `@PreAuthorize` 标注（§7 清单）+ `SecurityConfig` 收紧（ authenticated → 方法级权限） | auth/base Controller | 各接口权限码生效 |
| **H** | 端到端验证：Admin（平台超管）登录→访问租户管理/套餐管理全通；租户用户登录→只能访问 tenant:* 接口；越权访问 403 | 全链路 | 北极星：三 realm 准入落地 |

---

## 12. 验证清单（步骤 H）

```
✅ 平台超管 Admin 走 /v1/auth/platform/login → token realm=platform
✅ Admin 访问 /v1/tenants/list（platform:tenant:list）→ 200（super_admin 通配）
✅ Admin 访问 /v1/plans（platform:plan:create）→ 200
✅ 租户用户走 /v1/auth/login（带 tenantCode）→ token realm=tenant
✅ 租户用户访问 /v1/users/list（tenant:user:list）→ 200
✅ 租户用户访问 /v1/tenants/suspend（platform:tenant:suspend）→ 403 PERMISSION_DENIED
✅ 租户用户访问 /v1/plans/subscribe（tenant:plan:subscribe）→ 200
✅ 未登录访问受保护接口 → 401
✅ /rpc/v1/** 不受 @PreAuthorize 影响（服务间调用）
```

---

## 13. 风险与待决

1. **拆表影响面大**：`sys_user` 被 auth 全链路（`UserMapper`/`UserService`/`UserConverter`/`UserDetailsServiceImpl`/`copyTemplateMenus` 等）引用，改名 `tenant_user` 要全量改 Entity/Mapper/引用。建议步骤 A-B 用 `replace_all` 仔细改，`mvn compile` 兜底。
2. **多租户登录**（§8）：租户用户登录须带 `tenantCode`，现状 `loadUserByUsername(username)` 单参查多租户会查多条。步骤 F 须改登录接口 + `UserDetailsService` 签名（可能要自定义 `AuthenticationProvider` 而非默认 `loadUserByUsername`）。
3. **平台域放行靠 `tenantId==null`，不靠 `SUPER_TENANT_ID=0`**（§1.3）：拆表后平台用户 `tenantId=null`，`TenantLineHandlerImpl` 见 null 放行。复核 `ignoreTable`/`getTenantId` 逻辑：平台域 `sys_user` 等表应在 `IGNORE_TENANT_TABLES` 或靠 null 放行；`SUPER_TENANT_ID=0` 不再用于承载平台管理员账号，新代码改用 `realm==PLATFORM` 判定。
4. **菜单分表推迟**（§2.3）：第一版菜单单表 + 权限码带前缀；C 端菜单出现时再拆 `sys_menu`/`tenant_menu`/`c_menu`。
5. **与步骤 23 应用开通的关系**：应用开通（`sys_tenant_module`）的"开通校验"涉及租户域权限（`tenant:app:open` 等），本体系落地后步骤 23 直接复用 `@PreAuthorize('tenant:app:open')`。
6. **`c_user` 表先建空占位**：Phase 7 才用，现在建表 + Realm.USER 枚举就位，C 端登录/权限留 Phase 7。

---

## 14. 下一步

批准本设计后，从**步骤 A**（建三表 + 数据迁移）开始执行，逐步到 H。每步独立 `mvn compile`/验证，遇到实体字段细节（如 `User` 列名）以代码为准核对。

> 本设计对齐 `多租户应用市场架构设计.md` §2-3 目标架构，把"三 realm 拆表 + 分池 + 带前缀 + token realm"从"Phase 7 前再做"提前到现在落地，满足当前"3 类用户 + 编码体现类型 + 接口多类型准入 + Admin 全权限"诉求。
