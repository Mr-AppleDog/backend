# 三 realm 权限体系 · 阶段 G：双准入 + realm 错误码 + handler 收尾

> 📌 **文档性质**：可执行开发步骤文档（规则1「文档先行」）。**用户批准后才能改代码**。
>
> **所属**：三 realm 后续落地第五阶段。**前置 = A-2 + B + D 已执行**（分池 + 平台域 RBAC + 登录分流就位）。
>
> **设计依据**：`三realm权限体系-设计.md` §5.2（多类型准入 hasAnyAuthority）、§7.2（base 双准入清单）、§10（realm 错误码 1060+）、§11-F（AccessDeniedException handler）。
>
> 本步**非停服窗口**：纯标注 + 错误码枚举 + `@perm` 加方法，不动表结构。

---

## 0. 定位与现状核对

G 是 realm 落地的**收尾阶段**：把"单准入"接口补成"双准入"（平台 OR 租户）、补 realm 段错误码、确认 403 handler。摸底确认：

| 项 | 现状 | G 动作 |
|----|------|--------|
| `@perm.has(String)` | 只有单码校验，无 `hasAny` | **加 `hasAny(String...)`**（双准入） |
| auth `SecurityConfig` accessDeniedHandler | ✅ 已有（403 `AuthErrorCode.PERMISSION_DENIED`） | 不动（已就位） |
| base `SecurityConfig` accessDeniedHandler | ✅ 已有（403 `ResultCode.FORBIDDEN`） | 不动（已就位；base 不依赖 auth，用 core 的 `ResultCode.FORBIDDEN` 合理） |
| `AuthErrorCode.PERMISSION_DENIED` | ✅ 已有（1043，地基阶段加） | 不动 |
| realm 段错误码 1060+ | ❌ 未有（现到 1051） | **加 1060-1065**（REALM_REQUIRED/REALM_MISMATCH/PLATFORM_REQUIRED/TENANT_REQUIRED/TENANT_CODE_REQUIRED） |
| base 接口准入 | 单准入（`@perm.has('platform:...')` 或 `tenant:...`） | 按 §7.2 清单改**双准入**（`@perm.hasAny`） |
| Controller 裸权限码字符串 | 大量 `@perm.has('tenant:user:add')` 裸字符串 | **全量替换留后续**（动词不一致，见 §4.5）；G 只做双准入 3 接口 |
| `Realm` 序列化大小写 | `LoginVO.realm`（Realm 枚举）Jackson 序列化大写 `PLATFORM`，token 存小写 `platform` → 不一致 | **`Realm.value()` 加 `@JsonValue`** 统一小写（§4.7） |

> **关键**：设计文档 §11-F 的「AccessDeniedException handler」在**地基阶段（auth）+ 步骤22（base）已落地**——两个 `SecurityConfig` 都有 `accessDeniedHandler` 返回 403 JSON。G 不重复加，只确认。G 的实质工作是 `hasAny` + 双准入标注 + realm 错误码 + Realm `@JsonValue`。

---

## 1. 前置条件

- ✅ A-2/B/D 已执行：`SysRoleService`/`TenantRoleService` 就位，登录分流完成
- ✅ B 已建 `BasePermission`（平台域，kunlun-base）/`AuthPermission`（租户域，kunlun-auth）常量类
- ✅ `@perm`（`PermissionChecker`）现状 `has(String)`：超管通配 + `permissions.contains(code)`
- ✅ auth/base `SecurityConfig` 都有 `@EnableMethodSecurity` + `accessDeniedHandler`
- ✅ base Controller 现状单准入 `@perm.has(...)`（地基阶段打的）

---

## 2. 本步骤做什么

| 文件 | 动作 |
|------|------|
| `PermissionChecker.java` | 加 `hasAny(String...)` 方法（双准入，超管通配） |
| `AuthErrorCode.java` | 加 realm 段 1060-1065 |
| base `TenantController`/`PlanController` | 按 §5.2 清单把"平台+租户都可访问"接口改 `@perm.hasAny(...)` |
| auth/base Controller | 裸权限码字符串替换为 `BasePermission`/`AuthPermission` 常量 |
| `AuthPermission` | 补 `tenant:tenant:list`/`tenant:tenant:read`/`tenant:plan:list`（双准入租户侧码） |
| 菜单模板 `sys_menu` | 补授双准入租户码（`tenant:tenant:list` 等）给 `tenant_admin` 角色 |
| `Realm.java` | `value()` 加 `@JsonValue` 统一小写序列化（§4.7） |

