-- 建库（如果不存在）
CREATE DATABASE IF NOT EXISTS kunlun DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE kunlun;

-- 用户表
CREATE TABLE IF NOT EXISTS sys_user (
    id              BIGINT       NOT NULL                 COMMENT '主键（雪花ID）',
    tenant_id       BIGINT       DEFAULT NULL             COMMENT '租户ID',
    username        VARCHAR(50)  NOT NULL                 COMMENT '用户名',
    password        VARCHAR(100) NOT NULL                 COMMENT '密码（BCrypt 加密后约60字符）',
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
    -- 租户内用户名唯一（不同租户可以同名）
    UNIQUE KEY uk_tenant_username (tenant_id, username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户表';
