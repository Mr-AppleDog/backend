# 三 realm 权限体系 · 阶段 A-2：拆 sys_user 表 + 数据迁移

> 📌 **文档性质**：可执行开发步骤文档（规则1「文档先行」）。**用户批准后才能改代码**。
>
> **所属**：三 realm 后续落地第二阶段。**前置 = A-1 已执行**（`BaseEntity` 已无 `tenantId`、`TenantEntity` 就位、auth 4 Entity 已 `extends TenantEntity`、base 3 Entity 已删 `@TableField(exist=false)` workaround）。
>
> **设计依据**：`三realm权限体系-设计.md` §1.2/§1.3（三表 + 平台无 tenant_id）、§9.1（sys_user→tenant_user 迁移）、§3.5（UserDetailsServiceImpl 按 realm 路由）。
>
> ⚠️ **本步是停服迁移窗口**：SQL 改名 + Java `@TableName`/Mapper 同步切换，中间态不可用（`sys_user` 改名后 auth 查不到表），必须一次性上线。不像 A-1 那样可边改边编译。

---

## 0. 定位与范围收敛

### 0.1 为什么 A-2 只拆 sys_user 一张表（不拆 sys_role 等）

设计文档 §9 列了 sys_user / sys_role / sys_menu / sys_user_role / sys_role_menu 全套拆分。但**渐进式落地（规则2）要求最小可验证单元**。分析后，A-2 只拆 `sys_user` 即可让"平台/租户用户物理分离 + 登录可用"，其余表留 B：

| 表 | A-2 是否拆 | 理由 |
|----|-----------|------|
| `sys_user` | **拆**（改名 `tenant_user` + 新建无 tenant_id `sys_user`） | 平台/租户用户物理分离的核心；不拆则平台用户无法落库到无 tenant_id 的表 |
| `sys_role` / `sys_user_role` / `sys_role_menu` / `sys_menu` | **不拆** | 平台 admin 的角色（`super_admin`）、角色-菜单关联、菜单模板都在这些表的 `tenant_id=0` 记录里；`UserDetailsServiceImpl` 复用现状 `RoleService`/`MenuService` 即可加载平台 admin 权限（admin 登录时 `tenantId=null` → 租户拦截器放行 → 查到 `tenant_id=0` 的平台角色/关联/菜单）。拆这些表是"权限分池"，属 B |

→ A-2 后：平台 admin 物理落在新 `sys_user`（无 tenant_id），但 admin 的**角色/权限/菜单关联仍在原 sys_* 表的 tenant_id=0 记录**，登录链路完全可用。B 再把 sys_role 等分池（迁平台角色到新 sys_role + 平台域 Service）。

### 0.2 A-2 与 D（登录分流）的边界

A-2 的 `UserDetailsServiceImpl` 改成「先查 sys_user（平台），无则查 tenant_user（租户）」——这是**最小登录分流**（单入口 `/v1/auth/login` 仍可用）。完整登录分流（独立 `/v1/auth/platform/login` 入口 + `tenantCode` 多租户登录 + 自定义 `AuthenticationProvider`）是 **D** 的事。

→ A-2 后单入口登录对 admin（平台）和租户用户都可用；D 再拆独立入口。两文档不冲突，A-2 是 D 的地基。

### 0.3 关键简化：login 链路不用改

摸底确认 `UserServiceImpl.login()` 从 `LoginUser` 构造 `LoginVO`（`vo.setUserId(loginUser.getUserId())` 等，**不重查 User、不用 `UserConverter.toLoginVO`**），走 `authenticationManager.authenticate`。所以 A-2 改 `UserDetailsServiceImpl` 返回正确 `LoginUser` 后，**`AuthController` / `UserServiceImpl.login` / `UserConverter` 全不用改**，登录自动适配。

---

## 1. 前置条件

- ✅ A-1 已执行：`BaseEntity` 无 `tenantId`、`TenantEntity`（带 tenantId）就位、auth `User/Role/UserRole/RoleMenu` 已 `extends TenantEntity`、`TreeEntity extends TenantEntity`、base `Tenant/Plan/PlanModule` 已删 `@TableField(exist=false)` workaround
- ✅ 地基阶段已完成：`Realm` 枚举、`LoginUser` 有 `realm/userType/permissions`、`JwtUtil.generateToken(realm,userId,userName,tenantId,userType,permissions)`、`@perm` 通配 Bean
- ✅ 现状表结构：`sys_user` 带 `tenant_id DEFAULT NULL`，`uk_tenant_username(tenant_id, username)`；平台 admin 历史 `tenant_id` 为 `0` 或 `NULL`（两种都有，迁移脚本都要覆盖）
- ✅ `seed-superadmin.sql` 操作 `sys_menu/sys_role/sys_user_role/sys_role_menu`（A-2 不拆这些表 → 脚本不用改；`FROM sys_user u WHERE u.username='admin'` 查的是新 sys_user，admin 仍在新表里 → 仍可用）

---

## 2. 本步骤做什么