**不改**：表结构、`SecurityConfig`（handler 已就位）、`JwtUtil`、登录链路。

---

## 3. 为什么这么做（设计原因）

### 3.1 为什么需要双准入（hasAny）

部分接口**平台和租户都能访问**，但数据范围不同：
- `GET /v1/tenants/list`：平台看全部租户，租户看自己 → 平台用户有 `platform:tenant:list`，租户用户有 `tenant:tenant:list`，**任一命中即放行**（数据隔离由 `tenant_id` 拦截器负责：平台 `tenantId=null` 放行看全部，租户 `tenantId=N` 只看自己）
- 单准入 `@perm.has('platform:tenant:list')` 会把租户用户挡在外面（租户无 `platform:` 码）→ 租户看不到自己租户信息

→ 需要 `@perm.hasAny('platform:tenant:list','tenant:tenant:list')` 表达 OR。

### 3.2 为什么 base 用 ResultCode.FORBIDDEN 而非 AuthErrorCode.PERMISSION_DENIED

base 不依赖 auth 模块（独立服务），拿不到 `AuthErrorCode`。`ResultCode.FORBIDDEN`(403) 在 core（base 依赖 core）→ base 用 `ResultCode.FORBIDDEN` 合理。auth 用 `AuthErrorCode.PERMISSION_DENIED`(1043) 更细化。两套并存，语义都是"403 无权限"，不冲突。G 不强行统一（统一需把 `PERMISSION_DENIED` 下沉到 core，破坏"core 不放业务枚举"惯例）。

### 3.3 为什么 realm 错误码放 AuthErrorCode

realm 段错误码（`REALM_REQUIRED`/`PLATFORM_REQUIRED` 等）用于 **auth 侧业务层 BizAssert**（如登录分流断言 `tenantCode` 必填、某些操作限平台用户）。base 接口靠 `@perm` 拦（不靠 BizAssert 判 realm）→ base 用不到 realm 错误码。故放 `AuthErrorCode`（auth 用），不下沉 core。

### 3.4 为什么双准入要授租户码

`@perm.hasAny('platform:tenant:list','tenant:tenant:list')` 对租户用户：超管通配 true；非超管租户用户需 `permissions` 含 `tenant:tenant:list` 才放行。若 `tenant_admin` 角色未授 `tenant:tenant:list`（菜单模板没这个码）→ 租户用户访问 `/v1/tenants/list` 被拦。所以 G 要补授这些码（菜单模板 + 角色-菜单关联）。

---

## 4. 改动清单（完整代码 + 逐段解释）

### 4.1 `PermissionChecker` 加 `hasAny`

**文件**：`kunlun-common\kunlun-common-security\src\main\java\com\kunlun\common\security\access\PermissionChecker.java`

加 `hasAny` 方法（`has` 不动）：

```java
import java.util.Arrays;

/**
 * 校验当前用户是否拥有任一权限码（双准入：平台 OR 租户）
 *
 * 用法：@PreAuthorize("@perm.hasAny('platform:tenant:list','tenant:tenant:list')")
 * 超管通配 true；其余按 permissions 命中任一即放行；无上下文 false
 */
public boolean hasAny(String... codes) {
    LoginUser u = SecurityUtils.getLoginUser();
    if (ObjectUtil.isNull(u)) {
        return false;
    }
    // 平台超管通配放行
    if (u.getRealm() == Realm.PLATFORM && "super_admin".equals(u.getUserType())) {
        return true;
    }
    List<String> permissions = u.getPermissions();
    if (CollUtil.isEmpty(permissions)) {
        return false;
    }
    return Arrays.stream(codes).anyMatch(permissions::contains);
}
```

