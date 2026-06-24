# 步骤16 — RBAC 权限体系（角色 / 菜单 / 权限管理）

> 前置条件：步骤15已完成（参数校验框架生效，PARAM_VALID_ERROR(600) 有消费者）
> 完成标志：`mvn compile` 编译通过 + 4 张 RBAC 表建好 + 角色/菜单 CRUD 接口可调通 + getUserInfo 返回角色+权限

> 📌 **文档状态（2026-06-24 核对）**：本文为步骤16撰写快照。代码此后经多轮重构（规则8 v1化+POST化复数 / 规则6 QueryBuilder / 规则7 MapStruct / Spring Security 迁移，见 `refactor/API路径规范-POST化复数` 等），下列点已与代码不符，以代码为准：
> - RoleController/MenuController 迁入 `controller.v1` 子包，路径 `/v1/roles`、`/v1/menus`（复数资源名 + POST 化写操作，规则8）
> - AuthFilter 已删除（Spring Security 迁移，JwtAuthenticationFilter + SecurityConfig 取代）
> - MenuServiceImpl 全部查询改用 `QueryBuilder.build(criteria)`，映射改用 `MenuConverter.INSTANCE`（无 lambdaQuery/.select/手写 setter）
> - MenuCriteria/RoleCriteria/RoleMenuCriteria/UserRoleCriteria 均已存在于 `model.criteria` 包

---

## 1. 本步骤做什么

在 `kunlun-auth` 中搭建 RBAC（Role-Based Access Control）权限体系——4 张关联表、4 个实体、4 组 Mapper/Service/Controller、AuthErrorCode 扩展、AuthFilter 权限检查增强。

```
RBAC 核心模型：
  用户(User) ← 多对多 → 角色(Role) ← 多对多 → 菜单/权限(Menu)
  → 一个用户可以拥有多个角色（如：既是"教师"又是"班主任"）
  → 一个角色可以拥有多个菜单/权限（如："管理员"拥有所有菜单权限）
  → 菜单树形结构（TreeEntity）→ 有父子关系 → 方便前端渲染菜单树

4 张表：
  sys_role          → 角色表（租户内角色）
  sys_menu          → 菜单/权限表（树形结构）
  sys_user_role     → 用户-角色关联表（多对多中间表）
  sys_role_menu     → 角色-菜单关联表（多对多中间表）

目录结构变化（⚠️ 步骤17已将 model 类迁到 model/ 下，新增的也放 model/）：

kunlun-auth/
└── src/main/java/com/kunlun/auth/
    ├── model/
    │   ├── entity/
    │   │   ├── User.java                               ← 不变（步骤17已迁到model/entity/）
    │   │   ├── Role.java                                ← 新增（extends BaseEntity）
    │   │   ├── Menu.java                                ← 新增（extends TreeEntity）
    │   │   ├── UserRole.java                            ← 新增（关联表实体）
    │   │   └── RoleMenu.java                            ← 新增（关联表实体）
    │   ├── dto/
    │   │   ├── LoginDTO.java                            ← 不变（步骤17已迁到model/dto/）
    │   │   ├── RegisterDTO.java                         ← 不变
    │   │   ├── RoleCreateDTO.java                       ← 新增
    │   │   ├── MenuCreateDTO.java                       ← 新增
    │   │   ├── AssignMenuDTO.java                       ← 新增：角色分配菜单入参
    │   │   └── AssignRoleDTO.java                       ← 新增：用户分配角色入参
    │   ├── vo/
    │   │   ├── LoginVO.java                             ← 不变（步骤17已迁到model/vo/）
    │   │   ├── UserInfoVO.java                          ← 新增：用户信息+角色+权限
    │   │   └── MenuTreeVO.java                          ← 新增：菜单树节点
    │   └── criteria/
    │       └── UserCriteria.java                        ← 不变（步骤17已有）
    ├── mapper/
    │   ├── UserMapper.java                              ← 不变
    │   ├── RoleMapper.java                              ← 新增
    │   ├── MenuMapper.java                              ← 新增
    │   ├── UserRoleMapper.java                          ← 新增
    │   └── RoleMenuMapper.java                          ← 新增
    ├── service/
    │   ├── UserService.java                             ← 增强：加 getUserInfo + listUsers（步骤17已有）
    │   ├── RoleService.java                             ← 新增
    │   ├── MenuService.java                             ← 新增
    │   ├── UserRoleService.java                         ← 新增
    │   ├── RoleMenuService.java                         ← 新增
    │   └── impl/
    │       ├── UserServiceImpl.java                     ← 增强：实现 getUserInfo + listUsers
    │       ├── RoleServiceImpl.java                     ← 新增
    │       ├── MenuServiceImpl.java                     ← 新增
    │       ├── UserRoleServiceImpl.java                 ← 新增
    │       └── RoleMenuServiceImpl.java                 ← 新增
    ├── controller/
    │   ├── AuthController.java                          ← 不变
    │   ├── RoleController.java                          ← 新增：角色 CRUD + 分配菜单 + 分配用户
    │   ├── MenuController.java                          ← 新增：菜单 CRUD + 菜单树
    │   └── UserController.java                          ← 增强：合并 /user/list（步骤17）+ /user/info（步骤16）
    ├── enums/
    │   └── AuthErrorCode.java                           ← 增强：加 1030-1099 段（角色/菜单/权限错误码）
    ├── exception/
    │   └── AuthException.java                           ← 不变
    └── filter/
        └── AuthFilter.java                              ← 增强：加权限检查

backend/sql/
└── sys_role.sql                                    ← 新增
└── sys_menu.sql                                    ← 新增
└── sys_user_role.sql                               ← 新增
└── sys_role_menu.sql                               ← 新增
```

---

## 2. 为什么 RBAC 在步骤16？

```
依赖链：

步骤14 — 建了 User 实体 + 登录/注册 → 有用户了，但没有角色/权限
步骤15 — 参数校验框架 → DTO 校验注解就位 → RBAC 的 DTO 可以直接用 @NotBlank 等

步骤16 的必要性：
  1. 当前 AuthFilter 只解析 Token → 不检查权限 → 任何登录用户都能访问任何接口
     → 安全漏洞：普通用户能调管理员接口
  2. 当前 getUserInfo 只能返回用户基本信息 → 前端不知道用户有什么角色和权限
     → 前端无法根据角色渲染菜单 → 无法根据权限隐藏按钮
  3. 没有 Menu 表 → 前端菜单硬编码 → 不同角色看到的菜单不同 → 现在没法控制

→ RBAC 是认证体系的自然延伸 → 登录之后就要控制"谁能做什么"
→ 步骤14建了"你是谁"(认证) → 步骤16建"你能做什么"(权限)
```

---

## 3. SQL — 4 张 RBAC 表

### 3.1 sys_role.sql — 角色表

文件：`backend/sql/sys_role.sql`

```sql
USE kunlun;

-- 角色表 — 租户内角色（每个租户可以有自己的角色体系）
CREATE TABLE IF NOT EXISTS sys_role (
    id              BIGINT       NOT NULL                 COMMENT '主键（雪花ID）',
    tenant_id       BIGINT       DEFAULT NULL             COMMENT '租户ID（SaaS隔离）',
    role_name       VARCHAR(50)  NOT NULL                 COMMENT '角色名称（如：管理员、教师、学生）',
    role_code       VARCHAR(50)  NOT NULL                 COMMENT '角色编码（如：ADMIN、TEACHER、STUDENT）',
    status          TINYINT      DEFAULT 0                COMMENT '状态：0正常 1禁用',
    remark          VARCHAR(200) DEFAULT NULL             COMMENT '备注',
    create_by       BIGINT       DEFAULT NULL             COMMENT '创建人ID',
    create_by_name  VARCHAR(50)  DEFAULT NULL             COMMENT '创建人姓名快照',
    create_time     DATETIME     DEFAULT NULL             COMMENT '创建时间',
    update_by       BIGINT       DEFAULT NULL             COMMENT '更新人ID',
    update_by_name  VARCHAR(50)  DEFAULT NULL             COMMENT '更新人姓名快照',
    update_time     DATETIME     DEFAULT NULL             COMMENT '更新时间',
    is_deleted      TINYINT      DEFAULT 0                COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (id),
    -- 租户内角色编码唯一（不同租户可以有相同编码的角色）
    UNIQUE KEY uk_tenant_role_code (tenant_id, role_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色表';
```

### 3.2 sys_menu.sql — 菜单/权限表

文件：`backend/sql/sys_menu.sql`

```sql
USE kunlun;

-- 菜单/权限表 — 树形结构（目录→菜单→按钮三级）
-- 同时承担"菜单"和"权限"两个职责：
--   type=0 目录 → 前端渲染菜单分组（如"系统管理"）
--   type=1 菜单 → 前端渲染菜单项（如"用户管理"）→ 对应一个页面
--   type=2 按钮 → 前端渲染操作按钮（如"新增用户"）→ 对应一个操作权限
CREATE TABLE IF NOT EXISTS sys_menu (
    id              BIGINT       NOT NULL                 COMMENT '主键（雪花ID）',
    tenant_id       BIGINT       DEFAULT NULL             COMMENT '租户ID（SaaS隔离）',
    parent_id       BIGINT       DEFAULT 0                COMMENT '父节点ID（0=顶级）',
    ancestors       VARCHAR(200) DEFAULT '0'              COMMENT '祖先路径（逗号分隔ID链）',
    menu_name       VARCHAR(50)  NOT NULL                 COMMENT '菜单/权限名称',
    menu_code       VARCHAR(100) NOT NULL                 COMMENT '菜单/权限编码（如 sys:user:list）',
    menu_type       TINYINT      NOT NULL                 COMMENT '类型：0目录 1菜单 2按钮',
    path            VARCHAR(200) DEFAULT NULL             COMMENT '路由路径（菜单才需要）',
    component       VARCHAR(200) DEFAULT NULL             COMMENT '前端组件路径（菜单才需要）',
    icon            VARCHAR(100) DEFAULT NULL             COMMENT '图标',
    sort            INT          DEFAULT 0                COMMENT '排序号（越小越前）',
    visible         TINYINT      DEFAULT 1                COMMENT '是否可见：0隐藏 1显示',
    status          TINYINT      DEFAULT 0                COMMENT '状态：0正常 1禁用',
    permission      VARCHAR(100) DEFAULT NULL             COMMENT '权限标识（按钮才需要，如 sys:user:add）',
    create_by       BIGINT       DEFAULT NULL             COMMENT '创建人ID',
    create_by_name  VARCHAR(50)  DEFAULT NULL             COMMENT '创建人姓名快照',
    create_time     DATETIME     DEFAULT NULL             COMMENT '创建时间',
    update_by       BIGINT       DEFAULT NULL             COMMENT '更新人ID',
    update_by_name  VARCHAR(50)  DEFAULT NULL             COMMENT '更新人姓名快照',
    update_time     DATETIME     DEFAULT NULL             COMMENT '更新时间',
    is_deleted      TINYINT      DEFAULT 0                COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (id),
    -- 租户内菜单编码唯一
    UNIQUE KEY uk_tenant_menu_code (tenant_id, menu_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='菜单/权限表';
```

### 3.3 sys_user_role.sql — 用户-角色关联表

文件：`backend/sql/sys_user_role.sql`

