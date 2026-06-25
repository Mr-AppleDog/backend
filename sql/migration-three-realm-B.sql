-- ============================================================
-- 三 realm 阶段 B：sys_role / sys_user_role / sys_role_menu 分池
-- ============================================================
-- 作用：把平台角色/关联（tenant_id=0 或 NULL）和租户角色/关联物理分到两套表
--   sys_role → 改名 tenant_role + 新建 sys_role（无 tenant_id）
--   sys_user_role → 改名 tenant_user_role + 新建 sys_user_role（无 tenant_id）
--   sys_role_menu → 改名 tenant_role_menu + 新建 sys_role_menu（无 tenant_id）
--   （sys_menu 不拆 — 菜单暂单表，tenant_id 区分模板/租户复制）
-- 时机：停服窗口（SQL + Java 同步上线）
-- 前置：A-2 已执行（sys_user 已拆，平台 admin 在新 sys_user，id 保留 → sys_user_role.user_id 关联不断）
-- 幂等：不可重跑（RENAME 后表已不存在）— 一次性脚本
-- ============================================================

USE kunlun;

-- =========== sys_role 分池 ===========

-- ① sys_role 改名 tenant_role（保留全部数据 + tenant_id 列）
RENAME TABLE sys_role TO tenant_role;

-- ② 新建平台角色表 sys_role（无 tenant_id，role_code 全局唯一）
CREATE TABLE sys_role (
    id              BIGINT       NOT NULL,
    role_name       VARCHAR(50)  NOT NULL    COMMENT '角色名称',
    role_code       VARCHAR(50)  NOT NULL    COMMENT '角色编码（平台全局唯一）',
    status          TINYINT      DEFAULT 0,
    remark          VARCHAR(200) DEFAULT NULL,
    create_by       BIGINT       DEFAULT NULL,
    create_by_name  VARCHAR(50)  DEFAULT NULL,
    create_time     DATETIME     DEFAULT NULL,
    update_by       BIGINT       DEFAULT NULL,
    update_by_name  VARCHAR(50)  DEFAULT NULL,
    update_time     DATETIME     DEFAULT NULL,
    is_deleted      TINYINT      DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_code (role_code)     -- 无 tenant_id，平台全局唯一
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='平台角色表（无 tenant_id）';

-- ③ 平台角色（super_admin 等，tenant_id IS NULL 或 =0）迁到新 sys_role
INSERT INTO sys_role (id, role_name, role_code, status, remark,
                      create_by, create_by_name, create_time, update_by, update_by_name, update_time, is_deleted)
SELECT id, role_name, role_code, status, remark,
       create_by, create_by_name, create_time, update_by, update_by_name, update_time, is_deleted
FROM tenant_role
WHERE tenant_id IS NULL OR tenant_id = 0;

-- ④ 从 tenant_role 删除平台角色
DELETE FROM tenant_role WHERE tenant_id IS NULL OR tenant_id = 0;

-- ⑤（建议）tenant_role.tenant_id 改 NOT NULL
ALTER TABLE tenant_role MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '租户ID（NOT NULL）';


-- =========== sys_user_role 分池 ===========

-- ⑥ sys_user_role 改名 tenant_user_role
RENAME TABLE sys_user_role TO tenant_user_role;

-- ⑦ 新建平台 用户-角色关联 sys_user_role（无 tenant_id）
CREATE TABLE sys_user_role (
    id              BIGINT       NOT NULL,
    user_id         BIGINT       NOT NULL    COMMENT '平台用户ID（关联 sys_user.id）',
    role_id         BIGINT       NOT NULL    COMMENT '平台角色ID（关联 sys_role.id）',
    create_by       BIGINT       DEFAULT NULL,
    create_by_name  VARCHAR(50)  DEFAULT NULL,
    create_time     DATETIME     DEFAULT NULL,
    update_by       BIGINT       DEFAULT NULL,
    update_by_name  VARCHAR(50)  DEFAULT NULL,
    update_time     DATETIME     DEFAULT NULL,
    is_deleted      TINYINT      DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_role (user_id, role_id)   -- 无 tenant_id
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='平台 用户-角色关联（无 tenant_id）';

-- ⑧ 平台关联（tenant_id IS NULL 或 =0）迁到新 sys_user_role（user_id/role_id 保留，去 tenant_id）
INSERT INTO sys_user_role (id, user_id, role_id,
                           create_by, create_by_name, create_time, update_by, update_by_name, update_time, is_deleted)
SELECT id, user_id, role_id,
       create_by, create_by_name, create_time, update_by, update_by_name, update_time, is_deleted
FROM tenant_user_role
WHERE tenant_id IS NULL OR tenant_id = 0;

-- ⑨ 从 tenant_user_role 删除平台关联
DELETE FROM tenant_user_role WHERE tenant_id IS NULL OR tenant_id = 0;

-- ⑩（建议）tenant_user_role.tenant_id 改 NOT NULL
ALTER TABLE tenant_user_role MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '租户ID（NOT NULL）';


-- =========== sys_role_menu 分池 ===========

-- ⑪ sys_role_menu 改名 tenant_role_menu
RENAME TABLE sys_role_menu TO tenant_role_menu;

-- ⑫ 新建平台 角色-菜单关联 sys_role_menu（无 tenant_id）
CREATE TABLE sys_role_menu (
    id              BIGINT       NOT NULL,
    role_id         BIGINT       NOT NULL    COMMENT '平台角色ID（关联 sys_role.id）',
    menu_id         BIGINT       NOT NULL    COMMENT '菜单ID（关联 sys_menu.id，菜单暂不拆）',
    create_by       BIGINT       DEFAULT NULL,
    create_by_name  VARCHAR(50)  DEFAULT NULL,
    create_time     DATETIME     DEFAULT NULL,
    update_by       BIGINT       DEFAULT NULL,
    update_by_name  VARCHAR(50)  DEFAULT NULL,
    update_time     DATETIME     DEFAULT NULL,
    is_deleted      TINYINT      DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_menu (role_id, menu_id)   -- 无 tenant_id
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='平台 角色-菜单关联（无 tenant_id）';

-- ⑬ 平台角色-菜单关联（tenant_id IS NULL 或 =0）迁到新 sys_role_menu
INSERT INTO sys_role_menu (id, role_id, menu_id,
                           create_by, create_by_name, create_time, update_by, update_by_name, update_time, is_deleted)
SELECT id, role_id, menu_id,
       create_by, create_by_name, create_time, update_by, update_by_name, update_time, is_deleted
FROM tenant_role_menu
WHERE tenant_id IS NULL OR tenant_id = 0;

-- ⑭ 从 tenant_role_menu 删除平台关联
DELETE FROM tenant_role_menu WHERE tenant_id IS NULL OR tenant_id = 0;

-- ⑮（建议）tenant_role_menu.tenant_id 改 NOT NULL
ALTER TABLE tenant_role_menu MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '租户ID（NOT NULL）';

-- =========== 验证 ===========
-- SELECT role_code FROM sys_role;                       -- 应见 super_admin（平台角色）
-- SELECT role_code FROM tenant_role WHERE tenant_id IS NULL OR tenant_id=0;  -- 应为空
-- SELECT user_id, role_id FROM sys_user_role;           -- 平台 admin 的角色关联
-- SELECT role_id, menu_id FROM sys_role_menu;           -- 平台角色-菜单关联
