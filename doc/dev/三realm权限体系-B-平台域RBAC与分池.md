# 三 realm 权限体系 · 阶段 B：权限分池 + 平台域 RBAC + 租户域改名

> 📌 **文档性质**：可执行开发步骤文档（规则1「文档先行」）。**用户批准后才能改代码**。
>
> **所属**：三 realm 后续落地第三阶段。**前置 = A-2 已执行**（`sys_user` 已拆 `tenant_user`/`sys_user`，`SysUser`/`SysUserMapper` 就位，`UserDetailsServiceImpl` 已按 realm 路由）。
>
> **设计依据**：`三realm权限体系-设计.md` §2.1（分池）、§2.4（RBAC 公用策略 + 简化路径）、§6（权限码常量）、§7（接口标注）。
>
> ⚠️ **本步是停服迁移窗口**（含 `sys_role`/`sys_user_role`/`sys_role_menu` 改名 + Java 类名大批量改名，中间态不可用）。规模为 realm 后续最大的一篇。

---

## 0. 定位与策略

### 0.1 B 做什么

A-2 拆了 `sys_user`（用户表分平台/租户），但 `sys_role`/`sys_user_role`/`sys_role_menu` 仍是**单池**（平台 `super_admin` 角色和租户角色混在 `sys_role`，靠 `tenant_id=0` 区分）。B 把这三张表也**分池**，并补齐平台域 RBAC（Entity/Service/Controller），同时把租户域 Entity 改名（`User`→`TenantUser` 等，A-2 只改了 @TableName 没改类名）。

```
分池（SQL）：
  sys_role       → RENAME tenant_role + 新建 sys_role（无 tenant_id）
  sys_user_role  → RENAME tenant_user_role + 新建 sys_user_role（无 tenant_id）
  sys_role_menu  → RENAME tenant_role_menu + 新建 sys_role_menu（无 tenant_id）
  （sys_menu 不拆 — 菜单暂单表，§2.3 简化路径）

平台域新建（Java）：
  SysRole / SysUserRole / SysRoleMenu  Entity + Mapper（extends BaseEntity 无 tenantId）
  SysRoleService + SysRoleServiceImpl（操作 sys_role/sys_role_menu/sys_user_role 平台表）
  PlatformRoleController（/v1/platform/roles/**，权限码 platform:role:*）
  （SysUserService/PlatformUserController 同构复制，本文给范式）

租户域改名（Java）：
  User→TenantUser / Role→TenantRole / UserRole→TenantUserRole / RoleMenu→TenantRoleMenu
  （类名 + Mapper + Service + Converter + Criteria + 全链路引用 replace_all）

常量：
  BasePermission（平台域权限码，归 kunlun-base）/ AuthPermission（租户域，归 kunlun-auth）

切换：
  UserDetailsServiceImpl 平台分支 → 改用 SysRoleService（查 sys_role/sys_user_role 平台表，A-2 复用的 RoleService 现查 tenant_role 找不到平台角色）
  seed-superadmin.sql → 重写（适配新平台表结构，去 tenant_id）
  IGNORE_TENANT_TABLES → 加 sys_role/sys_user_role/sys_role_menu
```

### 0.2 策略：核心完整 + 同构精简（规则2 渐进式）

B 涉及大量**同构复制**（平台域 RBAC = 租户域 RBAC 改表名/Entity/权限码前缀）。本文档：
- **SQL 分池迁移脚本**：完整（B 核心，数据层）
- **平台域 Entity/Mapper**：完整（不长，同构 `SysUser`）
- **权限码常量类**：完整
- **租户域 Entity 改名**：清单 + `replace_all` 策略 + `mvn compile` 兜底（纯机械改名，不逐个贴完整代码）
- **平台域 Service/Controller**：给 `SysRoleService` + `PlatformRoleController` **一个完整范式**，`SysUserService`/`PlatformUserController` 等说明"同构复制"
- **`AbstractRbacService` 泛型基类**：**第一版不抽**（设计文档 §2.4：两域跑通后再上提共性，避免一开始过度抽象）。B 只复制两套，留 C+ 阶段抽基类
- **关键切换**（UserDetailsServiceImpl/seed/IGNORE）：给完整改动

---

## 1. 前置条件

- ✅ A-2 已执行：`sys_user` 拆 `tenant_user`/`sys_user`；`SysUser`/`SysUserMapper`/`SysUserCriteria`/`SysUserConverter` 就位；`UserDetailsServiceImpl` 按 realm 路由（平台查 `sys_user`，租户查 `tenant_user`）；`IGNORE_TENANT_TABLES` 已含 `sys_user`
- ✅ A-1 已执行：`BaseEntity` 无 tenantId、`TenantEntity` 就位
- ✅ 现状：`sys_role`/`sys_user_role`/`sys_role_menu` 都带 `tenant_id`，平台数据 `tenant_id=0`（或 NULL）；`Role`/`UserRole`/`RoleMenu` Entity `extends BaseEntity`（A-1 后仍 extends BaseEntity，B 改 extends TenantEntity + 改名）；`RoleService`/`RoleController` 接口已读（§0.3）

### 1.1 现状 RoleService / RoleController 接口（平台域复制参照）

`RoleService extends BaseService<Role>`：`createRole` / `updateRole` / `assignMenus(roleId, AssignMenuDTO)` / `assignRoleToUser(userId, roleId)` / `getUserRoles(userId)` + CRUD。

`RoleController` 接口（路径 + 权限码）：

| 接口 | 权限码 |
|------|--------|
| `POST /v1/roles` | `tenant:role:add` |
| `POST /v1/roles/{id}/update` | `tenant:role:edit` |
| `POST /v1/roles/{id}/delete` | `tenant:role:del` |
| `GET /v1/roles/{id}` | `tenant:role:read` |
| `GET /v1/roles/list` | `tenant:role:list` |
| `GET /v1/roles/{id}/menus` | `tenant:role:read` |
| `POST /v1/roles/{id}/assign-menus` | `tenant:role:perm` |
| `POST /v1/users/{userId}/roles/{roleId}` | `tenant:role:perm` |

> 权限码 action 用 `add/edit/del/read/list/perm`（与前端 v-auth 对齐，地基阶段已定）。平台域用同 action，前缀 `platform:`。

---

## 2. 本步骤做什么（改动总览）