```sql
USE kunlun;

-- 用户-角色关联表 — 多对多中间表
-- 一个用户可以拥有多个角色，一个角色可以分配给多个用户
CREATE TABLE IF NOT EXISTS sys_user_role (
    id              BIGINT       NOT NULL                 COMMENT '主键（雪花ID）',
    tenant_id       BIGINT       DEFAULT NULL             COMMENT '租户ID（SaaS隔离）',
    user_id         BIGINT       NOT NULL                 COMMENT '用户ID',
    role_id         BIGINT       NOT NULL                 COMMENT '角色ID',
    create_by       BIGINT       DEFAULT NULL             COMMENT '创建人ID',
    create_by_name  VARCHAR(50)  DEFAULT NULL             COMMENT '创建人姓名快照',
    create_time     DATETIME     DEFAULT NULL             COMMENT '创建时间',
    update_by       BIGINT       DEFAULT NULL             COMMENT '更新人ID',
    update_by_name  VARCHAR(50)  DEFAULT NULL             COMMENT '更新人姓名快照',
    update_time     DATETIME     DEFAULT NULL             COMMENT '更新时间',
    is_deleted      TINYINT      DEFAULT 0                COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (id),
    -- 租户内同一用户同一角色只能关联一次
    UNIQUE KEY uk_tenant_user_role (tenant_id, user_id, role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户-角色关联表';
```

### 3.4 sys_role_menu.sql — 角色-菜单关联表

文件：`backend/sql/sys_role_menu.sql`

```sql
USE kunlun;

-- 角色-菜单关联表 — 多对多中间表
-- 一个角色可以拥有多个菜单/权限，一个菜单/权限可以分配给多个角色
CREATE TABLE IF NOT EXISTS sys_role_menu (
    id              BIGINT       NOT NULL                 COMMENT '主键（雪花ID）',
    tenant_id       BIGINT       DEFAULT NULL             COMMENT '租户ID（SaaS隔离）',
    role_id         BIGINT       NOT NULL                 COMMENT '角色ID',
    menu_id         BIGINT       NOT NULL                 COMMENT '菜单/权限ID',
    create_by       BIGINT       DEFAULT NULL             COMMENT '创建人ID',
    create_by_name  VARCHAR(50)  DEFAULT NULL             COMMENT '创建人姓名快照',
    create_time     DATETIME     DEFAULT NULL             COMMENT '创建时间',
    update_by       BIGINT       DEFAULT NULL             COMMENT '更新人ID',
    update_by_name  VARCHAR(50)  DEFAULT NULL             COMMENT '更新人姓名快照',
    update_time     DATETIME     DEFAULT NULL             COMMENT '更新时间',
    is_deleted      TINYINT      DEFAULT 0                COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (id),
    -- 租户内同一角色同一菜单只能关联一次
    UNIQUE KEY uk_tenant_role_menu (tenant_id, role_id, menu_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色-菜单关联表';
```

### 逐段解释

```
为什么所有表都有 tenant_id？
  SaaS隔离 → 每个租户的角色体系独立
  → 租户A的"管理员"角色 ≠ 租户B的"管理员"角色
  → 租户A的菜单体系 ≠ 租户B的菜单体系
  → TenantLineHandler 自动拼 WHERE tenant_id = ? → 只查本租户数据
  → UNIQUE KEY 也带 tenant_id → 不同租户可以有相同编码

sys_menu 的三级结构（目录/菜单/按钮）：
  type=0 目录 → 前端渲染菜单分组 → 如"系统管理"
    → path="/system" → component=null → permission=null
  type=1 菜单 → 前端渲染菜单项 → 如"用户管理"
    → path="/system/user" → component="system/user/index" → permission=null
  type=2 按钮 → 前端渲染操作按钮 → 如"新增用户"
    → path=null → component=null → permission="sys:user:add"
  → 前端拿到菜单树 → 根据 type 渲染不同层级
  → 后端权限检查 → 用 permission 字段（按钮级别权限标识）

关联表为什么不精简字段？
  关联表也继承 BaseEntity 的审计字段 → 知道"谁在什么时候给用户分配了角色"
  → 审计需求：管理员查看"张三的角色是在2026-06-22由李四分配的"
  → 不精简 → 完整审计 → SaaS 平台合规要求

⚠️ UNIQUE KEY 带 tenant_id：
  uk_tenant_role_code (tenant_id, role_code)
  → 不同租户可以创建 role_code = 'ADMIN' 的角色 → 租户A的管理员 ≠ 租户B的管理员
  → 同一租户内 role_code 不能重复 → 保证唯一性
  → 其他表的唯一约束同理
```

---

## 4. AuthErrorCode.java — 扩展角色/菜单/权限错误码

文件：`kunlun-auth/src/main/java/com/kunlun/auth/enums/AuthErrorCode.java`

当前 AuthErrorCode 只有 1001-1006（步骤14定义），现在扩展 1030-1099 段放角色/菜单/权限相关错误码：

```java
package com.kunlun.auth.enums;

import com.kunlun.common.core.response.IErrorCode;

/**
 * 认证模块错误码 — 1000-1099 段（CLAUDE.md 错误码分配）
 *
 * 1001-1006：用户/登录/Token 相关（步骤14定义）
 * 1030-1099：角色/菜单/权限 相关（步骤16新增）
 *
 * ⚠️ 为什么用 1030 而不是 1010？
 *   留一段间隔（1007-1029）→ 给将来可能的其他认证扩展用
 *   → 如：密码重置(1010)、二次验证(1020)等
 *   → 预留空间 → 不挤在一起
 *
 * ⚠️ 角色和菜单都在 kunlun-auth 模块 → 用同一个 AuthErrorCode
 *   不单独建 RoleErrorCode → 因为角色/菜单/权限都是"认证权限"的一部分
 *   → 模块是错误码的归属单位 → 不是业务子领域
 *   → kunlun-auth 模块的所有错误码都放在 AuthErrorCode → 1000-1099 段
 */
public enum AuthErrorCode implements IErrorCode {

    // ===== 用户/登录/Token 错误码 1001-1006（步骤14定义） =====
    USER_NOT_FOUND(1001, "用户不存在"),
    USERNAME_EXISTS(1002, "用户名已存在"),
    USERNAME_OR_PASSWORD_WRONG(1003, "用户名或密码错误"),
    ACCOUNT_DISABLED(1004, "账号已禁用"),
    TOKEN_INVALID(1005, "Token 无效或已过期"),
    UNAUTHORIZED(1006, "未登录或登录已失效"),

    // ===== 角色 错误码 1030-1039 =====
    ROLE_NOT_FOUND(1030, "角色不存在"),
    ROLE_CODE_EXISTS(1031, "角色编码已存在"),
    ROLE_DISABLED(1032, "角色已禁用"),

    // ===== 菜单/权限 错误码 1040-1049 =====
    MENU_NOT_FOUND(1040, "菜单不存在"),
    MENU_CODE_EXISTS(1041, "菜单编码已存在"),
    MENU_PARENT_NOT_FOUND(1042, "父菜单不存在"),
    PERMISSION_DENIED(1043, "无操作权限"),

    // ===== 用户-角色/角色-菜单关联 错误码 1050-1059 =====
    USER_ROLE_EXISTS(1050, "用户已拥有该角色"),
    ROLE_MENU_EXISTS(1051, "角色已拥有该菜单权限"),

    ;

    private final int code;
    private final String msg;

    AuthErrorCode(int code, String msg) {
        this.code = code;
        this.msg = msg;
    }

    @Override
    public int getCode() {
        return code;
    }

    @Override
    public String getMsg() {
        return msg;
    }
}
```

### 逐段解释

```
为什么角色/菜单错误码不建独立枚举（如 RoleErrorCode）？
  CLAUDE.md 规定：1000-1099 = kunlun-auth 模块专属
  → 角色/菜单/权限都在 kunlun-auth 模块 → 属于"认证权限"领域
  → 模块是错误码的归属单位 → 不是业务子领域
  → 不建 RoleErrorCode → 避免碎片化 → 所有认证相关错误码统一管理

  → 如果将来角色模块拆成独立服务 kunlun-role → 再建 RoleErrorCode → 预留1100段
  → 但现在角色在 auth → 用 AuthErrorCode → 渐进式开发

错误码分段：
  1001-1006 → 用户/登录/Token（已有）
  1030-1039 → 角色（新增）
  1040-1049 → 菜单/权限（新增）
  1050-1059 → 关联（新增）
  → 1007-1029 预留给将来 → 不挤在一起 → 扩展方便

⚠️ PERMISSION_DENIED(1043) 的用途：
  AuthFilter 权限检查 → 用户没有对应权限 → 抛此异常
  → Result.fail(PERMISSION_DENIED) → 前端收到 1043 → 显示"无操作权限"
  → 和 UNAUTHORIZED(1006) 区别：
    1006 → 没登录（没有 Token）
    1043 → 已登录但没有权限（Token有效但角色不够）
    → 两个不同语义 → 两个不同错误码
```

---

## 5. Entity — 4 个 RBAC 实体

### 5.1 Role.java — 角色（extends BaseEntity）

文件：`kunlun-auth/src/main/java/com/kunlun/auth/model/entity/Role.java`

```java
package com.kunlun.auth.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kunlun.common.mybatis.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 角色实体 — extends BaseEntity（自动拥有 id/tenantId/审计字段/isDeleted）
 *
 * 只声明角色特有字段：roleName/roleCode/status/remark
 * BaseEntity 提供：id/tenantId/createBy/createByName/createTime/updateBy/updateByName/updateTime/isDeleted
 *
 * ⚠️ roleCode 是角色编码（如 ADMIN/TEACHER/STUDENT）→ 租户内唯一 → 唯一约束
 * ⚠️ roleName 是角色名称（如 管理员/教师/学生）→ 展示用 → 可修改
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_role")
public class Role extends BaseEntity {

    /** 角色名称 — 展示用（如：管理员、教师、学生） */
    private String roleName;

    /** 角色编码 — 标识用（如：ADMIN、TEACHER、STUDENT），租户内唯一 */
    private String roleCode;

    /** 状态：0正常 1禁用 */
    private Integer status;

    /** 备注 */
    private String remark;
}
```

### 5.2 Menu.java — 菜单/权限（extends TreeEntity）

文件：`kunlun-auth/src/main/java/com/kunlun/auth/model/entity/Menu.java`