**逐段解释**：
- 与 `has` 同构：超管通配、`permissions` 命中。区别是 `anyMatch`（任一命中）。
- `String... codes` 可变参，SpEL 传多个码：`@perm.hasAny('a','b','c')`。
- 超管通配逻辑与 `has` 完全一致（`realm==PLATFORM && userType==super_admin`）。

### 4.2 `AuthErrorCode` 加 realm 段 1060-1065

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\enums\AuthErrorCode.java`

在 `USER_ROLE_EXISTS(1050)`/`ROLE_MENU_EXISTS(1051)` 之后加：

```java
// ===== 三 realm 权限段 1060-1065 =====
REALM_REQUIRED(1060, "登录需指定用户域"),
REALM_MISMATCH(1061, "用户域与接口要求不匹配"),
PLATFORM_REQUIRED(1062, "该操作仅限平台用户"),
TENANT_REQUIRED(1063, "该操作仅限租户用户"),
TENANT_CODE_REQUIRED(1064, "租户用户登录需提供租户标识"),
// PERMISSION_DENIED(1043) 已在菜单/权限段，不重复定义
```

**逐段解释**：
- `REALM_REQUIRED`：登录未带 realm（D 的 principal 解析失败可用）。
- `REALM_MISMATCH`：用户域与接口要求不符（如平台用户访问限租户接口）。
- `PLATFORM_REQUIRED`/`TENANT_REQUIRED`：业务层 `BizAssert.isTrue(realm==PLATFORM, AuthErrorCode.PLATFORM_REQUIRED)` 用。
- `TENANT_CODE_REQUIRED`：租户登录未带 tenantCode（D 可用，但 D 现用 `@NotBlank` 校验 + `USERNAME_OR_PASSWORD_WRONG`，此码供未来细化）。
- `PERMISSION_DENIED` 已在 1043，不重复。CLAUDE.md 错误码分配 1000-1099 属 auth，1060+ 在段内 ✅。

### 4.3 `AuthPermission` 补双准入租户码

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\constant\AuthPermission.java`（B 已建）

补 base 双准入需要的租户侧码：

```java
// 租户查看自己租户/套餐（双准入租户侧）
public static final String TENANT_LIST  = "tenant:tenant:list";   // 租户看自己租户信息
public static final String TENANT_READ  = "tenant:tenant:read";
public static final String PLAN_LIST    = "tenant:plan:list";     // 租户看可订阅套餐
```

### 4.4 base 接口改双准入（按 §7.2 清单）

**文件**：`kunlun-base` 的 `TenantController`/`PlanController`（`controller.v1`）

把"平台+租户都可访问"的接口从单准入改双准入：

| 接口 | 改前（单准入） | 改后（双准入） |
|------|---------------|---------------|
| `GET /v1/tenants/list` | `@perm.has('platform:tenant:list')` | `@perm.hasAny('platform:tenant:list','tenant:tenant:list')` |
| `GET /v1/tenants/{id}` | `@perm.has('platform:tenant:read')` | `@perm.hasAny('platform:tenant:read','tenant:tenant:read')` |
| `GET /v1/plans/list` | `@perm.has('platform:plan:list')` | `@perm.hasAny('platform:plan:list','tenant:plan:list')` |

**保持单准入**（仅平台或仅租户）的接口不动：

| 接口 | 准入 | 理由 |
|------|------|------|
| `PUT /v1/tenants/{id}/update` | `platform:tenant:update`（仅平台） | 改租户信息是平台操作 |
| `PUT /v1/tenants/{id}/suspend`/`resume` | `platform:tenant:suspend`/`resume`（仅平台） | 停用/恢复租户是平台操作 |
| `POST /v1/plans`/`PUT /update`/`DELETE /delete`/`assign-modules` | `platform:plan:*`（仅平台） | 套餐管理是平台操作 |
| `POST /v1/plans/subscribe`/`change` | `tenant:plan:subscribe`/`change`（仅租户） | 租户自助订阅/切换 |

