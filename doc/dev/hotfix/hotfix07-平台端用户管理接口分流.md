# hotfix07 — 平台端用户管理走租户接口修复（落地 B §9.2 用户域平台侧 + 前端分流）

> 📌 **文档性质**：可执行开发步骤文档（规则1「文档先行」）。**用户批准后才能改代码**。
>
> **所属**：三 realm 后续落地 B 阶段用户域补全。B 文档 `三realm权限体系-B-平台域RBAC与分池.md` §9.2 把 `PlatformUserController` 列为"同构复制"未展开，实际落地时只做了角色域（`PlatformRoleController`），用户域平台侧漏做 → 平台管理员端用户管理页错走租户接口 `/v1/users/list`（查 `tenant_user`），看不到 admin（admin 在 `sys_user`）。
>
> **前置**：A-2 拆表（`sys_user`/`tenant_user` 两套实体就位）、B 角色域（`SysRoleService`/`PlatformRoleController` 就位）、D 登录分流、G 双准入（`@perm.hasAny`）均已落地。
>
> **规模**：小步补全（不动表结构、不动 SQL、不改名）。后端 4 文件新建 + 2 文件扩展 + 1 文件改 1 行；前端 2 文件改。

---

## 0. 定位与根因

### 0.1 Bug 现象

平台管理员（`admin`）登录平台端 → 用户管理页 → 列表空，SQL 打印：

```sql
==> Preparing: SELECT COUNT(*) AS total FROM tenant_user WHERE is_deleted = 0
==> Parameters:
<== Total: 1   (total=0)
```

平台管理员看不到自己（`admin`），但 `admin` 确实存在。

### 0.2 根因（历史根源）

| 阶段 | 发生了什么 | 后果 |
|------|-----------|------|
| RBAC 补全（06-24） | 建 `UserController` 6 接口 + 前端 `fetchGetUserList`→`/auth/v1/users/list`（写死、不分流） | 当时单池 `sys_user`，`/v1/users/list` 查 `sys_user`，admin 在里面 → **无 bug** |
| 三 realm A-2 拆表 | `sys_user` 改名 `tenant_user`（租户职责）+ 新建 `sys_user`（平台，无 tenant_id）；`User`→`TenantUser`，`UserController` 跟着改用 `TenantUserService`（查 `tenant_user`） | `/v1/users/list` 从查 `sys_user` 变成查 `tenant_user`；`UserController` 被**被动跟着改名归到租户域**，但平台域没补对应 Controller |
| 三 realm B | §9.1 给 `PlatformRoleController` **完整代码** → 落地；§9.2 对 `PlatformUserController` 只写"同构说明" → **没落地** | 角色域完整两套（平台/租户各走各）；**用户域平台侧缺失** |

→ 平台端用户管理页继续调 `/v1/users/list`（租户域，查 `tenant_user`），但 admin 已迁到新 `sys_user` → 看不到。**不是某行代码写错，是 B §9.2 未落地 + 前端 `fetchGetUserList` 没分流。**

### 0.3 为什么角色管理没这问题

角色域 B 阶段做了完整两套：`PlatformRoleController`（`/v1/platform/roles`，查 `sys_role`）+ `RoleController`（`/v1/roles`，查 `tenant_role`），前端 `roleBase()` 按 realm 选 url（`system-manage.ts:83`）。本 hotfix 照此模式给用户域补齐。

### 0.4 设计依据

`三realm权限体系-设计.md` §2.4 三层策略：
- Entity/Mapper **分**（`sys_user`/`tenant_user` 物理隔离，A-2 已做）
- Service 逻辑 **公用**（抽 `AbstractRbacService`，设计文档说"两域跑通后再抽"，**本 hotfix 不抽**，先同构复制 `SysUserService`）
- Controller **分流**（`/v1/platform/users` + `/v1/users` 两套，本 hotfix 落地用户域平台侧）

---

## 1. 前置条件

- ✅ A-2：`SysUser` entity（`@TableName("sys_user")`，extends `BaseEntity` 无 tenantId）、`SysUserMapper`、`SysUserCriteria`（仅 username EQ）、`SysUserConverter`（仅 `toUserInfoVO`）就位
- ✅ B 角色域：`SysRole`/`SysUserRole`/`SysRoleMenu` entity + Mapper + `SysRoleService`/`SysRoleServiceImpl`（含 `getUserRoles`/`getPermissionCodesByRoleIds`）+ `PlatformRoleController` 就位
- ✅ D：`UserDetailsServiceImpl.loadPlatform` 从 `sys_user` 查 admin
- ✅ G：`PermissionChecker.has/hasAny`，平台超管（`realm=PLATFORM` + `userType=super_admin`）通配放行
- ✅ `MybatisConstant.IGNORE_TENANT_TABLES` 含 `sys_user`/`sys_role`/`sys_user_role`/`sys_role_menu`
- ✅ 前端 `useUserStore().realm` 存登录域（`PLATFORM`/`TENANT`），`roleBase()` 已有分流范式

---

## 2. 改动总览