```java
package com.kunlun.auth.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kunlun.common.mybatis.entity.TreeEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 菜单/权限实体 — extends TreeEntity（自动拥有 parentId/ancestors/sort + BaseEntity全字段）
 *
 * TreeEntity 提供：parentId/ancestors/sort
 * BaseEntity 提供：id/tenantId/createBy/createByName/createTime/updateBy/updateByName/updateTime/isDeleted
 * Menu 自有：menuName/menuCode/menuType/path/component/icon/visible/status/permission
 *
 * ⚠️ Menu 是树形结构 → extends TreeEntity → 不是 BaseEntity
 *   → 有 parentId/ancestors → 前端渲染菜单树时需要父子关系
 *
 * ⚠️ Menu 同时承担"菜单"和"权限"两个职责：
 *   type=0 目录 → 前端渲染分组
 *   type=1 菜单 → 前端渲染页面路由
 *   type=2 按钮 → 权限标识 → AuthFilter 权限检查用
 *
 * ⚠️ permission 字段是权限标识 → AuthFilter 用来判断"当前用户是否有此权限"
 *   如：sys:user:add → 表示"新增用户"权限
 *   → 只有 type=2(按钮) 才有 permission → 目录和菜单没有
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_menu")
public class Menu extends TreeEntity {

    /** 菜单/权限名称 */
    private String menuName;

    /** 菜单/权限编码 — 租户内唯一（如：sys:user:list） */
    private String menuCode;

    /** 类型：0目录 1菜单 2按钮 */
    private Integer menuType;

    /** 路由路径 — type=1菜单才需要（如 /system/user） */
    private String path;

    /** 前端组件路径 — type=1菜单才需要（如 system/user/index） */
    private String component;

    /** 图标 */
    private String icon;

    /** 是否可见：0隐藏 1显示 */
    private Integer visible;

    /** 状态：0正常 1禁用 */
    private Integer status;

    /** 权限标识 — type=2按钮才需要（如 sys:user:add） */
    private String permission;
}
```

### 5.3 UserRole.java — 用户-角色关联（extends BaseEntity）

文件：`kunlun-auth/src/main/java/com/kunlun/auth/model/entity/UserRole.java`

```java
package com.kunlun.auth.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kunlun.common.mybatis.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 用户-角色关联实体 — extends BaseEntity
 *
 * 多对多中间表 → 一个用户可以拥有多个角色 → 一个角色可以分配给多个用户
 *
 * ⚠️ 关联表也继承 BaseEntity → 审计字段记录"谁分配了这个关联"
 *   → 知道"张三的角色是在什么时候由谁分配的" → 审计合规
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_user_role")
public class UserRole extends BaseEntity {

    /** 用户ID */
    private Long userId;

    /** 角色ID */
    private Long roleId;
}
```

### 5.4 RoleMenu.java — 角色-菜单关联（extends BaseEntity）

文件：`kunlun-auth/src/main/java/com/kunlun/auth/model/entity/RoleMenu.java`

```java
package com.kunlun.auth.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kunlun.common.mybatis.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 角色-菜单关联实体 — extends BaseEntity
 *
 * 多对多中间表 → 一个角色可以拥有多个菜单/权限 → 一个菜单可以分配给多个角色
 *
 * ⚠️ 关联表也继承 BaseEntity → 审计字段记录"谁分配了这个关联"
 *   → 知道"管理员角色的菜单权限是在什么时候由谁分配的" → 审计合规
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_role_menu")
public class RoleMenu extends BaseEntity {

    /** 角色ID */
    private Long roleId;

    /** 菜单/权限ID */
    private Long menuId;
}
```

### 逐段解释

```
为什么 Role extends BaseEntity 而 Menu extends TreeEntity？

Role → 普通实体 → 没有父子关系 → extends BaseEntity
  → 角色之间是独立的 → "管理员"和"教师"没有父子关系
  → 不需要 parentId/ancestors → BaseEntity 够用

Menu → 树形实体 → 有父子关系 → extends TreeEntity
  → 菜单是树形结构 → "系统管理"(目录) → "用户管理"(菜单) → "新增用户"(按钮)
  → 需要 parentId/ancestors/sort → TreeEntity 提供
  → TreeEntity extends BaseEntity → Menu 也有全部审计字段

⚠️ TreeEntity 自动提供：
  parentId → 父节点ID（0=顶级）
  ancestors → 祖先路径（"0,1,100"）
  sort → 排序号
  → Menu 只需要声明自己的业务字段 → 不重复写 parentId/ancestors/sort

为什么关联表也 extends BaseEntity？
  中间表也有审计需求 → "谁在什么时候给用户分配了角色"
  → BaseEntity 提供 createBy/createTime/updateBy/updateTime → 完整审计
  → 关联表不需要 parentId/ancestors → 不是树形 → 用 BaseEntity 就够

⚠️ Menu 的 menuCode 和 permission 的区别：
  menuCode → 菜单标识 → 唯一编码 → 如 "sys_user_list"
  → 前端用 menuCode 查找菜单 → 后端用 menuCode 做唯一约束

  permission → 权限标识 → 如 "sys:user:list"
  → AuthFilter 用 permission 检查 → 当前用户是否有此权限
  → 只有 type=2(按钮) 才有 permission → 目录和菜单没有

  → 两个字段的用途不同 → menuCode 是标识 → permission 是权限 → 不重复
```

---

## 6. Mapper — 4 个 RBAC Mapper

### 6.1 RoleMapper.java

文件：`kunlun-auth/src/main/java/com/kunlun/auth/mapper/RoleMapper.java`

```java
package com.kunlun.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kunlun.auth.model.entity.Role;
import org.apache.ibatis.annotations.Mapper;

/** 角色 Mapper — extends BaseMapper<Role> 自动拥有 CRUD */
@Mapper
public interface RoleMapper extends BaseMapper<Role> {
}
```

### 6.2 MenuMapper.java

文件：`kunlun-auth/src/main/java/com/kunlun/auth/mapper/MenuMapper.java`

```java
package com.kunlun.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kunlun.auth.model.entity.Menu;
import org.apache.ibatis.annotations.Mapper;

/** 菜单/权限 Mapper — extends BaseMapper<Menu> 自动拥有 CRUD */
@Mapper
public interface MenuMapper extends BaseMapper<Menu> {
}
```

### 6.3 UserRoleMapper.java

文件：`kunlun-auth/src/main/java/com/kunlun/auth/mapper/UserRoleMapper.java`

```java
package com.kunlun.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kunlun.auth.model.entity.UserRole;
import org.apache.ibatis.annotations.Mapper;

/** 用户-角色关联 Mapper — extends BaseMapper<UserRole> 自动拥有 CRUD */
@Mapper
public interface UserRoleMapper extends BaseMapper<UserRole> {
}
```

### 6.4 RoleMenuMapper.java

文件：`kunlun-auth/src/main/java/com/kunlun/auth/mapper/RoleMenuMapper.java`

```java
package com.kunlun.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kunlun.auth.model.entity.RoleMenu;
import org.apache.ibatis.annotations.Mapper;

/** 角色-菜单关联 Mapper — extends BaseMapper<RoleMenu> 自动拥有 CRUD */
@Mapper
public interface RoleMenuMapper extends BaseMapper<RoleMenu> {
}
```

---

## 7. Service — 接口与实现

### 7.1 RoleService.java — 接口

文件：`kunlun-auth/src/main/java/com/kunlun/auth/service/RoleService.java`

```java
package com.kunlun.auth.service;

import com.kunlun.auth.model.dto.AssignMenuDTO;
import com.kunlun.auth.model.dto.RoleCreateDTO;
import com.kunlun.auth.model.entity.Role;
import com.kunlun.common.mybatis.service.BaseService;

import java.util.List;

/**
 * 角色服务接口 — extends BaseService<Role> 自动拥有 CRUD
 * 业务方法：创建角色 / 分配菜单给角色 / 分配角色给用户
 */
public interface RoleService extends BaseService<Role> {

    /** 创建角色 */
    Long createRole(RoleCreateDTO dto);

    /** 分配菜单给角色 — 角色获得对应的菜单/权限 */
    void assignMenus(AssignMenuDTO dto);

    /** 分配角色给用户 — 用户获得对应的角色 */
    void assignRoleToUser(Long userId, Long roleId);

    /** 获取用户的所有角色 */
    List<Role> getUserRoles(Long userId);
}
```

### 7.2 RoleServiceImpl.java — 实现

文件：`kunlun-auth/src/main/java/com/kunlun/auth/service/impl/RoleServiceImpl.java`

```java
package com.kunlun.auth.service.impl;

import cn.hutool.core.collection.CollUtil;
import com.kunlun.auth.model.dto.AssignMenuDTO;
import com.kunlun.auth.model.dto.RoleCreateDTO;
import com.kunlun.auth.model.entity.Role;
import com.kunlun.auth.model.entity.RoleMenu;
import com.kunlun.auth.model.entity.UserRole;
import com.kunlun.auth.enums.AuthErrorCode;
import com.kunlun.auth.mapper.RoleMapper;
import com.kunlun.auth.service.RoleMenuService;
import com.kunlun.auth.service.RoleService;
import com.kunlun.auth.service.UserRoleService;
import com.kunlun.common.core.exception.BizAssert;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 角色服务实现
 *
 * ⚠️ @Transactional — 分配菜单/分配角色涉及多表操作 → 需要事务保证一致性
 *   → 分配菜单：删除旧关联 + 批量插入新关联 → 要么都成功要么都失败
 *   → 分配角色：检查 + 插入 → 事务保证原子性
 */
@Service
@RequiredArgsConstructor
public class RoleServiceImpl extends BaseServiceImpl<RoleMapper, Role> implements RoleService {

    private final UserRoleService userRoleService;
    private final RoleMenuService roleMenuService;

    /**
     * 创建角色
     *
     * 1. 检查 roleCode 是否已存在（租户内唯一）
     * 2. 组装 Role 实体
     * 3. 保存 → BaseEntity 审计字段自动填充
     */
    @Override
    public Long createRole(RoleCreateDTO dto) {
        // 1. 租户内 roleCode 唯一检查
        long count = lambdaQuery()
                .eq(Role::getRoleCode, dto.getRoleCode())
                .count();
        BizAssert.isTrue(count == 0, AuthErrorCode.ROLE_CODE_EXISTS);

        // 2. 组装角色
        Role role = new Role();
        role.setRoleName(dto.getRoleName());
        role.setRoleCode(dto.getRoleCode());
        role.setRemark(dto.getRemark());
        role.setStatus(0);   // 0=正常

        // 3. 保存
        save(role);
        return role.getId();
    }

    /**
     * 分配菜单给角色 — 全量替换
     *
     * 1. 检查角色是否存在
     * 2. 删除角色旧的菜单关联
     * 3. 批量插入新的菜单关联
     *
     * ⚠️ 全量替换策略：
     *   前端传 [1, 2, 3] → 表示角色拥有菜单1/2/3的权限
     *   → 不管原来有什么 → 全删 → 再全插新的
     *   → 简单 → 不用逐条对比增删 → 减少逻辑复杂度
     *
     * ⚠️ @Transactional → 删除+插入要在一个事务里 → 否则删了没插 → 权限丢失
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignMenus(AssignMenuDTO dto) {
        // 1. 角色存在检查
        Role role = getById(dto.getRoleId());
        BizAssert.notNull(role, AuthErrorCode.ROLE_NOT_FOUND);

        // 2. 删除角色旧的菜单关联
        roleMenuService.lambdaUpdate()
                .eq(RoleMenu::getRoleId, dto.getRoleId())
                .remove();

        // 3. 批量插入新的菜单关联
        if (CollUtil.isNotEmpty(dto.getMenuIds())) {
            List<RoleMenu> roleMenus = dto.getMenuIds().stream()
                    .map(menuId -> {
                        RoleMenu rm = new RoleMenu();
                        rm.setRoleId(dto.getRoleId());
                        rm.setMenuId(menuId);
                        return rm;
                    })
                    .toList();
            roleMenuService.saveBatch(roleMenus);
        }
    }

    /**
     * 分配角色给用户 — 单条插入
     *
     * 1. 检查角色是否存在
     * 2. 检查用户是否已拥有该角色（防止重复分配）
     * 3. 插入 UserRole 关联
     *
     * ⚠️ 不是全量替换 → 一个用户可以逐步加多个角色 → 每次加一个
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignRoleToUser(Long userId, Long roleId) {
        // 1. 角色存在检查
        Role role = getById(roleId);
        BizAssert.notNull(role, AuthErrorCode.ROLE_NOT_FOUND);

        // 2. 防重复分配
        long count = userRoleService.lambdaQuery()
                .eq(UserRole::getUserId, userId)
                .eq(UserRole::getRoleId, roleId)
                .count();
        BizAssert.isTrue(count == 0, AuthErrorCode.USER_ROLE_EXISTS);

        // 3. 插入关联
        UserRole ur = new UserRole();
        ur.setUserId(userId);
        ur.setRoleId(roleId);
        userRoleService.save(ur);
    }

    /**
     * 获取用户的所有角色
     *
     * 1. 从 UserRole 关联表查出所有 roleId
     * 2. 批量查 Role 表 → 返回角色列表
     *
     * ⚠️ 用 lambdaQuery → 自动带租户隔离 → 只查当前租户的数据
     */
    @Override
    public List<Role> getUserRoles(Long userId) {
        List<Long> roleIds = userRoleService.lambdaQuery()
                .eq(UserRole::getUserId, userId)
                .select(UserRole::getRoleId)
                .list()
                .stream()
                .map(UserRole::getRoleId)
                .toList();

        if (CollUtil.isEmpty(roleIds)) {
            return List.of();
        }

        return listByIds(roleIds);
    }
}
```

