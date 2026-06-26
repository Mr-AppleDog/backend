-- ============================================================
-- hotfix08：登录模型改 account 全局唯一
-- sys_user / tenant_user：删 username 唯一约束 + 加 phone/email 全局唯一
-- ============================================================
-- 作用：username 降为可重复显示名；phone/email 升为全局唯一登录标识（account）
-- 时机：停服窗口（DB + Java + 前端同步上线）
-- 前置：A-2/B 已执行（sys_user/tenant_user 两表就位，sys_user 无 tenant_id、uk_username 全局唯一）
-- 幂等：DROP/ADD 均用 information_schema 条件判断，可重复执行（MySQL 8.0+ 不支持 DROP/ADD INDEX IF EXISTS，故用 prepared stmt 守卫）
-- ============================================================

USE kunlun;

-- =========== sys_user（平台用户表，无 tenant_id） ===========
-- 删 username 全局唯一约束（username 降为可重复显示名）
SET @exist := (SELECT COUNT(*) FROM information_schema.statistics
               WHERE table_schema = DATABASE() AND table_name = 'sys_user' AND index_name = 'uk_username');
SET @sql := IF(@exist > 0, 'ALTER TABLE sys_user DROP INDEX uk_username', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 加 phone 全局唯一（可空，UNIQUE 索引允许多 NULL → 未填 phone 的用户不冲突）
SET @exist := (SELECT COUNT(*) FROM information_schema.statistics
               WHERE table_schema = DATABASE() AND table_name = 'sys_user' AND index_name = 'uk_phone');
SET @sql := IF(@exist > 0, 'SELECT 1', 'ALTER TABLE sys_user ADD UNIQUE KEY uk_phone (phone)');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 加 email 全局唯一
SET @exist := (SELECT COUNT(*) FROM information_schema.statistics
               WHERE table_schema = DATABASE() AND table_name = 'sys_user' AND index_name = 'uk_email');
SET @sql := IF(@exist > 0, 'SELECT 1', 'ALTER TABLE sys_user ADD UNIQUE KEY uk_email (email)');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;


-- =========== tenant_user（租户用户表，有 tenant_id） ===========
-- 删 (tenant_id, username) 租户内唯一约束
SET @exist := (SELECT COUNT(*) FROM information_schema.statistics
               WHERE table_schema = DATABASE() AND table_name = 'tenant_user' AND index_name = 'uk_tenant_username');
SET @sql := IF(@exist > 0, 'ALTER TABLE tenant_user DROP INDEX uk_tenant_username', 'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 加 phone 全局唯一（不带 tenant_id → 跨所有租户唯一，这是去掉 tenantCode 的关键）
SET @exist := (SELECT COUNT(*) FROM information_schema.statistics
               WHERE table_schema = DATABASE() AND table_name = 'tenant_user' AND index_name = 'uk_phone');
SET @sql := IF(@exist > 0, 'SELECT 1', 'ALTER TABLE tenant_user ADD UNIQUE KEY uk_phone (phone)');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 加 email 全局唯一
SET @exist := (SELECT COUNT(*) FROM information_schema.statistics
               WHERE table_schema = DATABASE() AND table_name = 'tenant_user' AND index_name = 'uk_email');
SET @sql := IF(@exist > 0, 'SELECT 1', 'ALTER TABLE tenant_user ADD UNIQUE KEY uk_email (email)');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;


-- =========== 数据补全：admin 补 account（若 phone/email 为空） ===========
-- ⚠️ 登录改 account 后，admin 必须有 phone 或 email，否则登不了
--    IF 处理 NULL 与空串两种空值（COALESCE 对空串不生效）；WHERE 兜底只更新缺失的行
UPDATE sys_user
SET phone = IF(phone IS NULL OR phone = '', '13800000000', phone),
    email = IF(email IS NULL OR email = '', 'admin@kunlun.com', email)
WHERE username = 'admin' AND is_deleted = 0
  AND (phone IS NULL OR phone = '' OR email IS NULL OR email = '');


-- =========== 验证（手动执行确认） ===========
-- SHOW INDEX FROM sys_user    WHERE Key_name IN ('uk_phone','uk_email');   -- 应见 uk_phone/uk_email，无 uk_username
-- SHOW INDEX FROM tenant_user WHERE Key_name IN ('uk_phone','uk_email');   -- 应见 uk_phone/uk_email，无 uk_tenant_username
-- SELECT username, phone, email FROM sys_user WHERE username='admin';      -- admin 应有 phone/email

-- ⚠️ 执行前检查现有数据（文档 §4 末尾）：
--    SELECT username, phone, email FROM sys_user;          -- 若有用户 phone 和 email 都为空，需先补（否则加 UNIQUE 后登录无 account）
--    SELECT username, phone, email FROM tenant_user;       -- 同上；ADD UNIQUE 前若已有重复 phone/email 会失败，先去重
