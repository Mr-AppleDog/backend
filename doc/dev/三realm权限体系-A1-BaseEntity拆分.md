# 三 realm 权限体系 · 阶段 A-1：BaseEntity 拆分（TenantEntity）

> 📌 **文档性质**：可执行开发步骤文档（遵守规则1「文档先行」）。**用户批准后才能改代码**。
>
> **所属**：三 realm 后续落地第一阶段。前置 = 「地基阶段」（2026-06-24，已完成：Realm 枚举 / LoginUser 加 realm·userType / token 带 permissions / `@perm` 通配 Bean / base `@EnableMethodSecurity` / 接口打 `tenant:`·`platform:` 单准入 / 菜单模板改前缀）。
>
> **设计依据**：`三realm权限体系-设计.md` §2.4（BaseEntity 拆分）、§1.3（平台域无 tenant_id）、§11（渐进步骤）。
>
> **本步不碰表结构、不拆表、不建平台域 Entity** —— 纯 Java 基类重构，可独立 `mvn compile` + 回归验证。

---

## 0. 定位与依赖重排（为什么先做这一步）

设计文档 §11 原列顺序是 `A 拆表 → B 平台域 Entity → C BaseEntity 拆分 → ...`。**本文档把 C（BaseEntity 拆分）提前为 A-1，先于 A 拆表执行**，理由是一条硬依赖链：

```
A-2 拆表后要建平台域 SysUser Entity
  → @TableName("sys_user")，新 sys_user 表【无 tenant_id 列】
  → SysUser 必须 extends【无 tenantId 字段】的 BaseEntity
  → 所以 BaseEntity 必须先拆掉 tenantId（= 本步 A-1）
  → 否则 SysUser extends 现状 BaseEntity（带 tenantId）→ MyBatis-Plus 按字段映射列 → 表无 tenant_id 列 → 报错
```

**为什么 A-1 能独立做、不用等停服窗口**：本步只改 Java 基类与 Entity 的 `extends` 归属，**不改任何表结构**。现状所有表都还有 `tenant_id` 列（`sys_user`/`sys_role`/`sys_menu`/`sys_user_role`/`sys_role_menu` 都带），拆分后：

- 租户域 Entity（`User`/`Role`/`Menu`/`UserRole`/`RoleMenu`）改 `extends TenantEntity` → 仍有 `tenantId` 字段 → 映射 `tenant_id` 列 → **行为不变** ✅
- 平台级 Entity（`Tenant`/`Plan`/`PlanModule`）继续 `extends BaseEntity`（已无 `tenantId`）→ 删掉原来的 `@TableField(exist=false)` workaround → **行为不变**（本来就不映射 `tenant_id`）✅

→ 表结构没动、字段映射没变，`mvn compile` + 全链路回归即可验证。是整个 realm 后续 6 步里**唯一不需要停服迁移窗口**的一步，所以排第一。

> 后续 A-2（拆表+数据迁移）才是停服窗口：SQL 改名 + Java `@TableName`/Mapper 同步切换，中间态不可用，必须一次性上线。A-1 先把 Java 基类地基铺好，A-2 才能直接建无 `tenant_id` 的平台域 Entity。

---

## 1. 前置条件（现状核对）

执行前确认现状（摸底已核对，逐项列出供执行时复核）：

| # | 现状 | 文件 |
|---|------|------|
| 1 | `BaseEntity` 带 `tenantId` 字段（`@TableField(fill=INSERT)`） | `kunlun-common-mybatis/.../entity/BaseEntity.java` |
| 2 | `TreeEntity extends BaseEntity`（带 parentId/ancestors/sort） | `kunlun-common-mybatis/.../entity/TreeEntity.java` |
| 3 | auth 4 Entity `extends BaseEntity`：`User`/`Role`/`UserRole`/`RoleMenu` | `kunlun-auth/.../model/entity/*.java` |
| 4 | `Menu extends TreeEntity`（间接经 TreeEntity→BaseEntity 带 tenantId） | `kunlun-auth/.../model/entity/Menu.java` |
| 5 | base 3 Entity `extends BaseEntity`，且用 `@TableField(exist=false) private Long tenantId;` **排除**继承来的 tenantId（workaround） | `Tenant.java`/`Plan.java`/`PlanModule.java` |
| 6 | `AutoFillMetaObjectHandler` 用 `strictInsertFill(metaObject,"tenantId",...)` 按字段名填，**无字段自动跳过**（注释已说明 parentId 对普通实体跳过） | `kunlun-common-mybatis/.../config/AutoFillMetaObjectHandler.java` |
| 7 | `TenantLineHandlerImpl` 靠 `tenantId==null \|\| tenantId==0` 放行全部表 + `IGNORE_TENANT_TABLES` 集合放行平台表 | `kunlun-common-mybatis/.../config/TenantLineHandlerImpl.java` |
| 8 | `IGNORE_TENANT_TABLES = Set.of("sys_tenant","sys_plan","sys_plan_module")`（不含 sys_user 等） | `MybatisConstant.java` |

