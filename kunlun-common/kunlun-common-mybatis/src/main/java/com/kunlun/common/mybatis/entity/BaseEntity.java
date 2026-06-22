package com.kunlun.common.mybatis.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 普通实体基类 — 所有非树形的业务实体继承此类
 *
 * 继承关系：
 *   BaseEntity ← 普通实体（用户、订单、配置等）
 *   TreeEntity extends BaseEntity ← 树形实体（菜单、组织、区域等）
 *
 * 字段一览：
 *   id             ← 雪花算法主键
 *   tenantId       ← 租户ID（SaaS隔离）
 *   createBy       ← 创建人ID（审计）
 *   createByName   ← 创建人快照（创建时的姓名）
 *   createTime     ← 创建时间（审计）
 *   updateBy       ← 更新人ID（审计）
 *   updateByName   ← 更新人快照（更新时的姓名）
 *   updateTime     ← 更新时间（审计）
 *   isDeleted      ← 逻辑删除标记
 *
 * 为什么要有快照字段（createByName / updateByName）？
 *   用户可能改名 → 如果只存ID，改名后历史记录显示的姓名会跟着变
 *   快照记录当时的姓名 → 改名不影响历史 → 审计信息准确
 *   快照还避免每次查订单都JOIN用户表 → 直接展示 → 性能好
 *
 * ⚠️ 字段映射规则（驼峰→下划线自动映射）：
 *   id            → id
 *   tenantId      → tenant_id
 *   createBy      → create_by
 *   createByName  → create_by_name
 *   createTime    → create_time
 *   updateBy      → update_by
 *   updateByName  → update_by_name
 *   updateTime    → update_time
 *   isDeleted     → is_deleted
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

    // ===== 租户 =====

    /**
     * 租户ID — 插入时自动填充
     *
     * SaaS数据隔离的核心字段
     * 暂不自动填充，等security模块建好后再加
     */
    @TableField(fill = FieldFill.INSERT)
    private Long tenantId;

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
     * 暂不自动填充，等security模块建好后再加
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
