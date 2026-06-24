# hotfix03 — 菜单图标选择器 + 图标格式对齐

> 类型：hotfix/功能增强。前端新建图标选择器组件 + 改编辑弹窗 + 后端模板 icon 改 ri 格式

> 📌 **文档状态（2026-06-24 核对）**：✅ 与代码一致（icon-picker.vue、ri:xxx 格式均落地）。

## 1. 现象与根因
菜单图标不显示。两层原因：
1. **数据层**：后端 `sys_menu_template.sql` 的 icon 是裸名 `Setting`/`User`/`Menu`/`Grid`/`Shop`（Element Plus 图标名）
2. **格式不对**：前端图标渲染用 **Iconify `ri:xxx`** 格式
   - 证据 A：`menu-dialog.vue:156` icon 输入框 placeholder = `如：ri:user-line`
   - 证据 B：`art-svg-icon` 注释 `<ArtSvgIcon icon="ri:home-line" />`、`iconify-loader.ts` 引 `@iconify/vue`
   - 证据 C：原生路由 `result.ts` icon = `ri:checkbox-circle-line`

裸名 `Setting` 既无 `ri:` 前缀、又非 Iconify 命名 → `ArtSvgIcon` 找不到 → 不显示。

3. **体验层**：编辑菜单时 icon 是手敲字符串（要记住 `ri:xxx` 名），易错 → 需可视化图标选择器。

## 2. 前端图标机制（确认）
- 渲染组件：`ArtSvgIcon`（`@/components/core/base/art-svg-icon`），接 `icon="ri:xxx"`
- 图标库：Iconify，命名空间 `ri`（Remix Icon），格式 `ri:图标名`
- 在线渲染：`@iconify/vue` 的 `Icon` 组件运行时从 Iconify API 取图（`iconify-loader.ts` 离线注册被注释 → 当前依赖联网）
- ⚠️ 前提：联调环境需联网（在线取 Iconify 图标）。若要纯离线，后续取消 `iconify-loader.ts` 注释 + `pnpm add -D @iconify-json/ri`（本次不做）

## 3. 改动清单
| 文件 | 改动 |
|---|---|
| `frontend/src/views/system/menu/modules/icon-picker.vue` | **新建** 图标选择器组件 |
| `frontend/src/views/system/menu/modules/menu-dialog.vue` | icon 字段文本输入 → 图标选择器（ArtForm slot） |
| `backend/sql/sys_menu_template.sql` | icon 裸名 → `ri:xxx`（治本） |
| 当前数据库 `sys_menu` | UPDATE icon 为 `ri:xxx`（当前租户立即生效） |

## 4. 完整代码

### 4.1 `icon-picker.vue`（新建）
```vue
<script setup lang="ts">
  import { Icon } from '@iconify/vue'

  interface Props {
    modelValue: string
  }
  interface Emits {
    (e: 'update:modelValue', value: string): void
  }

  const props = defineProps<Props>()
  const emit = defineEmits<Emits>()

  const visible = ref(false)
  const keyword = ref('')

  // 常用 Iconify (Remix Icon) 图标集
  const ICON_LIST = [
    'ri:home-line', 'ri:user-line', 'ri:user-settings-line', 'ri:settings-3-line',
    'ri:menu-2-line', 'ri:apps-2-line', 'ri:grid-line', 'ri:shopping-bag-3-line',
    'ri:store-2-line', 'ri:dashboard-line', 'ri:layout-line', 'ri:file-list-3-line',
    'ri:folder-line', 'ri:bar-chart-2-line', 'ri:pie-chart-2-line', 'ri:search-line',
    'ri:edit-line', 'ri:delete-bin-6-line', 'ri:add-line', 'ri:save-line',
    'ri:close-line', 'ri:check-line', 'ri:lock-line', 'ri:key-2-line',
    'ri:shield-keyhole-line', 'ri:eye-line', 'ri:notification-3-line', 'ri:mail-line',
    'ri:phone-line', 'ri:calendar-line', 'ri:time-line', 'ri:database-2-line',
    'ri:server-line', 'ri:cloud-line', 'ri:link', 'ri:logout-box-line',
    'ri:information-line', 'ri:error-warning-line', 'ri:star-line', 'ri:download-line',
    'ri:upload-line', 'ri:refresh-line', 'ri:filter-3-line', 'ri:tools-line',
    'ri:building-line', 'ri:team-line', 'ri:customer-service-2-line', 'ri:checkbox-blank-line'
  ]

  const filteredIcons = computed(() => {
    const kw = keyword.value.trim().toLowerCase()
    return kw ? ICON_LIST.filter((n) => n.toLowerCase().includes(kw)) : ICON_LIST
  })

  const select = (name: string) => {
    emit('update:modelValue', name)
    visible.value = false
  }
</script>

<template>
  <ElPopover :visible="visible" :width="380" trigger="click" placement="bottom-start">
    <template #reference>
      <ElInput
        :model-value="modelValue"
        placeholder="点击选择图标"
        readonly
        @click="visible = true"
      >
        <template #prepend>
          <Icon :icon="modelValue || 'ri:checkbox-blank-line'" width="18" />
        </template>
      </ElInput>
    </template>

    <div class="icon-picker-panel">
      <ElInput v-model="keyword" placeholder="搜索图标名" clearable size="small" />
      <ElScrollbar height="240px">
        <div class="icon-grid">
          <div
            v-for="name in filteredIcons"
            :key="name"
            class="icon-cell"
            :class="{ active: name === modelValue }"
            @click="select(name)"
          >
            <Icon :icon="name" width="20" />
          </div>
        </div>
      </ElScrollbar>
    </div>
  </ElPopover>
</template>

<style scoped>
  .icon-picker-panel {
    display: flex;
    flex-direction: column;
    gap: 8px;
  }
  .icon-grid {
    display: grid;
    grid-template-columns: repeat(8, 1fr);
    gap: 6px;
  }
  .icon-cell {
    display: flex;
    align-items: center;
    justify-content: center;
    height: 36px;
    border-radius: 4px;
    cursor: pointer;
    transition: background 0.2s;
  }
  .icon-cell:hover {
    background: var(--el-color-primary-light-9);
  }
  .icon-cell.active {
    background: var(--el-color-primary);
    color: #fff;
  }
</style>
```

