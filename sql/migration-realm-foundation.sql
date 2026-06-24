-- ============================================================
-- 三 realm 权限地基 — 菜单权限码同步脚本（已有库执行）
-- ============================================================
-- 作用：把菜单模板(tenant_id=0)及各租户已复制菜单的 permission 值
--       统一到 realm 前缀体系（sys:→tenant:，二级菜单补 list 码）
-- 时机：本阶段代码部署后执行（登录时从 sys_menu 读 permission，需先同步）
-- 幂等：可重复执行（已改前缀/已补 list 的行不再命中 WHERE）
--
-- ⚠️ 直接在 DB 执行，不走 MyBatis-Plus → 不受租户拦截器影响 → 改所有 tenant_id 的行（模板+各租户）
-- ⚠️ 配套代码改动：MenuServiceImpl.getPermissionCodesByRoleIds 去掉 menuType=2 限制
--   → 二级菜单 list 码与按钮操作码统一加载进 LoginUser.permissions
-- ============================================================

USE kunlun;

-- 1. 按钮权限码 sys:→tenant: 前缀（用户/角色/菜单操作均属租户域）
UPDATE sys_menu
SET permission = REPLACE(permission, 'sys:', 'tenant:')
WHERE permission LIKE 'sys:%' AND is_deleted = 0;

-- 2. 二级菜单补菜单级 list 码（页面访问权限，原 permission=NULL 或 ''空串）
--    ⚠️ 同时匹配 NULL 和空串 ''：历史数据二级菜单 permission 可能是 ''（非 NULL），
--       单 IS NULL 不匹配空串会漏 → permissions 缺 list 码 → @perm.has('tenant:user:list') false
UPDATE sys_menu SET permission = 'tenant:user:list'
WHERE menu_code = 'sys:user' AND menu_type = 1 AND (permission IS NULL OR permission = '') AND is_deleted = 0;
UPDATE sys_menu SET permission = 'tenant:role:list'
WHERE menu_code = 'sys:role' AND menu_type = 1 AND (permission IS NULL OR permission = '') AND is_deleted = 0;
UPDATE sys_menu SET permission = 'tenant:menu:list'
WHERE menu_code = 'sys:menu' AND menu_type = 1 AND (permission IS NULL OR permission = '') AND is_deleted = 0;

-- 3. 超管角色 code 统一为 super_admin（原 seed-superadmin.sql 用 'ADMIN'，
--    对齐三 realm 设计标准 + PermissionChecker 硬编码 "super_admin"，否则超管通配不触发）
UPDATE sys_role SET role_code = 'super_admin'
WHERE tenant_id = 0 AND role_code = 'ADMIN' AND is_deleted = 0;

-- 验证（执行后人工核对）：
-- SELECT menu_type, menu_code, permission FROM sys_menu
-- WHERE permission IS NOT NULL AND is_deleted = 0
-- ORDER BY menu_type, menu_code;
-- 预期：type=1 有 tenant:user:list/tenant:role:list/tenant:menu:list；type=2 有 tenant:user:add 等