| 类别 | 文件 | 动作 |
|------|------|------|
| 后端扩展 | `SysUserCriteria.java` | 加列表搜索字段（`username` LIKE_RIGHT + `usernameExact` EQ + `realName`/`phone`/`status` + `@QueryOrder`） |
| 后端扩展 | `SysUserConverter.java` | 改 `extends BaseConverter<RegisterDTO, SysUser>` + 加 `partialUpdate(UserUpdateDTO, SysUser)` |
| 后端新建 | `SysUserService.java` | 接口（`listUsers`/`createUser`/`updateUser`/`getRoleIds`/`assignRoles`/`resetPassword`，extends `BaseService<SysUser>`） |
| 后端新建 | `SysUserServiceImpl.java` | 实现（extends `BaseServiceImpl<SysUserMapper, SysUser>`，同构 `TenantUserServiceImpl` 改平台表） |
| 后端新建 | `PlatformUserController.java` | 8 接口 `/v1/platform/users/**`，权限码 `platform:user:*` |
| 后端改 1 行 | `UserDetailsServiceImpl.java` | `loadPlatform` 的 `c.setUsername` → `c.setUsernameExact`（配合 criteria 的 username 改 LIKE_RIGHT） |
| 前端改 | `system-manage.ts` | 加 `userBase()` + 7 个用户 fetch 函数按 realm 分流 |
| 前端改 | `user-role-dialog.vue` | `fetchGetTenantRoleList` → `fetchGetRoleList`（按 realm 分流取对应域角色） |
| 不动 | `UserController.java` | 继续承担租户域用户管理（`/v1/users/**`，查 `tenant_user`），本次不改名、不加 create |
| 不动 | `sys_menu_template.sql` / 前端 `v-auth` | `platform:user:*` 码现阶段仅作后端接口标识（平台超管通配放行，不依赖码值）；菜单项 + 前端 `v-auth` 分裂留 G 阶段（与角色管理现状一致） |

> ⚠️ `UserController` 不改名 `TenantUserController`（B §7 规划的改名是停服大窗口动作，本次小步补全不做）。它继续查 `tenant_user` 作为租户域用户 Controller，与新建的 `PlatformUserController`（查 `sys_user`）形成两套，前端靠 `userBase()` 分流。

---

## 3. 为什么这么做（设计原因）

### 3.1 为什么照角色管理的两套 Controller 模式（不做同接口多态路由）

设计文档 §2.4 明确 Controller 层**分流**（平台 `/v1/platform/users` + 租户 `/v1/users`），角色管理已按此落地且联调通过。用户域照同一模式补齐 → 全项目双域资源管理一致，前端 `userBase()` 照 `roleBase()` 复制。同接口多态路由虽更优雅，但偏离已批准的设计文档、与角色管理不一致，本 hotfix 不采纳（详见与用户的设计确认）。

### 3.2 为什么 SysUserConverter 改 extends BaseConverter<RegisterDTO, SysUser>

`BaseServiceImpl` 是抽象类、`getConverter()` 是抽象方法返回 `BaseConverter<?, Entity>`。`SysUserServiceImpl` 必须 override `getConverter()` 返回 `SysUserConverter.INSTANCE` → `SysUserConverter` 必须是 `BaseConverter` 子类，否则类型不匹配。`RegisterDTO` 字段（username/password/realName/phone/email）与平台用户创建入参完全一致 → 复用 `RegisterDTO` 作为泛型 D，不新建 `SysUserCreateDTO`（务实，与 `TenantUserConverter extends BaseConverter<RegisterDTO, TenantUser>` 对称）。

### 3.3 为什么 SysUserCriteria 的 username 改 LIKE_RIGHT + 加 usernameExact EQ

`SysUserCriteria.username` 现状是 EQ（登录精确查用）。但列表搜索前端传 `username`（如 "ad"）要走前缀模糊（LIKE_RIGHT）才能匹配 "admin"。若 username 保持 EQ，列表搜 "ad" 精确匹配找不到。照 `TenantUserCriteria` 的双字段方案：`username`=LIKE_RIGHT（列表搜索）+ `usernameExact`=EQ（登录精确）。`loadPlatform` 改用 `setUsernameExact` 保持登录精确查。两个职责分离，互不干扰。

### 3.4 为什么 platform:user:* 码不加进菜单模板、前端 v-auth 不改

平台超管走 `@perm` 通配放行（`realm=PLATFORM` + `userType=super_admin` → `has()` 直接 true，不查 permissions 码值）。所以后端 `PlatformUserController` 挂 `@perm.has('platform:user:list')` 等码，平台超管照样通配进。前端 `v-auth='tenant:user:add'` 等，平台超管 `permissions` 含 `tenant:user:*`（来自 `sys_menu` 模板，地基阶段未分裂前缀）→ 按钮显示。前后端码值不一致但都通过（前端靠 permissions 命中 tenant 码、后端靠通配），**与角色管理现状完全一致**（角色管理前端 `v-auth='tenant:role:*'`、后端 `PlatformRoleController` 挂 `platform:role:*`）。菜单项 + 前端 `v-auth` 统一改 `platform:*` 留 G 阶段权限码前缀分裂，本次不扩大范围。

### 3.5 为什么不给 UserController 加 create、租户端继续走 /auth/v1/auth/register

租户端"新增用户"现状走 `/auth/v1/auth/register`（`AuthController.register` → `TenantUserService.register`，建 `tenant_user`），能跑（本次不修 register 的 tenantId 注入既有问题，留后）。本次聚焦平台端 bug，平台端 create 走新 `POST /v1/platform/users`（建 `sys_user`），前端 `fetchCreateUser` 按 realm 分流：平台→`/v1/platform/users`，租户→`/auth/v1/auth/register`。最小改动、不引入新问题。

---

## 4. 后端：SysUserCriteria 扩展

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\model\criteria\SysUserCriteria.java`

```java
package com.kunlun.auth.model.criteria;

