package com.kunlun.common.mybatis.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.FieldFill;
import lombok.Data;
import lombok.EqualsAndHashCode;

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
 * ⚠️ ancestors（祖先路径）的作用：
 *   ancestors 存从根到当前节点的路径，格式：逗号分隔的ID链
 *   示例：
 *     根菜单         → ancestors = "0"           → parentId = 0
 *     系统管理        → ancestors = "0,1"         → parentId = 1
 *     用户管理        → ancestors = "0,1,100"     → parentId = 100
 *     新增用户        → ancestors = "0,1,100,200" → parentId = 200
 *
 *   查所有后代：WHERE ancestors LIKE '0,1,%' → 一次查出，不需递归SQL
 *   查所有祖先：WHERE id IN (0, 1, 100) → 一次查出，不需递归SQL
 *
 * ⚠️ parentId 插入时默认填充为0（顶级节点）
 *   不写parentId → 自动成为顶级节点
 *   写了parentId → 保留手动的值（strictInsertFill只填充null）
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class TreeEntity extends TenantEntity {

    /**
     * 父节点ID — 插入时默认填充为0（顶级节点）
     *
     * 0 = 根节点（没有父节点）
     * 其他值 = 父节点的ID
     */
    @TableField(fill = FieldFill.INSERT)
    private Long parentId;

    /**
     * 祖先路径 — 从根到当前节点的ID链，逗号分隔
     *
     * 示例：
     *   根节点：ancestors = "0"
     *   二级节点：ancestors = "0,{parentId}"
     *   三级节点：ancestors = "0,{grandParentId},{parentId}"
     *
     * 插入时默认填充为"0"（顶级节点）
     * 业务代码应该根据父节点的ancestors拼接自己的ancestors：
     *   parent.ancestors + "," + parent.id
     */
    @TableField(fill = FieldFill.INSERT)
    private String ancestors;

    /**
     * 同级排序号 — 数字越小排越前
     *
     * 查询时 ORDER BY sort ASC
     * 不设sort → 默认填0 → 排在最前
     */
    @TableField(fill = FieldFill.INSERT)
    private Integer sort;
}
