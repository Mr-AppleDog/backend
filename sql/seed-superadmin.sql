-- =====================================================================
-- 超管种子 + 按钮权限补全脚本（B 后版本：平台表无 tenant_id）
-- 用途：新库初始化 / 现有库补齐 RBAC 按钮权限码 + 超管平台角色
-- 背景：B 拆表后 sys_role/sys_user_role/sys_role_menu 为平台表（无 tenant_id 列）
--       → 原 seed 用 tenant_id=0 标记平台数据，重写为去 tenant_id
-- 执行：可在任意库状态跑（NOT EXISTS / ON DUPLICATE 防重，幂等）
-- 前置：migration-three-realm.sql（A-2）+ migration-three-realm-B.sql（B）已执行
-- 跑完：admin 重新登录 → 拿到所有权限码 → RBAC 所有按钮可见
-- =====================================================================

USE kunlun;

-- ① 自适应补全缺失的按钮权限菜单（跟随各父菜单 tenant_id，NOT EXISTS 防重）
--    sys_menu 不拆仍带 tenant_id（0=平台模板，N=租户复制）；按钮权限统一 tenant: 前缀
--    覆盖：角色 add/edit/del/perm、用户 edit/role、菜单 add/edit/delete
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, visible, status, sort, permission, create_time)
SELECT UUID_SHORT(),
       parent.tenant_id,
       parent.id,
       CONCAT(parent.ancestors, ',', parent.id),
       b.menu_name, b.menu_code, 2, NULL, NULL, NULL, 1, 0, b.sort, b.permission, NOW()
FROM sys_menu parent
JOIN (
  SELECT '新增角色' AS menu_name, 'sys:role:add'    AS menu_code, 1 AS sort, 'tenant:role:add'    AS permission, 'sys:role' AS parent_code UNION ALL
  SELECT '编辑角色',          'sys:role:edit',          2,          'tenant:role:edit',          'sys:role' UNION ALL
  SELECT '删除角色',          'sys:role:del',           3,          'tenant:role:del',           'sys:role' UNION ALL
  SELECT '分配菜单',          'sys:role:perm',          4,          'tenant:role:perm',          'sys:role' UNION ALL
  SELECT '编辑用户',          'sys:user:edit',          3,          'tenant:user:edit',          'sys:user' UNION ALL
  SELECT '分配角色',          'sys:user:role',          4,          'tenant:user:role',          'sys:user' UNION ALL
  SELECT '新增菜单',          'sys:menu:add',           1,          'tenant:menu:add',           'sys:menu' UNION ALL
  SELECT '编辑菜单',          'sys:menu:edit',          2,          'tenant:menu:edit',          'sys:menu' UNION ALL
  SELECT '删除菜单',          'sys:menu:delete',        3,          'tenant:menu:delete',        'sys:menu'
) b ON parent.menu_code = b.parent_code AND parent.menu_type = 1 AND parent.is_deleted = 0
WHERE NOT EXISTS (
  SELECT 1 FROM sys_menu ex
  WHERE ex.tenant_id = parent.tenant_id
    AND ex.menu_code = b.menu_code
    AND ex.is_deleted = 0
);

-- ② 建超管平台角色（sys_role 平台表，无 tenant_id；已存在则更新名称+code）
INSERT INTO sys_role (id, role_name, role_code, status, remark, create_time)
VALUES (1, '超级管理员', 'super_admin', 0, '平台超管（全权限）', NOW())
ON DUPLICATE KEY UPDATE role_name = VALUES(role_name), role_code = VALUES(role_code), status = 0;

-- ③ admin 关联超管角色（sys_user_role 平台表，无 tenant_id；admin 在 sys_user）
INSERT INTO sys_user_role (id, user_id, role_id, create_time)
SELECT UUID_SHORT(), u.id, 1, NOW()
FROM sys_user u                                  -- 平台用户表（A-2 后 admin 在此）
WHERE u.username = 'admin' AND u.is_deleted = 0
  AND NOT EXISTS (
    SELECT 1 FROM sys_user_role ex
    WHERE ex.user_id = u.id AND ex.role_id = 1
  );

-- ④ 超管关联全部平台菜单（sys_role_menu 平台表，无 tenant_id；菜单 sys_menu tenant_id=0 模板）
INSERT INTO sys_role_menu (id, role_id, menu_id, create_time)
SELECT UUID_SHORT(), 1, m.id, NOW()
FROM sys_menu m
WHERE m.tenant_id = 0 AND m.is_deleted = 0        -- sys_menu 仍带 tenant_id（不拆），0=平台模板
  AND NOT EXISTS (
    SELECT 1 FROM sys_role_menu ex
    WHERE ex.role_id = 1 AND ex.menu_id = m.id
  );

-- ⑤ admin 补 account（hotfix08：登录改 account 全局唯一，admin 必须有 phone 或 email 才能登录）
--    幂等：IF 处理 NULL 与空串，WHERE 只更新缺失的行；与 migration-hotfix08-account.sql 同义，覆盖"只跑 seed 未跑 migration"的补全路径
UPDATE sys_user
SET phone = IF(phone IS NULL OR phone = '', '13800000000', phone),
    email = IF(email IS NULL OR email = '', 'admin@kunlun.com', email)
WHERE username = 'admin' AND is_deleted = 0
  AND (phone IS NULL OR phone = '' OR email IS NULL OR email = '');