import com.kunlun.auth.model.entity.SysUser;
import com.kunlun.common.mybatis.annotation.Query;
import com.kunlun.common.mybatis.annotation.QueryOrder;
import com.kunlun.common.mybatis.criteria.BaseCriteria;
import com.kunlun.common.mybatis.enums.QueryType;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 平台用户查询条件 — hotfix07 扩展：从仅登录精确查 username，补齐列表搜索字段
 *
 * ⚠️ 照 TenantUserCriteria 双字段方案：
 *   username      = LIKE_RIGHT（列表前缀搜索，前端 ?username=ad 匹配 admin）
 *   usernameExact = EQ（登录精确查，平台全局唯一，selectOne 不报错）
 *   两个职责分离，互不干扰（loadPlatform 用 usernameExact，列表用 username）
 *
 * ⚠️ 不放 tenantId（sys_user 无 tenant_id 列，平台域不隔离）
 */
@Data
@EqualsAndHashCode(callSuper = false)
@QueryOrder(column = "create_time", desc = true)
public class SysUserCriteria extends BaseCriteria<SysUser> {

    /** 用户名前缀搜索（列表搜索用） */
    @Query(type = QueryType.LIKE_RIGHT)
    private String username;

    /** 用户名精确匹配（登录用，内部字段，前端列表不传） */
    @Query(type = QueryType.EQ, column = "username")
    private String usernameExact;

    /** 姓名模糊搜索 */
    @Query(type = QueryType.LIKE)
    private String realName;

    /** 手机号精确匹配 */
    @Query(type = QueryType.EQ)
    private String phone;

    /** 状态精确匹配 */
    @Query(type = QueryType.EQ)
    private Integer status;
}
```

**逐段解释**：
- `username` 由 EQ 改 LIKE_RIGHT —— 列表搜索前缀匹配；`usernameExact` 新增 EQ（column 显式指 `username` 列）—— 登录精确查。
- `realName` LIKE / `phone` EQ / `status` EQ —— 与 `TenantUserCriteria` 列表搜索字段对齐（前端 `UserSearchParams` = `{username, realName, phone, email, status, pageNum, pageSize}`，email 暂不加搜索条件，前端传了也不报错，Spring 绑定忽略未知字段）。
- `@QueryOrder(column = "create_time", desc = true)` —— 列表默认按创建时间倒序（与 `TenantUserCriteria` 一致）。
- 不放 `tenantId` —— `sys_user` 无此列，平台域不隔离。

---

## 5. 后端：SysUserConverter 扩展

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\converter\SysUserConverter.java`

```java
package com.kunlun.auth.converter;

import com.kunlun.auth.model.dto.RegisterDTO;
import com.kunlun.auth.model.dto.UserUpdateDTO;
import com.kunlun.auth.model.entity.SysUser;
import com.kunlun.auth.model.vo.UserInfoVO;
import com.kunlun.common.mybatis.converter.BaseConverter;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

/**
 * 平台用户对象映射 — hotfix07 扩展：从仅 toUserInfoVO，补齐创建/更新映射
 *
 * ⚠️ 改 extends BaseConverter<RegisterDTO, SysUser>：
 *   → toEntity(RegisterDTO)/toDto/集合/partialUpdate(SysUser,SysUser)/clone 已继承
 *   → SysUserServiceImpl.getConverter() 可返回 INSTANCE（类型匹配 BaseConverter<?, SysUser>）
 *   → RegisterDTO 字段与平台用户创建入参一致，复用不新建 SysUserCreateDTO（与 TenantUserConverter 绑 RegisterDTO 对称）
 *
 * ⚠️ 密码加密不在 Converter 处理 → Service 调完 toEntity 再覆盖 password（规则7）
 */
@Mapper(unmappedTargetPolicy = ReportingPolicy.IGNORE, unmappedSourcePolicy = ReportingPolicy.IGNORE)
public interface SysUserConverter extends BaseConverter<RegisterDTO, SysUser> {

    SysUserConverter INSTANCE = Mappers.getMapper(SysUserConverter.class);

    /**
     * 平台用户信息 VO — roles/permissions 由 Service 补
     * @Mapping(source = "id", target = "userId")      → SysUser.id → UserInfoVO.userId
     * @Mapping(source = "realName", target = "userName") → SysUser.realName → UserInfoVO.userName
     */
    @Mapping(source = "id", target = "userId")
    @Mapping(source = "realName", target = "userName")
    UserInfoVO toUserInfoVO(SysUser user);

    /**
     * 更新入参 → SysUser（非空字段覆盖，密码/审计字段 IGNORE）
     * UserUpdateDTO 字段为 null 的不覆盖 → 支持部分更新
     */
    void partialUpdate(UserUpdateDTO dto, @MappingTarget SysUser user);
}
```

**逐段解释**：
- `extends BaseConverter<RegisterDTO, SysUser>` —— 继承 `toEntity(RegisterDTO)→SysUser`（创建用）、`partialUpdate(SysUser, SysUser)`（Entity→Entity）、`clone` 等。`SysUserServiceImpl.getConverter()` 返回 `INSTANCE` 类型即 `BaseConverter<RegisterDTO, SysUser>` = `BaseConverter<?, SysUser>`，匹配。
- `toUserInfoVO` 保留（`getUserInfo` 平台分支用，A-2 已有）。
- `partialUpdate(UserUpdateDTO, @MappingTarget SysUser)` 新增 —— DTO→Entity 部分更新（基类的 `partialUpdate` 是 E→E，DTO→Entity 要子类自加，规则7）。`@MappingTarget` 表示 user 是被原地修改的已有 Entity。
- `toEntity(RegisterDTO)` 继承自基类 —— 同名字段（username/password/realName/phone/email）自动拷贝；password 是明文，Service 调完再 `encode` 覆盖。

---

## 6. 后端：SysUserService 接口（新建）

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\service\SysUserService.java`

```java
package com.kunlun.auth.service;

import com.kunlun.auth.model.criteria.SysUserCriteria;
import com.kunlun.auth.model.dto.RegisterDTO;
import com.kunlun.auth.model.dto.UserUpdateDTO;
import com.kunlun.auth.model.entity.SysUser;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.mybatis.service.BaseService;