> 用常量替换裸字符串（推荐）：`@perm.hasAny(T(com.kunlun.base.constant.BasePermission).TENANT_LIST, T(com.kunlun.auth.constant.AuthPermission).TENANT_LIST)`。但 base 不依赖 auth（拿不到 `AuthPermission`）→ base 双准入的租户码常量要放 base 能访问处。**决策（已执行）**：base 双准入用**裸字符串** `@perm.hasAny('platform:tenant:list', 'tenant:tenant:list')`。理由：base 不依赖 auth（拿不到 `AuthPermission`）；`BasePermission` 名义是平台域（`platform:*`），放 `tenant:tenant:list` 语义混乱；双准入仅 3 接口，裸字符串清晰。`tenant:tenant:list` 等租户码作为裸字符串用在 base Controller + seed SQL，不建跨模块常量（若未来要常量化，建独立跨模块常量类或下沉 core）。

### 4.5 裸权限码替换为常量（可选，建议同期做）

现有 Controller 大量 `@perm.has('tenant:user:add')` 裸字符串（规则3 零魔法值延伸）。替换为常量：

```java
// 改前
@PreAuthorize("@perm.has('tenant:user:add')")

// 改后（auth 侧，用 AuthPermission）
@PreAuthorize("@perm.has(T(com.kunlun.auth.constant.AuthPermission).USER_ADD)")
```

> SpEL 引用常量：`T(全限定名).FIELD_NAME`。无需把常量类注册成 Bean。
> **⚠️ 动词不一致（执行核对发现，G 不做全量替换）**：`BasePermission` 常量用 `add/edit/del`（B 照搬 `AuthPermission` 动词），但 base Controller 地基阶段打的是 `create/update/delete`（规范动词）→ 常量值（`platform:tenant:add`）与 Controller 值（`platform:tenant:create`）**不同**。全量替换会改变权限码值，影响 DB 已授权（`sys_menu.permission` 存 `create` 等）。→ **G 不做全量裸码替换**（需先统一动词，留后续专项）。G 只做双准入 3 接口（用裸字符串 hasAny，§4.4）。其余 Controller 裸码保持现状。

### 4.6 菜单模板补授双准入租户码

双准入接口要求租户用户有 `tenant:tenant:list`/`tenant:tenant:read`/`tenant:plan:list` 码。现状菜单模板（`sys_menu_template.sql`，地基阶段已 tenant: 前缀）可能没这些码（租户用户一般不通过菜单管理租户）。

**补授方式**（二选一）：
- **(a)** 菜单模板加"我的租户"菜单项（`tenant:tenant:list`/`read`），租户注册时复制给租户 → `tenant_admin` 角色关联 → 租户用户有码
- **(b)** `tenant_admin` 角色直接授这三个码（不通过菜单，`seed` 脚本里 `sys_role_menu` 关联虚拟菜单或直接 permissions）

> 简化（推荐 b 的变体）：`tenant_admin` 角色是租户超管，应有租户内全部权限。在租户注册流程（`TenantInitServiceImpl`）建 `tenant_admin` 角色时，关联全部租户菜单 + 额外授 `tenant:tenant:list`/`read`/`tenant:plan:list`（这三个可能不在菜单，通过 `sys_role_menu` 关联虚拟菜单 ID 或直接在 `getPermissionCodesByRoleIds` 补）。
>
> **最简落地**：菜单模板加"租户信息"/"套餐订阅"二级菜单（`tenant:tenant:list`/`tenant:plan:list`），租户注册复制 → `tenant_admin` 关联全部 → 有码。G 文档给菜单模板补菜单项的 SQL 片段。

**SQL**（`sql/migration-three-realm-G.sql`，补双准入菜单项 + 授权）：

