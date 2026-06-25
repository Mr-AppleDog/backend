-- ============================================================
-- 三 realm 阶段 G：补授双准入租户码菜单（tenant:tenant:list / tenant:plan:list）
-- ============================================================
-- 作用：双准入接口（/v1/tenants/list、/v1/tenants/{id}、/v1/plans/list）要求租户用户
--   permissions 含 tenant:tenant:list/read、tenant:plan:list 才放行（非超管走 @perm.hasAny 命中）。
--   现状菜单模板无这些码 → 租户 tenant_admin 拿不到 → 双准入租户分支永远 false。
--   本脚本：① 模板补"我的租户"/"套餐查看"二级菜单 ② 已注册租户复制 ③ tenant_admin 关联
-- 时机：非停服也可跑（纯 INSERT，幂等）。建议与 B 的 SQL 一起停服跑。
-- 前置：B 的 migration-three-realm-B.sql 已执行（tenant_role/tenant_role_menu 表已建）。
-- 幂等：NOT EXISTS 跳过已存在，可重跑。
-- ============================================================

USE kunlun;

-- =========== ① 菜单模板（tenant_id=0）补双准入租户码二级菜单 ===========

INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, visible, status, sort, permission, create_time)
SELECT UUID_SHORT(), 0, 0, '0', '我的租户', 'tenant:my', 1, 'my-tenant', '/my-tenant/index', 'ri:building-line', 1, 0, 0, 'tenant:tenant:list', NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE tenant_id = 0 AND menu_code = 'tenant:my' AND is_deleted = 0);

INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, visible, status, sort, permission, create_time)
SELECT UUID_SHORT(), 0, 0, '0', '套餐查看', 'tenant:plans', 1, 'my-plans', '/my-plans/index', 'ri:price-tag-3-line', 1, 0, 0, 'tenant:plan:list', NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE tenant_id = 0 AND menu_code = 'tenant:plans' AND is_deleted = 0);

-- =========== ② 已注册租户复制这两条模板菜单（tenant_id 改租户ID）==========
--    新注册租户由 TenantInitServiceImpl.copyTemplateMenus 自动复制；已注册租户在此补

INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, visible, status, sort, permission, create_time)
SELECT UUID_SHORT(), t.id, 0, '0', m.menu_name, m.menu_code, m.menu_type, m.path, m.component, m.icon, m.visible, m.status, m.sort, m.permission, NOW()
FROM sys_tenant t
JOIN sys_menu m ON m.tenant_id = 0 AND m.menu_code IN ('tenant:my', 'tenant:plans') AND m.is_deleted = 0
WHERE t.is_deleted = 0
  AND NOT EXISTS (
      SELECT 1 FROM sys_menu ex WHERE ex.tenant_id = t.id AND ex.menu_code = m.menu_code AND ex.is_deleted = 0
  );

-- =========== ③ 每个租户的 tenant_admin 角色关联这两条菜单 ===========
--    tenant_role.role_code='tenant_admin'（租户超管，应有租户内全部权限）

INSERT INTO tenant_role_menu (id, tenant_id, role_id, menu_id, create_time)
SELECT UUID_SHORT(), r.tenant_id, r.id, m.id, NOW()
FROM tenant_role r
JOIN sys_menu m ON m.tenant_id = r.tenant_id AND m.menu_code IN ('tenant:my', 'tenant:plans') AND m.is_deleted = 0
WHERE r.role_code = 'tenant_admin' AND r.is_deleted = 0
  AND NOT EXISTS (
      SELECT 1 FROM tenant_role_menu ex WHERE ex.tenant_id = r.tenant_id AND ex.role_id = r.id AND ex.menu_id = m.id
  );

-- =========== 验证 ===========
-- SELECT menu_code, permission FROM sys_menu WHERE tenant_id = 0 AND menu_code IN ('tenant:my','tenant:plans');
-- SELECT tenant_id, menu_code FROM sys_menu WHERE menu_code IN ('tenant:my','tenant:plans') ORDER BY tenant_id;
-- SELECT r.tenant_id, r.role_code, m.menu_code
--   FROM tenant_role_menu rm
--   JOIN tenant_role r ON r.id = rm.role_id
--   JOIN sys_menu m ON m.id = rm.menu_id
--   WHERE r.role_code = 'tenant_admin' AND m.menu_code IN ('tenant:my','tenant:plans');