> 第 5 项的 workaround 是历史不精确：`Tenant`/`Plan`/`PlanModule` 是平台级表（无 `tenant_id` 列），却继承了带 `tenantId` 的 `BaseEntity`，只好用 `@TableField(exist=false)` 把字段排除。**A-1 拆分后 `BaseEntity` 不再带 `tenantId`，这个 workaround 就能删掉** —— 拆分一举修正。

---

## 2. 本步骤做什么

```
BaseEntity（无 tenantId）                         ← 改：删 tenantId 字段
  ├── TenantEntity extends BaseEntity（+tenantId） ← 新建：租户域基类
  │   └── TreeEntity extends TenantEntity（+parentId/ancestors/sort）  ← 改：extends BaseEntity→TenantEntity
  │       └── Menu                                 ← 不动（间接经 TreeEntity→TenantEntity 拿 tenantId）
  ├── User / Role / UserRole / RoleMenu extends TenantEntity  ← 改：extends BaseEntity→TenantEntity（auth 4 个）
  └── Tenant / Plan / PlanModule extends BaseEntity           ← 不动 extends，删 @TableField(exist=false) tenantId（base 3 个）
```

**改动 11 个文件 + 新建 1 个文件**：

| 文件 | 动作 |
|------|------|
| `BaseEntity.java` | 删 `tenantId` 字段段 + 更新类注释 |
| `TenantEntity.java` | **新建**：`extends BaseEntity` + `tenantId` 字段 |
| `TreeEntity.java` | `extends BaseEntity` → `extends TenantEntity` + 更新注释 |
| `User.java` / `Role.java` / `UserRole.java` / `RoleMenu.java`（auth） | `extends BaseEntity` → `extends TenantEntity`（含 import 改） |
| `Tenant.java` / `Plan.java` / `PlanModule.java`（base） | 删 `@TableField(exist=false) private Long tenantId;` + 相关注释（`extends BaseEntity` 不变） |

**不改的 3 处**（§3.4 说明为什么不改）：
- `AutoFillMetaObjectHandler` —— `strictInsertFill` 容错，平台级 Entity 无 `tenantId` 字段自动跳过
- `TenantLineHandlerImpl` —— 放行逻辑靠 `tenantId==null||0`，拆分后平台用户 `tenantId=null` 仍放行；平台域表加 `IGNORE` 留 A-2
- `MybatisConstant.IGNORE_TENANT_TABLES` —— A-2 拆表后才需要加 `sys_user`/`sys_role` 等平台域表名

---

## 3. 为什么这么做（设计原因）

### 3.1 为什么平台域 Entity 不能 extends 现状 BaseEntity

三 realm 拆表后，平台域 `sys_user`/`sys_role` 表**无 `tenant_id` 列**（设计文档 §1.3：平台用户无租户归属）。MyBatis-Plus 按 Entity 字段映射列：Entity 有 `tenantId` 字段 → 期望表有 `tenant_id` 列 → 表无此列 → `SELECT/INSERT` 报错。

所以平台域 Entity（`SysUser`/`SysRole`，A-2 建）必须 `extends` 一个**无 `tenantId` 字段**的基类 → 即拆分后的 `BaseEntity`。

→ 本步先把 `tenantId` 从 `BaseEntity` 移到 `TenantEntity`，给 A-2 铺地基。

### 3.2 为什么 base 三 Entity 删 workaround 是"修正"而非"改动"

`Tenant`/`Plan`/`PlanModule` 对应的 `sys_tenant`/`sys_plan`/`sys_plan_module` 是平台级表（在 `IGNORE_TENANT_TABLES`，无 `tenant_id` 列）。它们现状 `extends BaseEntity`（带 `tenantId`）+ `@TableField(exist=false)` 排除 —— 是"继承了不想要的字段、再排除"的绕路。