| 类别 | 文件 | 动作 |
|------|------|------|
| SQL | `sql/migration-three-realm-B.sql` | 新建：sys_role/sys_user_role/sys_role_menu 分池迁移 |
| SQL | `sql/seed-superadmin.sql` | 重写：适配新平台表结构（去 tenant_id） |
| 平台 Entity | `SysRole.java`/`SysUserRole.java`/`SysRoleMenu.java` | 新建（extends BaseEntity 无 tenantId） |
| 平台 Mapper | `SysRoleMapper`/`SysUserRoleMapper`/`SysRoleMenuMapper` | 新建 |
| 平台 Service | `SysRoleService`/`SysRoleServiceImpl` | 新建（范式） |
| 平台 Controller | `PlatformRoleController` | 新建（范式，`/v1/platform/roles/**`） |
| 常量 | `BasePermission`/`AuthPermission` | 新建 |
| 租户改名 | `User`→`TenantUser` 等 4 套 | 类名 + Mapper + Service + Converter + Criteria + 引用 replace_all |
| 切换 | `UserDetailsServiceImpl` 平台分支 | 改用 `SysRoleService`（查平台 sys_role 等） |
| 切换 | `MybatisConstant.IGNORE_TENANT_TABLES` | 加 sys_role/sys_user_role/sys_role_menu |
| 不动 | `sys_menu` 表/`Menu` Entity/`MenuService` | 菜单暂不拆（§2.3） |

---

## 3. 为什么这么做（设计原因）

### 3.1 为什么分池（不靠 tenant_id 区分平台/租户角色）

A-2 后 `sys_role` 仍单池：平台 `super_admin`（tenant_id=0）和租户 `tenant_admin`（tenant_id=N）混在一张表。**风险**：租户用户被误授 `super_admin`（租户域 Service 操作 sys_role 时若漏拼 tenant_id 过滤，可能触及平台角色）。分池后 `tenant_role` 只能引用 `tenant_permission`/`tenant_menu`，`sys_role` 只能引用平台权限——**结构上杜绝跨域误配**（设计文档 §2.1）。

### 3.2 为什么 UserDetailsServiceImpl 平台分支要切 SysRoleService

A-2 平台分支复用 `RoleService.getUserRoles(adminId)` 查 `sys_role`/`sys_user_role`。B 把这两表改名 `tenant_role`/`tenant_user_role`（租户域），`Role`→`TenantRole` Entity @TableName 改 `tenant_role`。`RoleService`（改名 `TenantRoleService`）改查 `tenant_role`/`tenant_user_role` → **查不到 admin 的平台角色**（在 `sys_role`/`sys_user_role`）。

→ B 必须让平台分支改用 `SysRoleService.getUserRoles(adminId)`（查 `sys_role`/`sys_user_role` 平台表）。否则 admin 登录 permissions 空（回归地基前 bug）。

### 3.3 为什么菜单不拆但角色-菜单关联要分池

`sys_menu` 暂单表（§2.3：第一版菜单不拆，`tenant_id=0` 是平台模板、`tenant_id=N` 是租户复制菜单）。但 `sys_role_menu`（角色-菜单关联）分池：平台 `sys_role_menu`（无 tenant_id）关联平台角色 + `sys_menu`（模板/平台菜单）；租户 `tenant_role_menu` 关联租户角色 + `sys_menu`（租户菜单）。

→ `sys_menu` 一张表被两个 role_menu 表引用（靠 menu_id），菜单本身不分平台/租户表（tenant_id 字段区分）。这是 §2.3 简化路径，C 端菜单出现时再拆 `sys_menu`。

### 3.4 为什么第一版不抽 AbstractRbacService

设计文档 §2.4 明示：先让两域各跑一套（`TenantRoleService` + `SysRoleService`，逻辑几乎一样但操作不同表），**跑通后再上提共性**到 `AbstractRbacService<R, M>`。一开始就抽泛型基类 = 为不存在的复用抽象（规则2）。B 只复制，抽基类留后续。

---

## 4. SQL 分池迁移脚本（新建）

**文件**：`sql\migration-three-realm-B.sql`（停服窗口执行，前置 = A-2 的 `migration-three-realm.sql` 已执行）

