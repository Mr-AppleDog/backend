# hotfix02 — 菜单模板数据对齐前端路由约定

> 类型：hotfix（联调菜单路由生成失败修复）。改后端 SQL 模板 + 前端 2 个占位页

> 📌 **文档状态（2026-06-24 核对）**：✅ 与代码一致（sys_menu_template.sql path/component、apps 占位页均落地）。

## 1. 现象
后端菜单数据返回后，前端路由生成报两类错：
- `[路由配置错误] 2级菜单的 path 不能以 / 开头`（用户管理/角色管理/菜单管理/套餐选购/应用市场）
- `[ComponentLoader] 未找到组件: system/user/index`（路径拼成 `../../viewssystem/user/index.vue`，缺斜杠）

## 2. 根因
**都在后端 `sql/sys_menu_template.sql` 的菜单数据，不符合前端 Art Design Pro 路由约定：**

| 字段 | 后端当前 | 前端约定 | 证据 |
|---|---|---|---|
| 二级菜单 `path` | `/system/user`（绝对） | 相对父级，不带 `/` | `MenuProcessor.validateMenuPaths`：非一级 path 以 `/` 开头即报错；`buildFullPath` 自动拼父级 |
| `component` | `system/user/index`（无前导 /） | 必须带前导 `/` | 前端原生路由 `result.ts`：`component: '/result/success'`；`ComponentLoader` 用 `../../views${component}` 拼接，依赖前导 `/` |
| apps 页面 | `/apps/plan`、`/apps/market` | 前端需有对应 vue 文件 | `views/apps/` 目录不存在 → 组件加载不了 |

一级目录 path `/system`、`/apps`（绝对）正确，不动。

## 3. 改动清单

### 文件1：`backend/sql/sys_menu_template.sql`（模板数据修正）
- 二级菜单 `path` 去前导 `/`：`/system/user`→`user`，余同理
- `component` 加前导 `/`：`system/user/index`→`/system/user/index`，余同理
- apps 菜单保留（本次不删）

### 文件2、3：前端占位页（新建）
- `frontend/src/views/apps/plan/index.vue`（套餐选购，步骤23 填实）
- `frontend/src/views/apps/market/index.vue`（应用市场，步骤23 填实）

## 4. 完整改后代码

### 4.1 `sys_menu_template.sql`（完整替换）
```sql
USE kunlun;

-- 平台菜单模板（tenant_id=0）→ 新租户注册时复制一份到租户
-- ⚠️ 这些记录 tenant_id=0 是模板，不直接给任何租户用
-- id 用固定值便于 parent_id 引用（复制时重新生成新 id，旧 id 仅作 parent 引用）

-- 一级目录（path 绝对带 /；目录 component=NULL，前端 menuTransformer 给 Layout）
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, visible, status, sort, permission, create_time) VALUES
  (1001, 0, 0, '0', '系统管理', 'system', 0, '/system', NULL, 'Setting', 1, 0, 1, NULL, NOW()),
  (1002, 0, 0, '0', '应用管理', 'apps', 0, '/apps', NULL, 'Grid', 1, 0, 2, NULL, NOW());

-- 二级菜单（path 相对父级不带 /；component 必须带 / 对齐前端 ComponentLoader 拼接）
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, visible, status, sort, permission, create_time) VALUES
  (1101, 0, 1001, '0,1001', '用户管理', 'sys:user', 1, 'user', '/system/user/index', 'User', 1, 0, 1, NULL, NOW()),
  (1102, 0, 1001, '0,1001', '角色管理', 'sys:role', 1, 'role', '/system/role/index', 'UserFilled', 1, 0, 2, NULL, NOW()),
  (1103, 0, 1001, '0,1001', '菜单管理', 'sys:menu', 1, 'menu', '/system/menu/index', 'Menu', 1, 0, 3, NULL, NOW()),
  (1201, 0, 1002, '0,1002', '套餐选购', 'apps:plan', 1, 'plan', '/apps/plan/index', 'Shop', 1, 0, 1, NULL, NOW()),
  (1202, 0, 1002, '0,1002', '应用市场', 'apps:market', 1, 'market', '/apps/market/index', 'Shop', 1, 0, 2, NULL, NOW());

-- 按钮权限（type=2，parent_id 指向二级菜单）
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, visible, status, sort, permission, create_time) VALUES
  (11011, 0, 1101, '0,1001,1101', '新增用户', 'sys:user:add', 2, NULL, NULL, NULL, 1, 0, 1, 'sys:user:add', NOW()),
  (11012, 0, 1101, '0,1001,1101', '删除用户', 'sys:user:del', 2, NULL, NULL, NULL, 1, 0, 2, 'sys:user:del', NOW());
```

### 4.2 `frontend/src/views/apps/plan/index.vue`（新建占位页）
```vue
<script setup lang="ts">
// 套餐选购 — 步骤23 应用开通落地，当前为占位页
</script>

<template>
  <div class="placeholder">
    <el-empty description="套餐选购（开发中，步骤23 落地）" />
  </div>
</template>

<style scoped>
.placeholder {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
}
</style>
```

### 4.3 `frontend/src/views/apps/market/index.vue`（新建占位页）
```vue
<script setup lang="ts">
// 应用市场 — 步骤23 应用开通落地，当前为占位页
</script>

<template>
  <div class="placeholder">
    <el-empty description="应用市场（开发中，步骤23 落地）" />
  </div>
</template>

<style scoped>
.placeholder {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
}
</style>
```

## 5. 生效方式（重要）
`sys_menu_template.sql` 是**模板**（tenant_id=0），只影响**新注册**的租户。当前已注册租户的 `sys_menu` 是复制的旧错误数据，需让正确数据生效，二选一：

**方式A — 重建库（推荐，联调期最干净）**
1. drop database kunlun;（或用工具删库）
2. 重跑全部 9 个 SQL（含修正后的模板）
3. 重新注册租户（`POST /v1/tenant/register`，自动复制修正后的模板）
4. 用新租户管理员登录

**方式B — 不重建库，重灌模板 + 注册新租户**
1. `DELETE FROM sys_menu WHERE tenant_id = 0;`
2. 重跑修正后的 `sys_menu_template.sql`（重灌 tenant_id=0 模板）
3. 注册一个**新**租户（复制新模板，旧租户菜单仍是错的）
4. 用新租户登录测试

## 6. 验证
前端重新登录（新租户管理员），控制台**无** `[路由配置错误]` / `[ComponentLoader] 未找到组件`：
- 左侧菜单正常渲染：系统管理（用户/角色/菜单）、应用管理（套餐选购/应用市场）
- 点击「用户管理」→ 加载 `views/system/user/index.vue`，不报错
- 点击「套餐选购」→ 显示占位页「套餐选购（开发中）」

## 7. 范围说明
- 本次只修菜单路由生成（path/component 数据）+ apps 占位页，让菜单和路由跑通
- 各页面内部 API 调用是否对接正确，后续逐页联调验证
- apps 占位页步骤23 应用开通时填实