import java.util.List;

/**
 * 平台用户服务 — 操作 sys_user / sys_user_role 平台表
 *
 * ⚠️ 同构 TenantUserService 的「用户管理」部分（list/create/update/assignRoles/resetPassword/getRoleIds）；
 *   不含 login/register（认证留 TenantUserService，平台登录走 UserDetailsServiceImpl.loadPlatform）。
 *   get(id)/delete(id) 用 BaseService 继承的 getById/removeById，Controller 直接调。
 *
 * ⚠️ 设计文档 §2.4：先复制两套，跑通后抽 AbstractRbacService（本 hotfix 不抽，同构复制）
 */
public interface SysUserService extends BaseService<SysUser> {

    /** 平台用户列表查询 — Criteria + 分页 */
    PageResult<SysUser> listUsers(SysUserCriteria criteria, int pageNum, int pageSize);

    /** 创建平台用户 — 返回新用户ID（username 全局唯一） */
    Long createUser(RegisterDTO dto);

    /** 更新平台用户（不含密码） */
    void updateUser(Long id, UserUpdateDTO dto);

    /** 获取平台用户已分配的角色ID列表（查 sys_user_role → sys_role.id） */
    List<Long> getRoleIds(Long userId);

    /** 给平台用户分配角色（全量覆盖，操作 sys_user_role） */
    void assignRoles(Long userId, List<Long> roleIds);

    /** 重置平台用户密码 */
    void resetPassword(Long userId, String newPassword);
}
```

**逐段解释**：
- `extends BaseService<SysUser>` —— 继承 `getById`/`removeById`/`page`/`save`/`updateById` 等 CRUD（Controller 的 get/delete 直接调）。
- 6 个业务方法与 `TenantUserService` 用户管理部分同构，仅操作平台表。
- 不含 `login`/`register`/`getUserInfo` —— 平台登录认证由 `UserDetailsServiceImpl.loadPlatform` 负责，`getUserInfo` 已在 `TenantUserServiceImpl` 按 realm 分流处理（A-2 平台分支）。

---

## 7. 后端：SysUserServiceImpl（新建）

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\service\impl\SysUserServiceImpl.java`

```java
package com.kunlun.auth.service.impl;

import cn.hutool.core.collection.CollUtil;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.kunlun.auth.converter.SysUserConverter;
import com.kunlun.auth.enums.AuthErrorCode;
import com.kunlun.auth.mapper.SysUserMapper;
import com.kunlun.auth.mapper.SysUserRoleMapper;
import com.kunlun.auth.model.criteria.SysUserCriteria;
import com.kunlun.auth.model.criteria.SysUserRoleCriteria;
import com.kunlun.auth.model.dto.RegisterDTO;
import com.kunlun.auth.model.dto.UserUpdateDTO;
import com.kunlun.auth.model.entity.SysRole;
import com.kunlun.auth.model.entity.SysUser;
import com.kunlun.auth.model.entity.SysUserRole;
import com.kunlun.auth.service.SysRoleService;
import com.kunlun.auth.service.SysUserService;
import com.kunlun.common.core.exception.BizAssert;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.mybatis.converter.BaseConverter;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 平台用户服务实现 — 操作 sys_user / sys_user_role 平台表
 *
 * ⚠️ 同构 TenantUserServiceImpl 的用户管理方法，改：
 *   - Mapper/Entity 指向平台表（SysUserMapper/SysUser/SysUserRoleMapper/SysUserRole）
 *   - 角色相关复用 SysRoleService（getUserRoles 取角色ID，操作 sys_role/sys_user_role）
 *   - 无 tenantId（sys_user 无此列，不 set）
 *
 * ⚠️ assignRoles 直连 SysUserRoleMapper（先删后建，照 SysRoleServiceImpl.assignMenus 循环 insert 风格，
 *   不建 SysUserRoleService，B 简化）
 */
@Service
@RequiredArgsConstructor
public class SysUserServiceImpl extends BaseServiceImpl<SysUserMapper, SysUser> implements SysUserService {

    private final SysUserRoleMapper sysUserRoleMapper;
    private final SysRoleService sysRoleService;
    private final PasswordEncoder passwordEncoder;

    @Override
    public BaseConverter<?, SysUser> getConverter() {
        return SysUserConverter.INSTANCE;
    }

    @Override
    public PageResult<SysUser> listUsers(SysUserCriteria criteria, int pageNum, int pageSize) {
        IPage<SysUser> page = new Page<>(pageNum, pageSize);
        IPage<SysUser> result = page(page, QueryBuilder.build(criteria));
        return PageResult.of(result.getRecords(), result.getTotal(), pageNum, pageSize);
    }

    @Override
    public Long createUser(RegisterDTO dto) {
        // 检查用户名唯一性 → usernameExact 精确查（平台全局唯一）
        SysUserCriteria c = new SysUserCriteria();
        c.setUsernameExact(dto.getUsername());
        SysUser existing = getOne(QueryBuilder.build(c));
        BizAssert.isNull(existing, AuthErrorCode.USERNAME_EXISTS);

        // Converter 同名字段拷贝，password 加密 + status 默认值由 Service 补（规则7）
        SysUser user = SysUserConverter.INSTANCE.toEntity(dto);
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setStatus(0);

        save(user);
        return user.getId();
    }

    @Override
    public void updateUser(Long id, UserUpdateDTO dto) {
        SysUser user = getById(id);
        BizAssert.notNull(user, AuthErrorCode.USER_NOT_FOUND);

        // Converter 非空字段覆盖（规则7）→ status/phone/email/realName 非 null 才覆盖
        SysUserConverter.INSTANCE.partialUpdate(dto, user);
        updateById(user);
    }

    @Override
    public List<Long> getRoleIds(Long userId) {
        // 复用 SysRoleService.getUserRoles（查 sys_user_role → sys_role）→ 取 roleId
        return sysRoleService.getUserRoles(userId).stream()
                .map(SysRole::getId)
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignRoles(Long userId, List<Long> roleIds) {
        BizAssert.notNull(getById(userId), AuthErrorCode.USER_NOT_FOUND);

        // 全量覆盖：先删该用户的所有旧角色关联（sys_user_role），再按 roleIds 批量建新关联
        SysUserRoleCriteria delCriteria = new SysUserRoleCriteria();
        delCriteria.setUserId(userId);
        sysUserRoleMapper.delete(QueryBuilder.build(delCriteria));

        if (CollUtil.isNotEmpty(roleIds)) {
            roleIds.forEach(roleId -> {
                SysUserRole ur = new SysUserRole();
                ur.setUserId(userId);
                ur.setRoleId(roleId);
                sysUserRoleMapper.insert(ur);
            });
        }
    }

    @Override
    public void resetPassword(Long userId, String newPassword) {
        SysUser user = getById(userId);
        BizAssert.notNull(user, AuthErrorCode.USER_NOT_FOUND);
        user.setPassword(passwordEncoder.encode(newPassword));
        updateById(user);
    }
}
```