```
SQL：sys_user → RENAME tenant_user（保留全部数据 + tenant_id 列）
     新建 sys_user（无 tenant_id 列，平台用户表，username 全局唯一）
     平台账号（tenant_id IS NULL 或 =0）从 tenant_user 迁到新 sys_user → 从 tenant_user 删除
     建 c_user 占位空表（Phase 7）
     sys_role / sys_user_role / sys_role_menu / sys_menu 不动（留 B）

Java：
  User.java                 @TableName("sys_user") → ("tenant_user")          ← 改 1 行
  SysUser.java              新建（@TableName("sys_user"), extends BaseEntity 无 tenantId）
  SysUserMapper.java        新建（extends BaseMapper<SysUser>）
  SysUserCriteria.java      新建（@Query(EQ) username，登录精确匹配）
  SysUserConverter.java     新建（toUserInfoVO(SysUser)，过渡不 extends BaseConverter）
  UserDetailsServiceImpl    改造：先查 sys_user（平台）→ 后查 tenant_user（租户）；realm/tenantId 按分支
  UserServiceImpl           getUserInfo 按 realm 路由（平台查 SysUser）；注入 SysUserMapper
  MybatisConstant           IGNORE_TENANT_TABLES 加 "sys_user"
```

**不改**：`AuthController`、`UserServiceImpl.login/register/listUsers/updateUser/assignRoles/resetPassword`、`UserConverter`、`seed-superadmin.sql`、`sys_role/sys_user_role/sys_role_menu/sys_menu` 表与 Entity、`TenantLineHandlerImpl`、`AutoFillMetaObjectHandler`、`SecurityConfig`。

---

## 3. 为什么这么做（设计原因）

### 3.1 为什么平台用户必须落在无 tenant_id 的 sys_user

设计文档 §1.3：平台用户无租户归属，`sys_user` 表无 `tenant_id` 列。若平台 admin 仍留在带 `tenant_id` 的旧表，`LoginUser.tenantId` 永远非 null，`TenantLineHandlerImpl` 的「`tenantId==null` 放行」分支永远不走 → 平台用户无法跨租户查数据。拆出新 `sys_user`（无 tenant_id）后，平台用户 `LoginUser.tenantId=null` → 放行全部表（符合 §1.3「平台域放行靠 null，不靠魔数 0」）。

### 3.2 为什么不拆 sys_role 等也能让 admin 登录拿到权限

平台 admin 的 `super_admin` 角色、角色-菜单关联、菜单模板都在 `sys_role`/`sys_user_role`/`sys_role_menu`/`sys_menu` 的 `tenant_id=0` 记录里。`UserDetailsServiceImpl` 平台分支调 `roleService.getUserRoles(adminId)` → 查 `sys_user_role`（`user_id=adminId`）+ `sys_role`（`tenant_id=0`）→ 命中。认证阶段无 `SecurityContext` → `TenantLineHandlerImpl.getTenantId()` 返回 null → 放行全部表 → 不拼 `WHERE tenant_id` → 能查到 `tenant_id=0` 的平台记录 ✅。

→ 复用现状 `RoleService`/`MenuService`，A-2 不用建平台域角色 Service（那是 B）。

### 3.3 为什么 getUserInfo 要加平台分支

现状 `getUserInfo(userId)` 用 `getById(userId)` 查 `tenant_user`（A-2 后 User @TableName 改了）。平台 admin 的 `userId` 在新 `sys_user` → `getById` 查 tenant_user 找不到 → `USER_NOT_FOUND`。前端 admin 登录后调 `/v1/users/me` 会 404。所以 `getUserInfo` 要按 `realm` 路由：平台查 `sysUserMapper.selectById`。

### 3.4 为什么 SysUserCriteria.username 用 EQ 而 UserCriteria 用 LIKE_RIGHT

`UserCriteria.username` 现状是 `LIKE_RIGHT`（前缀搜索，列表筛选用）。登录场景下若库里有 `admin` 和 `administrator`，`LIKE_RIGHT 'admin'` 匹配两条 → `selectOne` 报错（潜在 bug）。平台用户 `username` 全局唯一，登录应精确匹配 → `SysUserCriteria.username` 用 `EQ`，更安全。

---

## 4. 改动清单（完整代码 + 逐段解释）

### 4.1 SQL 迁移脚本（新建）

**文件**：`sql\migration-three-realm.sql`（停服窗口执行）