拆分后 `BaseEntity` 无 `tenantId` → 它们 `extends BaseEntity` 天然无 `tenantId` → **workaround 多此一举，删掉**。字段映射行为完全不变（本来就不映射 `tenant_id`）。

### 3.3 为什么 `TreeEntity extends TenantEntity`

`Menu`（`sys_menu`）是租户域表（带 `tenant_id` 列，租户注册时复制模板成租户菜单）。`Menu extends TreeEntity`，要同时拥有「树字段（parentId/ancestors/sort）」和「tenantId」。

Java 单继承下，最干净且符合规则2（不过度抽象）的层次：

```
BaseEntity ← TenantEntity ← TreeEntity ← Menu
```

即 `TreeEntity extends TenantEntity`。这样 `Menu` 经 `TreeEntity→TenantEntity` 自动拿到 `tenantId`，`Menu.java` 一行不改。

> 为什么不新建 `TenantTreeEntity extends TreeEntity`？—— 当前项目唯一的树实体就是 `Menu`（租户域），没有平台级树。多一层 `TenantTreeEntity` 是为不存在的需求抽象，违反规则2。等真出现平台级树（如平台组织树）再拆。`TreeEntity extends TenantEntity` 当前足够，文档标注此决策即可。
>
> **代价**：`TreeEntity` 绑定租户域，未来平台级树不能直接 `extends TreeEntity`（会带 `tenantId`，靠 `null` 不进 SQL 无害但语义不精确）。可接受 —— 平台级树出现时再拆 `TenantTreeEntity` / `PlatformTreeEntity`。

### 3.4 为什么 AutoFill / TenantLine / MybatisConstant 不改

**AutoFillMetaObjectHandler**：填充靠 `strictInsertFill(metaObject, "tenantId", Long.class, tenantId)`。MyBatis-Plus 的 `strictInsertFill` 先判 `metaObject.hasSetter("tenantId")`：有则填、无则跳过（现状注释已说明 `parentId` 对普通实体自动跳过）。拆分后：
- 平台级 Entity（`Tenant`/`Plan`/`PlanModule`，无 `tenantId` 字段）→ `hasSetter` 假 → 跳过，不填、不报错 ✅
- 租户域 Entity（`User`/`Role`/...，经 `TenantEntity` 有 `tenantId`）→ 正常填 ✅

→ **不用改**。

**TenantLineHandlerImpl**：现状放行逻辑 = `tenantId==null || tenantId==0` 放行全部表 + `IGNORE_TENANT_TABLES` 放行平台表。A-1 不动表结构，平台用户登录后 `LoginUser.tenantId` 仍为 `0`（地基阶段现状，Admin 还在 `sys_user` 里 `tenant_id=0`）→ 放行逻辑照常工作。平台域表加 `IGNORE` 要等 A-2 拆表后（新 `sys_user`/`sys_role` 表出现才需要保护）→ **A-1 不改**。

**MybatisConstant.IGNORE_TENANT_TABLES**：同上，A-2 拆表后加平台域表名。**A-1 不改**。

---

## 4. 改动清单（完整代码 + 逐段解释）

### 4.1 `BaseEntity.java`（删 tenantId）

**文件**：`kunlun-common\kunlun-common-mybatis\src\main\java\com\kunlun\common\mybatis\entity\BaseEntity.java`

**改动**：删除「租户」字段段（原第 57-66 行），并更新类顶部注释的「字段一览」与「字段映射规则」去掉 `tenantId`。

改后的完整文件：