**逐段解释**：
- `extends BaseServiceImpl<SysUserMapper, SysUser>` —— 自带 `page`/`getById`/`save`/`updateById`/`removeById`/`getOne`。
- `getConverter()` —— 返回 `SysUserConverter.INSTANCE`（`SysUserConverter` 已 `extends BaseConverter`，类型匹配；`BaseServiceImpl.updateById(id, patch)` 基类范式要用 converter，故必须 override）。
- `listUsers` —— `page(new Page, QueryBuilder.build(criteria))` 走规则6 单一入口，返回 `PageResult<SysUser>`（Entity 直接出，照 `RoleController` 返回 `SysRole` 的范式，不新建 VO）。
- `createUser` —— `usernameExact` 精确查重 → `BizAssert.isNull`（规则3/4，枚举不传裸字符串）→ `Converter.toEntity` 同名拷贝 → `passwordEncoder.encode` 加密覆盖（规则7，Converter 不加密）→ `status=0` 默认值 Service 补 → `save`。`sys_user` 无 tenantId 列，不 set。
- `updateUser` —— `getById` → `BizAssert.notNull` → `Converter.partialUpdate(dto, user)` 非空字段覆盖 → `updateById`。
- `getRoleIds` —— 复用 `sysRoleService.getUserRoles(userId)`（查 `sys_user_role`+`sys_role`）取 `SysRole.getId`，不重复造轮子。
- `assignRoles` —— `@Transactional`（先删后建要原子）；`SysUserRoleCriteria.setUserId` + `QueryBuilder.build` 删旧（规则6）；`CollUtil.isNotEmpty`（规则4 Hutool 判空）判非空再循环 `insert` 建 new（照 `SysRoleServiceImpl.assignMenus` 风格，关联表数据量小，循环 insert 可接受）。
- `resetPassword` —— `getById` → `BizAssert.notNull` → `encode` → `updateById`。

---

## 8. 后端：PlatformUserController（新建）

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\controller\v1\PlatformUserController.java`

```java
package com.kunlun.auth.controller.v1;

import com.kunlun.auth.model.criteria.SysUserCriteria;
import com.kunlun.auth.model.dto.AssignRolesDTO;
import com.kunlun.auth.model.dto.RegisterDTO;
import com.kunlun.auth.model.dto.ResetPasswordDTO;
import com.kunlun.auth.model.dto.UserUpdateDTO;
import com.kunlun.auth.model.entity.SysUser;
import com.kunlun.auth.service.SysUserService;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.core.response.Result;
import com.kunlun.common.mybatis.constant.MybatisConstant;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 平台用户管理 — /v1/platform/users/**，权限码 platform:user:*
 *
 * ⚠️ 规则8：方法写全路径（含 /v1/platform 前缀），类上不抽 @RequestMapping
 * ⚠️ 同构 UserController（租户域 /v1/users），改路径前缀 + 权限码前缀 + Service（SysUserService 查 sys_user）
 * ⚠️ 平台超管走 @perm 通配放行（不依赖 platform:user:* 码值）；非超管平台用户未来按码命中（G 阶段补菜单项）
 */
@Tag(name = "平台用户管理", description = "平台用户 CRUD / 分配角色 / 重置密码")
@RestController
@RequiredArgsConstructor
public class PlatformUserController {

    private final SysUserService sysUserService;

    @Operation(summary = "平台用户列表查询")
    @PreAuthorize("@perm.has('platform:user:list')")
    @GetMapping("/v1/platform/users/list")
    public Result<PageResult<SysUser>> listUsers(SysUserCriteria criteria,
                                                 @RequestParam(defaultValue = MybatisConstant.DEFAULT_PAGE_NUM + "") int pageNum,
                                                 @RequestParam(defaultValue = MybatisConstant.DEFAULT_PAGE_SIZE + "") int pageSize) {
        return Result.success(sysUserService.listUsers(criteria, pageNum, pageSize));
    }

    @Operation(summary = "平台用户详情")
    @PreAuthorize("@perm.has('platform:user:read')")
    @GetMapping("/v1/platform/users/{id}")
    public Result<SysUser> getUser(@PathVariable Long id) {
        return Result.success(sysUserService.getById(id));
    }

