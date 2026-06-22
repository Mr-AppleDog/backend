-- 建库（如果不存在）
CREATE DATABASE IF NOT EXISTS kunlun DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE kunlun;

-- 租户表 — SaaS 多租户的核心表
-- ⚠️ 此表没有 tenant_id 列！因为 sys_tenant.id 就是其他表里的 tenant_id 值
-- ⚠️ TenantLineHandlerImpl.ignoreTable("sys_tenant") → 此表不受租户隔离
CREATE TABLE IF NOT EXISTS sys_tenant (
    id              BIGINT       NOT NULL                 COMMENT '主键（雪花ID）= 其他表里的 tenant_id',
    tenant_name     VARCHAR(100) NOT NULL                 COMMENT '租户名称（如"清华大学"）',
    tenant_code     VARCHAR(50)  NOT NULL                 COMMENT '租户编码（如"TSINGHUA"），全局唯一',
    contact_name    VARCHAR(50)  DEFAULT NULL             COMMENT '联系人姓名',
    contact_phone   VARCHAR(20)  DEFAULT NULL             COMMENT '联系人电话',
    domain          VARCHAR(200) DEFAULT NULL             COMMENT '自定义域名（可选）',
    license_type    TINYINT      DEFAULT 0                COMMENT '许可证类型：0试用 1标准 2高级',
    status          TINYINT      DEFAULT 0                COMMENT '租户状态：0正常 1暂停 2过期',
    expire_time     DATETIME     DEFAULT NULL             COMMENT '许可证过期时间',
    max_users       INT          DEFAULT 100              COMMENT '用户配额（最大用户数）',
    max_org_depth   INT          DEFAULT 3                COMMENT '组织层级配额（最大深度：3=学校→院系→班级）',
    logo            VARCHAR(500) DEFAULT NULL             COMMENT '租户 Logo URL',
    remark          VARCHAR(200) DEFAULT NULL             COMMENT '备注',
    create_by       BIGINT       DEFAULT NULL             COMMENT '创建人ID',
    create_by_name  VARCHAR(50)  DEFAULT NULL             COMMENT '创建人姓名快照',
    create_time     DATETIME     DEFAULT NULL             COMMENT '创建时间',
    update_by       BIGINT       DEFAULT NULL             COMMENT '更新人ID',
    update_by_name  VARCHAR(50)  DEFAULT NULL             COMMENT '更新人姓名快照',
    update_time     DATETIME     DEFAULT NULL             COMMENT '更新时间',
    is_deleted      TINYINT      DEFAULT 0                COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (id),
    -- ⚠️ tenant_code 全局唯一（跨所有租户） → 没有 tenant_id 在唯一键里
    UNIQUE KEY uk_tenant_code (tenant_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='租户表';
