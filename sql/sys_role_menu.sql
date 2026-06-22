USE kunlun;

-- 角色-菜单关联表 — 多对多中间表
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
    UNIQUE KEY uk_tenant_role_menu (tenant_id, role_id, menu_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色-菜单关联表';
