-- =====================================================================
-- 超管种子 + 按钮权限补全脚本
-- 用途：新库初始化 / 现有库补齐 RBAC 按钮权限码 + 超管角色
-- 背景：步骤16 RBAC 未含超管种子数据，且菜单模板按钮权限项不全
--       → admin 无角色 → permissions 空 → v-auth 把按钮全删（详见 dev/no-superadmin-seed 记忆）
-- 执行：可在任意库状态跑（NOT EXISTS / ON DUPLICATE 防重，幂等）
-- 跑完：admin 重新登录 → 拿到所有权限码 → RBAC 所有按钮可见
-- =====================================================================

USE kunlun;

-- ① 自适应补全缺失的按钮权限菜单（跟随各父菜单 tenant_id，NOT EXISTS 防重）
--    覆盖：角色 add/edit/del/perm、用户 edit/role、菜单 add/edit/delete
--    user add/del（11011/11012）模板已有；此处补的是缺失项，已有的会被 NOT EXISTS 跳过
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, visible, status, sort, permission, create_time)
SELECT UUID_SHORT(),
       parent.tenant_id,
       parent.id,
       CONCAT(parent.ancestors, ',', parent.id),
       b.menu_name, b.menu_code, 2, NULL, NULL, NULL, 1, 0, b.sort, b.permission, NOW()
FROM sys_menu parent
JOIN (
  SELECT '新增角色' AS menu_name, 'sys:role:add'    AS menu_code, 1 AS sort, 'sys:role:add'    AS permission, 'sys:role' AS parent_code UNION ALL
  SELECT '编辑角色',          'sys:role:edit',          2,          'sys:role:edit',          'sys:role' UNION ALL
  SELECT '删除角色',          'sys:role:del',           3,          'sys:role:del',           'sys:role' UNION ALL
  SELECT '分配菜单',          'sys:role:perm',          4,          'sys:role:perm',          'sys:role' UNION ALL
  SELECT '编辑用户',          'sys:user:edit',          3,          'sys:user:edit',          'sys:user' UNION ALL
  SELECT '分配角色',          'sys:user:role',          4,          'sys:user:role',          'sys:user' UNION ALL
  SELECT '新增菜单',          'sys:menu:add',           1,          'sys:menu:add',           'sys:menu' UNION ALL
  SELECT '编辑菜单',          'sys:menu:edit',          2,          'sys:menu:edit',          'sys:menu' UNION ALL
  SELECT '删除菜单',          'sys:menu:delete',        3,          'sys:menu:delete',        'sys:menu'
) b ON parent.menu_code = b.parent_code AND parent.menu_type = 1 AND parent.is_deleted = 0
WHERE NOT EXISTS (
  SELECT 1 FROM sys_menu ex
  WHERE ex.tenant_id = parent.tenant_id
    AND ex.menu_code = b.menu_code
    AND ex.is_deleted = 0
);

-- ② 建超管角色（tenant_id=0 平台租户；已存在则更新名称+code）
INSERT INTO sys_role (id, tenant_id, role_name, role_code, status, remark, create_time)
VALUES (1, 0, '超级管理员', 'super_admin', 0, '平台超管（全权限）', NOW())
ON DUPLICATE KEY UPDATE role_name = VALUES(role_name), role_code = VALUES(role_code), status = 0;

-- ③ admin 关联超管角色（按 username='admin' 自适应找 user_id，已关联则跳过）
INSERT INTO sys_user_role (id, tenant_id, user_id, role_id, create_time)
SELECT UUID_SHORT(), 0, u.id, 1, NOW()
FROM sys_user u
WHERE u.username = 'admin' AND u.is_deleted = 0
  AND NOT EXISTS (
    SELECT 1 FROM sys_user_role ex
    WHERE ex.tenant_id = 0 AND ex.user_id = u.id AND ex.role_id = 1
  );

-- ④ 超管关联全部 tenant_id=0 菜单（含 ① 新补的所有按钮权限码）→ admin 一次性拿到全权限
INSERT INTO sys_role_menu (id, tenant_id, role_id, menu_id, create_time)
SELECT UUID_SHORT(), 0, 1, m.id, NOW()
FROM sys_menu m
WHERE m.tenant_id = 0 AND m.is_deleted = 0
  AND NOT EXISTS (
    SELECT 1 FROM sys_role_menu ex
    WHERE ex.tenant_id = 0 AND ex.role_id = 1 AND ex.menu_id = m.id
  );