### 7.3 MenuService.java — 接口

文件：`kunlun-auth/src/main/java/com/kunlun/auth/service/MenuService.java`

```java
package com.kunlun.auth.service;

import com.kunlun.auth.model.dto.MenuCreateDTO;
import com.kunlun.auth.model.entity.Menu;
import com.kunlun.auth.model.vo.MenuTreeVO;
import com.kunlun.common.mybatis.service.BaseService;

import java.util.List;

/**
 * 菜单/权限服务接口 — extends BaseService<Menu> 自动拥有 CRUD
 * 业务方法：创建菜单 / 菜单树 / 按角色查菜单
 */
public interface MenuService extends BaseService<Menu> {

    /** 创建菜单/权限 */
    Long createMenu(MenuCreateDTO dto);

    /** 按租户查菜单树 — 返回当前租户的完整菜单树 */
    List<MenuTreeVO> getMenuTree();

    /** 按角色查菜单权限标识列表 — AuthFilter 权限检查用 */
    List<String> getPermissionCodesByRoleIds(List<Long> roleIds);
}
```

### 7.4 MenuServiceImpl.java — 实现

文件：`kunlun-auth/src/main/java/com/kunlun/auth/service/impl/MenuServiceImpl.java`

```java
package com.kunlun.auth.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import com.kunlun.auth.model.dto.MenuCreateDTO;
import com.kunlun.auth.model.entity.Menu;
import com.kunlun.auth.model.entity.RoleMenu;
import com.kunlun.auth.enums.AuthErrorCode;
import com.kunlun.auth.mapper.MenuMapper;
import com.kunlun.auth.service.MenuService;
import com.kunlun.auth.service.RoleMenuService;
import com.kunlun.auth.model.vo.MenuTreeVO;
import com.kunlun.common.core.exception.BizAssert;
import com.kunlun.common.mybatis.constant.MybatisConstant;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 菜单/权限服务实现
 *
 * ⚠️ 菜单树的构建方式：
 *   1. 从数据库查出当前租户所有菜单 → List<Menu>
 *   2. 按 parentId 分组 → Map<Long, List<Menu>>
 *   3. 从根节点(parentId=0)开始 → 递归构建树 → List<MenuTreeVO>
 *
 * ⚠️ ancestors 的维护：
 *   创建菜单时 → 根据父菜单的 ancestors + parentId 拼接自己的 ancestors
 *   → 不手写 → 从父菜单取 → 保证一致性
 */
@Service
@RequiredArgsConstructor
public class MenuServiceImpl extends BaseServiceImpl<MenuMapper, Menu> implements MenuService {

    private final RoleMenuService roleMenuService;

    /**
     * 创建菜单/权限
     *
     * 1. 检查 menuCode 是否已存在（租户内唯一）
     * 2. 如果有父菜单 → 校验父菜单存在 + 拼接 ancestors
     * 3. 如果没有父菜单 → ancestors = "0"（顶级节点）
     * 4. 保存 → TreeEntity 的 sort 自动填充（默认0）
     */
    @Override
    public Long createMenu(MenuCreateDTO dto) {
        // 1. 租户内 menuCode 唯一检查
        long count = lambdaQuery()
                .eq(Menu::getMenuCode, dto.getMenuCode())
                .count();
        BizAssert.isTrue(count == 0, AuthErrorCode.MENU_CODE_EXISTS);

        // 2. 处理父菜单和 ancestors
        String ancestors;
        if (ObjectUtil.equal(dto.getParentId(), MybatisConstant.ROOT_PARENT_ID)) {
            // 顶级菜单 → ancestors = "0"
            ancestors = MybatisConstant.ROOT_ANCESTORS;
        } else {
            // 子菜单 → 校验父菜单存在 → 拼接 ancestors
            Menu parentMenu = getById(dto.getParentId());
            BizAssert.notNull(parentMenu, AuthErrorCode.MENU_PARENT_NOT_FOUND);
            ancestors = parentMenu.getAncestors() + "," + parentMenu.getId();
        }

        // 3. 组装菜单
        Menu menu = new Menu();
        menu.setParentId(dto.getParentId());
        menu.setAncestors(ancestors);
        menu.setMenuName(dto.getMenuName());
        menu.setMenuCode(dto.getMenuCode());
        menu.setMenuType(dto.getMenuType());
        menu.setPath(dto.getPath());
        menu.setComponent(dto.getComponent());
        menu.setIcon(dto.getIcon());
        menu.setVisible(dto.getVisible());
        menu.setStatus(0);   // 0=正常
        menu.setPermission(dto.getPermission());

        // 4. 保存
        save(menu);
        return menu.getId();
    }

    /**
     * 按租户查菜单树
     *
     * 1. 查出当前租户所有菜单（TenantLineHandler 自动拼 WHERE tenant_id=?）
     * 2. 转 MenuTreeVO
     * 3. 按 parentId 分组
     * 4. 从根节点递归构建树
     *
     * ⚠️ TenantLineHandler 自动生效 → 不需要手动加 tenantId 条件
     *   → lambdaQuery().list() → 自动拼 WHERE tenant_id = ? → 只查当前租户数据
     */
    @Override
    public List<MenuTreeVO> getMenuTree() {
        // 1. 查所有菜单（租户隔离自动生效）
        List<Menu> allMenus = lambdaQuery()
                .eq(Menu::getStatus, 0)          // 只查正常状态的菜单
                .orderByAsc(Menu::getSort)       // 按 sort 排序
                .list();

        if (CollUtil.isEmpty(allMenus)) {
            return List.of();
        }

        // 2. 转 MenuTreeVO
        List<MenuTreeVO> voList = allMenus.stream()
                .map(this::toMenuTreeVO)
                .toList();

        // 3. 按 parentId 分组
        Map<Long, List<MenuTreeVO>> parentMap = voList.stream()
                .collect(Collectors.groupingBy(MenuTreeVO::getParentId));

        // 4. 从根节点(parentId=0)开始递归构建树
        return buildTree(parentMap, MybatisConstant.ROOT_PARENT_ID);
    }

    /**
     * 按角色查菜单权限标识列表
     *
     * 用于 AuthFilter 权限检查：
     *   用户有角色 → 角色有菜单 → 菜单有 permission → 用户的权限标识列表
     *
     * 1. 从 RoleMenu 查出角色拥有的菜单ID列表
     * 2. 批量查 Menu → 过滤出 type=2(按钮) → 取 permission 字段
     * 3. 返回权限标识列表（如 ["sys:user:add", "sys:user:edit", ...]）
     *
     * ⚠️ 只取 type=2(按钮) 的 permission → 目录和菜单没有 permission
     */
    @Override
    public List<String> getPermissionCodesByRoleIds(List<Long> roleIds) {
        if (CollUtil.isEmpty(roleIds)) {
            return List.of();
        }

        // 1. 从 RoleMenu 查菜单ID
        List<Long> menuIds = roleMenuService.lambdaQuery()
                .in(RoleMenu::getRoleId, roleIds)
                .select(RoleMenu::getMenuId)
                .list()
                .stream()
                .map(RoleMenu::getMenuId)
                .toList();

        if (CollUtil.isEmpty(menuIds)) {
            return List.of();
        }

        // 2. 批量查 Menu → 过滤 type=2 → 取 permission
        return lambdaQuery()
                .in(Menu::getId, menuIds)
                .eq(Menu::getMenuType, 2)          // 只取按钮类型（有 permission 的）
                .eq(Menu::getStatus, 0)            // 只取正常状态
                .isNotNull(Menu::getPermission)    // permission 不能为 null
                .select(Menu::getPermission)
                .list()
                .stream()
                .map(Menu::getPermission)
                .toList();
    }

    // ===== 辅助方法 =====

    /**
     * Menu → MenuTreeVO 转换
     */
    private MenuTreeVO toMenuTreeVO(Menu menu) {
        MenuTreeVO vo = new MenuTreeVO();
        vo.setId(menu.getId());
        vo.setParentId(menu.getParentId());
        vo.setMenuName(menu.getMenuName());
        vo.setMenuCode(menu.getMenuCode());
        vo.setMenuType(menu.getMenuType());
        vo.setPath(menu.getPath());
        vo.setComponent(menu.getComponent());
        vo.setIcon(menu.getIcon());
        vo.setSort(menu.getSort());
        vo.setVisible(menu.getVisible());
        vo.setPermission(menu.getPermission());
        vo.setChildren(new ArrayList<>());       // 子节点列表 → 构建树时填充
        return vo;
    }

    /**
     * 递归构建菜单树
     *
     * @param parentMap  按 parentId 分组的菜单 Map
     * @param parentId   当前父节点ID
     * @return           当前父节点下的子树列表
     */
    private List<MenuTreeVO> buildTree(Map<Long, List<MenuTreeVO>> parentMap, Long parentId) {
        List<MenuTreeVO> children = parentMap.get(parentId);
        if (CollUtil.isEmpty(children)) {
            return List.of();
        }
        // 递归 → 每个子节点再查自己的子节点
        for (MenuTreeVO child : children) {
            child.setChildren(buildTree(parentMap, child.getId()));
        }
        return children;
    }
}
```

### 7.5 UserRoleService.java — 接口

文件：`kunlun-auth/src/main/java/com/kunlun/auth/service/UserRoleService.java`

```java
package com.kunlun.auth.service;

import com.kunlun.auth.model.entity.UserRole;
import com.kunlun.common.mybatis.service.BaseService;

/** 用户-角色关联服务 — CRUD 操作 */
public interface UserRoleService extends BaseService<UserRole> {
}
```

### 7.6 UserRoleServiceImpl.java — 实现

文件：`kunlun-auth/src/main/java/com/kunlun/auth/service/impl/UserRoleServiceImpl.java`

