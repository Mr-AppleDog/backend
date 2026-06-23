USE kunlun;

-- 套餐-模块矩阵表 — 平台级
CREATE TABLE IF NOT EXISTS sys_plan_module (
    id              BIGINT       NOT NULL                 COMMENT '主键',
    plan_id         BIGINT       NOT NULL                 COMMENT '套餐ID（sys_plan.id）',
    module_code     VARCHAR(50)  NOT NULL                 COMMENT '模块编码（mall/blog/delivery）',
    module_name     VARCHAR(100) DEFAULT NULL             COMMENT '模块名称快照',
    enabled         TINYINT      DEFAULT 1                COMMENT '是否包含：1包含 0不包含',
    create_by       BIGINT       DEFAULT NULL,
    create_by_name  VARCHAR(50)  DEFAULT NULL,
    create_time     DATETIME     DEFAULT NULL,
    update_by       BIGINT       DEFAULT NULL,
    update_by_name  VARCHAR(50)  DEFAULT NULL,
    update_time     DATETIME     DEFAULT NULL,
    is_deleted      TINYINT      DEFAULT 0,
    PRIMARY KEY (id),
    -- 一个套餐下同一模块唯一
    UNIQUE KEY uk_plan_module (plan_id, module_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='套餐-模块功能矩阵';

-- 示例：标准版含商城+博客；高级版含全部
INSERT INTO sys_plan_module (id, plan_id, module_code, module_name, enabled, create_time) VALUES
  (101, 2, 'mall',  '商城', 1, NOW()),
  (102, 2, 'blog',  '博客', 1, NOW()),
  (103, 3, 'mall',  '商城', 1, NOW()),
  (104, 3, 'blog',  '博客', 1, NOW()),
  (105, 3, 'delivery', '跑腿', 1, NOW());