```sql
-- ============================================================
-- 三 realm 阶段 B：sys_role / sys_user_role / sys_role_menu 分池
-- ============================================================
-- 作用：把平台角色/关联（tenant_id=0 或 NULL）和租户角色/关联物理分到两套表
--   sys_role → 改名 tenant_role + 新建 sys_role（无 tenant_id）
--   sys_user_role → 改名 tenant_user_role + 新建 sys_user_role（无 tenant_id）
--   sys_role_menu → 改名 tenant_role_menu + 新建 sys_role_menu（无 tenant_id）
--   （sys_menu 不拆 — 菜单暂单表，tenant_id 区分模板/租户复制）
-- 时机：停服窗口（SQL + Java 同步上线）
-- 前置：A-2 已执行（sys_user 已拆，平台 admin 在新 sys_user，id 保留 → sys_user_role.user_id 关联不断）
-- 幂等：不可重跑（RENAME 后表已不存在）— 一次性脚本
-- ============================================================

USE kunlun;

-- =========== sys_role 分池 ===========

-- ① sys_role 改名 tenant_role（保留全部数据 + tenant_id 列）
RENAME TABLE sys_role TO tenant_role;

-- ② 新建平台角色表 sys_role（无 tenant_id，role_code 全局唯一）
CREATE TABLE sys_role (
    id              BIGINT       NOT NULL,
    role_name       VARCHAR(50)  NOT NULL    COMMENT '角色名称',
    role_code       VARCHAR(50)  NOT NULL    COMMENT '角色编码（平台全局唯一）',
    status          TINYINT      DEFAULT 0,
    remark          VARCHAR(200) DEFAULT NULL,
    create_by       BIGINT       DEFAULT NULL,
    create_by_name  VARCHAR(50)  DEFAULT NULL,
    create_time     DATETIME     DEFAULT NULL,
    update_by       BIGINT       DEFAULT NULL,
    update_by_name  VARCHAR(50)  DEFAULT NULL,
    update_time     DATETIME     DEFAULT NULL,
    is_deleted      TINYINT      DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_code (role_code)     -- 无 tenant_id，平台全局唯一
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='平台角色表（无 tenant_id）';

-- ③ 平台角色（super_admin 等，tenant_id IS NULL 或 =0）迁到新 sys_role
INSERT INTO sys_role (id, role_name, role_code, status, remark,
                      create_by, create_by_name, create_time, update_by, update_by_name, update_time, is_deleted)
SELECT id, role_name, role_code, status, remark,
       create_by, create_by_name, create_time, update_by, update_by_name, update_time, is_deleted
FROM tenant_role
WHERE tenant_id IS NULL OR tenant_id = 0;

-- ④ 从 tenant_role 删除平台角色
DELETE FROM tenant_role WHERE tenant_id IS NULL OR tenant_id = 0;

-- ⑤（建议）tenant_role.tenant_id 改 NOT NULL
ALTER TABLE tenant_role MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '租户ID（NOT NULL）';


-- =========== sys_user_role 分池 ===========

-- ⑥ sys_user_role 改名 tenant_user_role
RENAME TABLE sys_user_role TO tenant_user_role;

-- ⑦ 新建平台 用户-角色关联 sys_user_role（无 tenant_id）
CREATE TABLE sys_user_role (
    id              BIGINT       NOT NULL,
    user_id         BIGINT       NOT NULL    COMMENT '平台用户ID（关联 sys_user.id）',
    role_id         BIGINT       NOT NULL    COMMENT '平台角色ID（关联 sys_role.id）',
    create_by       BIGINT       DEFAULT NULL,
    create_by_name  VARCHAR(50)  DEFAULT NULL,
    create_time     DATETIME     DEFAULT NULL,
    update_by       BIGINT       DEFAULT NULL,
    update_by_name  VARCHAR(50)  DEFAULT NULL,
    update_time     DATETIME     DEFAULT NULL,
    is_deleted      TINYINT      DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_role (user_id, role_id)   -- 无 tenant_id
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='平台 用户-角色关联（无 tenant_id）';

-- ⑧ 平台关联（tenant_id IS NULL 或 =0）迁到新 sys_user_role（user_id/role_id 保留，去 tenant_id）
INSERT INTO sys_user_role (id, user_id, role_id,
                           create_by, create_by_name, create_time, update_by, update_by_name, update_time, is_deleted)
SELECT id, user_id, role_id,
       create_by, create_by_name, create_time, update_by, update_by_name, update_time, is_deleted
FROM tenant_user_role
WHERE tenant_id IS NULL OR tenant_id = 0;

-- ⑨ 从 tenant_user_role 删除平台关联
DELETE FROM tenant_user_role WHERE tenant_id IS NULL OR tenant_id = 0;

-- ⑩（建议）tenant_user_role.tenant_id 改 NOT NULL
ALTER TABLE tenant_user_role MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '租户ID（NOT NULL）';


-- =========== sys_role_menu 分池 ===========

-- ⑪ sys_role_menu 改名 tenant_role_menu
RENAME TABLE sys_role_menu TO tenant_role_menu;

-- ⑫ 新建平台 角色-菜单关联 sys_role_menu（无 tenant_id）
CREATE TABLE sys_role_menu (
    id              BIGINT       NOT NULL,
    role_id         BIGINT       NOT NULL    COMMENT '平台角色ID（关联 sys_role.id）',
    menu_id         BIGINT       NOT NULL    COMMENT '菜单ID（关联 sys_menu.id，菜单暂不拆）',
    create_by       BIGINT       DEFAULT NULL,
    create_by_name  VARCHAR(50)  DEFAULT NULL,
    create_time     DATETIME     DEFAULT NULL,
    update_by       BIGINT       DEFAULT NULL,
    update_by_name  VARCHAR(50)  DEFAULT NULL,
    update_time     DATETIME     DEFAULT NULL,
    is_deleted      TINYINT      DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_menu (role_id, menu_id)   -- 无 tenant_id
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='平台 角色-菜单关联（无 tenant_id）';

-- ⑬ 平台角色-菜单关联（tenant_id IS NULL 或 =0）迁到新 sys_role_menu
INSERT INTO sys_role_menu (id, role_id, menu_id,
                           create_by, create_by_name, create_time, update_by, update_by_name, update_time, is_deleted)
SELECT id, role_id, menu_id,
       create_by, create_by_name, create_time, update_by, update_by_name, update_time, is_deleted
FROM tenant_role_menu
WHERE tenant_id IS NULL OR tenant_id = 0;

-- ⑭ 从 tenant_role_menu 删除平台关联
DELETE FROM tenant_role_menu WHERE tenant_id IS NULL OR tenant_id = 0;

-- ⑮（建议）tenant_role_menu.tenant_id 改 NOT NULL
ALTER TABLE tenant_role_menu MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '租户ID（NOT NULL）';

-- =========== 验证 ===========
-- SELECT role_code FROM sys_role;                       -- 应见 super_admin（平台角色）
-- SELECT role_code FROM tenant_role WHERE tenant_id IS NULL OR tenant_id=0;  -- 应为空
-- SELECT user_id, role_id FROM sys_user_role;           -- 平台 admin 的角色关联
-- SELECT role_id, menu_id FROM sys_role_menu;           -- 平台角色-菜单关联
```

**逐段解释**：三张表同构迁移（RENAME 改租户名 → 新建无 tenant_id 平台表 → INSERT 平台数据 → DELETE 源 → tenant 表 tenant_id 改 NOT NULL）。`id`/`user_id`/`role_id`/`menu_id` 全保留 → 关联不断（admin 的 sys_user_role.user_id 仍指 sys_user.id，sys_role_menu.role_id 仍指 sys_role.id）。`sys_menu` 不动（菜单暂不拆）。

---

## 5. 平台域 Entity + Mapper（新建，完整）

均 `extends BaseEntity`（A-1 后无 tenantId），`@TableName` 指向新平台表，无 tenantId 字段。同构 `SysUser`（A-2 已建）。

### 5.1 `SysRole.java`

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\model\entity\SysRole.java`

```java
package com.kunlun.auth.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kunlun.common.mybatis.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 平台角色实体 — 平台域角色（无 tenant_id，role_code 全局唯一）
 * extends BaseEntity（无 tenantId）→ 不映射 tenant_id 列
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_role")
public class SysRole extends BaseEntity {
    /** 角色名称 */
    private String roleName;
    /** 角色编码 — 平台全局唯一（如 super_admin/platform_ops） */
    private String roleCode;
    /** 状态：0正常 1禁用 */
    private Integer status;
    /** 备注 */
    private String remark;
}
```

### 5.2 `SysUserRole.java`

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\model\entity\SysUserRole.java`

```java
package com.kunlun.auth.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kunlun.common.mybatis.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 平台 用户-角色关联（无 tenant_id，user_id→sys_user.id, role_id→sys_role.id） */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_user_role")
public class SysUserRole extends BaseEntity {
    private Long userId;
    private Long roleId;
}
```

### 5.3 `SysRoleMenu.java`

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\model\entity\SysRoleMenu.java`

```java
package com.kunlun.auth.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kunlun.common.mybatis.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 平台 角色-菜单关联（无 tenant_id，role_id→sys_role.id, menu_id→sys_menu.id 菜单暂不拆） */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_role_menu")
public class SysRoleMenu extends BaseEntity {
    private Long roleId;
    private Long menuId;
}
```

### 5.4 Mapper（3 个，各一行）

`SysRoleMapper`/`SysUserRoleMapper`/`SysRoleMenuMapper`，同构 `SysUserMapper`：

```java
@Mapper
public interface SysRoleMapper extends BaseMapper<SysRole> {}
```

另两个同理（`SysUserRoleMapper extends BaseMapper<SysUserRole>`、`SysRoleMenuMapper extends BaseMapper<SysRoleMenu>`）。

---

## 6. 权限码常量类（新建，完整）

按规则5「常量跟着模块走」+ 规则3「零魔法值」延伸：权限码字符串集中定义，接口注解引用常量。

### 6.1 `BasePermission`（平台域，归 kunlun-base）

**文件**：`kunlun-base\src\main\java\com\kunlun\base\constant\BasePermission.java`

```java
package com.kunlun.base.constant;