```java
package com.kunlun.auth.service.impl;

import com.kunlun.auth.mapper.UserRoleMapper;
import com.kunlun.auth.model.entity.UserRole;
import com.kunlun.auth.service.UserRoleService;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import org.springframework.stereotype.Service;

/** 用户-角色关联服务实现 — 继承 BaseServiceImpl 即有全部 CRUD */
@Service
public class UserRoleServiceImpl extends BaseServiceImpl<UserRoleMapper, UserRole> implements UserRoleService {
}
```

### 7.7 RoleMenuService.java — 接口

文件：`kunlun-auth/src/main/java/com/kunlun/auth/service/RoleMenuService.java`

```java
package com.kunlun.auth.service;

import com.kunlun.auth.model.entity.RoleMenu;
import com.kunlun.common.mybatis.service.BaseService;

/** 角色-菜单关联服务 — CRUD 操作 */
public interface RoleMenuService extends BaseService<RoleMenu> {
}
```

### 7.8 RoleMenuServiceImpl.java — 实现

文件：`kunlun-auth/src/main/java/com/kunlun/auth/service/impl/RoleMenuServiceImpl.java`

```java
package com.kunlun.auth.service.impl;

import com.kunlun.auth.mapper.RoleMenuMapper;
import com.kunlun.auth.model.entity.RoleMenu;
import com.kunlun.auth.service.RoleMenuService;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import org.springframework.stereotype.Service;

/** 角色-菜单关联服务实现 — 继承 BaseServiceImpl 即有全部 CRUD */
@Service
public class RoleMenuServiceImpl extends BaseServiceImpl<RoleMenuMapper, RoleMenu> implements RoleMenuService {
}
```

### 逐段解释

```
为什么 RoleServiceImpl 注入 UserRoleService 和 RoleMenuService 而不是直接注入 Mapper？
  → 角色的业务方法（assignMenus / assignRoleToUser）操作的是关联表
  → 关联表的 CRUD 通过 Service 操作 → 不是直接用 Mapper
  → 原因：BaseServiceImpl 继承 ServiceImpl → 有 saveBatch / lambdaUpdate 等方法
  → Mapper 只有 BaseMapper → 方法少 → 不够用
  → 通过 Service → 用 BaseServiceImpl 的方法 → 更丰富

  ⚠️ 注入的是接口（UserRoleService / RoleMenuService）→ 不是实现类
  → Spring 自动注入实现类 → 解耦 → 符合依赖倒置原则

为什么 assignMenus 用"全量替换"策略？
  前端传菜单ID列表 [1, 2, 3] → 表示"这个角色拥有菜单1/2/3的权限"
  → 不需要逐条对比 → 先删旧的 → 再全插新的 → 简单可靠
  → 缺点：每次都删+插 → 数据量大时效率低 → 但菜单数量通常几十个 → 不影响

  → @Transactional 保证：删+插在一个事务里 → 不怕删了没插 → 权限不丢失

为什么 assignRoleToUser 用"单条插入"策略？
  → 一个用户可以逐步加多个角色 → 不是一次性替换 → 每次加一个
  → 防重复分配 → 先查 UserRole 是否存在 → 不存在才插入
  → 如果是"全量替换" → 每次分配一个角色都要删旧的全插 → 不合理

菜单树构建为什么用"Map分组+递归"而不是"递归SQL"？
  → 递归SQL（MySQL 8 CTE / Oracle CONNECT BY）→ 数据库依赖强 → 不是所有数据库支持
  → Map分组+递归 → 纯Java → 不依赖数据库特性 → 移植性好
  → 性能：一次查出所有菜单 → O(n) 分组 → O(n) 递归 → 整体 O(n)
  → 菜单数量通常几十到几百 → O(n) 够快

getPermissionCodesByRoleIds 的作用：
  → AuthFilter 权限检查用
  → 用户登录 → SecurityContext 有 userId → 查用户角色 → 查角色菜单 → 取 permission 列表
  → permission 列表缓存到 SecurityContext → 权限检查时直接比对

  → 只取 type=2(按钮) 的 permission → 目录和菜单没有 permission → 不需要检查

⚠️ ObjectUtil.equal() — 规则4（禁止手写判空）：
  ObjectUtil.equal(dto.getParentId(), MybatisConstant.ROOT_PARENT_ID)
  → 代替 dto.getParentId() != null && dto.getParentId().equals(MybatisConstant.ROOT_PARENT_ID)
  → Hutool 的 ObjectUtil.equal 内部调用 Objects.equals → 安全 → null 不报错
```

---

## 8. UserService 增强 — getUserInfo

### 8.1 UserService.java — 加 getUserInfo 方法

文件：`kunlun-auth/src/main/java/com/kunlun/auth/service/UserService.java`

在现有接口上加 `getUserInfo` 方法：

```java
package com.kunlun.auth.service;

import com.kunlun.auth.model.dto.LoginDTO;
import com.kunlun.auth.model.dto.RegisterDTO;
import com.kunlun.auth.model.entity.User;
import com.kunlun.auth.model.vo.LoginVO;
import com.kunlun.auth.model.vo.UserInfoVO;
import com.kunlun.common.mybatis.service.BaseService;

/**
 * 用户服务接口 — extends BaseService<User> 自动拥有 CRUD 方法
 */
public interface UserService extends BaseService<User> {

    /** 注册 — 返回新用户ID */
    Long register(RegisterDTO dto);

    /** 登录 — 返回 Token + 用户信息 */
    LoginVO login(LoginDTO dto);

    /** 获取当前用户信息 — 用户 + 角色 + 权限标识列表 */
    UserInfoVO getUserInfo(Long userId);
}
```

### 8.2 UserServiceImpl.java — 实现 getUserInfo

文件：`kunlun-auth/src/main/java/com/kunlun/auth/service/impl/UserServiceImpl.java`

在现有实现类上加 `getUserInfo` 方法：

```java
package com.kunlun.auth.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.crypto.digest.BCrypt;
import com.kunlun.auth.model.dto.LoginDTO;
import com.kunlun.auth.model.dto.RegisterDTO;
import com.kunlun.auth.model.entity.Role;
import com.kunlun.auth.model.entity.User;
import com.kunlun.auth.enums.AuthErrorCode;
import com.kunlun.auth.service.RoleService;
import com.kunlun.auth.service.MenuService;
import com.kunlun.auth.service.UserService;
import com.kunlun.auth.model.vo.LoginVO;
import com.kunlun.auth.model.vo.UserInfoVO;
import com.kunlun.common.core.exception.BizAssert;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import com.kunlun.common.security.util.JwtUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 用户服务实现 — 增强 getUserInfo
 *
 * ⚠️ 注入 RoleService 和 MenuService → 查角色和权限
 *   → 不直接注入 UserRoleService / RoleMenuService → 通过 RoleService / MenuService 聚合
 *   → getUserInfo 的逻辑：查用户 → 查角色 → 查权限 → 组装 VO
 */
@Service
@RequiredArgsConstructor
public class UserServiceImpl extends BaseServiceImpl<com.kunlun.auth.mapper.UserMapper, User> implements UserService {

    private final JwtUtil jwtUtil;
    private final RoleService roleService;
    private final MenuService menuService;

    /**
     * 注册 — 不变（步骤14的代码）
     */
    @Override
    public Long register(RegisterDTO dto) {
        long count = lambdaQuery()
                .eq(User::getUsername, dto.getUsername())
                .count();
        BizAssert.isTrue(count == 0, AuthErrorCode.USERNAME_EXISTS);

        User user = new User();
        user.setUsername(dto.getUsername());
        user.setPassword(BCrypt.hashpw(dto.getPassword()));
        user.setRealName(dto.getRealName());
        user.setPhone(dto.getPhone());
        user.setStatus(0);

        save(user);
        return user.getId();
    }

    /**
     * 登录 — 不变（步骤14的代码）
     */
    @Override
    public LoginVO login(LoginDTO dto) {
        User user = lambdaQuery()
                .eq(User::getUsername, dto.getUsername())
                .one();
        BizAssert.notNull(user, AuthErrorCode.USERNAME_OR_PASSWORD_WRONG);

        boolean ok = BCrypt.checkpw(dto.getPassword(), user.getPassword());
        BizAssert.isTrue(ok, AuthErrorCode.USERNAME_OR_PASSWORD_WRONG);

        BizAssert.isTrue(user.getStatus() == 0, AuthErrorCode.ACCOUNT_DISABLED);

        String token = jwtUtil.generateToken(user.getId(), user.getRealName(), user.getTenantId());

        LoginVO vo = new LoginVO();
        vo.setToken(token);
        vo.setUserId(user.getId());
        vo.setUserName(user.getRealName());
        vo.setTenantId(user.getTenantId());
        return vo;
    }

    /**
     * 获取当前用户信息 — 用户 + 角色 + 权限标识列表
     *
     * 1. 查用户 → BizAssert 校验
     * 2. 查用户的所有角色 → List<Role>
     * 3. 取角色ID列表 → 查权限标识 → List<String>
     * 4. 组装 UserInfoVO
     *
     * ⚠️ 权限标识列表的用途：
     *   → 前端拿到 permissions 列表 → 根据 "sys:user:add" 显示/隐藏"新增用户"按钮
     *   → AuthFilter 权限检查 → 比对当前用户的 permissions 和接口要求的 permission
     */
    @Override
    public UserInfoVO getUserInfo(Long userId) {
        // 1. 查用户
        User user = getById(userId);
        BizAssert.notNull(user, AuthErrorCode.USER_NOT_FOUND);

        // 2. 查用户的所有角色
        List<Role> roles = roleService.getUserRoles(userId);

        // 3. 查权限标识列表（按角色查菜单的 permission）
        List<String> permissions;
        if (CollUtil.isNotEmpty(roles)) {
            List<Long> roleIds = roles.stream()
                    .map(Role::getId)
                    .toList();
            permissions = menuService.getPermissionCodesByRoleIds(roleIds);
        } else {
            permissions = List.of();
        }

        // 4. 组装 UserInfoVO
        UserInfoVO vo = new UserInfoVO();
        vo.setUserId(user.getId());
        vo.setUserName(user.getRealName());
        vo.setTenantId(user.getTenantId());
        vo.setUsername(user.getUsername());
        vo.setRoles(roles.stream()
                .map(Role::getRoleCode)
                .toList());
        vo.setPermissions(permissions);
        return vo;
    }
}
```

### 逐段解释

```
getUserInfo 的链路：
  getById(userId) → User
  → roleService.getUserRoles(userId) → List<Role>
  → roles → roleIds → menuService.getPermissionCodesByRoleIds(roleIds) → List<String>
  → 组装 UserInfoVO

UserInfoVO 返回什么？
  userId → 用户ID
  userName → 用户姓名
  tenantId → 租户ID
  username → 用户名（登录名）
  roles → 角色编码列表 → 如 ["ADMIN", "TEACHER"]
  permissions → 权限标识列表 → 如 ["sys:user:add", "sys:user:edit", "sys:user:delete"]

前端怎么用？
  roles → 渲染菜单（管理员看全部菜单，教师看部分菜单）
  permissions → 显示/隐藏按钮（有 sys:user:add → 显示"新增"按钮）

⚠️ CollUtil.isNotEmpty(roles) — 规则4（禁止手写判空）：
  → 不写 roles != null && !roles.isEmpty()
  → 用 Hutool → 简洁 → 安全
```

