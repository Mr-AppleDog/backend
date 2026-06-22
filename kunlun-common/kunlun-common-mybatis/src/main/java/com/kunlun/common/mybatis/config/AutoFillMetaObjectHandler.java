package com.kunlun.common.mybatis.config;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.kunlun.common.mybatis.constant.MybatisConstant;
import com.kunlun.common.security.context.SecurityContext;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 自动填充处理器 — 让 BaseEntity / TreeEntity 上的 @TableField(fill) 标注生效
 *
 * 工作原理：
 *   1. 实体上标注了 @TableField(fill = FieldFill.INSERT) 等
 *   2. MyBatis-Plus 执行 INSERT/UPDATE 时，扫描实体上的 fill 标注
 *   3. 找到标注后，调用 MetaObjectHandler 的 insertFill / updateFill 方法
 *   4. Handler 填充值 → MyBatis-Plus 把填充后的值写入 SQL
 *
 * ⚠️ 没有这个Handler → 标注了fill的字段不会被填充 → 值为null
 *
 * 填充策略：
 *   strictInsertFill → 只在字段为null时填充（不覆盖手动值）
 *   strictUpdateFill → 只在字段为null时填充（不覆盖手动值）
 *
 * ⚠️ 审计字段来源 — SecurityContext（ThreadLocal中的当前登录用户信息）
 *   tenantId     ← SecurityContext.getTenantId()
 *   createBy     ← SecurityContext.getUserId()
 *   createByName ← SecurityContext.getUserName()
 *   updateBy     ← SecurityContext.getUserId()
 *   updateByName ← SecurityContext.getUserName()
 *
 * ⚠️ 无登录场景的处理：
 *   SecurityContext.getUserId() == null → 系统初始化/定时任务
 *   → strictInsertFill 只填充null → 字段保持null → 不报错
 *   → 等有登录场景时才填充 → 灵活
 *
 * ⚠️ strictInsertFill 对不存在字段的容错：
 *   普通实体（extends BaseEntity）没有 parentId / ancestors / sort
 *   strictInsertFill 尝试填充 → 实体没有 → 自动跳过 → 不报错
 *   树形实体（extends TreeEntity）有 → 正常填充
 */
@Slf4j
@Component
public class AutoFillMetaObjectHandler implements MetaObjectHandler {

    /**
     * 插入时自动填充
     */
    @Override
    public void insertFill(MetaObject metaObject) {
        log.debug("MyBatis-Plus 自动填充: INSERT操作");

        // ===== 租户 =====

        // tenantId — 从SecurityContext获取当前租户ID
        Long tenantId = SecurityContext.getTenantId();
        this.strictInsertFill(metaObject, "tenantId", Long.class, tenantId);

        // ===== 创建审计（INSERT时填充，不再修改） =====

        // createBy — 从SecurityContext获取当前用户ID
        Long userId = SecurityContext.getUserId();
        this.strictInsertFill(metaObject, "createBy", Long.class, userId);

        // createByName — 从SecurityContext获取当前用户姓名（快照）
        String userName = SecurityContext.getUserName();
        this.strictInsertFill(metaObject, "createByName", String.class, userName);

        // createTime — 创建时间
        this.strictInsertFill(metaObject, "createTime", LocalDateTime.class, LocalDateTime.now());

        // ===== 更新审计（INSERT时首次填充） =====

        // updateBy — 首次插入时 = createBy（同一个人）
        this.strictInsertFill(metaObject, "updateBy", Long.class, userId);

        // updateByName — 首次插入时 = createByName（同一个人的快照）
        this.strictInsertFill(metaObject, "updateByName", String.class, userName);

        // updateTime — 首次插入时 = createTime
        this.strictInsertFill(metaObject, "updateTime", LocalDateTime.class, LocalDateTime.now());

        // ===== TreeEntity 字段（普通实体没有这些字段 → 自动跳过） =====

        // parentId — 默认填0（顶级节点）
        this.strictInsertFill(metaObject, "parentId", Long.class, MybatisConstant.ROOT_PARENT_ID);

        // ancestors — 默认填"0"（顶级节点的祖先路径）
        this.strictInsertFill(metaObject, "ancestors", String.class, MybatisConstant.ROOT_ANCESTORS);

        // sort — 默认填0（排最前）
        this.strictInsertFill(metaObject, "sort", Integer.class, 0);
    }

    /**
     * 更新时自动填充
     */
    @Override
    public void updateFill(MetaObject metaObject) {
        log.debug("MyBatis-Plus 自动填充: UPDATE操作");

        // updateBy — 更新人ID（从SecurityContext获取当前操作人）
        Long userId = SecurityContext.getUserId();
        this.strictUpdateFill(metaObject, "updateBy", Long.class, userId);

        // updateByName — 更新人姓名快照
        String userName = SecurityContext.getUserName();
        this.strictUpdateFill(metaObject, "updateByName", String.class, userName);

        // updateTime — 更新时间
        this.strictUpdateFill(metaObject, "updateTime", LocalDateTime.class, LocalDateTime.now());
    }
}
