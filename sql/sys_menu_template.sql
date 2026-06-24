USE kunlun;

-- 平台菜单模板（tenant_id=0）→ 新租户注册时复制一份到租户
-- ⚠️ 这些记录 tenant_id=0 是模板，不直接给任何租户用
-- id 用固定值便于 parent_id 引用（复制时重新生成新 id，旧 id 仅作 parent 引用）
-- icon 用 Iconify ri:xxx 格式（前端 ArtSvgIcon 渲染，对齐 menu-dialog 图标选择器）
-- ⚠️ 三 realm 地基：permission 字段带 realm 前缀（tenant:）—— 租户域权限码
--   二级菜单(type=1) permission = 菜单级 list 码（页面访问权限）
--   按钮(type=2)   permission = 操作权限码（add/del/edit/role/perm/delete）

-- 一级目录（path 绝对带 /；目录 component=NULL，前端 menuTransformer 给 Layout）
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, visible, status, sort, permission, create_time) VALUES
  (1001, 0, 0, '0', '系统管理', 'system', 0, '/system', NULL, 'ri:settings-3-line', 1, 0, 1, NULL, NOW()),
  (1002, 0, 0, '0', '应用管理', 'apps', 0, '/apps', NULL, 'ri:apps-2-line', 1, 0, 2, NULL, NOW());

-- 二级菜单（path 相对父级不带 /；component 必须带 / 对齐前端 ComponentLoader 拼接）
-- permission = 菜单级 list 码（页面访问权限，三 realm 地基补；原为 NULL）
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, visible, status, sort, permission, create_time) VALUES
  (1101, 0, 1001, '0,1001', '用户管理', 'sys:user', 1, 'user', '/system/user/index', 'ri:user-line', 1, 0, 1, 'tenant:user:list', NOW()),
  (1102, 0, 1001, '0,1001', '角色管理', 'sys:role', 1, 'role', '/system/role/index', 'ri:user-settings-line', 1, 0, 2, 'tenant:role:list', NOW()),
  (1103, 0, 1001, '0,1001', '菜单管理', 'sys:menu', 1, 'menu', '/system/menu/index', 'ri:menu-2-line', 1, 0, 3, 'tenant:menu:list', NOW()),
  (1201, 0, 1002, '0,1002', '套餐选购', 'apps:plan', 1, 'plan', '/apps/plan/index', 'ri:shopping-bag-3-line', 1, 0, 1, NULL, NOW()),
  (1202, 0, 1002, '0,1002', '应用市场', 'apps:market', 1, 'market', '/apps/market/index', 'ri:store-2-line', 1, 0, 2, NULL, NOW());

-- 按钮权限（type=2，parent_id 指向二级菜单；permission 带 tenant: 前缀）
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, visible, status, sort, permission, create_time) VALUES
  (11011, 0, 1101, '0,1001,1101', '新增用户', 'sys:user:add', 2, NULL, NULL, NULL, 1, 0, 1, 'tenant:user:add', NOW()),
  (11012, 0, 1101, '0,1001,1101', '删除用户', 'sys:user:del', 2, NULL, NULL, NULL, 1, 0, 2, 'tenant:user:del', NOW());

-- 用户管理补充按钮权限（编辑/分配角色；add/del 已在上方 11011/11012）
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, visible, status, sort, permission, create_time) VALUES
  (11013, 0, 1101, '0,1001,1101', '编辑用户', 'sys:user:edit', 2, NULL, NULL, NULL, 1, 0, 3, 'tenant:user:edit', NOW()),
  (11014, 0, 1101, '0,1001,1101', '分配角色', 'sys:user:role', 2, NULL, NULL, NULL, 1, 0, 4, 'tenant:user:role', NOW());

-- 角色管理按钮权限（parent_id=1102）
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, visible, status, sort, permission, create_time) VALUES
  (11021, 0, 1102, '0,1001,1102', '新增角色', 'sys:role:add',  2, NULL, NULL, NULL, 1, 0, 1, 'tenant:role:add',  NOW()),
  (11022, 0, 1102, '0,1001,1102', '编辑角色', 'sys:role:edit', 2, NULL, NULL, NULL, 1, 0, 2, 'tenant:role:edit', NOW()),
  (11023, 0, 1102, '0,1001,1102', '删除角色', 'sys:role:del',  2, NULL, NULL, NULL, 1, 0, 3, 'tenant:role:del',  NOW()),
  (11024, 0, 1102, '0,1001,1102', '分配菜单', 'sys:role:perm', 2, NULL, NULL, NULL, 1, 0, 4, 'tenant:role:perm', NOW());

-- 菜单管理按钮权限（parent_id=1103）
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, visible, status, sort, permission, create_time) VALUES
  (11031, 0, 1103, '0,1001,1103', '新增菜单', 'sys:menu:add',    2, NULL, NULL, NULL, 1, 0, 1, 'tenant:menu:add',    NOW()),
  (11032, 0, 1103, '0,1001,1103', '编辑菜单', 'sys:menu:edit',   2, NULL, NULL, NULL, 1, 0, 2, 'tenant:menu:edit',   NOW()),
  (11033, 0, 1103, '0,1001,1103', '删除菜单', 'sys:menu:delete', 2, NULL, NULL, NULL, 1, 0, 3, 'tenant:menu:delete', NOW());