```java
package com.kunlun.common.mybatis.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 实体基类 — 所有业务实体的顶层基类
 *
 * 继承关系（三 realm 拆分后）：
 *   BaseEntity（无 tenantId）              ← 平台级实体基类（sys_user/sys_role/sys_tenant/sys_plan 等）
 *   ├── TenantEntity extends BaseEntity（+tenantId）  ← 租户域实体基类（tenant_user/tenant_role/tenant_menu 等）
 *   │   └── TreeEntity extends TenantEntity（+parentId/ancestors/sort）  ← 租户域树基类（sys_menu 等）
 *
 * ⚠️ 平台级 Entity（表无 tenant_id 列）extends 本类（BaseEntity，无 tenantId）
 *    租户域 Entity（表有 tenant_id 列）extends TenantEntity（带 tenantId）
 *    乱继承会导致 MyBatis-Plus 按字段映射列时报错（Entity 有字段、表无列）
 *
 * 字段一览：
 *   id             ← 雪花算法主键
 *   createBy       ← 创建人ID（审计）
 *   createByName   ← 创建人快照（创建时的姓名）
 *   createTime     ← 创建时间（审计）
 *   updateBy       ← 更新人ID（审计）
 *   updateByName   ← 更新人快照（更新时的姓名）
 *   updateTime     ← 更新时间（审计）
 *   isDeleted      ← 逻辑删除标记
 *   （tenantId 移到 TenantEntity，平台级实体不持有）
 *
 * 为什么要有快照字段（createByName / updateByName）？
 *   用户可能改名 → 如果只存ID，改名后历史记录显示的姓名会跟着变
 *   快照记录当时的姓名 → 改名不影响历史 → 审计信息准确
 *   快照还避免每次查订单都JOIN用户表 → 直接展示 → 性能好
 *
 * ⚠️ 字段映射规则（驼峰→下划线自动映射）：
 *   id            → id
 *   createBy      → create_by
 *   createByName  → create_by_name
 *   createTime    → create_time
 *   updateBy      → update_by
 *   updateByName  → update_by_name
 *   updateTime    → update_time
 *   isDeleted     → is_deleted
 *   （tenantId → tenant_id 在 TenantEntity 上）
 */
@Data
public class BaseEntity {

    // ===== 主键 =====

    /**
     * 主键ID — 雪花算法生成
     *
     * IdType.ASSIGN_ID：MyBatis-Plus内置雪花算法
     * 插入时不写id → 自动生成19位Long型ID
     * 不依赖数据库、全局唯一、趋势递增、不可遍历
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    // ===== 创建审计（INSERT时填充，不再修改） =====

    /**
     * 创建人ID — 插入时自动填充
     *
     * 记录谁创建了这条数据，永远不变
     * 暂不自动填充，等security模块建好后再加
     */
    @TableField(fill = FieldFill.INSERT)
    private Long createBy;

    /**
     * 创建人快照 — 插入时自动填充
     *
     * 创建时该用户的姓名（快照），用户改名不影响此值
     * 作用：
     *   1. 前端直接展示"创建人：张三" → 不需要JOIN用户表
     *   2. 用户改名后 → 历史记录仍显示"张三" → 审计准确
     * 暂不自动填充，等security模块建好后再加
     */
    @TableField(fill = FieldFill.INSERT)
    private String createByName;

    /**
     * 创建时间 — 插入时自动填充
     *
     * FieldFill.INSERT：只在INSERT时填充，UPDATE时不修改
     * 创建时间一旦确定就不变
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    // ===== 更新审计（INSERT+UPDATE时填充，每次修改都刷新） =====

    /**
     * 更新人ID — 插入和更新时自动填充
     *
     * 记录最后一次修改的人
     * INSERT时填创建人ID，UPDATE时刷新为当前操作人ID
     * 暂不自动填充，等security模块建好后再加
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updateBy;

    /**
     * 更新人快照 — 插入和更新时自动填充
     *
     * 最后修改时该用户的姓名（快照）
     * INSERT时填创建人姓名，UPDATE时刷新为当前操作人姓名
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private String updateByName;

    /**
     * 更新时间 — 插入和更新时自动填充
     *
     * FieldFill.INSERT_UPDATE：INSERT时填充，UPDATE时刷新
     * 为什么INSERT也要填？→ 首次插入时 updateTime = createTime，不应为null
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    // ===== 逻辑删除 =====

    /**
     * 逻辑删除标记 — 0=未删除，1=已删除
     *
     * Integer类型（不是boolean）：
     *   boolean只能true/false → 和数据库的0/1映射容易混乱
     *   Integer → 0/1/null都能表达 → 更灵活
     *
     * @TableLogic 效果：
     *   deleteById → UPDATE SET is_deleted = 1（假删，数据可恢复）
     *   selectList → 自动拼接 WHERE is_deleted = 0（过滤已删除）
     */
    @TableLogic(value = "0", delval = "1")
    private Integer isDeleted;
}
```

**逐段解释**：
- 删除了原「// ===== 租户 =====」段（`tenantId` 字段 + `@TableField(fill=INSERT)` + 注释）。
- 类注释顶部新增「三 realm 拆分后」继承关系图，明确 `BaseEntity` 是平台级基类、`tenantId` 移到 `TenantEntity`。
- 「字段一览」与「字段映射规则」去掉 `tenantId` 行，补一句指向 `TenantEntity`。
- 其余字段（主键/审计/逻辑删除）一字不动。

---

### 4.2 新建 `TenantEntity.java`