### 4.2 `menu-dialog.vue`（改 icon 字段为选择器）
**改动1** — 顶部加 import（script 区，约第 45 行 `QuestionFilled` import 附近）：
```ts
import IconPicker from './icon-picker.vue'
```
**改动2** — 模板 `<ArtForm>` 内加 slot（`#menuType` 下方）：
```vue
<template #icon>
  <IconPicker v-model="form.icon" />
</template>
```
**改动3** — `formItems` 里 icon 项（第 156 行）改：
```ts
// 原：{ label: '图标', key: 'icon', type: 'input', props: { placeholder: '如：ri:user-line' } }
{ label: '图标', key: 'icon' }
```
（去掉 `type:'input'`，改由 `<template #icon>` slot 渲染 IconPicker —— 与现有 `menuType` slot 同模式）

### 4.3 后端模板 icon 改 ri 格式
**文件 `sys_menu_template.sql`**（icon 列改值）：
| menu_code | 原 icon | 新 icon |
|---|---|---|
| system | Setting | ri:settings-3-line |
| apps | Grid | ri:apps-2-line |
| sys:user | User | ri:user-line |
| sys:role | UserFilled | ri:user-settings-line |
| sys:menu | Menu | ri:menu-2-line |
| apps:plan | Shop | ri:shopping-bag-3-line |
| apps:market | Shop | ri:store-2-line |

**当前数据库 UPDATE**（立即生效，不用重建库）：
```sql
UPDATE sys_menu SET icon = 'ri:settings-3-line'      WHERE menu_code = 'system';
UPDATE sys_menu SET icon = 'ri:apps-2-line'           WHERE menu_code = 'apps';
UPDATE sys_menu SET icon = 'ri:user-line'            WHERE menu_code = 'sys:user';
UPDATE sys_menu SET icon = 'ri:user-settings-line'    WHERE menu_code = 'sys:role';
UPDATE sys_menu SET icon = 'ri:menu-2-line'           WHERE menu_code = 'sys:menu';
UPDATE sys_menu SET icon = 'ri:shopping-bag-3-line'  WHERE menu_code = 'apps:plan';
UPDATE sys_menu SET icon = 'ri:store-2-line'         WHERE menu_code = 'apps:market';
```

## 5. 验证
1. 数据库跑上面 7 条 UPDATE
2. 前端刷新（Ctrl+F5）重新登录 → 侧边栏菜单图标正常显示（联网取 Iconify）
3. 进「菜单管理」→ 编辑任一菜单 → 图标字段变成「点击选择图标」输入框，左侧预览当前图标
4. 点击 → 弹出图标网格，搜索/点选 → 回填 `ri:xxx`，预览更新 → 保存
5. 保存后菜单图标更新（调 `/v1/menu` PUT）

## 6. 范围说明
- 本次做图标选择器 + 模板 icon 格式对齐
- 图标选择器图标集为预定义常用 ri 图标（48 个），后续要全量可接 Iconify 在线搜索（本次不做）
- 联网前提：Iconify 在线取图；离线方案见 §2 备注