/**
 * 平台域权限码常量 — 管租户/套餐等平台资源（platform:*）
 * 接口注解引用：@PreAuthorize("@perm.has(@basePermission.TENANT_LIST)")
 *   或全限定名：@PreAuthorize("hasAuthority(T(com.kunlun.base.constant.BasePermission).TENANT_LIST)")
 */
public final class BasePermission {
    // 租户管理（平台）
    public static final String TENANT_LIST    = "platform:tenant:list";
    public static final String TENANT_READ    = "platform:tenant:read";
    public static final String TENANT_ADD     = "platform:tenant:add";
    public static final String TENANT_EDIT    = "platform:tenant:edit";
    public static final String TENANT_DEL     = "platform:tenant:del";
    public static final String TENANT_SUSPEND = "platform:tenant:suspend";
    public static final String TENANT_RESUME  = "platform:tenant:resume";
    // 套餐管理（平台）
    public static final String PLAN_LIST      = "platform:plan:list";
    public static final String PLAN_ADD       = "platform:plan:add";
    public static final String PLAN_EDIT      = "platform:plan:edit";
    public static final String PLAN_DEL       = "platform:plan:del";
    public static final String PLAN_ASSIGN    = "platform:plan:assign";
    // 平台角色/用户管理（platform:role:* / platform:user:*）
    public static final String ROLE_LIST      = "platform:role:list";
    public static final String ROLE_ADD       = "platform:role:add";
    public static final String ROLE_EDIT      = "platform:role:edit";
    public static final String ROLE_DEL       = "platform:role:del";
    public static final String ROLE_PERM      = "platform:role:perm";
    public static final String USER_LIST      = "platform:user:list";
    public static final String USER_ADD       = "platform:user:add";
    public static final String USER_EDIT      = "platform:user:edit";
    public static final String USER_DEL       = "platform:user:del";
    private BasePermission() {}
}
```

### 6.2 `AuthPermission`（租户域，归 kunlun-auth）

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\constant\AuthPermission.java`

```java
package com.kunlun.auth.constant;

/**
 * 租户域权限码常量 — 管租户内用户/角色/菜单（tenant:*）
 * 现有 Controller 的 @perm.has('tenant:role:add') 等裸字符串逐步替换为常量引用
 */
public final class AuthPermission {
    public static final String USER_LIST  = "tenant:user:list";
    public static final String USER_ADD   = "tenant:user:add";
    public static final String USER_EDIT  = "tenant:user:edit";
    public static final String USER_DEL   = "tenant:user:del";
    public static final String USER_READ  = "tenant:user:read";
    public static final String ROLE_LIST  = "tenant:role:list";
    public static final String ROLE_ADD   = "tenant:role:add";
    public static final String ROLE_EDIT  = "tenant:role:edit";
    public static final String ROLE_DEL   = "tenant:role:del";
    public static final String ROLE_READ  = "tenant:role:read";
    public static final String ROLE_PERM  = "tenant:role:perm";
    public static final String MENU_LIST  = "tenant:menu:list";
    public static final String MENU_ADD   = "tenant:menu:add";
    public static final String MENU_EDIT  = "tenant:menu:edit";
    public static final String MENU_DEL   = "tenant:menu:delete";
    // 租户自助套餐操作
    public static final String PLAN_SUBSCRIBE = "tenant:plan:subscribe";
    public static final String PLAN_CHANGE    = "tenant:plan:change";
    private AuthPermission() {}
}
```

> **落地节奏**：B 先建常量类 + 平台域 Controller 引用 `BasePermission`；现有租户域 Controller 的裸字符串 `'tenant:role:add'` 可在 B 顺带替换为 `AuthPermission.ROLE_ADD`（SpEL：`@perm.has(T(com.kunlun.auth.constant.AuthPermission).ROLE_ADD)`），或留 G 阶段统一替换。不强制 B 一次换完。

---

## 7. 租户域 Entity 改名（清单 + replace_all 策略）

A-2 只改了 `User` 的 `@TableName`，类名仍 `User`。B 把租户域 4 个 Entity 类名改为 `Tenant*`，全链路引用同步。**纯机械改名，用 `replace_all` + `mvn compile` 兜底**（设计文档 §13.1）。

### 7.1 改名映射表

| 旧名 | 新名 | @TableName | extends |
|------|------|-----------|---------|
| `User` | `TenantUser` | `tenant_user`（A-2 已改） | `TenantEntity`（A-1 已改） |
| `Role` | `TenantRole` | `tenant_role`（B SQL 改名后） | `TenantEntity` |
| `UserRole` | `TenantUserRole` | `tenant_user_role`（B SQL 改名后） | `TenantEntity` |
| `RoleMenu` | `TenantRoleMenu` | `tenant_role_menu`（B SQL 改名后） | `TenantEntity` |

> `Role`/`UserRole`/`RoleMenu` 现状 `extends BaseEntity`（A-1 没改它们 extends，因为 A-1 改的是 User/Role/UserRole/RoleMenu... 等等，A-1 §4.4 说 auth 4 Entity 改 extends TenantEntity）。
>
> **核对**：A-1 已把 `User/Role/UserRole/RoleMenu` 改 `extends TenantEntity`。所以 B 改名时 extends 已就位，只改类名 + @TableName（Role/UserRole/RoleMenu 的 @TableName sys_role/sys_user_role/sys_role_menu → tenant_role/tenant_user_role/tenant_role_menu）。

### 7.2 改名涉及的文件（replace_all 范围）

**Entity 文件本身**（4 个，重命名 + 改类名 + @TableName）：
- `User.java` → `TenantUser.java`
- `Role.java` → `TenantRole.java`（@TableName `sys_role`→`tenant_role`）
- `UserRole.java` → `TenantUserRole.java`（@TableName `sys_user_role`→`tenant_user_role`）
- `RoleMenu.java` → `TenantRoleMenu.java`（@TableName `sys_role_menu`→`tenant_role_menu`）

**Mapper**（4 个，重命名 + extends 泛型改）：
- `UserMapper`→`TenantUserMapper`（`extends BaseMapper<TenantUser>`）
- `RoleMapper`→`TenantRoleMapper`
- `UserRoleMapper`→`TenantUserRoleMapper`
- `RoleMenuMapper`→`TenantRoleMenuMapper`

**Service / ServiceImpl**（重命名 + 泛型改）：
- `UserService`→`TenantUserService`（`extends BaseService<TenantUser>`）
- `UserServiceImpl`→`TenantUserServiceImpl`（`extends BaseServiceImpl<TenantUserMapper, TenantUser>`）
- `RoleService`→`TenantRoleService`（`extends BaseService<TenantRole>`，方法 `getUserRoles` 返回 `List<TenantRole>`）
- `RoleServiceImpl`→`TenantRoleServiceImpl`
- `UserRoleService`→`TenantUserRoleService` / `RoleMenuService`→`TenantRoleMenuService` 同理