    @Operation(summary = "创建平台用户")
    @PreAuthorize("@perm.has('platform:user:add')")
    @PostMapping("/v1/platform/users")
    public Result<Long> createUser(@Valid @RequestBody RegisterDTO dto) {
        return Result.success(sysUserService.createUser(dto));
    }

    @Operation(summary = "更新平台用户")
    @PreAuthorize("@perm.has('platform:user:edit')")
    @PostMapping("/v1/platform/users/{id}/update")
    public Result<Void> updateUser(@PathVariable Long id, @Valid @RequestBody UserUpdateDTO dto) {
        sysUserService.updateUser(id, dto);
        return Result.success();
    }

    @Operation(summary = "删除平台用户")
    @PreAuthorize("@perm.has('platform:user:del')")
    @PostMapping("/v1/platform/users/{id}/delete")
    public Result<Void> deleteUser(@PathVariable Long id) {
        sysUserService.removeById(id);
        return Result.success();
    }

    @Operation(summary = "查询平台用户已分配的角色ID列表")
    @PreAuthorize("@perm.has('platform:user:read')")
    @GetMapping("/v1/platform/users/{id}/roles")
    public Result<List<Long>> getUserRoleIds(@PathVariable Long id) {
        return Result.success(sysUserService.getRoleIds(id));
    }

    @Operation(summary = "给平台用户分配角色（批量、全量覆盖）")
    @PreAuthorize("@perm.has('platform:user:role')")
    @PostMapping("/v1/platform/users/{id}/assign-roles")
    public Result<Void> assignRoles(@PathVariable Long id, @Valid @RequestBody AssignRolesDTO dto) {
        sysUserService.assignRoles(id, dto.getRoleIds());
        return Result.success();
    }

    @Operation(summary = "重置平台用户密码")
    @PreAuthorize("@perm.has('platform:user:role')")
    @PostMapping("/v1/platform/users/{id}/reset-password")
    public Result<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordDTO dto) {
        sysUserService.resetPassword(id, dto.getNewPassword());
        return Result.success();
    }
}
```

**逐段解释**：
- 8 接口与 `UserController`（租户域）一一对应，路径前缀 `/v1/platform/users`，权限码前缀 `platform:user`。
- `@PreAuthorize("@perm.has('platform:user:xxx')")` —— 平台超管通配放行（`PermissionChecker.has` 见 `realm=PLATFORM`+`super_admin` → true）。
- `getUser`/`deleteUser` 直接调 `sysUserService.getById`/`removeById`（BaseService 继承，不声明在接口）。
- `createUser` 接 `RegisterDTO`（复用，字段同创建入参），`@Valid` 触发 DTO 校验。
- 规则8：类上无 `@RequestMapping`，每方法写全路径（`/v1/platform/users/...`）。

---

## 9. 后端：UserDetailsServiceImpl.loadPlatform 改 1 行

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\service\UserDetailsServiceImpl.java`

`loadPlatform` 方法（原第 79-87 行）：

```java
// 改前：
private LoginUser loadPlatform(String username) {
    SysUserCriteria c = new SysUserCriteria();
    c.setUsername(username);                    // ← username 现在是 LIKE_RIGHT，登录精确查会 LIKE 前缀 → selectOne 可能报错
    SysUser u = sysUserMapper.selectOne(QueryBuilder.build(c));
    ...
}

// 改后：
private LoginUser loadPlatform(String username) {
    SysUserCriteria c = new SysUserCriteria();
    c.setUsernameExact(username);               // ← 改用 usernameExact（EQ 精确查），与 SysUserCriteria 双字段方案对齐
    SysUser u = sysUserMapper.selectOne(QueryBuilder.build(c));
    ...
}
```

**逐段解释**：`SysUserCriteria.username` 由 EQ 改 LIKE_RIGHT 后（§4），登录若仍 `setUsername` 会走前缀模糊（如 "admin" 匹配 "admin"/"administrator"）→ `selectOne` 多条报错。改 `setUsernameExact` 走 EQ 精确，登录正确。与 `loadTenant` 用 `setUsernameExact`（D 阶段已用）一致。

---

## 10. 前端：system-manage.ts 加 userBase + 分流

**文件**：`D:\my\Kunlun\frontend\src\api\system-manage.ts`

在「用户管理」区（文件顶部 `fetchGetUserList` 等处）改造。照角色管理的 `roleBase()` 范式加 `userBase()`，7 个用户 fetch 函数按 realm 分流：