---

## 9. DTO / VO

### 9.1 RoleCreateDTO.java — 角色创建入参

文件：`kunlun-auth/src/main/java/com/kunlun/auth/model/dto/RoleCreateDTO.java`

```java
package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 角色创建入参 — 加校验注解（步骤15的校验框架生效）
 *
 * ⚠️ roleName 和 roleCode 的区别：
 *   roleName → 展示名称 → 用户看的 → 如"管理员"
 *   roleCode → 编码标识 → 程序用的 → 如"ADMIN" → 唯一约束
 */
@Data
public class RoleCreateDTO {

    /** 角色名称 — 不能为空 */
    @NotBlank(message = "角色名称不能为空")
    @Size(max = 50, message = "角色名称最多50字符")
    private String roleName;

    /** 角色编码 — 不能为空，只允许字母数字下划线 */
    @NotBlank(message = "角色编码不能为空")
    @Size(min = 2, max = 50, message = "角色编码长度必须在2-50之间")
    @jakarta.validation.constraints.Pattern(regexp = "^[A-Z_]+$", message = "角色编码只允许大写字母和下划线")
    private String roleCode;

    /** 备注 — 可选 */
    private String remark;
}
```

### 9.2 MenuCreateDTO.java — 菜单创建入参

文件：`kunlun-auth/src/main/java/com/kunlun/auth/model/dto/MenuCreateDTO.java`

```java
package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 菜单/权限创建入参 — 加校验注解
 *
 * ⚠️ parentId 默认 0 → 顶级目录 → 用 @NotNull 保证不为 null（Long 类型用 @NotNull）
 * ⚠️ menuType 必须传 → 0=目录 1=菜单 2=按钮 → 用 @NotNull 保证
 */
@Data
public class MenuCreateDTO {

    /** 父节点ID — 0=顶级，其他值=子菜单 */
    @NotNull(message = "父节点ID不能为null")
    private Long parentId;

    /** 菜单/权限名称 — 不能为空 */
    @NotBlank(message = "菜单名称不能为空")
    @Size(max = 50, message = "菜单名称最多50字符")
    private String menuName;

    /** 菜单/权限编码 — 不能为空 */
    @NotBlank(message = "菜单编码不能为空")
    @Size(max = 100, message = "菜单编码最多100字符")
    private String menuCode;

    /** 类型：0目录 1菜单 2按钮 — 必须传 */
    @NotNull(message = "菜单类型不能为null")
    private Integer menuType;

    /** 路由路径 — type=1菜单才需要，可选 */
    private String path;

    /** 前端组件路径 — type=1菜单才需要，可选 */
    private String component;

    /** 图标 — 可选 */
    private String icon;

    /** 是否可见：0隐藏 1显示 — 可选，默认1 */
    private Integer visible;

    /** 权限标识 — type=2按钮才需要，可选 */
    private String permission;
}
```

### 9.3 AssignMenuDTO.java — 角色分配菜单入参

文件：`kunlun-auth/src/main/java/com/kunlun/auth/model/dto/AssignMenuDTO.java`

```java
package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 角色分配菜单入参 — 角色ID + 菜单ID列表
 *
 * ⚠️ menuIds 可以是空列表 → 表示"清空角色的所有菜单权限"
 *   → 不加 @NotEmpty → 允许空列表 → 全量替换时传空列表 = 清空
 */
@Data
public class AssignMenuDTO {

    /** 角色ID — 必须传 */
    @NotNull(message = "角色ID不能为null")
    private Long roleId;

    /** 菜单ID列表 — 全量替换，空列表=清空权限 */
    private List<Long> menuIds;
}
```

### 9.4 AssignRoleDTO.java — 用户分配角色入参

文件：`kunlun-auth/src/main/java/com/kunlun/auth/model/dto/AssignRoleDTO.java`

```java
package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 用户分配角色入参 — 用户ID + 角色ID（单条分配）
 *
 * ⚠️ 为什么是单条分配而不是批量？
 *   → 渐进式开发 → 先做单条 → 够用
 *   → 批量分配将来可加（传 userId + roleIds 列表 → 批量插入 UserRole）
 *   → 但现在先简单 → 一个用户加一个角色 → 逐步加
 */
@Data
public class AssignRoleDTO {

    /** 用户ID — 必须传 */
    @NotNull(message = "用户ID不能为null")
    private Long userId;

    /** 角色ID — 必须传 */
    @NotNull(message = "角色ID不能为null")
    private Long roleId;
}
```

### 9.5 UserInfoVO.java — 用户信息+角色+权限

文件：`kunlun-auth/src/main/java/com/kunlun/auth/model/vo/UserInfoVO.java`

```java
package com.kunlun.auth.model.vo;

import lombok.Data;

import java.util.List;

/**
 * 用户信息 VO — 包含角色和权限标识列表
 *
 * 前端拿到这个 VO 后：
 *   roles → 渲染菜单（不同角色看不同菜单）
 *   permissions → 显示/隐藏按钮（不同权限看不同按钮）
 *   userId / userName / tenantId → 展示用户信息
 */
@Data
public class UserInfoVO {

    /** 用户ID */
    private Long userId;

    /** 用户姓名 */
    private String userName;

    /** 租户ID */
    private Long tenantId;

    /** 用户名（登录名） */
    private String username;

    /** 角色编码列表 — 如 ["ADMIN", "TEACHER"] */
    private List<String> roles;

    /** 权限标识列表 — 如 ["sys:user:add", "sys:user:edit"] */
    private List<String> permissions;
}
```

### 9.6 MenuTreeVO.java — 菜单树节点

文件：`kunlun-auth/src/main/java/com/kunlun/auth/model/vo/MenuTreeVO.java`

```java
package com.kunlun.auth.model.vo;

import lombok.Data;

import java.util.List;

/**
 * 菜单树节点 VO — 前端渲染菜单树用
 *
 * 和 Menu 实体的区别：
 *   Menu 实体 → 数据库映射 → 有审计字段（createBy/updateBy等）
 *   MenuTreeVO → 前端展示 → 只保留前端需要的字段 + children 子节点列表
 *   → 不把审计字段暴露给前端 → 数据安全
 */
@Data
public class MenuTreeVO {

    /** 菜单ID */
    private Long id;

    /** 父节点ID */
    private Long parentId;

    /** 菜单名称 */
    private String menuName;

    /** 菜单编码 */
    private String menuCode;

    /** 类型：0目录 1菜单 2按钮 */
    private Integer menuType;

    /** 路由路径 */
    private String path;

    /** 前端组件路径 */
    private String component;

    /** 图标 */
    private String icon;

    /** 排序号 */
    private Integer sort;

    /** 是否可见 */
    private Integer visible;

    /** 权限标识 */
    private String permission;

    /** 子节点列表 — 递归构建树时填充 */
    private List<MenuTreeVO> children;
}
```

---

## 10. Controller — 3 个 RBAC Controller

### 10.1 RoleController.java — 角色 CRUD + 分配菜单 + 分配用户

文件：`kunlun-auth/src/main/java/com/kunlun/auth/controller/RoleController.java`

```java
package com.kunlun.auth.controller;

import com.kunlun.auth.model.dto.AssignMenuDTO;
import com.kunlun.auth.model.dto.AssignRoleDTO;
import com.kunlun.auth.model.dto.RoleCreateDTO;
import com.kunlun.auth.model.entity.Role;
import com.kunlun.auth.service.RoleService;
import com.kunlun.common.core.response.Result;
import com.kunlun.common.log.annotation.AuditLog;
import com.kunlun.common.log.enums.OperationType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 角色管理接口 — CRUD + 分配菜单 + 分配用户
 */
@Tag(name = "角色管理", description = "角色 CRUD / 分配菜单 / 分配用户")
@RestController
@RequestMapping("/role")
@RequiredArgsConstructor
public class RoleController {

    private final RoleService roleService;

    @Operation(summary = "创建角色")
    @AuditLog(module = "角色", value = "创建角色", type = OperationType.INSERT)
    @PostMapping
    public Result<Long> createRole(@Valid @RequestBody RoleCreateDTO dto) {
        return Result.success(roleService.createRole(dto));
    }

    @Operation(summary = "查询角色详情")
    @GetMapping("/{id}")
    public Result<Role> getRole(@PathVariable Long id) {
        return Result.success(roleService.getById(id));
    }

    @Operation(summary = "查询角色列表")
    @GetMapping("/list")
    public Result<List<Role>> listRoles() {
        return Result.success(roleService.list());
    }

    @Operation(summary = "分配菜单给角色")
    @AuditLog(module = "角色", value = "分配菜单给角色", type = OperationType.UPDATE)
    @PostMapping("/assignMenus")
    public Result<Void> assignMenus(@Valid @RequestBody AssignMenuDTO dto) {
        roleService.assignMenus(dto);
        return Result.success();
    }

    @Operation(summary = "分配角色给用户")
    @AuditLog(module = "角色", value = "分配角色给用户", type = OperationType.UPDATE)
    @PostMapping("/assignUser")
    public Result<Void> assignRoleToUser(@Valid @RequestBody AssignRoleDTO dto) {
        roleService.assignRoleToUser(dto.getUserId(), dto.getRoleId());
        return Result.success();
    }
}
```

### 10.2 MenuController.java — 菜单 CRUD + 菜单树

文件：`kunlun-auth/src/main/java/com/kunlun/auth/controller/MenuController.java`

```java
package com.kunlun.auth.controller;

import com.kunlun.auth.model.dto.MenuCreateDTO;
import com.kunlun.auth.model.entity.Menu;
import com.kunlun.auth.service.MenuService;
import com.kunlun.auth.model.vo.MenuTreeVO;
import com.kunlun.common.core.response.Result;
import com.kunlun.common.log.annotation.AuditLog;
import com.kunlun.common.log.enums.OperationType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 菜单/权限管理接口 — CRUD + 菜单树
 */
@Tag(name = "菜单管理", description = "菜单/权限 CRUD / 菜单树")
@RestController
@RequestMapping("/menu")
@RequiredArgsConstructor
public class MenuController {

    private final MenuService menuService;

    @Operation(summary = "创建菜单/权限")
    @AuditLog(module = "菜单", value = "创建菜单", type = OperationType.INSERT)
    @PostMapping
    public Result<Long> createMenu(@Valid @RequestBody MenuCreateDTO dto) {
        return Result.success(menuService.createMenu(dto));
    }

    @Operation(summary = "查询菜单详情")
    @GetMapping("/{id}")
    public Result<Menu> getMenu(@PathVariable Long id) {
        return Result.success(menuService.getById(id));
    }

    @Operation(summary = "查询菜单列表")
    @GetMapping("/list")
    public Result<List<Menu>> listMenus() {
        return Result.success(menuService.list());
    }

    @Operation(summary = "获取菜单树 — 前端渲染菜单用")
    @GetMapping("/tree")
    public Result<List<MenuTreeVO>> getMenuTree() {
        return Result.success(menuService.getMenuTree());
    }
}
```

### 10.3 UserController.java — getUserInfo

文件：`kunlun-auth/src/main/java/com/kunlun/auth/controller/UserController.java`