**Converter**（重命名 + 泛型改）：
- `UserConverter`→`TenantUserConverter`（`extends BaseConverter<RegisterDTO, TenantUser>`，`toLoginVO`/`toUserInfoVO`/`toEntity(TenantInitDTO)`/`partialUpdate(UserUpdateDTO, TenantUser)` 参数类型改 `TenantUser`）
- `RoleConverter`→`TenantRoleConverter`（如有）/ `RoleMenu` 相关同理

**Criteria**（重命名 + extends 泛型改）：
- `UserCriteria`→`TenantUserCriteria`（`extends BaseCriteria<TenantUser>`）
- `RoleCriteria`/`RoleMenuCriteria`/`UserRoleCriteria` → `TenantRole*Criteria` 同理

**引用点**（`replace_all` 全局替换类名）：
- `UserController`：`UserService`→`TenantUserService`、`User`→`TenantUser`、`UserConverter`→`TenantUserConverter`
- `RoleController`：`RoleService`→`TenantRoleService`、`Role`→`TenantRole`、`RoleMenu`→`TenantRoleMenu`、`RoleMenuCriteria`→`TenantRoleMenuCriteria`、`RoleMenuService`→`TenantRoleMenuService`
- `MenuController`/`MenuServiceImpl`：`Menu` 不改名（菜单不拆），但若引用 `Role`/`RoleMenu` 要改
- `AuthController`：`UserService`→`TenantUserService`
- `TenantInitServiceImpl`：`UserService`→`TenantUserService`、`UserConverter`→`TenantUserConverter`、`User`→`TenantUser`、`UserRole`→`TenantUserRole`（建管理员 + 角色关联）
- `UserDetailsServiceImpl`：`UserMapper`→`TenantUserMapper`、`User`→`TenantUser`、`Role`→`TenantRole`（租户分支）、`RoleService`→`TenantRoleService`（租户分支，平台分支改 `SysRoleService` 见 §8）
- `UserServiceImpl`→`TenantUserServiceImpl` 内部引用

### 7.3 改名策略

```bash
# 1. 文件重命名（IDE Refactor → Rename，自动改引用，最稳）
#    或手动 mv + 改类名 + replace_all 引用

# 2. 全局 replace_all（按"整词"替换，避免 User 误伤 UserInfoVO 等）：
#    User → TenantUser          （注意：UserInfoVO/UserUpdateDTO/RegisterDTO/LoginDTO 不改名，它们是 DTO/VO 不绑 Entity 名）
#    Role → TenantRole          （注意：RoleCreateDTO/AssignMenuDTO 不改名）
#    UserRole → TenantUserRole
#    RoleMenu → TenantRoleMenu

# 3. mvn compile 兜底 — 编译错的全是漏改的引用，逐一修
mvn -f D:/my/Kunlun/backend/pom.xml compile -q
```

> ⚠️ **replace_all 注意**：`User`→`TenantUser` 会误伤 `UserInfoVO`/`UserUpdateDTO`/`RegisterDTO`(无 User)/`LoginDTO`(无 User) 等。**这些 DTO/VO 不改名**（它们不绑 Entity 名，是入参/出参契约）。建议用 IDE Refactor→Rename（只改类引用，不误伤字符串子串），或 replace_all 时用"整词匹配"（`\bUser\b`）。`mvn compile` 会暴露误伤（如 `TenantUserInfoVO` 找不到）。

> ⚠️ `UserConverter`→`TenantUserConverter` 后，A-2 建的 `SysUserConverter.toUserInfoVO(SysUser)` 返回 `UserInfoVO`（共用），不冲突。

---

## 8. 关键切换：UserDetailsServiceImpl 平台分支改用 SysRoleService

A-2 平台分支复用 `RoleService.getUserRoles`（查 sys_role）。B 改名后 `RoleService`→`TenantRoleService` 查 `tenant_role` → 平台 admin 角色查不到。平台分支改用新建的 `SysRoleService`。

### 8.1 新建 `SysRoleService`（范式）

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\service\SysRoleService.java`

```java
package com.kunlun.auth.service;

import com.kunlun.auth.model.entity.SysRole;
import com.kunlun.common.mybatis.service.BaseService;

import java.util.List;

/**
 * 平台角色服务 — 操作 sys_role/sys_user_role/sys_role_menu 平台表
 * 接口与 TenantRoleService 同构（设计文档 §2.4 简化路径：先复制两套，跑通后抽 AbstractRbacService）
 */
public interface SysRoleService extends BaseService<SysRole> {

    /** 创建平台角色 */
    Long createRole(SysRoleCreateDTO dto);     // SysRoleCreateDTO 同构 RoleCreateDTO，B 顺带新建

    /** 更新平台角色 */
    void updateRole(Long id, SysRoleCreateDTO dto);

    /** 分配菜单给平台角色（操作 sys_role_menu） */
    void assignMenus(Long roleId, AssignMenuDTO dto);

    /** 获取平台用户的所有平台角色（查 sys_user_role + sys_role） */
    List<SysRole> getUserRoles(Long userId);

    /** 获取平台角色的权限码列表（查 sys_role_menu + sys_menu，菜单暂不拆） */
    List<String> getPermissionCodesByRoleIds(List<Long> roleIds);
}
```

### 8.2 `SysRoleServiceImpl`（范式，同构 `RoleServiceImpl`）

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\service\impl\SysRoleServiceImpl.java`

逻辑与 `RoleServiceImpl`（改名 `TenantRoleServiceImpl`）**完全同构**，只改：
- 注入 `SysRoleMapper`/`SysUserRoleMapper`/`SysRoleMenuMapper`（平台表）
- 操作 `SysRole`/`SysUserRole`/`SysRoleMenu`（平台 Entity）
- `getUserRoles(userId)`：查 `sys_user_role`（user_id=userId）→ role_id → 查 `sys_role`
- `getPermissionCodesByRoleIds(roleIds)`：查 `sys_role_menu`（role_id IN roleIds）→ menu_id → 查 `sys_menu.permission`（菜单不拆，仍 sys_menu）