**文件**：`kunlun-common\kunlun-common-mybatis\src\main\java\com\kunlun\common\mybatis\entity\TenantEntity.java`（与 `BaseEntity`/`TreeEntity` 同包）

完整新文件：

```java
package com.kunlun.common.mybatis.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 租户域实体基类 — 属于某个租户的业务实体继承此类
 *
 * 继承关系：
 *   BaseEntity（无 tenantId）              ← 平台级实体基类
 *   └── TenantEntity extends BaseEntity（+tenantId）  ← 本类，租户域实体基类
 *       └── TreeEntity extends TenantEntity（+parentId/ancestors/sort）  ← 租户域树基类
 *
 * ⚠️ 哪些 Entity extends TenantEntity（表有 tenant_id 列）：
 *    auth：User / Role / UserRole / RoleMenu（sys_user/sys_role/sys_user_role/sys_role_menu）
 *    auth：Menu（经 TreeEntity 间接 extends TenantEntity，sys_menu 有 tenant_id）
 *    base：未来 tenant_user 等租户域表（A-2 拆表后）
 *
 * ⚠️ 哪些 Entity extends BaseEntity（表无 tenant_id 列，平台级）：
 *    base：Tenant / Plan / PlanModule（sys_tenant/sys_plan/sys_plan_module）
 *    未来：SysUser / SysRole（A-2 拆表后的平台域 sys_user/sys_role）
 *
 * 为什么从 BaseEntity 拆出 TenantEntity：
 *    平台域表无 tenant_id 列 → 平台 Entity 不能带 tenantId 字段
 *    （MyBatis-Plus 按字段映射列，表无此列报错）
 *    → BaseEntity 去掉 tenantId（平台域基类），TenantEntity 加回 tenantId（租户域基类）
 *
 * tenantId 填充：
 *    @TableField(fill = FieldFill.INSERT) → AutoFillMetaObjectHandler 在 INSERT 时
 *    从 SecurityUtils.getTenantId() 取值填充（strictInsertFill，不覆盖手动值）
 *    平台级 Entity（extends BaseEntity）无此字段 → strictInsertFill 自动跳过，不填不报错
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class TenantEntity extends BaseEntity {

    /**
     * 租户ID — SaaS 数据隔离的核心字段
     *
     * 插入时由 AutoFillMetaObjectHandler 从 SecurityUtils.getTenantId() 自动填充
     * （strictInsertFill 策略：字段为 null 才填，不覆盖手动 set 的值）
     *
     * 平台用户登录后 tenantId 为 null（A-2 拆表后平台域 sys_user 无此列）；
     * 地基阶段现状 Admin 仍为 0（sys_user.tenant_id=0），A-2 拆表后改 null。
     */
    @TableField(fill = FieldFill.INSERT)
    private Long tenantId;
}
```

**逐段解释**：
- `extends BaseEntity`：拿到 id/审计/逻辑删除字段，自己只加 `tenantId`。
- `@EqualsAndHashCode(callSuper = true)`：`equals/hashCode` 纳入父类字段（Lombok 规范，和 `TreeEntity` 一致）。
- `tenantId` 的 `@TableField(fill = FieldFill.INSERT)` 与原 `BaseEntity` 上的注解一字不差 → `AutoFillMetaObjectHandler.insertFill` 里 `strictInsertFill(metaObject,"tenantId",...)` 照常命中。
- 注释把「哪些 extends TenantEntity / 哪些 extends BaseEntity」列清，给后续 A-2 建 `SysUser` 时参考。

---

### 4.3 `TreeEntity.java`（extends 改）

**文件**：`kunlun-common\kunlun-common-mybatis\src\main\java\com\kunlun\common\mybatis\entity\TreeEntity.java`

**改动**：`extends BaseEntity` → `extends TenantEntity`，并更新类顶部注释。

只改两处（其余字段 parentId/ancestors/sort 一字不动）：

第 45-47 行（类声明）：

```java
// 改前
@Data
@EqualsAndHashCode(callSuper = true)
public class TreeEntity extends BaseEntity {

// 改后
@Data
@EqualsAndHashCode(callSuper = true)
public class TreeEntity extends TenantEntity {
```

类顶部注释（第 8-28 行）更新继承关系描述 —— 把「TreeEntity extends BaseEntity」改为「TreeEntity extends TenantEntity」，并把「自动拥有 BaseEntity 的所有字段」列表里 `tenantId` 标注为「经 TenantEntity 继承」：