```typescript
// ===================== 用户管理 =====================
// ⚠️ API 规范：资源复数 users；写入统一 POST；更新 /update、删除 /delete 结尾
// ⚠️ 三 realm 分流（hotfix07）：平台超管（realm=PLATFORM）走 /v1/platform/users（PlatformUserController, 查 sys_user），
//   租户走 /v1/users（UserController, 查 tenant_user）。realm 来自 user store（登录时存入）。
//   按钮权限码仍用 tenant:user:*（后端菜单未分平台/租户两套 permission，平台超管 permissions 全是 tenant:* 码；
//   super_admin 走 @perm 通配放行平台接口，G 阶段再做权限码前缀分裂）—— 与角色管理一致

/**
 * 用户接口 base 路径 — 按当前用户 realm 分流
 * platform → /auth/v1/platform/users（平台用户，查 sys_user）
 * 其他（tenant/''）→ /auth/v1/users（租户用户，查 tenant_user）
 */
const userBase = () =>
  useUserStore().realm === 'PLATFORM' ? '/auth/v1/platform/users' : '/auth/v1/users'

/** 获取用户列表（GET {userBase}/list，分页参数 pageNum/pageSize） */
export function fetchGetUserList(params: Api.SystemManage.UserSearchParams) {
  return request.get<Api.SystemManage.UserList>({
    url: `${userBase()}/list`,
    params
  })
}

/** 创建用户（POST，按 realm 分流：平台→/v1/platform/users，租户→/v1/auth/register 自助注册接口） */
export function fetchCreateUser(data: {
  username: string
  password: string
  realName: string
  phone?: string
  email?: string
}) {
  // ⚠️ 租户端 create 仍走 /auth/v1/auth/register（建 tenant_user，现状能跑）；平台端走 /v1/platform/users（建 sys_user）
  //    未来 B/G 阶段可统一租户 create 到 POST /v1/users（本次不扩大范围）
  const url =
    useUserStore().realm === 'PLATFORM' ? '/auth/v1/platform/users' : '/auth/v1/auth/register'
  return request.post<{ msg: string }>({ url, data })
}

/** 更新用户（POST {userBase}/{id}/update，body） */
export function fetchUpdateUser(
  id: number | string,
  data: { realName?: string; phone?: string; email?: string; status?: number }
) {
  return request.post<{ msg: string }>({
    url: `${userBase()}/${id}/update`,
    data
  })
}

/** 删除用户（POST {userBase}/{id}/delete，无 body） */
export function fetchDeleteUser(id: number | string) {
  return request.post<{ msg: string }>({
    url: `${userBase()}/${id}/delete`
  })
}

/** 给用户分配角色（单角色，POST {userBase}/{userId}/roles/{roleId}，path 取两 id；目前前端未使用，保留分流） */
export function fetchAssignRoleToUser(data: { userId: number | string; roleId: number | string }) {
  return request.post<{ msg: string }>({
    url: `${userBase()}/${data.userId}/roles/${data.roleId}`
  })
}

/** 查询用户已分配的角色ID列表（GET {userBase}/{id}/roles） */
export function fetchGetUserRoles(userId: number | string) {
  return request.get<(number | string)[]>({
    url: `${userBase()}/${userId}/roles`
  })
}

/** 给用户分配角色（POST {userBase}/{id}/assign-roles，body 全量覆盖） */
export function fetchAssignRolesToUser(userId: number | string, roleIds: (number | string)[]) {
  return request.post<{ msg: string }>({
    url: `${userBase()}/${userId}/assign-roles`,
    data: { roleIds }
  })
}
```

**逐段解释**：
- `userBase()` 照 `roleBase()`（`system-manage.ts:83`）复制，平台→`/auth/v1/platform/users`，租户→`/auth/v1/users`。
- `fetchGetUserList`/`fetchUpdateUser`/`fetchDeleteUser`/`fetchGetUserRoles`/`fetchAssignRolesToUser`/`fetchAssignRoleToUser` 全部用 `${userBase()}/...` 分流。
- `fetchCreateUser` 特殊：平台→`/auth/v1/platform/users`（新 POST create），租户→`/auth/v1/auth/register`（现状不动）。
- `user/index.vue` **不用改** —— 它调这些 fetch 函数，函数内部分流，调用方无感；`v-auth='tenant:user:*'` 也不改（平台超管 permissions 含 tenant 码，按钮显示）。

---

## 11. 前端：user-role-dialog.vue 改取角色来源

**文件**：`D:\my\Kunlun\frontend\src\views\system\user\modules\user-role-dialog.vue`

`fetchGetTenantRoleList`（写死租户角色）→ `fetchGetRoleList`（按 realm 分流：平台→平台角色，租户→租户角色）。

```typescript
// 改前（导入 + 调用）：
import { fetchGetTenantRoleList, fetchGetUserRoles, fetchAssignRolesToUser } from '@/api/system-manage'
...
const { data } = await fetchGetTenantRoleList()

// 改后：
import { fetchGetRoleList, fetchGetUserRoles, fetchAssignRolesToUser } from '@/api/system-manage'
...
const { data } = await fetchGetRoleList()
```

**逐段解释**：
- 原来用 `fetchGetTenantRoleList`（固定 `/v1/roles/list` 租户角色）—— 因为旧假设"用户管理页只显示租户用户"。
- 多态分流后，平台端显示平台用户、租户端显示租户用户 → 分配的角色也该是对应域。`fetchGetRoleList` 已 `roleBase()` 分流（平台→`/v1/platform/roles/list` 平台角色，租户→`/v1/roles/list` 租户角色），正好匹配。
- 返回类型同为 `Api.SystemManage.RoleList`，穿梭框 `props={key:'id',label:'roleName'}` 不变，无需改组件其余逻辑。
- `fetchGetUserRoles`/`fetchAssignRolesToUser` 已在 §10 改为 `userBase()` 分流（平台用户查/分配平台角色关联，租户同理），本文件只改角色列表来源。

> `fetchGetTenantRoleList` 若无其他引用，可保留导出（不删，避免破坏其他可能引用）；`system-manage.ts` 不删它。

---

## 12. 权限码策略（不动菜单模板）

| 接口（PlatformUserController） | 权限码 | 平台超管如何过 |
|------|--------|------|
| `GET /v1/platform/users/list` | `platform:user:list` | `@perm` 通配（realm=PLATFORM + super_admin） |
| `GET /v1/platform/users/{id}` | `platform:user:read` | 通配 |
| `POST /v1/platform/users` | `platform:user:add` | 通配 |
| `POST /v1/platform/users/{id}/update` | `platform:user:edit` | 通配 |
| `POST /v1/platform/users/{id}/delete` | `platform:user:del` | 通配 |
| `GET /v1/platform/users/{id}/roles` | `platform:user:read` | 通配 |
| `POST /v1/platform/users/{id}/assign-roles` | `platform:user:role` | 通配 |
| `POST /v1/platform/users/{id}/reset-password` | `platform:user:role` | 通配 |

