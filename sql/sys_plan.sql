USE kunlun;

-- 套餐表 — 平台级，所有租户共享
-- ⚠️ 无 tenant_id 列！TenantLineHandlerImpl.ignoreTable() 命中 sys_plan → 不拼接 WHERE
CREATE TABLE IF NOT EXISTS sys_plan (
    id              BIGINT        NOT NULL                 COMMENT '主键（雪花ID）',
    plan_name       VARCHAR(50)   NOT NULL                 COMMENT '套餐名称',
    plan_code       VARCHAR(50)   NOT NULL                 COMMENT '套餐编码（TRIAL/STANDARD/PREMIUM），全局唯一',
    plan_type       TINYINT       DEFAULT 0                COMMENT '许可证类型：0试用 1标准 2高级',
    status          TINYINT       DEFAULT 0                COMMENT '套餐状态：0启用 1停用',
    price           DECIMAL(10,2) DEFAULT 0.00             COMMENT '套餐价格（元）',
    duration_days   INT           DEFAULT 365              COMMENT '套餐时长（天），0=永久',
    max_users       INT           DEFAULT 100              COMMENT '用户配额上限',
    max_storage_mb  INT           DEFAULT 10240            COMMENT '存储配额上限（MB）',
    sort            INT           DEFAULT 0                COMMENT '排序',
    description     VARCHAR(500)  DEFAULT NULL             COMMENT '套餐描述',
    create_by       BIGINT       DEFAULT NULL,
    create_by_name  VARCHAR(50)  DEFAULT NULL,
    create_time     DATETIME     DEFAULT NULL,
    update_by       BIGINT       DEFAULT NULL,
    update_by_name  VARCHAR(50)  DEFAULT NULL,
    update_time     DATETIME     DEFAULT NULL,
    is_deleted      TINYINT      DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_plan_code (plan_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='套餐定义表';

-- 初始化三个基础套餐
INSERT INTO sys_plan (id, plan_name, plan_code, plan_type, status, price, duration_days, max_users, max_storage_mb, sort, description, create_time)
VALUES
  (1, '试用版', 'TRIAL',    0, 0, 0.00,   30,  10,    512, 1, '免费试用30天', NOW()),
  (2, '标准版', 'STANDARD', 1, 0, 99.00, 365, 100,  10240, 2, '标准套餐', NOW()),
  (3, '高级版', 'PREMIUM',  2, 0, 599.00, 0, 1000, 102400, 3, '永久高级套餐', NOW());

-- 步骤21：给租户表加套餐关联列（租户的能力边界由套餐决定）
-- ⚠️ 若已存在该列则跳过此行（MySQL 无 ADD COLUMN IF NOT EXISTS，首次执行即可）
ALTER TABLE sys_tenant ADD COLUMN plan_id BIGINT DEFAULT NULL COMMENT '套餐ID' AFTER license_type;