```java
package com.kunlun.auth.controller;

import com.kunlun.auth.service.UserService;
import com.kunlun.auth.model.vo.UserInfoVO;
import com.kunlun.common.core.response.Result;
import com.kunlun.common.security.context.SecurityContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户信息接口 — 获取当前登录用户信息（用户+角色+权限）
 *
 * ⚠️ 从 SecurityContext 取 userId → 不需要前端传 userId
 *   → 防止前端篡改 userId → 只能查自己的信息 → 安全
 */
@Tag(name = "用户信息", description = "获取当前登录用户信息")
@RestController
@RequestMapping("/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @Operation(summary = "获取当前用户信息 — 用户+角色+权限")
    @GetMapping("/info")
    public Result<UserInfoVO> getUserInfo() {
        Long userId = SecurityContext.getUserId();
        return Result.success(userService.getUserInfo(userId));
    }
}
```

### 逐段解释

```
为什么 UserController 从 SecurityContext 取 userId？
  → 不让前端传 userId → 防篡改
  → 如果前端能传 userId → 用户A可以传用户B的 userId → 看到B的角色和权限
  → 从 SecurityContext 取 → 只能查自己 → 安全

  → 前端调用 /user/info → AuthFilter 已经解析 Token → SecurityContext 有 userId
  → getUserInfo() → 直接取 → 不需要参数 → 安全

RoleController 的接口一览：
  POST /role            → 创建角色
  GET  /role/{id}       → 查角色详情
  GET  /role/list       → 查角色列表
  POST /role/assignMenus → 分配菜单给角色
  POST /role/assignUser  → 分配角色给用户

MenuController 的接口一览：
  POST /menu            → 创建菜单/权限
  GET  /menu/{id}       → 查菜单详情
  GET  /menu/list       → 查菜单列表
  GET  /menu/tree       → 获取菜单树

UserController 的接口一览：
  GET  /user/info       → 获取当前用户信息（用户+角色+权限）

⚠️ @AuditLog → 所有写操作（创建角色/分配菜单/分配角色）都记录审计日志
  → 读操作（查询）不记录 → 查不影响数据 → 不审计
  → 符合审计合规要求 → 只记录"谁做了什么修改"
```

---

## 11. AuthFilter.java — 权限检查增强

文件：`kunlun-auth/src/main/java/com/kunlun/auth/filter/AuthFilter.java`

在步骤14的 AuthFilter 基础上增加权限检查逻辑：

```java
package com.kunlun.auth.filter;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.kunlun.auth.enums.AuthErrorCode;
import com.kunlun.auth.exception.AuthException;
import com.kunlun.auth.service.RoleService;
import com.kunlun.auth.service.MenuService;
import com.kunlun.common.security.constant.SecurityConstant;
import com.kunlun.common.security.context.SecurityContext;
import com.kunlun.common.security.util.JwtUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.util.List;
import java.util.Set;

/**
 * 认证过滤器 — 增强：Token解析 + 权限检查
 *
 * 步骤14版：解析 Token → SecurityContext（不检查权限）
 * 步骤16版：解析 Token → SecurityContext → 查用户权限 → 检查接口权限
 *
 * ⚠️ 权限检查策略（简单版）：
 *   1. 白名单 → 放行（不解析 Token）
 *   2. 有 Token → 解析 → SecurityContext → 查用户权限列表 → 缓存到请求属性
 *   3. 非 API 接口（如静态资源）→ 放行
 *   4. API 接口 → 检查用户是否拥有对应权限标识
 *      → 有 → 放行
 *      → 没有 → 抛 PERMISSION_DENIED(1043)
 *
 * ⚠️ 权限标识匹配规则：
 *   接口权限标识 → 从请求路径推导 → 如 /role/list → "sys:role:list"
 *   → 简单版：权限标识 = 请求路径中的模块 + 操作
 *   → 精确版将来可加（Controller 方法上标注 @RequirePermission）
 *
 * ⚠️ 渐进式设计：
 *   当前权限检查是"简单版" → 能覆盖基本场景
 *   → 不追求完美 → 先跑起来 → 后续迭代优化
 */
@Component
@RequiredArgsConstructor
public class AuthFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final RoleService roleService;
    private final MenuService menuService;

    /**
     * 白名单 — 不需要 Token 就能访问的路径
     */
    private static final List<String> WHITE_LIST = List.of(
            "/auth/login",
            "/auth/register",
            "/doc.html",
            "/swagger-ui",
            "/v3/api-docs",
            "/webjars",
            "/favicon.ico"
    );

    /**
     * 权限检查豁免路径 — 需要 Token 但不需要检查权限
     *   如：获取用户信息 → 任何登录用户都能查自己的信息 → 不需要权限标识
     */
    private static final List<String> PERMISSION_SKIP_LIST = List.of(
            "/user/info",
            "/role/list",
            "/menu/list",
            "/menu/tree"
    );

    /**
     * 请求属性键名 — 权限标识列表缓存到请求属性 → Controller 可以取
     */
    private static final String ATTR_PERMISSIONS = "userPermissions";

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws jakarta.servlet.ServletException, java.io.IOException {
        String uri = request.getRequestURI();

        try {
            // 1. 白名单 → 直接放行
            if (isWhitelisted(uri)) {
                filterChain.doFilter(request, response);
                return;
            }

            // 2. 解析 Token → 设置 SecurityContext
            String authHeader = request.getHeader(SecurityConstant.HEADER_AUTHORIZATION);
            if (StrUtil.isNotBlank(authHeader) && authHeader.startsWith(SecurityConstant.TOKEN_PREFIX)) {
                String token = authHeader.substring(SecurityConstant.TOKEN_PREFIX_LENGTH);
                jwtUtil.setContextFromToken(token);

                // 3. 查用户权限 → 缓存到请求属性
                Long userId = SecurityContext.getUserId();
                if (userId != null) {
                    List<String> permissions = loadUserPermissions(userId);
                    request.setAttribute(ATTR_PERMISSIONS, permissions);
                }
            }

            // 4. 权限检查 → 非豁免路径需要检查
            if (!isPermissionSkipped(uri) && SecurityContext.getUserId() != null) {
                checkPermission(uri, request);
            }

            filterChain.doFilter(request, response);
        } finally {
            SecurityContext.clear();
        }
    }

    /**
     * 加载用户权限标识列表
     *
     * 1. 查用户角色
     * 2. 查角色对应的权限标识
     * 3. 返回权限标识列表
     *
     * ⚠️ 将来可以缓存到 Redis → 避免每次请求都查数据库
     *   → 渐进式：先查DB → 够用 → 后续加缓存优化性能
     */
    private List<String> loadUserPermissions(Long userId) {
        List<com.kunlun.auth.model.entity.Role> roles = roleService.getUserRoles(userId);
        if (CollUtil.isEmpty(roles)) {
            return List.of();
        }
        List<Long> roleIds = roles.stream()
                .map(com.kunlun.auth.model.entity.Role::getId)
                .toList();
        return menuService.getPermissionCodesByRoleIds(roleIds);
    }

    /**
     * 权限检查 — 比对用户权限和接口所需权限
     *
     * ⚠️ 简单版：从 URI 推导权限标识
     *   URI = /role/assignMenus → 权限标识 = "sys:role:assignMenus"
     *   → 推导规则：sys + 第1段路径 + 第2段路径
     *   → 如 /role/list → sys:role:list
     *   → 如 /menu/tree → sys:menu:tree
     *
     * ⚠️ 将来的精确版：
     *   Controller 方法上加 @RequirePermission("sys:role:assignMenus")
     *   → 注解标注精确权限标识 → 不从 URI 推导 → 更准确
     *   → 渐进式：先用简单版 → 够用 → 后续加注解
     */
    private void checkPermission(String uri, HttpServletRequest request) {
        List<String> permissions = (List<String>) request.getAttribute(ATTR_PERMISSIONS);

        // 管理员角色(ADMIN) → 超级权限 → 拥有所有权限 → 放行
        // ⚠️ 从角色列表检查 → 不是从权限标识检查
        List<com.kunlun.auth.model.entity.Role> roles = roleService.getUserRoles(SecurityContext.getUserId());
        boolean isAdmin = roles.stream()
                .anyMatch(role -> StrUtil.equals(role.getRoleCode(), "ADMIN"));
        if (isAdmin) {
            return;
        }

        // 从 URI 推导权限标识
        String requiredPermission = derivePermissionFromUri(uri);

        // 没有对应权限标识的接口 → 放行（不是所有接口都需要权限检查）
        if (StrUtil.isBlank(requiredPermission)) {
            return;
        }

        // 检查用户权限列表是否包含所需权限
        if (CollUtil.isEmpty(permissions) || !permissions.contains(requiredPermission)) {
            throw new AuthException(AuthErrorCode.PERMISSION_DENIED);
        }
    }

    /**
     * 从 URI 推导权限标识
     *
     * URI → 权限标识 推导规则：
     *   /role/assignMenus → sys:role:assignMenus
     *   /menu/tree → sys:menu:tree
     *   /user/info → sys:user:info（但 /user/info 在 PERMISSION_SKIP_LIST → 不检查）
     *
     * ⚠️ 推导规则简单 → 前缀 "sys:" + 路径段拼接
     *   → 不够精确 → 但渐进式开发 → 先够用 → 后续优化
     */
    private String derivePermissionFromUri(String uri) {
        // 去掉前缀 "/" → "role/assignMenus"
        String path = StrUtil.removePrefix(uri, "/");
        if (StrUtil.isBlank(path)) {
            return "";
        }

        // 分割路径段 → ["role", "assignMenus"]
        String[] segments = path.split("/");
        if (segments.length < 2) {
            // 只有1段（如 /role）→ 不推导权限 → 放行
            return "";
        }

        // 拼接权限标识 → "sys:role:assignMenus"
        return "sys:" + segments[0] + ":" + segments[1];
    }

    /**
     * 判断 URI 是否在白名单（前缀匹配）
     */
    private boolean isWhitelisted(String uri) {
        for (String prefix : WHITE_LIST) {
            if (uri.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 判断 URI 是否在权限豁免列表（精确匹配）
     */
    private boolean isPermissionSkipped(String uri) {
        for (String skip : PERMISSION_SKIP_LIST) {
            if (uri.equals(skip)) {
                return true;
            }
        }
        return false;
    }
}
```

### 逐段解释