```java
package com.kunlun.auth.service.impl;

import com.kunlun.auth.mapper.SysRoleMapper;
import com.kunlun.auth.mapper.SysRoleMenuMapper;
import com.kunlun.auth.mapper.SysUserRoleMapper;
import com.kunlun.auth.model.entity.SysRole;
import com.kunlun.auth.model.entity.SysRoleMenu;
import com.kunlun.auth.model.entity.SysUserRole;
import com.kunlun.auth.service.SysRoleService;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class SysRoleServiceImpl extends BaseServiceImpl<SysRoleMapper, SysRole> implements SysRoleService {

    private final SysUserRoleMapper sysUserRoleMapper;
    private final SysRoleMenuMapper sysRoleMenuMapper;
    private final MenuService menuService;   // 菜单不拆，复用（查 sys_menu）

    @Override
    public List<SysRole> getUserRoles(Long userId) {
        // 查 sys_user_role（user_id=userId）→ role_id 列表 → 查 sys_role
        // ⚠️ 走规则6：SysUserRoleCriteria @Query(userId) → QueryBuilder.build
        //   （B 顺带建 SysUserRoleCriteria，同构 UserRoleCriteria→TenantUserRoleCriteria）
        // 实现照 TenantRoleServiceImpl.getUserRoles 改 Mapper/Entity
        ... // 同构 TenantRoleServiceImpl.getUserRoles，改 SysUserRoleMapper/SysRole
    }

    @Override
    public List<String> getPermissionCodesByRoleIds(List<Long> roleIds) {
        // 查 sys_role_menu（role_id IN roleIds）→ menu_id → 查 sys_menu.permission
        // 复用 menuService.getPermissionCodesByRoleIds？— 该方法查 tenant_role_menu（租户），不能复用
        //   平台版要查 sys_role_menu → B 在本类实现，或 menuService 加 platform 重载
        ... // 照 MenuServiceImpl.getPermissionCodesByRoleIds 改查 SysRoleMenuMapper（sys_role_menu）
    }

    // createRole/updateRole/assignMenus 同构 TenantRoleServiceImpl，改表名/Entity
}
```

> **关键**：`menuService.getPermissionCodesByRoleIds(roleIds)` 现状查 `sys_role_menu`（B 改名后 `TenantRoleMenu` @TableName `tenant_role_menu`，租户域）。平台 admin 权限要查 `sys_role_menu`（平台）。两条路：
> - **(a)** `SysRoleServiceImpl` 自己实现 `getPermissionCodesByRoleIds`（查 `SysRoleMenuMapper` + `sys_menu`）—— 推荐，平台域自包含
> - **(b)** `menuService` 加 `getPermissionCodesByRoleIdsPlatform` 重载 —— 菜单不拆但关联分池，menuService 要区分
>
> B 选 (a)：`SysRoleServiceImpl.getPermissionCodesByRoleIds` 查 `sys_role_menu`（`SysRoleMenuMapper`）+ `sys_menu`（`MenuMapper` 或 `menuService`），逻辑照 `MenuServiceImpl.getPermissionCodesByRoleIds` 改关联表 Mapper。

### 8.3 `UserDetailsServiceImpl` 平台分支切换

A-2 平台分支调 `roleService.getUserRoles` + `menuService.getPermissionCodesByRoleIds`。B 改为 `sysRoleService.getUserRoles` + `sysRoleService.getPermissionCodesByRoleIds`：

```java
// UserDetailsServiceImpl（B 改名后注入）
private final TenantUserMapper tenantUserMapper;     // 租户（改名后）
private final SysUserMapper sysUserMapper;           // 平台（A-2）
private final TenantRoleService tenantRoleService;   // 租户角色（改名后）
private final SysRoleService sysRoleService;         // 平台角色（B 新增）
private final MenuService menuService;               // 菜单（不拆，租户分支用）

// loadRolesAndPermissions 改造：按 realm 选角色 Service
private void loadRolesAndPermissions(LoginUser loginUser, Long userId) {
    boolean isPlatform = loginUser.getRealm() == Realm.PLATFORM;
    // 平台 → SysRoleService（查 sys_role/sys_user_role/sys_role_menu + sys_menu）
    // 租户 → TenantRoleService（查 tenant_role/tenant_user_role/tenant_role_menu + sys_menu）
    List<? extends hasRoleCode> roles = isPlatform
            ? sysRoleService.getUserRoles(userId)
            : tenantRoleService.getUserRoles(userId);
    loginUser.setUserType(CollUtil.isNotEmpty(roles) ? roles.get(0).getRoleCode() : null);
    if (CollUtil.isNotEmpty(roles)) {
        List<Long> roleIds = roles.stream().map(Role::getId).toList();   // SysRole/TenantRole 都有 getId
        List<String> permissions = isPlatform
                ? sysRoleService.getPermissionCodesByRoleIds(roleIds)
                : menuService.getPermissionCodesByRoleIds(roleIds);
        loginUser.setPermissions(permissions);
    }
}
```

> `SysRole`/`TenantRole` 都有 `getRoleCode()`/`getId()`（同字段），但无公共父接口。可用 `List<?>` + 反射，或定义 `Role` 公共接口（`getRoleCode`/`getId`）。**简化**：平台分支和租户分支各写一段（不抽公共），逻辑一致但调不同 Service：

```java
private void loadRolesAndPermissions(LoginUser loginUser, Long userId) {
    if (loginUser.getRealm() == Realm.PLATFORM) {
        List<SysRole> roles = sysRoleService.getUserRoles(userId);
        loginUser.setUserType(CollUtil.isNotEmpty(roles) ? roles.get(0).getRoleCode() : null);
        if (CollUtil.isNotEmpty(roles)) {
            loginUser.setPermissions(sysRoleService.getPermissionCodesByRoleIds(
                    roles.stream().map(SysRole::getId).toList()));
        }
    } else {
        List<TenantRole> roles = tenantRoleService.getUserRoles(userId);
        loginUser.setUserType(CollUtil.isNotEmpty(roles) ? roles.get(0).getRoleCode() : null);
        if (CollUtil.isNotEmpty(roles)) {
            loginUser.setPermissions(menuService.getPermissionCodesByRoleIds(
                    roles.stream().map(TenantRole::getId).toList()));
        }
    }
}
```

> 两段重复正是 §3.4「第一版不抽基类」的体现——跑通后抽 `AbstractRbacService` 统一。

`UserServiceImpl.getUserInfo` 平台分支同理改 `sysRoleService.getUserRoles` + `sysRoleService.getPermissionCodesByRoleIds`（A-2 平台分支复用的 `roleService`/`menuService` 改 `sysRoleService`）。

---

## 9. 平台域 Controller（范式）

### 9.1 `PlatformRoleController`（完整范式，参照 RoleController 改）

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\controller\v1\PlatformRoleController.java`

```java
package com.kunlun.auth.controller.v1;

import com.kunlun.auth.model.dto.AssignMenuDTO;
import com.kunlun.auth.model.entity.SysRole;
import com.kunlun.auth.model.entity.SysRoleMenu;
import com.kunlun.auth.service.SysRoleMenuService;       // B 顺带建（同构 TenantRoleMenuService）
import com.kunlun.auth.service.SysRoleService;
import com.kunlun.common.core.response.Result;
import com.kunlun.common.log.annotation.AuditLog;
import com.kunlun.common.log.enums.OperationType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 平台角色管理 — /v1/platform/roles/**，权限码 platform:role:*
 * ⚠️ 规则8：方法写全路径（含 /v1/platform 前缀），类上不抽 @RequestMapping
 */
@Tag(name = "平台角色管理", description = "平台角色 CRUD / 分配菜单")
@RestController
@RequiredArgsConstructor
public class PlatformRoleController {