- `sys_menu_template.sql` **不加** `platform:user:*` 项 —— 现阶段平台超管通配、不依赖码值；加了反而让平台超管菜单膨胀且与前端 `v-auth`（仍 `tenant:user:*`）不一致。留 G 阶段权限码前缀分裂时统一补平台菜单项 + 前端 `v-auth` 改 `platform:*`。
- 前端 `v-auth` **不改** —— 平台超管 `permissions` 含 `tenant:user:*`（来自 `sys_menu` 模板），`v-auth='tenant:user:add'` 命中显示按钮；后端 `@perm.has('platform:user:add')` 通配放行。前后端码值不一致但都通过，**与角色管理现状一致**（角色管理前端 `tenant:role:*`、后端 `platform:role:*`）。

---

## 13. 验证

```
1. mvn -f D:/my/Kunlun/backend/pom.xml compile -q   → BUILD SUCCESS
2. 启动 gateway(8010) + auth(8081) + base(8082)
3. 平台超管登录（/v1/auth/platform/login，admin/123456）→ realm=platform
4. 访问用户管理页 → 前端 fetchGetUserList 走 /auth/v1/platform/users/list
   → 后端 PlatformUserController.listUsers → 查 sys_user
   → SQL: SELECT ... FROM sys_user WHERE is_deleted = 0（不拼 tenant_id，sys_user 在 IGNORE + 平台 null 放行）
   → 列表显示 admin（至少 1 条）✅ bug 修复
5. 平台超管点「编辑 admin」→ /v1/platform/users/{id}/update → 200
6. 平台超管点「分配角色」→ user-role-dialog 调 fetchGetRoleList → /v1/platform/roles/list → 显示平台角色（super_admin）✅
7. 租户管理员登录（/v1/auth/login，tenantCode+username+password）→ realm=tenant
   → fetchGetUserList 走 /auth/v1/users/list → UserController → 查 tenant_user
   → SQL: SELECT ... FROM tenant_user WHERE is_deleted = 0 AND tenant_id = ?（拼租户隔离）✅ 只看本租户用户
8. 租户管理员「分配角色」→ fetchGetRoleList → /v1/roles/list → 租户角色 ✅
9. 越权：租户管理员访问 /auth/v1/platform/users/list → 后端 @perm.has('platform:user:list')
   → 租户非超管，permissions 不含 platform:* → 403 ✅（平台域防越权）
```

### 13.1 回归（确保未碰坏现有）

```
✅ 租户用户 CRUD/角色/菜单 全链路 200（UserController 未改，租户域不动）
✅ 平台登录返回 token realm=platform（loadProfile 改 usernameExact 不影响认证流程）
✅ /v1/users/me（admin）→ 200，roles=[super_admin]，permissions 全（getUserInfo 平台分支未动）
✅ 角色管理平台/租户分流不受影响（roleBase 未动）
```

---

## 14. 风险

1. **`loadProfile` 改 `setUsernameExact`**：`SysUserCriteria.username` 改 LIKE_RIGHT 后必须同步改此行，否则平台登录 `selectOne` LIKE 前缀可能多条报错。§9 必须改到位。改后与 `loadTenant` 一致（都用 `usernameExact`）。
2. **`SysUserConverter` 改 `extends BaseConverter`**：基类有 `toDto(SysUser)→RegisterDTO` 反向映射（RegisterDTO.password `@NotBlank`），但 `createUser` 只调 `toEntity` 不调 `toDto`，生成的 `toDto` impl 不被调用，无副作用。若未来调用 `toDto` 需复查 password 字段。
3. **`assignRoles` 循环 insert**：平台用户-角色关联用 `sysUserRoleMapper.insert` 循环（照 `SysRoleServiceImpl.assignMenus` 风格），数据量小可接受；若未来大批量分配可改 `saveBatch`（需建 `SysUserRoleService`）。本次不优化。
4. **`platform:user:*` 码未进菜单**：非超管平台用户（未来）调 `PlatformUserController` 会被 `@perm.has('platform:user:list')` 拦（permissions 无此码）→ 403。现阶段只有 admin（super_admin 通配），无影响。加非超管平台用户时须同步补 `sys_menu` 平台项 + 授权。
5. **`UserController` 未改名 `TenantUserController`**：B §7 规划的改名是停服大窗口动作，本次不做。`UserController` 继续查 `tenant_user` 作租户域 Controller，与 `PlatformUserController` 形成"事实两套"。改名留后续停服窗口。
6. **租户端 create 仍走 `/auth/v1/auth/register`**：`register` 建的 `tenant_user` 既有 tenantId 注入问题（register 未 set tenantId），**不是本次引入**，本次不修（聚焦平台端 bug）。留后续单独修 register 的 tenantId 注入。

---

## 15. 下一步预告

- **G 阶段权限码前缀分裂**：`sys_menu` 平台菜单项 permission 改 `platform:*` + 前端 `v-auth` 改 `platform:*`（平台域）+ `tenant:*`（租户域），消除"前端 tenant 码、后端 platform 码"的不一致。
- **`AbstractRbacService` 抽基类**：`SysUserService`/`TenantUserService` 用户管理逻辑同构，跑通后上提共性到泛型基类（设计文档 §2.4）。
- **`UserController` 改名 `TenantUserController`**：停服窗口统一改名（B §7），与 `PlatformUserController` 对称。
- **`register` tenantId 注入修复**：租户自助注册建 `tenant_user` 时正确 set tenantId（单独 hotfix）。

---

## 16. 执行批准

本文件为**开发步骤文档**（规则1）。**用户批准后**方可按 §4-9 改/建后端 Java + §10-11 改前端 + §13 `mvn compile` 验证。规模小（不动表/SQL/改名），可不停服执行。未批准前不改任何代码。