```sql
-- 给菜单模板(tenant_id=0)补"我的租户"/"套餐查看"二级菜单（双准入租户码）
-- 执行后租户注册复制模板时自带这些码；现有租户需手动补关联或重跑复制
USE kunlun;

-- ① 模板补菜单项（若已存在 NOT EXISTS 跳过，幂等）
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, visible, status, sort, permission, create_time)
SELECT UUID_SHORT(), 0, 0, '0', '我的租户', 'tenant:my', 1, 'my-tenant', '/my-tenant/index', 'ri:building-line', 1, 0, 0, 'tenant:tenant:list', NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE tenant_id = 0 AND menu_code = 'tenant:my' AND is_deleted = 0);

INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, visible, status, sort, permission, create_time)
SELECT UUID_SHORT(), 0, 0, '0', '套餐查看', 'tenant:plans', 1, 'my-plans', '/my-plans/index', 'ri:price-tag-3-line', 1, 0, 0, 'tenant:plan:list', NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE tenant_id = 0 AND menu_code = 'tenant:plans' AND is_deleted = 0);

-- ② 现有租户补复制这两条菜单（租户注册后才有，已注册租户需补）
--    （执行时按需：对每个已存在租户，复制这两条模板菜单，tenant_id 改租户ID）
--    简化：重跑 TenantInitServiceImpl 的 copyTemplateMenus 对已有租户（或手动 INSERT）

-- ③ tenant_admin 角色关联这两条菜单（各租户）
--    （租户注册时 copyTemplateMenus + 建角色 + 关联全部菜单，已含这两条；已注册租户需补关联）
```

> 这部分较琐碎（涉及已注册租户补数据）。G 文档给模板补菜单 + 说明"已注册租户需补复制/关联"，执行时按实际租户数据处理。已落 `sql/migration-three-realm-G.sql`（含 ①②③ 三段，幂等，前置 = B 的 `migration-three-realm-B.sql` 已执行）。

### 4.7 `Realm` 加 `@JsonValue` 统一小写序列化（记忆补充项，已执行）

**文件**：`kunlun-common\kunlun-common-security\src\main\java\com\kunlun\common\security\context\Realm.java`

**现状问题**：`LoginVO.realm` 是 `Realm` 枚举类型，Jackson 默认序列化枚举为 `name()`（大写 `PLATFORM`）；但 `JwtUtil.generateToken` 用 `realm.value()` 存小写 `platform` 进 token claim → **LoginVO 返回的 realm（大写）与 token 里的 realm（小写）不一致**。前端 `setRealm` 已 `toUpperCase` 容错（功能无 bug），但后端侧应统一，不依赖前端容错。

**方案**（已执行）：`Realm.value()` 加 `@JsonValue`，Jackson 序列化 Realm 时输出小写 `value()`，与 token 一致。

```java
import com.fasterxml.jackson.annotation.JsonValue;

public enum Realm {
    PLATFORM, TENANT, USER;

    @JsonValue
    public String value() {
        return name().toLowerCase();   // platform / tenant / user
    }
}
```

> 不影响 `JwtUtil`（generateToken/parseToLoginUser 手动调 value()/valueOf，不走 Jackson）。`LoginUser.realm` 不直接序列化返回（principal 不返前端）。仅 `LoginVO.realm` 等输出字段受影响，统一变小写，前端 toUpperCase 容错不变。

---

## 5. 验证

```bash
mvn -f D:/my/Kunlun/backend/pom.xml compile -q
```

执行 `sql/migration-three-realm-G.sql`（补菜单模板）。启动 gateway + auth + base，回归：

| 验证项 | 操作 | 预期 |
|--------|------|------|
| 平台 admin 访问 /v1/tenants/list | `GET /base/v1/tenants/list`（admin token） | 200（超管通配），看全部租户 |
| 租户 admin 访问 /v1/tenants/list | `GET /base/v1/tenants/list`（tenant_admin token，有 tenant:tenant:list） | 200，只看自己租户 |
| 租户普通用户访问 /v1/tenants/list | 无 tenant:tenant:list 码 | 403 |
| 平台 admin 访问 /v1/tenants/{id}/suspend | `platform:tenant:suspend` | 200（超管通配） |
| 租户用户访问 /v1/tenants/{id}/suspend | 仅平台码 | 403 |
| 租户用户访问 /v1/plans/subscribe | `tenant:plan:subscribe` | 200 |
| 越权 403 返回 | 任意越权 | 403 JSON（auth: PERMISSION_DENIED 1043；base: FORBIDDEN 403） |
| 裸码替换后 | 各接口权限码生效（常量值同裸字符串） | 行为不变 |

### 5.1 验证清单