    private final SysRoleService sysRoleService;
    private final SysRoleMenuService sysRoleMenuService;

    @Operation(summary = "创建平台角色")
    @PreAuthorize("@perm.has('platform:role:add')")
    @AuditLog(module = "平台角色", value = "创建角色", type = OperationType.INSERT)
    @PostMapping("/v1/platform/roles")
    public Result<Long> createRole(@Valid @RequestBody SysRoleCreateDTO dto) {
        return Result.success(sysRoleService.createRole(dto));
    }

    @Operation(summary = "更新平台角色")
    @PreAuthorize("@perm.has('platform:role:edit')")
    @PostMapping("/v1/platform/roles/{id}/update")
    public Result<Void> updateRole(@PathVariable Long id, @Valid @RequestBody SysRoleCreateDTO dto) {
        sysRoleService.updateRole(id, dto);
        return Result.success();
    }

    @Operation(summary = "删除平台角色")
    @PreAuthorize("@perm.has('platform:role:del')")
    @PostMapping("/v1/platform/roles/{id}/delete")
    public Result<Void> deleteRole(@PathVariable Long id) {
        sysRoleService.removeById(id);
        return Result.success();
    }

    @Operation(summary = "平台角色列表")
    @PreAuthorize("@perm.has('platform:role:list')")
    @GetMapping("/v1/platform/roles/list")
    public Result<List<SysRole>> listRoles() {
        return Result.success(sysRoleService.list());
    }

    @Operation(summary = "平台角色已分配菜单ID")
    @PreAuthorize("@perm.has('platform:role:read')")
    @GetMapping("/v1/platform/roles/{id}/menus")
    public Result<List<Long>> getRoleMenuIds(@PathVariable Long id) {
        SysRoleMenuCriteria criteria = new SysRoleMenuCriteria();   // B 顺带建
        criteria.setRoleId(id);
        List<SysRoleMenu> list = sysRoleMenuService.list(QueryBuilder.build(criteria));
        return Result.success(list.stream().map(SysRoleMenu::getMenuId).toList());
    }

    @Operation(summary = "分配菜单给平台角色")
    @PreAuthorize("@perm.has('platform:role:perm')")
    @PostMapping("/v1/platform/roles/{id}/assign-menus")
    public Result<Void> assignMenus(@PathVariable Long id, @Valid @RequestBody AssignMenuDTO dto) {
        sysRoleService.assignMenus(id, dto);
        return Result.success();
    }
}
```

### 9.2 `PlatformUserController`（同构说明）

参照 `UserController`（地基阶段 RBAC 补全的 6 接口）复制，改：
- 路径前缀 `/v1/platform/users`（如 `GET /v1/platform/users/{id}`、`POST /v1/platform/users/{id}/update`、`POST /v1/platform/users/{id}/assign-roles`、`POST /v1/platform/users/{id}/reset-password`、`GET /v1/platform/users/{id}/roles`、`GET /v1/platform/users/list`）
- 权限码 `platform:user:*`（`BasePermission.USER_*`）
- Service `SysUserService`（B 新建，同构 `TenantUserService`，操作 `sys_user` + `sys_user_role` 平台表）
- Entity `SysUser`（A-2 已建）

> 平台用户管理接口的 DTO（`SysUserCreateDTO`/`SysUserUpdateDTO`/`AssignRolesDTO` 复用）B 顺带建。`AssignRolesDTO`/`ResetPasswordDTO` 可跨域复用（不绑 Entity 名）。

---

## 10. `seed-superadmin.sql` 重写（适配新平台表）

B 拆表后，`seed-superadmin.sql` 操作的 `sys_role`/`sys_user_role`/`sys_role_menu` 变成**平台表（无 tenant_id）**。原脚本用 `tenant_id=0` 标记平台数据 → 重写为去 `tenant_id`。

**文件**：`sql\seed-superadmin.sql`（重写）

```sql
-- 超管种子（B 后版本：平台表无 tenant_id）
USE kunlun;

-- ① 补全按钮权限菜单（sys_menu 不拆，仍带 tenant_id=0 标记平台模板）
--    这段不变（操作 sys_menu，tenant_id=0 是平台菜单模板）
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, visible, status, sort, permission, create_time)
SELECT UUID_SHORT(), 0, parent.id, CONCAT(parent.ancestors, ',', parent.id),
       b.menu_name, b.menu_code, 2, NULL, NULL, NULL, 1, 0, b.sort, b.permission, NOW()
FROM sys_menu parent
JOIN (
  SELECT '新增角色' AS menu_name, 'sys:role:add' AS menu_code, 1 AS sort, 'tenant:role:add' AS permission, 'sys:role' AS parent_code UNION ALL
  SELECT '编辑角色', 'sys:role:edit', 2, 'tenant:role:edit', 'sys:role' UNION ALL
  SELECT '删除角色', 'sys:role:del', 3, 'tenant:role:del', 'sys:role' UNION ALL
  SELECT '分配菜单', 'sys:role:perm', 4, 'tenant:role:perm', 'sys:role' UNION ALL
  SELECT '编辑用户', 'sys:user:edit', 3, 'tenant:user:edit', 'sys:user' UNION ALL
  SELECT '分配角色', 'sys:user:role', 4, 'tenant:user:role', 'sys:user' UNION ALL
  SELECT '新增菜单', 'sys:menu:add', 1, 'tenant:menu:add', 'sys:menu' UNION ALL
  SELECT '编辑菜单', 'sys:menu:edit', 2, 'tenant:menu:edit', 'sys:menu' UNION ALL
  SELECT '删除菜单', 'sys:menu:delete', 3, 'tenant:menu:delete', 'sys:menu'
) b ON parent.menu_code = b.parent_code AND parent.menu_type = 1 AND parent.is_deleted = 0
WHERE NOT EXISTS (SELECT 1 FROM sys_menu ex WHERE ex.tenant_id = parent.tenant_id AND ex.menu_code = b.menu_code AND ex.is_deleted = 0);

-- ② 建超管平台角色（sys_role 平台表，无 tenant_id）
INSERT INTO sys_role (id, role_name, role_code, status, remark, create_time)
VALUES (1, '超级管理员', 'super_admin', 0, '平台超管（全权限）', NOW())
ON DUPLICATE KEY UPDATE role_name = VALUES(role_name), role_code = VALUES(role_code), status = 0;

-- ③ admin 关联超管角色（sys_user_role 平台表，无 tenant_id；admin 在 sys_user）
INSERT INTO sys_user_role (id, user_id, role_id, create_time)
SELECT UUID_SHORT(), u.id, 1, NOW()
FROM sys_user u                                  -- 平台用户表（A-2 后 admin 在此）
WHERE u.username = 'admin' AND u.is_deleted = 0
  AND NOT EXISTS (SELECT 1 FROM sys_user_role ex WHERE ex.user_id = u.id AND ex.role_id = 1);