```sql
-- ============================================================
-- 三 realm 阶段 A-2：sys_user 拆表 + 数据迁移
-- ============================================================
-- 作用：把"平台用户"和"租户用户"物理分到两张表
--   sys_user → 改名 tenant_user（租户用户，带 tenant_id）
--   新建 sys_user（平台用户，无 tenant_id）
--   平台账号（tenant_id IS NULL 或 =0）迁到新 sys_user
--   建 c_user 占位（Phase 7 C 端用户）
-- 时机：停服窗口执行（SQL + Java 同步上线，中间态 auth 查不到 sys_user 会崩）
-- 不动：sys_role / sys_user_role / sys_role_menu / sys_menu（留 B 分池）
-- 前置：A-1 已执行（BaseEntity 已拆 tenantId）；migration-realm-foundation.sql 已执行（菜单 permission 已 tenant: 前缀、超管 code 已 super_admin）
-- ============================================================

USE kunlun;

-- ① 现有 sys_user 改名 tenant_user（保留全部数据 + tenant_id 列 + 索引）
RENAME TABLE sys_user TO tenant_user;

-- ② 新建平台用户表 sys_user（无 tenant_id 列，username 全局唯一）
CREATE TABLE sys_user (
    id              BIGINT       NOT NULL                 COMMENT '主键（雪花ID）',
    username        VARCHAR(50)  NOT NULL                 COMMENT '用户名（平台全局唯一）',
    password        VARCHAR(100) NOT NULL                 COMMENT '密码（BCrypt加密）',
    real_name       VARCHAR(50)  DEFAULT NULL             COMMENT '姓名',
    phone           VARCHAR(20)  DEFAULT NULL             COMMENT '手机号',
    email           VARCHAR(100) DEFAULT NULL             COMMENT '邮箱',
    status          TINYINT      DEFAULT 0                COMMENT '状态：0正常 1禁用',
    create_by       BIGINT       DEFAULT NULL             COMMENT '创建人ID',
    create_by_name  VARCHAR(50)  DEFAULT NULL             COMMENT '创建人姓名快照',
    create_time     DATETIME     DEFAULT NULL             COMMENT '创建时间',
    update_by       BIGINT       DEFAULT NULL             COMMENT '更新人ID',
    update_by_name  VARCHAR(50)  DEFAULT NULL             COMMENT '更新人姓名快照',
    update_time     DATETIME     DEFAULT NULL             COMMENT '更新时间',
    is_deleted      TINYINT      DEFAULT 0                COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username)                     -- 平台全局唯一（无 tenant_id）
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='平台用户表（无 tenant_id，跨租户）';

-- ③ 平台账号从 tenant_user 迁到新 sys_user
--    平台账号历史 tenant_id 有两种：NULL（建库时未填）和 0（SUPER_TENANT_ID 标记），都要迁
--    id 保留（admin 的 id 不变 → sys_user_role.user_id=adminId 关联不断）
INSERT INTO sys_user (id, username, password, real_name, phone, email, status,
                      create_by, create_by_name, create_time, update_by, update_by_name, update_time, is_deleted)
SELECT id, username, password, real_name, phone, email, status,
       create_by, create_by_name, create_time, update_by, update_by_name, update_time, is_deleted
FROM tenant_user
WHERE tenant_id IS NULL OR tenant_id = 0;

-- ④ 从 tenant_user 删除已迁走的平台账号（tenant_user 只剩租户用户）
DELETE FROM tenant_user WHERE tenant_id IS NULL OR tenant_id = 0;

-- ⑤（可选，建议）tenant_user.tenant_id 改 NOT NULL —— 租户用户必须有租户
--    执行前确认 tenant_user 已无 tenant_id IS NULL 的脏数据（④ 已清）
ALTER TABLE tenant_user MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '租户ID（NOT NULL）';

-- ⑥ 建 c_user 占位空表（Phase 7 C 端用户，每租户一份，租户内手机号唯一）
CREATE TABLE IF NOT EXISTS c_user (
    id          BIGINT       NOT NULL                 COMMENT '主键（雪花ID）',
    tenant_id   BIGINT       NOT NULL                 COMMENT '租户ID',
    phone       VARCHAR(20)  DEFAULT NULL             COMMENT '手机号',
    openid      VARCHAR(64)  DEFAULT NULL             COMMENT '微信 openid',
    unionid     VARCHAR(64)  DEFAULT NULL             COMMENT '微信 unionid',
    nickname    VARCHAR(50)  DEFAULT NULL             COMMENT '昵称',
    status      TINYINT      DEFAULT 0                COMMENT '状态：0正常 1禁用',
    create_time DATETIME     DEFAULT NULL,
    update_time DATETIME     DEFAULT NULL,
    is_deleted  TINYINT      DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_tenant_phone (tenant_id, phone)     -- 租户内手机号唯一，跨租户可重复
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='C端用户表（Phase 7 占位，本步不使用）';

-- ============================================================
-- 验证（执行后人工核对）
-- ============================================================
-- SELECT COUNT(*) FROM sys_user;          -- 平台用户数（应 = 原 tenant_id IS NULL/0 的记录数）
-- SELECT COUNT(*) FROM tenant_user;       -- 租户用户数（应 = 原 sys_user 总数 - 平台用户数）
-- SELECT username FROM sys_user;          -- 应看到 admin 等平台账号
-- SELECT id, username, tenant_id FROM tenant_user WHERE tenant_id IS NULL OR tenant_id = 0;  -- 应为空
```

**逐段解释**：
- ① `RENAME` 保留全部数据和索引，只是换表名。`tenant_user` 仍有 `tenant_id` 列 + `uk_tenant_username(tenant_id, username)`。
- ② 新 `sys_user` 无 `tenant_id` 列，唯一键 `uk_username(username)` 全局唯一。字段与旧 `sys_user` 业务字段一致（去 `tenant_id`）。
- ③ `INSERT...SELECT` 把平台账号迁过去，**`id` 保留** → `sys_user_role.user_id=adminId` 的关联不会断（seed-superadmin 建的关联仍有效）。`WHERE tenant_id IS NULL OR tenant_id=0` 覆盖两种历史数据。
- ④ 删源，`tenant_user` 只剩租户用户。
- ⑤ `tenant_user.tenant_id` 改 `NOT NULL`（租户用户必有租户；④ 已清空 null 记录，可安全改）。
- ⑥ `c_user` 占位，本步不用，Phase 7 C 端业务才填。