```java
/**
 * 树形实体基类 — 所有有父子关系的【租户域】业务实体继承此类
 *
 * 继承关系：
 *   BaseEntity ← 平台级实体
 *   TenantEntity extends BaseEntity ← 租户域实体（+tenantId）
 *   TreeEntity extends TenantEntity ← 树形实体（多了 parentId / ancestors / sort）
 *
 * TreeEntity 自动拥有：
 *   id / createBy / createByName / createTime
 *   updateBy / updateByName / updateTime / isDeleted   ← 经 BaseEntity
 *   tenantId                                            ← 经 TenantEntity
 *   + parentId / ancestors / sort                       ← TreeEntity 自有
 *
 * ⚠️ TreeEntity extends TenantEntity：当前唯一的树实体 Menu（sys_menu）是租户域表，
 *    故 TreeEntity 绑定租户域。未来出现平台级树时再拆 TenantTreeEntity / PlatformTreeEntity。
 *
 * 子类示例：
 *   @TableName("sys_menu")
 *   public class Menu extends TreeEntity {
 *       private String name;
 *       // id / tenantId / createBy / ... → 经 BaseEntity/TenantEntity
 *       // parentId / ancestors / sort → 继承自 TreeEntity
 *   }
 *
 * ⚠️ ancestors（祖先路径）的作用：……（原文不变）
 */
```

> 注释里「ancestors 作用」「parentId 默认 0」等说明段保持原文，只改继承关系描述。

**逐段解释**：`TreeEntity extends TenantEntity` 后，`Menu extends TreeEntity` 经 `TreeEntity→TenantEntity→BaseEntity` 自动持有 `tenantId`，`Menu.java` **一行不改**（§4.4 不含 Menu）。

---

### 4.4 auth 4 个 Entity（extends 改）

**文件**：
- `kunlun-auth\src\main\java\com\kunlun\auth\model\entity\User.java`
- `kunlun-auth\src\main\java\com\kunlun\auth\model\entity\Role.java`
- `kunlun-auth\src\main\java\com\kunlun\auth\model\entity\UserRole.java`
- `kunlun-auth\src\main\java\com\kunlun\auth\model\entity\RoleMenu.java`

**每个文件改两处**（以 `User.java` 为例，其余 3 个同理）：

```java
// 改前
import com.kunlun.common.mybatis.entity.BaseEntity;
...
public class User extends BaseEntity {

// 改后
import com.kunlun.common.mybatis.entity.TenantEntity;
...
public class User extends TenantEntity {
```

**逐段解释**：
- 这 4 张表（`sys_user`/`sys_role`/`sys_user_role`/`sys_role_menu`）都带 `tenant_id` 列（摸底确认）→ 对应 Entity 必须持有 `tenantId` → `extends TenantEntity`。
- import 把 `BaseEntity` 换成 `TenantEntity`。若某文件里还显式引用了 `BaseEntity` 类型（如方法签名 `BaseEntity x`），保留两个 import；一般没有，只 `extends` 用到，换一个即可。执行时 `mvn compile` 会暴露遗漏。
- `User.java` 里 `TenantInitServiceImpl` 调的 `user.setTenantId(tenantId)` —— `setTenantId` 现在从 `TenantEntity` 来，仍可用 ✅。
- **`Menu.java` 不改**：它 `extends TreeEntity`，经 §4.3 间接拿到 `tenantId`。

---

### 4.5 base 3 个 Entity（删 tenantId workaround）

**文件**：
- `kunlun-base\src\main\java\com\kunlun\base\model\entity\Tenant.java`
- `kunlun-base\src\main\java\com\kunlun\base\model\entity\Plan.java`
- `kunlun-base\src\main\java\com\kunlun\base\model\entity\PlanModule.java`

**每个文件删一段**（`@TableField(exist=false) private Long tenantId;` + 其上方的解释注释），`extends BaseEntity` 不变。

以 `Tenant.java` 为例（删原第 76-81 行）：

```java
// 删前（文件末尾）
    /** 备注 */
    private String remark;

    /**
     * ⚠️ BaseEntity 的 tenantId 字段 → 在 Tenant 上排除
     * sys_tenant 表不需要 tenant_id 列 → 它本身就是定义 tenant_id 的表
     */
    @TableField(exist = false)
    private Long tenantId;
}

// 删后（文件末尾）
    /** 备注 */
    private String remark;
}
```

`Plan.java` 同理删末尾：

