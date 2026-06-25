-- ============================================================
-- 三 realm 阶段 A-2：sys_user 拆表 + 数据迁移
-- ============================================================
-- 作用：把"平台用户"和"租户用户"物理分到两张表
--   sys_user → 改名 tenant_user（租户用户，带 tenant_id）
--   新建 sys_user（平台用户，无 tenant_id）
--   平台账号（tenant_id IS NULL 或 =0）迁到新 sys_user
--   建 c_user 占位（Phase 7 C 端用户）
-- 时机：停服窗口执行（SQL + Java 同步上线，中间态 auth 查不到 sys_user 会崩）
-- 不动：sys_role / sys_user_role / sys_role_menu / sys_menu（留 B 分池）
-- 前置：A-1 已执行（BaseEntity 已拆 tenantId）；migration-realm-foundation.sql 已执行（菜单 permission 已 tenant: 前缀、超管 code 已 super_admin）
-- ============================================================

USE kunlun;

-- ① 现有 sys_user 改名 tenant_user（保留全部数据 + tenant_id 列 + 索引）
RENAME TABLE sys_user TO tenant_user;

-- ② 新建平台用户表 sys_user（无 tenant_id 列，username 全局唯一）
CREATE TABLE sys_user (
    id              BIGINT       NOT NULL                 COMMENT '主键（雪花ID）',
    username        VARCHAR(50)  NOT NULL                 COMMENT '用户名（平台全局唯一）',
    password        VARCHAR(100) NOT NULL                 COMMENT '密码（BCrypt加密）',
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
    UNIQUE KEY uk_username (username)                     -- 平台全局唯一（无 tenant_id）
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='平台用户表（无 tenant_id，跨租户）';

-- ③ 平台账号从 tenant_user 迁到新 sys_user
--    平台账号历史 tenant_id 有两种：NULL（建库时未填）和 0（SUPER_TENANT_ID 标记），都要迁
--    id 保留（admin 的 id 不变 → sys_user_role.user_id=adminId 关联不断）
INSERT INTO sys_user (id, username, password, real_name, phone, email, status,
                      create_by, create_by_name, create_time, update_by, update_by_name, update_time, is_deleted)
SELECT id, username, password, real_name, phone, email, status,
       create_by, create_by_name, create_time, update_by, update_by_name, update_time, is_deleted
FROM tenant_user
WHERE tenant_id IS NULL OR tenant_id = 0;

-- ④ 从 tenant_user 删除已迁走的平台账号（tenant_user 只剩租户用户）
DELETE FROM tenant_user WHERE tenant_id IS NULL OR tenant_id = 0;

-- ⑤（可选，建议）tenant_user.tenant_id 改 NOT NULL —— 租户用户必须有租户
--    执行前确认 tenant_user 已无 tenant_id IS NULL 的脏数据（④ 已清）
ALTER TABLE tenant_user MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '租户ID（NOT NULL）';

-- ⑥ 建 c_user 占位空表（Phase 7 C 端用户，每租户一份，租户内手机号唯一）
CREATE TABLE IF NOT EXISTS c_user (
    id          BIGINT       NOT NULL                 COMMENT '主键（雪花ID）',
    tenant_id   BIGINT       NOT NULL                 COMMENT '租户ID',
    phone       VARCHAR(20)  DEFAULT NULL             COMMENT '手机号',
    openid      VARCHAR(64)  DEFAULT NULL             COMMENT '微信 openid',
    unionid     VARCHAR(64)  DEFAULT NULL             COMMENT '微信 unionid',
    nickname    VARCHAR(50)  DEFAULT NULL             COMMENT '昵称',
    status      TINYINT      DEFAULT 0                COMMENT '状态：0正常 1禁用',
    create_time DATETIME     DEFAULT NULL,
    update_time DATETIME     DEFAULT NULL,
    is_deleted  TINYINT      DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_tenant_phone (tenant_id, phone)     -- 租户内手机号唯一，跨租户可重复
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='C端用户表（Phase 7 占位，本步不使用）';

-- ============================================================
-- 验证（执行后人工核对）
-- ============================================================
-- SELECT COUNT(*) FROM sys_user;          -- 平台用户数（应 = 原 tenant_id IS NULL/0 的记录数）
-- SELECT COUNT(*) FROM tenant_user;       -- 租户用户数（应 = 原 sys_user 总数 - 平台用户数）
-- SELECT username FROM sys_user;          -- 应看到 admin 等平台账号
-- SELECT id, username, tenant_id FROM tenant_user WHERE tenant_id IS NULL OR tenant_id = 0;  -- 应为空