---

### 4.2 `User.java`（改 @TableName）

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\model\entity\User.java`

```java
// 改前
@TableName("sys_user")
public class User extends TenantEntity {     // A-1 已改 extends TenantEntity

// 改后
@TableName("tenant_user")
public class User extends TenantEntity {
```

**逐段解释**：`User` 类名暂不改（留 B 改 `TenantUser`），只改 `@TableName` 指向新表名 `tenant_user`。`extends TenantEntity`（A-1 已就位）→ 仍有 `tenantId` 字段映射 `tenant_user.tenant_id` 列。`UserMapper`/`UserService`/`UserConverter` 全部仍用 `User` 类型，自动跟进新表名，**不用改**。

---

### 4.3 新建 `SysUser.java`

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\model\entity\SysUser.java`

```java
package com.kunlun.auth.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.kunlun.common.mybatis.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 平台用户实体 — 平台运营方账号（跨租户，无 tenant_id）
 *
 * ⚠️ extends BaseEntity（A-1 拆分后已无 tenantId）→ 不映射 tenant_id 列
 *    sys_user 表无 tenant_id 列 → 必须用无 tenantId 的 BaseEntity，不能 extends TenantEntity
 *
 * ⚠️ 与 User（租户用户，tenant_user 表）的区别：
 *    SysUser：平台用户，无 tenant_id，username 全局唯一，realm=PLATFORM
 *    User：租户用户，有 tenant_id，username 租户内唯一，realm=TENANT
 *
 * 字段与 User 业务字段一致（username/password/realName/phone/email/status），仅无 tenantId
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_user")
public class SysUser extends BaseEntity {

    /** 用户名 — 平台全局唯一 */
    private String username;

    /** 密码 — BCrypt 加密（密文） */
    @JsonIgnore
    private String password;

    /** 姓名 */
    private String realName;

    /** 手机号 */
    private String phone;

    /** 邮箱 */
    private String email;

    /** 状态：0正常 1禁用 */
    private Integer status;
}
```

**逐段解释**：
- `extends BaseEntity`（非 `TenantEntity`）→ 无 `tenantId` 字段 → 映射无 `tenant_id` 列的 `sys_user` 表。**这是 A-1 拆分的意义所在**：没有 A-1 的 `BaseEntity` 去 tenantId，`SysUser extends BaseEntity` 会带上 tenantId 字段 → 表无此列 → 报错。
- 字段与 `User` 业务字段完全一致（去 tenantId），便于 A-2 的 Converter/路由复用映射逻辑。

---

### 4.4 新建 `SysUserMapper.java`

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\mapper\SysUserMapper.java`

```java
package com.kunlun.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kunlun.auth.model.entity.SysUser;
import org.apache.ibatis.annotations.Mapper;

/**
 * 平台用户 Mapper — 操作 sys_user 表（无 tenant_id，平台域）
 */
@Mapper
public interface SysUserMapper extends BaseMapper<SysUser> {
}
```

**逐段解释**：与 `UserMapper` 同构，`extends BaseMapper<SysUser>`。`UserDetailsServiceImpl` 和 `UserServiceImpl.getUserInfo` 平台分支注入它。

---

### 4.5 新建 `SysUserCriteria.java`

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\model\criteria\SysUserCriteria.java`

```java
package com.kunlun.auth.model.criteria;

import com.kunlun.auth.model.entity.SysUser;
import com.kunlun.common.mybatis.annotation.Query;
import com.kunlun.common.mybatis.criteria.BaseCriteria;
import com.kunlun.common.mybatis.enums.QueryType;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 平台用户查询条件 — 供 QueryBuilder.build() 单一入口用（规则6）
 *
 * ⚠️ username 用 EQ（精确匹配），不用 UserCriteria 的 LIKE_RIGHT：
 *    登录按完整 username 精确查；LIKE_RIGHT 在有 admin/administrator 同前缀时 selectOne 会报错
 *    平台 username 全局唯一，EQ 更安全
 */
@Data
@EqualsAndHashCode(callSuper = false)
public class SysUserCriteria extends BaseCriteria<SysUser> {

    /** 用户名精确匹配（登录用） */
    @Query(type = QueryType.EQ)
    private String username;
}
```

**逐段解释**：
- `extends BaseCriteria<SysUser>`，`@Query(EQ) username` → `QueryBuilder.build` 生成 `eq("username", ?)`，合规（规则6 不裸构造 wrapper）。
- 只放登录需要的 `username` 字段；平台用户列表查询/筛选是 B 的事（届时补 `status`/`realName` 等）。

---

### 4.6 新建 `SysUserConverter.java`

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\converter\SysUserConverter.java`

```java
package com.kunlun.auth.converter;

import com.kunlun.auth.model.entity.SysUser;
import com.kunlun.auth.model.vo.UserInfoVO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

/**
 * 平台用户对象映射
 *
 * ⚠️ 过渡形态：A-2 只需 toUserInfoVO（getUserInfo 平台分支用）。
 *    平台用户注册 DTO（SysUserRegisterDTO 等）在 B 建平台域 RBAC 时补，
 *    届时改 extends BaseConverter<SysUserRegisterDTO, SysUser>（规则7）。
 *    本步暂不 extends BaseConverter（无 DTO 可绑，强绑 D=E=SysUser 无意义）。
 */
@Mapper(unmappedTargetPolicy = ReportingPolicy.IGNORE, unmappedSourcePolicy = ReportingPolicy.IGNORE)
public interface SysUserConverter {