```java
// 删前
    /** 套餐描述 */
    private String description;

    /** 平台级表无 tenant_id 列 → 排除继承来的字段 */
    @TableField(exist = false)
    private Long tenantId;
}

// 删后
    /** 套餐描述 */
    private String description;
}
```

`PlanModule.java` 同理删末尾：

```java
// 删前
    /** 是否包含 — 1=套餐包含此模块 0=不包含 */
    private Integer enabled;

    /** 平台级表无 tenant_id 列 → 排除 */
    @TableField(exist = false)
    private Long tenantId;
}

// 删后
    /** 是否包含 — 1=套餐包含此模块 0=不包含 */
    private Integer enabled;
}
```

**逐段解释**：
- 删字段后，`import com.baomidou.mybatisplus.annotation.TableField;` 若本文件不再有其他 `@TableField` 用到，可一并删掉（`mvn compile` 会提示未使用 import，但未使用 import 不报错，留着无害；`@TableName` 来自另一个 import 不受影响）。执行时按编译器提示清理。
- 三张表 `sys_tenant`/`sys_plan`/`sys_plan_module` 无 `tenant_id` 列（摸底确认 `sys_tenant` 无；`sys_plan`/`sys_plan_module` 在 `IGNORE_TENANT_TABLES` 且注释明示无 `tenant_id` 列）→ Entity 不该有 `tenantId` 字段 → 删 workaround 后映射行为不变。
- `extends BaseEntity` 不变：拆分后 `BaseEntity` 已无 `tenantId`，正合平台级表。

---

### 4.6 不改的三处（确认说明）

| 文件 | 不改原因 |
|------|----------|
| `AutoFillMetaObjectHandler.java` | `strictInsertFill` 按 `hasSetter` 判定：平台级 Entity 无 `tenantId` setter → 跳过；租户域 Entity 有 → 填。天然适配拆分后结构，无需改（§3.4） |
| `TenantLineHandlerImpl.java` | 放行靠 `tenantId==null\|\|0` + `IGNORE` 集合，A-1 不动表结构，逻辑照常。平台域表加 `IGNORE` 留 A-2 |
| `MybatisConstant.java` | `IGNORE_TENANT_TABLES` 现含 `sys_tenant`/`sys_plan`/`sys_plan_module`；A-2 拆出新 `sys_user`/`sys_role` 等平台域表后再加 |

---

## 5. 验证

### 5.1 编译（关键）

```bash
# 根目录全量编译（common-mybatis 改了基类，auth/base 都依赖，必须全量）
mvn -f D:/my/Kunlun/backend/pom.xml compile -q
```

预期：`BUILD SUCCESS`。若失败，大概率是 base 三 Entity 删 `tenantId` 后，某处代码调了 `xxx.getTenantId()`/`xxx.setTenantId()`（`xxx` 为 `Tenant`/`Plan`/`PlanModule` 类型）→ 编译期暴露 → 去掉那处调用即可（平台级对象不该操作 tenantId）。

### 5.2 grep 检查残留（编译前可先跑）

```bash
# base 模块里对 Tenant/Plan/PlanModule 调 getTenantId/setTenantId 的地方
# （应为空；若有则一并改掉）
```

用 Grep 工具搜 `kunlun-base` 下 `\.(get|set)TenantId\(\)` 命中点，人工核对调用方变量类型——若变量是 `Tenant`/`Plan`/`PlanModule`，移除该调用。

### 5.3 启动 + 回归（表结构没变，全链路应正常）

启动 `kunlun-gateway`(8010) + `kunlun-auth`(8081) + `kunlun-base`(8082)，回归地基阶段已走通的链路：

| 验证项 | 操作 | 预期 |
|--------|------|------|
| 平台超管登录 | `POST /auth/v1/auth/login`（admin） | 200，token 含 realm=platform |
| 租户用户登录 | `POST /auth/v1/auth/login`（租户用户） | 200，token 含 realm=tenant |
| 租户注册 | `POST /base/v1/tenants/register` | 200，建租户 + Feign 建 admin/角色/复制菜单 |
| 菜单树 | `GET /auth/v1/menus/tree` | 200，返回当前租户菜单 |
| 用户 CRUD | `GET/POST/PUT/DELETE /auth/v1/users/**` | 200，权限码 `tenant:user:*` 生效 |
| 套餐 | `GET /base/v1/plans/list`、`/subscribe`、`/change` | 200 |

> 这些链路在 A-1 前已走通；A-1 只改 Java 基类继承、字段映射行为不变，回归应全绿。若某链路报错，多半是 `tenantId` 字段迁移引发的 AutoFill/拦截器边界——对照 §3.4 排查。

