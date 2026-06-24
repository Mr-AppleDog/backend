USE kunlun;

-- 平台菜单模板（tenant_id=0）→ 新租户注册时复制一份到租户
-- ⚠️ 这些记录 tenant_id=0 是模板，不直接给任何租户用
-- id 用固定值便于 parent_id 引用（复制时重新生成新 id，旧 id 仅作 parent 引用）
-- icon 用 Iconify ri:xxx 格式（前端 ArtSvgIcon 渲染，对齐 menu-dialog 图标选择器）

-- 一级目录（path 绝对带 /；目录 component=NULL，前端 menuTransformer 给 Layout）
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, visible, status, sort, permission, create_time) VALUES
  (1001, 0, 0, '0', '系统管理', 'system', 0, '/system', NULL, 'ri:settings-3-line', 1, 0, 1, NULL, NOW()),
  (1002, 0, 0, '0', '应用管理', 'apps', 0, '/apps', NULL, 'ri:apps-2-line', 1, 0, 2, NULL, NOW());

-- 二级菜单（path 相对父级不带 /；component 必须带 / 对齐前端 ComponentLoader 拼接）
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, visible, status, sort, permission, create_time) VALUES
  (1101, 0, 1001, '0,1001', '用户管理', 'sys:user', 1, 'user', '/system/user/index', 'ri:user-line', 1, 0, 1, NULL, NOW()),
  (1102, 0, 1001, '0,1001', '角色管理', 'sys:role', 1, 'role', '/system/role/index', 'ri:user-settings-line', 1, 0, 2, NULL, NOW()),
  (1103, 0, 1001, '0,1001', '菜单管理', 'sys:menu', 1, 'menu', '/system/menu/index', 'ri:menu-2-line', 1, 0, 3, NULL, NOW()),
  (1201, 0, 1002, '0,1002', '套餐选购', 'apps:plan', 1, 'plan', '/apps/plan/index', 'ri:shopping-bag-3-line', 1, 0, 1, NULL, NOW()),
  (1202, 0, 1002, '0,1002', '应用市场', 'apps:market', 1, 'market', '/apps/market/index', 'ri:store-2-line', 1, 0, 2, NULL, NOW());

-- 按钮权限（type=2，parent_id 指向二级菜单）
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, visible, status, sort, permission, create_time) VALUES
  (11011, 0, 1101, '0,1001,1101', '新增用户', 'sys:user:add', 2, NULL, NULL, NULL, 1, 0, 1, 'sys:user:add', NOW()),
  (11012, 0, 1101, '0,1001,1101', '删除用户', 'sys:user:del', 2, NULL, NULL, NULL, 1, 0, 2, 'sys:user:del', NOW());