    SysUserConverter INSTANCE = Mappers.getMapper(SysUserConverter.class);

    /**
     * 平台用户信息 VO — roles/permissions 由 Service 补（与 UserConverter.toUserInfoVO 同构）
     */
    @Mapping(source = "id", target = "userId")
    @Mapping(source = "realName", target = "userName")
    UserInfoVO toUserInfoVO(SysUser user);
}
```

**逐段解释**：
- `toUserInfoVO(SysUser)` 映射与 `UserConverter.toUserInfoVO(User)` 完全同构（`id→userId`、`realName→userName`，`roles/permissions` Service 补）。
- 不 `extends BaseConverter` 是过渡（B 补平台域 DTO 后改）。规则7 允许 VO 转换由子类自由声明，本步只声明 `toUserInfoVO` 不违反规则7 的"对象映射用 MapStruct"精神。

---

### 4.7 `UserDetailsServiceImpl.java`（改造，完整）

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\service\UserDetailsServiceImpl.java`

改造后完整代码：

```java
package com.kunlun.auth.service;

import cn.hutool.core.collection.CollUtil;
import com.kunlun.auth.mapper.SysUserMapper;
import com.kunlun.auth.mapper.UserMapper;
import com.kunlun.auth.model.criteria.SysUserCriteria;
import com.kunlun.auth.model.criteria.UserCriteria;
import com.kunlun.auth.model.entity.Role;
import com.kunlun.auth.model.entity.SysUser;
import com.kunlun.auth.model.entity.User;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.common.security.context.LoginUser;
import com.kunlun.common.security.context.Realm;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Spring Security 用户加载 — 登录认证时由 AuthenticationManager 调用
 *
 * ⚠️ A-2 改造：按 realm 路由查两张身份表
 *   先查 sys_user（平台用户，username 全局唯一）→ 命中则 PLATFORM
 *   未命中 → 查 tenant_user（租户用户）→ 命中则 TENANT
 *   都未命中 → UsernameNotFoundException
 *
 * ⚠️ 平台用户 tenantId=null（sys_user 无 tenant_id 列）→ LoginUser.tenantId=null
 *   → TenantLineHandlerImpl 走 null 放行分支 → 平台用户可跨租户查数据（§1.3）
 *
 * ⚠️ 角色加载复用 RoleService（查 sys_role/sys_user_role，平台 admin 的 tenant_id=0 关联仍在）
 *   认证阶段无 SecurityContext → 租户拦截器放行 → 能查到 tenant_id=0 的平台角色
 *
 * ⚠️ 断环（hotfix01）：直连 Mapper 查询，不依赖 UserService（避免构造器循环依赖）
 */
@Service
@RequiredArgsConstructor
public class UserDetailsServiceImpl implements UserDetailsService {

    private final UserMapper userMapper;           // 租户用户（tenant_user）
    private final SysUserMapper sysUserMapper;     // 平台用户（sys_user，A-2 新增）
    private final RoleService roleService;
    private final MenuService menuService;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        // ① 先查平台 sys_user（username 全局唯一，EQ 精确匹配）
        SysUserCriteria sysCriteria = new SysUserCriteria();
        sysCriteria.setUsername(username);
        SysUser platformUser = sysUserMapper.selectOne(QueryBuilder.build(sysCriteria));
        if (platformUser != null) {
            return buildLoginUser(platformUser, Realm.PLATFORM, null);
        }

        // ② 平台未命中 → 查租户 tenant_user
        UserCriteria criteria = new UserCriteria();
        criteria.setUsername(username);
        User tenantUser = userMapper.selectOne(QueryBuilder.build(criteria));
        if (tenantUser == null) {
            throw new UsernameNotFoundException("用户不存在: " + username);
        }
        return buildLoginUser(tenantUser, Realm.TENANT, tenantUser.getTenantId());
    }

    /**
     * 构造 LoginUser — 平台/租户共用，仅 realm + tenantId + 字段来源不同
     *
     * @param userId      平台取 sysUser.getId()，租户取 user.getId()
     * @param realName    同上
     * @param password    同上（密文，供 BCryptPasswordEncoder 校验）
     * @param status      同上
     * @param realm       PLATFORM / TENANT
     * @param tenantId    平台传 null，租户传 user.getTenantId()
     */
    private LoginUser buildLoginUser(Long userId, String realName, String password,
                                     Integer status, Realm realm, Long tenantId) {
        LoginUser loginUser = new LoginUser();
        loginUser.setRealm(realm);
        loginUser.setUserId(userId);
        loginUser.setRealName(realName);
        loginUser.setTenantId(tenantId);
        loginUser.setPassword(password);
        loginUser.setStatus(status);
        // 角色 + 权限加载（复用 RoleService/MenuService，平台/租户逻辑一致）
        loadRolesAndPermissions(loginUser, userId);
        return loginUser;
    }

    /** 平台用户 → LoginUser（tenantId=null） */
    private LoginUser buildLoginUser(SysUser u, Realm realm, Long tenantId) {
        return buildLoginUser(u.getId(), u.getRealName(), u.getPassword(),
                u.getStatus(), realm, tenantId);
    }

    /** 租户用户 → LoginUser */
    private LoginUser buildLoginUser(User u, Realm realm, Long tenantId) {
        return buildLoginUser(u.getId(), u.getRealName(), u.getPassword(),
                u.getStatus(), realm, tenantId);
    }

    /**
     * 加载角色 → userType + permissions
     * 平台 admin 的角色（super_admin）+ 菜单权限仍查 sys_role/sys_user_role/sys_role_menu/sys_menu
     * （这些表 A-2 不拆，平台数据 tenant_id=0 还在；认证阶段拦截器放行能查到）
     */
    private void loadRolesAndPermissions(LoginUser loginUser, Long userId) {
        List<Role> roles = roleService.getUserRoles(userId);
        // userType = 主角色码（super_admin/tenant_admin，超管通配放行用）
        loginUser.setUserType(CollUtil.isNotEmpty(roles) ? roles.get(0).getRoleCode() : null);
        if (CollUtil.isNotEmpty(roles)) {
            List<Long> roleIds = roles.stream().map(Role::getId).toList();
            List<String> permissions = menuService.getPermissionCodesByRoleIds(roleIds);
            loginUser.setPermissions(permissions);
        }
    }
}
```

**逐段解释**：
- `loadUserByUsername` 先查 `sys_user`（平台），后查 `tenant_user`（租户）。两处都走 `QueryBuilder.build(criteria)`（规则6 合规）。
- 平台分支 `tenantId=null`（硬编码，语义"平台无租户"，非魔法值——null 是合法的"无租户"标识，符合 §1.3）。
- `buildLoginUser` 抽公共构造，平台/租户只差 `realm`/`tenantId`/字段来源。三个重载：核心 6 参版 + `SysUser` 版 + `User` 版。
- `loadRolesAndPermissions` 复用现状 `roleService.getUserRoles` + `menuService.getPermissionCodesByRoleIds`，平台/租户一致（admin 的平台角色关联仍在 sys_* 表 tenant_id=0）。
- 认证阶段无 `SecurityContext` → `TenantLineHandlerImpl.getTenantId()` 返回 null → `ignoreTable` 返回 true（放行）→ 查 sys_user/tenant_user 都不拼 `WHERE tenant_id` → 按 username 查 ✅（与地基阶段现状行为一致）。

> **注意**：删掉了原 import `MybatisConstant`/`Objects`/`ObjectUtil`（不再靠 `tenantId==0` 判 realm）。执行时按编译器提示清理未用 import。

---

### 4.8 `UserServiceImpl.java`（getUserInfo 加平台分支 + 注入 SysUserMapper）

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\service\impl\UserServiceImpl.java`

**改动 1**：注入 `SysUserMapper` + `SysUserConverter` 静态调用（Converter 是 INSTANCE 静态，不用注入）。

```java
// 类字段加（@RequiredArgsConstructor 自动注入）
private final SysUserMapper sysUserMapper;     // A-2 新增：平台用户查询
```

**改动 2**：`getUserInfo` 按 realm 路由。

```java
@Override
public UserInfoVO getUserInfo(Long userId) {
    Realm realm = SecurityUtils.getLoginUser().getRealm();

    // 平台用户 → 查 sys_user（SysUser），用 SysUserConverter
    if (realm == Realm.PLATFORM) {
        SysUser user = sysUserMapper.selectById(userId);
        BizAssert.notNull(user, AuthErrorCode.USER_NOT_FOUND);
        List<Role> roles = roleService.getUserRoles(userId);
        List<String> permissions = CollUtil.isNotEmpty(roles)
                ? menuService.getPermissionCodesByRoleIds(roles.stream().map(Role::getId).toList())
                : List.of();
        UserInfoVO vo = SysUserConverter.INSTANCE.toUserInfoVO(user);
        vo.setRoles(roles.stream().map(Role::getRoleCode).toList());
        vo.setPermissions(permissions);
        return vo;
    }

    // 租户用户 → 现状逻辑（查 tenant_user）
    User user = getById(userId);
    BizAssert.notNull(user, AuthErrorCode.USER_NOT_FOUND);

    List<Role> roles = roleService.getUserRoles(userId);
    List<String> permissions;
    if (CollUtil.isNotEmpty(roles)) {
        List<Long> roleIds = roles.stream().map(Role::getId).toList();
        permissions = menuService.getPermissionCodesByRoleIds(roleIds);
    } else {
        permissions = List.of();
    }

    UserInfoVO vo = UserConverter.INSTANCE.toUserInfoVO(user);
    vo.setRoles(roles.stream().map(Role::getRoleCode).toList());
    vo.setPermissions(permissions);
    return vo;
}
```

需新增 import：`SysUser`、`SysUserMapper`、`SysUserConverter`、`Realm`、`SecurityUtils`。

**逐段解释**：
- 从 `SecurityUtils.getLoginUser().getRealm()` 取当前用户域（token 已带 realm，地基阶段就位）。
- 平台分支 `sysUserMapper.selectById(userId)`（按主键查，同现状 `getById`，不涉规则6 条件查询）+ `SysUserConverter.INSTANCE.toUserInfoVO`（规则7 合规）。
- 角色权限加载两分支一致（复用 `roleService`/`menuService`）。
- 租户分支逻辑不变，只是从原方法体迁过来。

> **不改** `login`/`register`/`listUsers`/`updateUser`/`assignRoles`/`resetPassword`：
> - `login` 从 `LoginUser` 构造 `LoginVO`，不重查 User → 自动适配 ✅
> - `register` 存 `User`（@TableName 已改 tenant_user）→ 落 tenant_user（行为同现状，只是表名变；`/v1/auth/register` 在步骤22 后已被 `/v1/tenants/register` 取代，A-2 不动其行为）
> - `listUsers` 查 tenant_user → 租户用户列表（admin 通配能调，看所有租户用户；平台用户列表走 B 的 `/v1/platform/users/list`）
> - `updateUser`/`assignRoles`/`resetPassword` 对**租户 userId** 仍 work（`getById` 查 tenant_user 命中）；对**平台 userId** 会 `USER_NOT_FOUND`（平台用户管理走 B 的 `/v1/platform/users/**`，A-2 不涉及）

---

### 4.9 `MybatisConstant.java`（IGNORE 加 sys_user）

**文件**：`kunlun-common\kunlun-common-mybatis\src\main\java\com\kunlun\common\mybatis\constant\MybatisConstant.java`

```java
// 改前
public static final Set<String> IGNORE_TENANT_TABLES = Set.of("sys_tenant", "sys_plan", "sys_plan_module");

// 改后
public static final Set<String> IGNORE_TENANT_TABLES = Set.of(
        "sys_tenant", "sys_plan", "sys_plan_module",
        "sys_user"        // A-2：平台用户表（无 tenant_id 列），防租户用户查询时拼 WHERE tenant_id 报错
);
```

**逐段解释**：
- `sys_user` 现在是平台表（无 `tenant_id` 列）。若租户用户（`tenantId=N`）误查 `sys_user`，`TenantLineHandlerImpl` 会拼 `WHERE tenant_id=N` → 表无此列 → SQL 报错。加进 `IGNORE` → 不拼列 → 不报错。
- **数据隔离不靠这里**：租户用户不该查 `sys_user`，靠接口层 `@PreAuthorize('platform:*')` 控制（G 阶段补全双准入）。`IGNORE` 只是防 SQL 报错的防御。
- `tenant_user` **不加** IGNORE（租户域表，要正常拦截）。
- `sys_role`/`sys_user_role`/`sys_role_menu`/`sys_menu` **不加**（A-2 不拆，仍按 tenant_id 拦截；平台 admin 查它们靠 `tenantId=null` 放行）。

---

## 5. 验证（停服窗口执行顺序）

### 5.1 执行顺序（一次性上线，不可中间态运行）

```
1. 停服（auth + base + gateway 全停）
2. 执行 sql/migration-three-realm.sql（§4.1）
3. 按 §4.2-4.9 改 Java（User @TableName + 4 新建 + UserDetailsServiceImpl + UserServiceImpl + MybatisConstant）
4. mvn compile 全量
5. 启动 gateway(8010) + auth(8081) + base(8082)
6. 回归（§5.3）
```

> ⚠️ 步骤 2-3 必须在服务停的状态下完成。SQL 改名后若 auth 还在跑（旧代码查 sys_user），会立刻表不存在报错。

### 5.2 编译

```bash
mvn -f D:/my/Kunlun/backend/pom.xml compile -q
```

预期 `BUILD SUCCESS`。新增 4 个文件（SysUser/SysUserMapper/SysUserCriteria/SysUserConverter）+ 改 4 个文件，编译应通过。MapStruct 会生成 `SysUserConverterImpl`。

### 5.3 回归（表结构已变，全链路验证）

| 验证项 | 操作 | 预期 |
|--------|------|------|
| 平台 admin 登录 | `POST /auth/v1/auth/login` {admin/admin} | 200，token realm=platform，tenantId=null |
| admin 拿用户信息 | `GET /auth/v1/users/me`（带 token） | 200，返回 admin 信息 + roles=[super_admin] + permissions 全 |
| admin 访问租户管理 | `GET /base/v1/tenants/list` | 200（@perm 通配，tenantId=null 放行看全部） |
| 租户用户登录 | `POST /auth/v1/auth/login` {租户用户} | 200，token realm=tenant，tenantId=N |
| 租户用户信息 | `GET /auth/v1/users/me` | 200，tenantId=N |
| 租户用户 CRUD | `GET/POST/PUT/DELETE /auth/v1/users/**` | 200，查 tenant_user 命中 |
| 租户注册 | `POST /base/v1/tenants/register` | 200，建租户 + Feign 建 admin（落 tenant_user）+ 复制菜单 |
| 越权 | 租户用户访问 admin 才有的接口 | 403（@perm 拦） |

### 5.4 验证清单

```
✅ migration-three-realm.sql 执行：sys_user=平台账号数，tenant_user=租户用户数，tenant_user 无 tenant_id IS NULL/0
✅ mvn compile BUILD SUCCESS
✅ admin 登录 realm=platform，/v1/users/me 返回完整信息+权限（getUserInfo 平台分支生效）
✅ 租户用户登录 realm=tenant，CRUD 全链路 200
✅ 租户注册 + 跨服务初始化管理员正常（TenantInitServiceImpl 建 User 落 tenant_user）
✅ 越权访问 403
```

---

## 6. 风险

1. **停服窗口**：SQL + Java 必须同步上线，中间态不可用。建议低峰期执行，先在测试库跑通 §5 全流程再上生产。
2. **`UserServiceImpl.register` 落 tenant_user（tenant_id=null）**：`/v1/auth/register` 存的 user 无 tenantId（permitAll 无 SecurityContext）→ `tenant_user.tenant_id=null`。若 §4.1 ⑤ 把 `tenant_user.tenant_id` 改了 `NOT NULL`，register 会插入失败。**建议**：`/v1/auth/register` 在步骤22 后已被 `/v1/tenants/register` 取代，A-2 后可废弃或改为内部接口；若保留，要么不执行 ⑤（tenant_id 保留可空），要么 register 里显式 `setTenantId`（但无登录态取不到）。文档默认执行 ⑤，执行时确认 `/v1/auth/register` 是否还在用。
3. **平台用户 CRUD 失效**：`updateUser`/`assignRoles`/`resetPassword` 对平台 userId 会 `USER_NOT_FOUND`（查 tenant_user 找不到）。平台用户管理走 B 的 `/v1/platform/users/**`。A-2 过渡期 admin 不通过 `/v1/users/{id}/update` 改自己。
4. **`tenant_user.tenant_id` 改 NOT NULL 的连带**：若有历史脏数据（非平台账号但 tenant_id=null），⑤ 会失败。执行前 `SELECT * FROM tenant_user WHERE tenant_id IS NULL` 核对，确认都是平台账号（已在 ③ 迁走、④ 删除）再执行 ⑤。
5. **`c_user` 占位表无代码引用**：建表后无 Entity/Mapper（Phase 7 才用）。`Realm.USER` 枚举已就位但无登录入口（D 只做 platform/tenant 分流，C 端登录留 Phase 7）。
6. **多租户登录仍简化**：A-2 单入口 `/v1/auth/login`，租户用户按 username 查 tenant_user（`UserCriteria.username` 是 `LIKE_RIGHT`，跨租户重名时 selectOne 报错——地基阶段现状限制，A-2 未修；D 阶段用 `tenantCode` + 独立入口解决）。

---

## 7. 下一步预告：B 平台域 RBAC

A-2 后平台 admin 物理落 `sys_user`、登录可用，但：
- `sys_role`/`sys_user_role`/`sys_role_menu` 仍是单池（平台角色 `super_admin` 和租户角色混在 sys_role，靠 `tenant_id=0` 区分）
- 平台用户管理（列表/新增/改/删/分配角色）无接口（`/v1/users/**` 对平台 userId 失效）
- 无 `/v1/platform/**` Controller

**B 阶段**做：
- 拆 `sys_role`→`tenant_role` + 新建 `sys_role`（无 tenant_id）；`sys_user_role`→`tenant_user_role` + 新建 `sys_user_role`；`sys_role_menu`→`tenant_role_menu` + 新建 `sys_role_menu`（平台角色-菜单关联）
- 平台域 Entity：`SysRole`/`SysPermission`/`SysUserRole`/`SysRoleMenu` + Mapper（`extends BaseEntity` 无 tenantId）
- 平台域 Service：`SysRoleService`/`SysUserService` 等（抽 `AbstractRbacService` 泛型基类，把 A-2 里 `UserDetailsServiceImpl`/`getUserInfo` 直查 Mapper 的平台逻辑收拢成正式 Service）
- 平台域 Controller：`/v1/platform/users|roles|menus/**`（权限码 `platform:*`）
- 权限码常量类 `BasePermission`/`AuthPermission`
- 租户域 Entity 改名 `User`→`TenantUser`/`Role`→`TenantRole`（A-2 只改了 @TableName，B 改类名 + 全链路引用）
- `UserConverter`→`TenantUserConverter` + 正式 `SysUserConverter`（补 DTO + extends BaseConverter）

> B 之后：D 登录分流（独立 `/v1/auth/platform/login` + `tenantCode` 多租户登录 + `AuthenticationProvider`）→ G 双准入 + realm 错误码 + `AccessDeniedException` handler → H 端到端验证。

---

## 8. 执行批准

本文件为**开发步骤文档**（规则1）。**用户批准后**方可按 §4 执行 SQL 迁移 + 改/建 8 个 Java 文件，按 §5 停服窗口验证。未批准前不改任何代码/SQL。
