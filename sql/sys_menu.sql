USE kunlun;

-- 菜单/权限表 — 树形结构（目录→菜单→按钮三级）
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
    UNIQUE KEY uk_tenant_menu_code (tenant_id, menu_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='菜单/权限表';