```
✅ mvn compile BUILD SUCCESS
✅ @perm.hasAny 逻辑：超管通配 + 任一命中 + 无上下文 false
✅ /v1/tenants/list 双准入：平台看全部、租户看自己
✅ /v1/plans/list 双准入：平台看全部套餐、租户看可订阅
✅ 仅平台/仅租户接口单准入生效
✅ 403 返回 JSON（auth 1043 / base FORBIDDEN）
✅ 双准入租户码已授 tenant_admin（菜单模板补 + 角色-菜单关联）
```

---

## 6. 风险

1. **双准入租户码未授**：若 `tenant:tenant:list` 等未授给 `tenant_admin`，双准入的租户分支永远 false → 租户用户访问 `/v1/tenants/list` 403。§4.6 必须补授（菜单模板 + 已注册租户补数据）。
2. **已注册租户补数据**：§4.6 ② 对已存在租户要补复制菜单 + 关联。若漏补，老租户的 tenant_admin 拿不到双准入码。执行时按实际租户清单处理（或写循环 SQL）。
3. **常量跨模块**：base 双准入要用 `tenant:tenant:list` 常量，但 `AuthPermission` 在 auth（base 不依赖）。§4.4 选项：双准入租户码常量放 `BasePermission`（base 侧），或 base 用裸字符串。两模块同名常量字符串值相同即可，不强制单一来源。
4. **`hasAny` 的超管通配**：与 `has` 一致（`realm==PLATFORM && super_admin`）。复核：非超管平台用户（如 `platform_ops` 角色）走 `hasAny` 不通配，按 `permissions` 命中。符合预期。
5. **裸码替换面**：若 G 替换所有 Controller 裸码为常量，面较大（auth/base 11 Controller）。漏替换不报错（裸字符串仍工作），但不一致。建议分批或一次 `replace_all` + `mvn compile` 兜底。
6. **base `ResultCode.FORBIDDEN` vs auth `PERMISSION_DENIED` 不统一**：§3.2 决策保留两套。前端要兼容两种 403 响应码（auth 1043 / base 403）。若前端按 code 判断，注意区分。

---

## 7. 下一步预告：H 端到端验证

G 后 realm 权限体系**全部就位**：分池 + 平台域 RBAC + 登录分流 + 双准入 + 错误码。**H** 做端到端验证（设计文档 §12 验证清单）：

```
✅ 平台超管 Admin 走 /v1/auth/platform/login → token realm=platform
✅ Admin 访问 /v1/tenants/list（双准入）→ 200（超管通配，看全部）
✅ Admin 访问 /v1/plans（platform:plan:create）→ 200
✅ 租户用户走 /v1/auth/login（带 tenantCode）→ token realm=tenant
✅ 租户用户访问 /v1/users/list（tenant:user:list）→ 200
✅ 租户用户访问 /v1/tenants/{id}/suspend（platform:tenant:suspend）→ 403
✅ 租户用户访问 /v1/plans/subscribe（tenant:plan:subscribe）→ 200
✅ 未登录访问受保护接口 → 401
✅ /rpc/v1/** 不受 @PreAuthorize 影响（服务间 Feign）
```

H 通过即**北极星达成**：三 realm 准入落地（平台/租户/C 端用户按域隔离，权限码带前缀，接口支持单/双准入，Admin 全权限通配）。

---

## 8. 执行批准

本文件为**开发步骤文档**（规则1）。

**✅ 已执行**（2026-06-25）：`PermissionChecker.hasAny` + `AuthErrorCode` realm 段 1060-1064 + `Realm.value()` `@JsonValue` + base `TenantController`/`PlanController` 双准入 3 接口（`listTenants`/`getTenant`/`listPlans`）+ `sql/migration-three-realm-G.sql`（菜单补授）。
**未做（留后续）**：全量裸码替换常量（动词不一致 `add/edit/del` vs `create/update/delete`，需先统一动词）；运行时回归（依赖 B 的 SQL 先落地 + G SQL 跑）。
**运行时验证前置**：① 停服跑 B 的 `migration-three-realm-B.sql`+`seed-superadmin.sql`（未应用 DB）② 跑 `migration-three-realm-G.sql` ③ 启 gateway+auth+base 按 §5.1 回归。