### 5.4 验证清单

```
✅ mvn compile BUILD SUCCESS
✅ grep 确认 base 模块无 Tenant/Plan/PlanModule.getTenantId()/setTenantId() 残留
✅ admin 登录正常（realm=platform，tenantId=0，@perm 通配）
✅ 租户用户登录正常（realm=tenant，tenantId=N）
✅ 租户注册 + 复制菜单模板正常（Menu 经 TreeEntity→TenantEntity 带 tenantId，复制逻辑不变）
✅ 用户/角色/菜单/套餐 CRUD 全链路 200
```

---

## 6. 风险

1. **base 模块对 tenantId 的残留调用**：删 `Tenant`/`Plan`/`PlanModule` 的 `tenantId` 字段后，若 `TenantServiceImpl`/`PlanServiceImpl` 等调过 `tenant.getTenantId()`，编译报错。属编译期暴露，改掉即可。§5.2 先 grep 排查。
2. **`User.setTenantId` 调用方**：`TenantInitServiceImpl` 里 `user.setTenantId(tenantId)` —— `User extends TenantEntity` 后 `setTenantId` 从 `TenantEntity` 来，仍可用，无风险。
3. **`TreeEntity` 绑定租户域**：§3.3 决策。当前无平台级树，无影响；未来平台级树出现需拆分。已在 `TreeEntity` 注释标注。
4. **`AutoFillMetaObjectHandler` 依赖 `strictInsertFill` 容错**：§3.4 已论证 `hasSetter` 判定跳过无字段 Entity。若 MyBatis-Plus 版本行为有变（极低概率），平台级 Entity INSERT 会尝试填 `tenantId` 报错——执行时以 5.3 回归为准。
5. **本步不引入任何表结构变化** → 无数据迁移风险，可随时回滚（还原 `extends` 与 `tenantId` 字段即可）。

---

## 7. 下一步预告：A-2 拆三表 + 数据迁移

A-1 编译 + 回归通过后，进入 **A-2（停服迁移窗口）**：

- **SQL**：`sys_user`→改名 `tenant_user` + 抽 `tenant_id=0/NULL` 的平台账号到新 `sys_user`（无 `tenant_id` 列）；`sys_role`→`tenant_role` + 新 `sys_role`；`sys_user_role`→`tenant_user_role` + 新 `sys_user_role`；`sys_role_menu`→`tenant_role_menu` + 新 `sys_role_menu`；建 `c_user` 占位空表。落 `sql/migration-three-realm.sql`。
- **Java 同步切换**（与 SQL 同一窗口上线，否则中间态 auth 全崩）：
  - `User`→`TenantUser`（`@TableName("tenant_user")`）+ `UserMapper`→`TenantUserMapper`；新建 `SysUser`/`SysUserMapper`（`@TableName("sys_user")`，`extends BaseEntity` 无 tenantId —— **依赖 A-1 拆好的 BaseEntity**）
  - `UserDetailsServiceImpl` 按 realm 路由（PLATFORM 查 `sys_user`/SysUser，TENANT 查 `tenant_user`/TenantUser）
  - `UserConverter`→`TenantUserConverter` + 新建 `SysUserConverter`
  - `MybatisConstant.IGNORE_TENANT_TABLES` 加平台域表名（`sys_user`/`sys_role`/`sys_user_role`/`sys_role_menu`），防租户用户查询时拼不存在的 `tenant_id` 列
  - `copyTemplateMenus` 仍查 `sys_menu`（菜单暂不拆，§2.3 简化路径），模板 `tenant_id=0` 语义不变
- **平台域放行**：A-2 后平台用户 `LoginUser.tenantId=null`（不再 0），`TenantLineHandlerImpl` 走 `null` 分支放行全部表 —— 符合设计文档 §1.3「平台域放行靠 null，不靠魔数 0」。

> A-2 之后：B 平台域 `Sys*` Service+Controller+权限分池 → D 登录分流（`/v1/auth/platform/login` + tenantCode）→ G base 双准入 + realm 错误码 + `AccessDeniedException` handler → H 端到端验证。任务依赖链已建（见会话 task 列表）。

---

## 8. 执行批准

本文件为**开发步骤文档**（规则1）。**用户批准后**方可按 §4 改动 11 个文件 + 新建 `TenantEntity.java`，按 §5 验证。未批准前不改任何代码。