```
权限检查的三层过滤：

第1层 — 白名单（WHITE_LIST）：
  /auth/login /auth/register → 不需要 Token → 放行
  /doc.html /swagger-ui → 文档 → 放行

第2层 — 权限豁免（PERMISSION_SKIP_LIST）：
  /user/info → 任何登录用户都能查自己 → 不需要特定权限 → 放行
  /role/list /menu/list → 查看列表 → 不改变数据 → 放行（将来可以收紧）
  → 需要 Token → 但不需要权限标识

第3层 — 权限检查：
  其他接口 → 需要 Token + 权限标识
  → /role/assignMenus → 需要 sys:role:assignMenus 权限 → 检查
  → 没有 → 抛 PERMISSION_DENIED(1043)

ADMIN 角色的超级权限：
  ADMIN 角色 → 拥有所有权限 → 不需要逐条检查 → 放行
  → 方便管理员操作 → 不需要给管理员逐个分配权限
  → 检查方式：角色列表中是否有 roleCode="ADMIN" → 有 → 放行

权限标识的推导规则：
  URI → 权限标识
  /role/assignMenus → sys:role:assignMenus
  /menu/tree → sys:menu:tree
  → 前缀 "sys:" + 第1段(模块) + 第2段(操作)
  → 简单推导 → 不100%精确 → 但渐进式 → 先够用

将来优化方向：
  1. Controller 方法加 @RequirePermission("sys:role:assignMenus") → 精确标注
  2. 权限缓存到 Redis → 避免每次查数据库
  3. 权限豁免列表从配置文件读取 → 不硬编码
  → 渐进式：当前版本能跑 → 后续迭代 → 不一次做到位

⚠️ request.setAttribute(ATTR_PERMISSIONS, permissions)：
  权限列表缓存到请求属性 → checkPermission 时从属性取 → 不需要再查DB
  → 一个请求只查一次 → 减少DB查询
  → 权限列表在 SecurityContext.clear() 之前就查好了 → 请求结束 → 属性也清除

⚠️ StrUtil.equals() / StrUtil.removePrefix() — 规则4（禁止手写判空）：
  StrUtil.equals(role.getRoleCode(), "ADMIN") → 代替 roleCode != null && roleCode.equals("ADMIN")
  StrUtil.removePrefix(uri, "/") → 代替 uri.substring(1)（如果 uri 不以 "/" 开头 → 不截取）
  → Hutool → 安全 → null 不报错
```

---

## 12. AuthFilter 白名单更新

步骤14 的 AuthFilter 白名单只有 `/auth/login` 和 `/auth/register` 等。步骤16 新增了 `/role/list`、`/menu/list`、`/menu/tree` 到权限豁免列表（PERMISSION_SKIP_LIST），以及 `/user/info`。

这些新增路径不在 WHITE_LIST（它们需要 Token），但在 PERMISSION_SKIP_LIST（不需要权限标识）。所以它们仍然需要 Token 才能访问，只是不需要特定权限。

```
三种路径的访问规则：

WHITE_LIST（不需要 Token）：
  /auth/login → 任何人都能调 → 注册/登录是公开接口
  /auth/register → 任何人都能调
  /doc.html → 文档是公开的
  /swagger-ui → 文档是公开的

PERMISSION_SKIP_LIST（需要 Token，不需要权限）：
  /user/info → 登录用户都能查自己 → 不需要"sys:user:info"权限
  /role/list → 登录用户都能查角色列表 → 不需要"sys:role:list"权限
  /menu/list → 登录用户都能查菜单列表 → 不需要"sys:menu:list"权限
  /menu/tree → 登录用户都能查菜单树 → 不需要"sys:menu:tree"权限

需要权限的接口（需要 Token + 权限标识）：
  /role/assignMenus → 需要 sys:role:assignMenus 权限
  /role/assignUser → 需要 sys:role:assignUser 权限
  POST /role → 需要 sys:role:create 权限（推导）
  POST /menu → 需要 sys:menu:create 权限（推导）
```

---

## 13. 验证

### 13.1 编译验证

```bash
cd backend
mvn compile
```

看到 `BUILD SUCCESS` → 编译通过。

### 13.2 前提准备

```
1. 跑 4 个 SQL 文件 → 建好 sys_role / sys_menu / sys_user_role / sys_role_menu 表
2. 启动 kunlun-auth 服务
```

### 13.3 初始化数据脚本

先插入基础角色和菜单数据，方便测试：

```sql
USE kunlun;

-- ===== 初始化角色 =====
-- tenant_id 暂用 1（将来多租户时每个租户有自己的角色）

INSERT INTO sys_role (id, tenant_id, role_name, role_code, status, remark) VALUES
(1, 1, '管理员', 'ADMIN', 0, '系统管理员，拥有所有权限'),
(2, 1, '教师', 'TEACHER', 0, '教师角色'),
(3, 1, '学生', 'STUDENT', 0, '学生角色');

-- ===== 初始化菜单/权限（树形结构）=====

-- 一级目录：系统管理
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, sort, visible, status, permission) VALUES
(100, 1, 0, '0', '系统管理', 'sys_system', 0, '/system', NULL, 'setting', 1, 1, 0, NULL);

-- 二级菜单：用户管理
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, sort, visible, status, permission) VALUES
(101, 1, 100, '0,100', '用户管理', 'sys_user', 1, '/system/user', 'system/user/index', 'user', 1, 1, 0, NULL);

-- 三级按钮：新增用户
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, sort, visible, status, permission) VALUES
(1011, 1, 101, '0,100,101', '新增用户', 'sys_user_add', 2, NULL, NULL, NULL, 1, 1, 0, 'sys:user:add');

-- 三级按钮：编辑用户
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, sort, visible, status, permission) VALUES
(1012, 1, 101, '0,100,101', '编辑用户', 'sys_user_edit', 2, NULL, NULL, NULL, 2, 1, 0, 'sys:user:edit');

-- 二级菜单：角色管理
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, sort, visible, status, permission) VALUES
(102, 1, 100, '0,100', '角色管理', 'sys_role', 1, '/system/role', 'system/role/index', 'peoples', 2, 1, 0, NULL);

-- 三级按钮：创建角色
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, sort, visible, status, permission) VALUES
(1021, 1, 102, '0,100,102', '创建角色', 'sys_role_create', 2, NULL, NULL, NULL, 1, 1, 0, 'sys:role:create');

-- 三级按钮：分配菜单
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, sort, visible, status, permission) VALUES
(1022, 1, 102, '0,100,102', '分配菜单给角色', 'sys_role_assignMenus', 2, NULL, NULL, NULL, 2, 1, 0, 'sys:role:assignMenus');

-- 三级按钮：分配用户
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, sort, visible, status, permission) VALUES
(1023, 1, 102, '0,100,102', '分配角色给用户', 'sys_role_assignUser', 2, NULL, NULL, NULL, 3, 1, 0, 'sys:role:assignUser');

-- 二级菜单：菜单管理
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, sort, visible, status, permission) VALUES
(103, 1, 100, '0,100', '菜单管理', 'sys_menu', 1, '/system/menu', 'system/menu/index', 'tree-table', 3, 1, 0, NULL);

-- 三级按钮：创建菜单
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, sort, visible, status, permission) VALUES
(1031, 1, 103, '0,100,103', '创建菜单', 'sys_menu_create', 2, NULL, NULL, NULL, 1, 1, 0, 'sys:menu:create');

-- ===== 管理员角色拥有所有菜单权限 =====
INSERT INTO sys_role_menu (id, tenant_id, role_id, menu_id) VALUES
(1, 1, 1, 100),
(2, 1, 1, 101),
(3, 1, 1, 1011),
(4, 1, 1, 1012),
(5, 1, 1, 102),
(6, 1, 1, 1021),
(7, 1, 1, 1022),
(8, 1, 1, 1023),
(9, 1, 1, 103),
(10, 1, 1, 1031);

-- ===== 给 admin 用户分配管理员角色 =====
-- 假设步骤14注册的 admin 用户 ID 为 1（实际需要查 sys_user 表确认）
INSERT INTO sys_user_role (id, tenant_id, user_id, role_id) VALUES
(1, 1, 1, 1);
```

> ⚠️ 注意：admin 用户 ID 可能不是 1（雪花ID是随机19位数），需要先查 `SELECT id FROM sys_user WHERE username = 'admin'` 确认，再更新 `sys_user_role` 的 `user_id`。

### 13.4 功能验证

**① 创建角色**
```
POST http://localhost:8081/role
Content-Type: application/json
Authorization: Bearer <管理员Token>

{ "roleName": "班主任", "roleCode": "HEAD_TEACHER", "remark": "班主任角色" }
```
期望返回：`{ "code": 200, "data": <角色ID> }`

**② 查角色列表**
```
GET http://localhost:8081/role/list
Authorization: Bearer <管理员Token>
```
期望返回：`{ "code": 200, "data": [{ "roleName": "管理员", "roleCode": "ADMIN" }, ...] }`

**③ 分配菜单给角色**
```
POST http://localhost:8081/role/assignMenus
Content-Type: application/json
Authorization: Bearer <管理员Token>

{ "roleId": <角色ID>, "menuIds": [100, 101, 1011] }
```
期望返回：`{ "code": 200, "msg": "操作成功" }`

**④ 分配角色给用户**
```
POST http://localhost:8081/role/assignUser
Content-Type: application/json
Authorization: Bearer <管理员Token>

{ "userId": <用户ID>, "roleId": <角色ID> }
```
期望返回：`{ "code": 200, "msg": "操作成功" }`

**⑤ 获取菜单树**
```
GET http://localhost:8081/menu/tree
Authorization: Bearer <管理员Token>
```
期望返回：`{ "code": 200, "data": [{ "menuName": "系统管理", "children": [...], ... }] }`

**⑥ 获取当前用户信息（用户+角色+权限）**
```
GET http://localhost:8081/user/info
Authorization: Bearer <管理员Token>
```
期望返回：
```json
{
  "code": 200,
  "data": {
    "userId": ...,
    "userName": "管理员",
    "username": "admin",
    "tenantId": 1,
    "roles": ["ADMIN"],
    "permissions": ["sys:user:add", "sys:user:edit", "sys:role:create", "sys:role:assignMenus", "sys:role:assignUser", "sys:menu:create"]
  }
}
```

**⑦ 权限检查测试**
```
POST http://localhost:8081/role/assignMenus
Content-Type: application/json
Authorization: Bearer <没有权限的用户Token>

{ "roleId": 1, "menuIds": [100] }
```
期望返回：`{ "code": 1043, "msg": "无操作权限" }`

### 13.5 验证清单

```
✅ kunlun-auth 编译通过（新增 4 实体 + 4 Mapper + 5 Service + 3 Controller）
✅ 4 张 RBAC 表建好（sys_role / sys_menu / sys_user_role / sys_role_menu）
✅ 创建角色成功 → roleCode 租户内唯一（重复创建返回 1031）
✅ 查角色列表成功 → 自动带租户隔离
✅ 分配菜单给角色成功 → sys_role_menu 有数据
✅ 分配角色给用户成功 → sys_user_role 有数据
✅ 获取菜单树成功 → 返回嵌套的树形结构
✅ getUserInfo 返回用户+角色+权限列表
✅ 管理员(ADMIN) → 所有权限接口都放行
✅ 非管理员 → 没有权限 → 返回 PERMISSION_DENIED(1043)
✅ 白名单接口 → 不需要 Token → 正常访问
✅ 审计日志 → 创建角色/分配菜单/分配角色都有记录
✅ 校验框架 → DTO 不合法参数返回 600 + 字段明细（步骤15的能力仍然生效）
```

---

## 14. 下一步预告

**步骤17** — 继续 kunlun-auth 能力扩展或开始第二个服务：

可选方向：
1. **退出登录 + Token 缓存** — Redis 缓存 Token → 退出时清除 → 支持踢人下线
2. **权限注解 @RequirePermission** — 精确标注每个接口的权限标识 → 不从 URI 推导
3. **权限缓存到 Redis** — 避免每次请求查数据库 → 提升性能
4. **开始 kunlun-base 服务** — SaaS 核心：租户管理 / 租户配置
5. **开始 kunlun-gateway** — API 网关：统一入口 / 路由 / 限流
