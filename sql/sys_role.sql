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
    UNIQUE KEY uk_tenant_role_code (tenant_id, role_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色表';