-- ④ 超管关联全部平台菜单（sys_role_menu 平台表，无 tenant_id；菜单 sys_menu tenant_id=0 模板）
INSERT INTO sys_role_menu (id, role_id, menu_id, create_time)
SELECT UUID_SHORT(), 1, m.id, NOW()
FROM sys_menu m
WHERE m.tenant_id = 0 AND m.is_deleted = 0        -- sys_menu 仍带 tenant_id（不拆），0=平台模板
  AND NOT EXISTS (SELECT 1 FROM sys_role_menu ex WHERE ex.role_id = 1 AND ex.menu_id = m.id);
```

**逐段解释**：`sys_role`/`sys_user_role`/`sys_role_menu` 平台表无 `tenant_id` 列 → INSERT 去掉 `tenant_id` 字段。`sys_menu` 不拆仍带 `tenant_id`（0=平台模板），菜单补全段不变。`FROM sys_user u`（平台用户表，admin 在此，A-2 已迁）。

---

## 11. `IGNORE_TENANT_TABLES` 加平台表

**文件**：`MybatisConstant.java`

```java
public static final Set<String> IGNORE_TENANT_TABLES = Set.of(
        "sys_tenant", "sys_plan", "sys_plan_module",
        "sys_user",              // A-2 加
        "sys_role",              // B 加：平台角色表（无 tenant_id）
        "sys_user_role",         // B 加：平台 用户-角色关联（无 tenant_id）
        "sys_role_menu"          // B 加：平台 角色-菜单关联（无 tenant_id）
);
```

**逐段解释**：三张平台表无 `tenant_id` 列，加 IGNORE 防租户用户误查时拼 `WHERE tenant_id` 报错。数据隔离靠 `@PreAuthorize('platform:*')`（G 阶段补全）。`tenant_role`/`tenant_user_role`/`tenant_role_menu`/`sys_menu` 不加（正常拦截）。

---

## 12. 验证（停服窗口）

```
1. 停服
2. 执行 sql/migration-three-realm-B.sql
3. 按 §5-11 改/建 Java（平台 Entity/Mapper/Service/Controller/常量 + 租户改名 + UserDetailsServiceImpl/getUserInfo 切换 + seed 重写 + IGNORE）
4. mvn compile 全量（改名兜底）
5. 执行 sql/seed-superadmin.sql（重写版，建超管角色/关联）
6. 启动 gateway + auth + base
7. 回归
```

### 12.1 回归清单

```
✅ mvn compile BUILD SUCCESS（改名无遗漏）
✅ admin 登录 → realm=platform → permissions 含全部 tenant:* 码（SysRoleService.getPermissionCodesByRoleIds 查 sys_role_menu+sys_menu 命中）
✅ /v1/users/me（admin）→ 200，roles=[super_admin]，permissions 全
✅ 租户用户登录 → realm=tenant → TenantRoleService 查 tenant_role 命中
✅ 租户用户 CRUD/角色/菜单 全链路 200
✅ POST /v1/platform/roles（平台角色 CRUD）→ 200（platform:role:add，admin 通配）
✅ GET /v1/platform/roles/list → 返回 sys_role 平台角色
✅ 越权：租户用户访问 /v1/platform/roles → 403
✅ 租户注册 → TenantInitServiceImpl 建 TenantUser（tenant_user）+ 角色（tenant_role）+ 菜单复制（sys_menu）
```

---

## 13. 风险

1. **改名面大**：`User`→`TenantUser` 等触及 auth 全链路。用 IDE Refactor→Rename 最稳；`replace_all` 易误伤 `UserInfoVO`/`UserUpdateDTO` 等不改名的 DTO/VO。`mvn compile` 兜底逐一修。
2. **平台权限加载切 SysRoleService**：若漏改 `UserDetailsServiceImpl`/`getUserInfo` 平台分支（仍调 `TenantRoleService`），admin 登录 permissions 空 → 回归地基前 bug。§8.3 必须改到位。
3. **`menuService.getPermissionCodesByRoleIds` 跨域**：该方法查 `tenant_role_menu`（租户）。平台 admin 权限必须走 `SysRoleService.getPermissionCodesByRoleIds`（查 `sys_role_menu`）。两域不能混用。
4. **`AbstractRbacService` 第一版不抽**：两域 Service/Controller 有重复代码（`getUserRoles`/`getPermissionCodes` 逻辑同构）。这是有意为之（§3.4），跑通后再抽。不要在 B 强行抽泛型基类（规则2）。
5. **`sys_menu` 不拆的连带**：平台/租户角色-菜单关联分池（sys_role_menu/tenant_role_menu），但都引用 `sys_menu`（一张表，tenant_id 区分）。平台角色关联 sys_menu tenant_id=0 模板，租户角色关联 sys_menu tenant_id=N 复制菜单。逻辑正确，但 `sys_menu` 一表两用需在 Service 查询时注意（平台角色查 sys_menu 不拼 tenant_id 因 admin 放行；租户角色查 sys_menu 拼 tenant_id=N）。
6. **DTO/VO 改名边界**：`UserCreateDTO`/`UserUpdateDTO`/`UserInfoVO`/`LoginVO`/`RegisterDTO`/`LoginDTO`/`RoleCreateDTO`/`AssignMenuDTO`/`AssignRolesDTO`/`ResetPasswordDTO` **不改名**（入参/出参契约，不绑 Entity 名）。只有 Entity/Mapper/Service/Converter/Criteria 改名。`mvn compile` 会暴露误改名的 DTO。

---

## 14. 下一步预告：D 登录分流

B 后 RBAC 完整分池，但登录仍是单入口 `/v1/auth/login`（A-2 的"先查 sys_user 后查 tenant_user"最小分流）。**D** 做完整登录分流：

- 独立入口 `POST /v1/auth/platform/login`（查 sys_user，realm=platform）
- 租户登录 body 带 `tenantCode` → 查 sys_tenant 得 tenantId → 带租户查 tenant_user（realm=tenant）
- `UserDetailsServiceImpl` 拆 `loadPlatform`/`loadTenant` 两方法（或拆三个 `XxxUserDetailsServiceImpl`）
- 多租户登录签名问题：`loadUserByUsername(String)` 单参无法传 realm/tenantCode → D 上自定义 `AuthenticationProvider`（或 username 拼 `realm::username`）
- 网关 `AuthGlobalFilter` 白名单同步加 `/auth/v1/auth/platform/login`
- C 端登录 `POST /v1/auth/c/login` 留 Phase 7（c_user 占位表已建）

> D 之后：G 双准入 + realm 错误码 + AccessDeniedException handler → H 端到端验证。

---

## 15. 执行批准

本文件为**开发步骤文档**（规则1）。**用户批准后**方可按 §4 执行 SQL + 按 §5-11 改/建 Java + §10 重写 seed，按 §12 停服窗口验证。规模大、改名面广，建议执行时小步 `mvn compile` 兜底。未批准前不改任何代码/SQL。
