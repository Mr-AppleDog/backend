# RBAC 补全 — 用户角色分配 + 权限码全覆盖

> 所属阶段：Phase 2 认证服务（步骤16 RBAC 的完整性收尾）
> 类型：功能补全文档（不占用步骤编号）
> 前置：步骤16 RBAC、步骤20 MapStruct、步骤22 已完成
> 状态：⬜ 待批准执行

---

## 0. 背景 — 为什么有这份文档

步骤16 已落地 RBAC 五张表 + 角色/菜单的 CRUD。但**用户管理的 CRUD 和「给用户分配角色」是断的**，权限码也没全覆盖。全面盘点后，缺口集中在三处：

### 0.1 前后端 RBAC 能力对照矩阵

| 资源 | 列表 | 详情 | 新增 | 编辑 | 删除 | 分配关系 | 权限码覆盖 |
|------|:---:|:---:|:---:|:---:|:---:|:---:|:---:|
| **菜单** | ✅ | ✅ | ✅ | ✅ | ✅ | — | ❌ 按钮裸奔 |
| **角色** | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ 分配菜单 | ❌ 按钮裸奔 |
| **用户** | ✅ | ❌ | ⚠️ | ❌ | ❌ | ❌ **缺分配角色** | ❌ 按钮裸奔 |

### 0.2 核心缺口（本次补全）

| # | 缺口 | 后端 | 前端 |
|---|------|:---:|:---:|
| C1 | **用户编辑/删除接口后端不存在**（前端 `fetchUpdateUser`/`fetchDeleteUser` 调的 `/v1/users/{id}/update`、`/delete` 后端没实现 → 点编辑/删除直接失败） | ❌ 缺 | ⚠️ 调了坏接口 |
| C2 | **用户详情接口缺失** | ❌ 缺 | — |
| C3 | **给用户分配角色：无操作入口、无弹窗**（后端单条接口 `POST /v1/users/{userId}/roles/{roleId}` 有，前端 `fetchAssignRoleToUser` 定义了却从未调用） | ⚠️ 仅单条 | ❌ 缺 |
| C4 | **查用户已有角色缺失**（Service 有 `getUserRoles`，未暴露为 HTTP） | ❌ 缺 | — |
| C5 | **权限码全覆盖**（全项目只 3 个「新增」按钮挂了 v-auth，编辑/删除/分配全部裸奔；菜单模板也缺对应按钮权限项） | ❌ 模板缺按钮项 | ❌ 按钮缺 v-auth |

> 单角色 vs 多角色：`sys_user_role` 表是**多对多**（`uk_tenant_user_role(tenant_id, user_id, role_id)`），设计即支持一个用户多角色。本次按「多角色批量分配」实现（全量覆盖式）。

---

## 1. 补全方案总览

分三块、可独立验证：

```
第一块（后端）→ UserController 补全 + DTO + Service
第二块（前端）→ 用户「分配角色」弹窗 + 操作列接入 + API 对齐
第三块（数据）→ 菜单模板按钮权限项 + 超管种子关联 + 前端 v-auth 全覆盖
```

---

## 第一块：后端补全（UserController + DTO + Service）

### 1.1 新增 DTO — `UserUpdateDTO`

> 路径：`kunlun-auth/src/main/java/com/kunlun/auth/model/dto/UserUpdateDTO.java`
>
> 为什么单独建：`RegisterDTO` 是「注册即建用户」（含 username/password，自助场景）；管理员改用户是另一套入参（改姓名/手机/邮箱/状态，**不改密码**）。职责不同 → 分开（规则：一个 model 类只属于一个子包、职责唯一）。

```java
package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 用户更新入参 — 管理员编辑用户（不含密码，密码重置走单独接口）
 *
 * 校验注解放在 dto（操作入参），entity 不放校验（规则：entity 是纯持久化模型）
 */
@Data
public class UserUpdateDTO {

    /** 姓名 */
    private String realName;

    /** 手机号 — 格式校验 */
    @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;

    /** 邮箱 — 格式校验 */
    @Email(message = "邮箱格式不正确")
    private String email;

    /** 状态：0正常 1禁用 */
    private Integer status;
}
```

### 1.2 新增 DTO — `AssignRolesDTO`

> 路径：`kunlun-auth/src/main/java/com/kunlun/auth/model/dto/AssignRolesDTO.java`
>
> 为什么新而不复用 `AssignRoleDTO`：`AssignRoleDTO` 是单条（userId+roleId），注释也写了「先做单条、批量将来加」。现在补完整 RBAC → 用全量覆盖的批量入参（userId 在 path，body 只需 roleIds）。

```java
package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 给用户分配角色入参（批量、全量覆盖式）
 *
 * ⚠️ 全量覆盖语义：传什么 roleIds，该用户最终就拥有这些角色（先清旧再建新）
 *    → 前端穿梭框「右栏」即最终角色集合，提交整个数组
 *    → roleIds 传空列表 = 解除该用户所有角色
 */
@Data
public class AssignRolesDTO {

    /** 角色ID列表（空列表表示解除全部角色） */
    @NotNull(message = "roleIds不能为null")
    private List<Long> roleIds;
}
```

### 1.3 UserConverter 加更新方法

> 文件：`kunlun-auth/src/main/java/com/kunlun/auth/converter/UserConverter.java`（在现有接口体内追加一个方法）
>
> 为什么：`UserConverter extends BaseConverter<RegisterDTO, User>` 只继承了 `partialUpdate(RegisterDTO, User)`，但更新入参是 `UserUpdateDTO` 类型不匹配 → 子类声明一个 `UserUpdateDTO → User` 的 partialUpdate（规则7：更新场景用 `@MappingTarget` + IGNORE 策略做非空字段覆盖）。

在 `UserConverter` 接口内追加（其他不动）：

```java
    /**
     * 更新入参 → User（非空字段覆盖，密码/审计字段 IGNORE）
     * UserUpdateDTO 字段为 null 的不覆盖 → 支持部分更新
     */
    void partialUpdate(UserUpdateDTO dto, @MappingTarget User user);
```

> 需 import：`import com.kunlun.auth.model.dto.UserUpdateDTO;` 和 `import org.mapstruct.MappingTarget;`

### 1.4 UserService 接口加方法

> 文件：`kunlun-auth/src/main/java/com/kunlun/auth/service/UserService.java`（追加方法声明）

```java
    /** 更新用户（不含密码） */
    void updateUser(Long id, UserUpdateDTO dto);

    /** 给用户分配角色（全量覆盖） */
    void assignRoles(Long userId, List<Long> roleIds);

    /** 重置用户密码 */
    void resetPassword(Long userId, String newPassword);
```

> 需 import：`import com.kunlun.auth.model.dto.UserUpdateDTO;`

### 1.5 UserServiceImpl 实现

> 文件：`kunlun-auth/src/main/java/com/kunlun/auth/service/impl/UserServiceImpl.java`
>
> 改动点：① 注入 `UserRoleService`；② 追加三个方法。

字段区追加注入（与现有 `roleService` 等并列）：

```java
    private final UserRoleService userRoleService;
```

实现区追加（放类末尾）：

```java
    @Override
    public void updateUser(Long id, UserUpdateDTO dto) {
        User user = getById(id);
        BizAssert.notNull(user, AuthErrorCode.USER_NOT_FOUND);

        // Converter 非空字段覆盖（规则7）→ status/phone/email/realName 非 null 才覆盖
        UserConverter.INSTANCE.partialUpdate(dto, user);
        updateById(user);
    }

    @Override
    public void assignRoles(Long userId, List<Long> roleIds) {
        BizAssert.notNull(getById(userId), AuthErrorCode.USER_NOT_FOUND);

        // 全量覆盖：先删该用户的所有旧角色关联，再按 roleIds 批量建新关联
        UserRoleCriteria delCriteria = new UserRoleCriteria();
        delCriteria.setUserId(userId);
        userRoleService.remove(QueryBuilder.build(delCriteria));

        if (CollUtil.isNotEmpty(roleIds)) {
            List<UserRole> list = roleIds.stream().map(roleId -> {
                UserRole ur = new UserRole();
                ur.setUserId(userId);
                ur.setRoleId(roleId);
                return ur;
            }).toList();
            userRoleService.saveBatch(list);
        }
    }

    @Override
    public void resetPassword(Long userId, String newPassword) {
        User user = getById(userId);
        BizAssert.notNull(user, AuthErrorCode.USER_NOT_FOUND);
        user.setPassword(passwordEncoder.encode(newPassword));
        updateById(user);
    }
```

> 需 import：`UserUpdateDTO`、`UserRole`、`UserRoleCriteria`、`UserRoleService`、`CollUtil`（已有）

### 1.6 UserController 补全接口

> 文件：`kunlun-auth/src/main/java/com/kunlun/auth/controller/v1/UserController.java`
>
> 现状只有 `/v1/users/list` 和 `/v1/users/me`。追加：详情/更新/删除/查角色/分配角色/重置密码。
>
> 规则8：方法上写全路径、含 /v1 前缀；API 规范：写入统一 POST、更新 /update、删除 /delete 结尾。

追加字段注入（现有只有 `userService`，加 `roleService`）：

```java
    private final RoleService roleService;
```

接口区追加（与 listUsers/getUserInfo 同级）：

```java
    @Operation(summary = "用户详情")
    @GetMapping("/v1/users/{id}")
    public Result<User> getUser(@PathVariable Long id) {
        return Result.success(userService.getById(id));
    }

    @Operation(summary = "更新用户")
    @PostMapping("/v1/users/{id}/update")
    public Result<Void> updateUser(@PathVariable Long id, @Valid @RequestBody UserUpdateDTO dto) {
        userService.updateUser(id, dto);
        return Result.success();
    }

    @Operation(summary = "删除用户")
    @PostMapping("/v1/users/{id}/delete")
    public Result<Void> deleteUser(@PathVariable Long id) {
        userService.removeById(id);
        return Result.success();
    }

    @Operation(summary = "查询用户已分配的角色ID列表")
    @GetMapping("/v1/users/{id}/roles")
    public Result<List<Long>> getUserRoleIds(@PathVariable Long id) {
        // roleService.getUserRoles 返回 List<Role> → 取 id
        return Result.success(roleService.getUserRoles(id).stream()
                .map(Role::getId)
                .toList());
    }

    @Operation(summary = "给用户分配角色（批量、全量覆盖）")
    @PostMapping("/v1/users/{id}/assign-roles")
    public Result<Void> assignRoles(@PathVariable Long id, @Valid @RequestBody AssignRolesDTO dto) {
        userService.assignRoles(id, dto.getRoleIds());
        return Result.success();
    }

    @Operation(summary = "重置用户密码")
    @PostMapping("/v1/users/{id}/reset-password")
    public Result<Void> resetPassword(@PathVariable Long id, @RequestBody ResetPasswordDTO dto) {
        userService.resetPassword(id, dto.getNewPassword());
        return Result.success();
    }
```

> 需 import：`User`、`Role`、`UserUpdateDTO`、`AssignRolesDTO`、`RoleService`、`@Valid`、`@RequestBody`、`@PathVariable`、`jakarta.annotation.PostConstruct` 无需、`PostMapping`/`GetMapping`

### 1.7 重置密码入参 DTO（可选，与 C5 一并）

> 路径：`kunlun-auth/src/main/java/com/kunlun/auth/model/dto/ResetPasswordDTO.java`

```java
package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ResetPasswordDTO {

    @NotBlank(message = "新密码不能为空")
    @Size(min = 5, max = 20, message = "密码长度5-20")
    private String newPassword;
}
```

### 1.8 后端验证

```bash
cd D:/my/Kunlun/backend
mvn -pl kunlun-auth -am compile
```

启动 auth 服务，Knife4j（http://localhost:8081/doc.html）应能看到「用户」分组下新增的 6 个接口。

---

## 第二块：前端补全 — 用户「分配角色」

### 2.1 修正/新增 API（system-manage.ts）

> 文件：`D:\my\Kunlun\frontend\src\api\system-manage.ts`
>
> ⚠️ **关键**：后端这些接口用 `@RequestBody`，前端必须用 `data`（请求体）而非 `params`（query string）。现有 `fetchCreateUser`/`fetchUpdateUser`/`fetchDeleteUser`/`fetchAssignMenusToRole` 都用了 `params` —— 这是潜在 bug（`@RequestBody` 收 query string 会 400）。本块一并修正为 `data`。

```ts
// ---- 修正（params → data，对齐后端 @RequestBody）----

/** 更新用户（POST /v1/users/{id}/update，body） */
export function fetchUpdateUser(
  id: number,
  data: { realName?: string; phone?: string; email?: string; status?: number }
) {
  return request.post<{ msg: string }>({
    url: `/auth/v1/users/${id}/update`,
    data
  })
}

/** 删除用户（POST /v1/users/{id}/delete，无 body） */
export function fetchDeleteUser(id: number) {
  return request.post<{ msg: string }>({
    url: `/auth/v1/users/${id}/delete`
  })
}

// ---- 新增（用户-角色分配）----

/** 查询用户已分配的角色ID列表（GET /v1/users/{id}/roles） */
export function fetchGetUserRoles(userId: number) {
  return request.get<number[]>({
    url: `/auth/v1/users/${userId}/roles`
  })
}

/** 给用户分配角色（POST /v1/users/{id}/assign-roles，body 全量覆盖） */
export function fetchAssignRolesToUser(userId: number, roleIds: number[]) {
  return request.post<{ msg: string }>({
    url: `/auth/v1/users/${userId}/assign-roles`,
    data: { roleIds }
  })
}
```

> 同理 `fetchCreateUser`（走 `/v1/auth/register`，后端 `@Valid @RequestBody RegisterDTO`）也应改 `params → data`；`fetchAssignMenusToRole` 的 `menuIds` 必须改 `data`（数组 query 会序列化错）。见 §4 风险点。

### 2.2 新增组件 — `user-role-dialog.vue`（分配角色弹窗）

> 路径：`D:\my\Kunlun\frontend\src\views\system\user\modules\user-role-dialog.vue`
>
> 交互：穿梭框（ElTransfer），左「未分配角色」、右「已分配角色」，提交右栏全量。
> 参照 `role-permission-dialog.vue` 的 open/close/props 模式。

```vue
<!-- 用户分配角色对话框（对齐后端 GET /v1/users/{id}/roles + POST /v1/users/{id}/assign-roles） -->
<template>
  <ElDialog
    v-model="visible"
    title="分配角色"
    width="640px"
    align-center
    class="el-dialog-border"
    @open="handleOpen"
    @close="handleClose"
  >
    <ElTransfer
      v-model="selectedRoleIds"
      :data="transferData"
      :titles="['未分配', '已分配']"
      :props="{ key: 'id', label: 'roleName' }"
      filterable
      filter-placeholder="搜索角色"
    />
    <template #footer>
      <ElButton @click="visible = false">取消</ElButton>
      <ElButton type="primary" :loading="saving" @click="handleSave">保存</ElButton>
    </template>
  </ElDialog>
</template>

<script setup lang="ts">
  import {
    fetchGetRoleList,
    fetchGetUserRoles,
    fetchAssignRolesToUser
  } from '@/api/system-manage'

  type RoleListItem = Api.SystemManage.RoleListItem

  interface Props {
    modelValue: boolean
    userData?: { id: number; username?: string }
  }
  interface Emits {
    (e: 'update:modelValue', v: boolean): void
    (e: 'success'): void
  }

  const props = withDefaults(defineProps<Props>(), {
    modelValue: false,
    userData: undefined
  })
  const emit = defineEmits<Emits>()

  const visible = computed({
    get: () => props.modelValue,
    set: (v) => emit('update:modelValue', v)
  })

  // ElTransfer 的 data：全部可选角色（id 作 key）
  const transferData = ref<RoleListItem[]>([])
  // 右栏选中（已分配）的 roleId 列表
  const selectedRoleIds = ref<number[]>([])
  const saving = ref(false)

  const handleOpen = async () => {
    if (!props.userData?.id) return
    try {
      // 并行加载全部角色 + 该用户已有角色
      const [allRoles, userRoleIds] = await Promise.all([
        fetchGetRoleList(),
        fetchGetUserRoles(props.userData.id)
      ])
      transferData.value = allRoles || []
      selectedRoleIds.value = userRoleIds || []
    } catch (e) {
      console.error('加载角色数据失败:', e)
    }
  }

  const handleSave = async () => {
    if (!props.userData?.id) return
    saving.value = true
    try {
      // 全量覆盖：把右栏（selectedRoleIds）整组提交
      await fetchAssignRolesToUser(props.userData.id, [...selectedRoleIds.value])
      ElMessage.success('分配成功')
      emit('success')
      visible.value = false
    } catch (e) {
      console.error('分配角色失败:', e)
    } finally {
      saving.value = false
    }
  }

  const handleClose = () => {
    selectedRoleIds.value = []
    transferData.value = []
  }
</script>
```

### 2.3 用户管理页面接入分配角色（user/index.vue）

> 文件：`D:\my\Kunlun\frontend\src\views\system\user\index.vue`
>
> 改动：① 操作列加「分配角色」按钮；② 引入并挂载 UserRoleDialog；③ 加状态变量。

模板区，操作列 formatter 改为（追加「分配角色」按钮，挂 `v-auth`，与编辑/删除并列）：

```ts
        {
          prop: 'operation',
          label: '操作',
          width: 220,
          fixed: 'right',
          formatter: (row: UserListItem) =>
            h('div', [
              h(ArtButtonTable, {
                type: 'edit',
                onClick: () => showDialog('edit', row)
              }),
              h(ArtButtonTable, {
                // 分配角色：自定义文字按钮（ArtButtonTable 不支持 type=assign，用 ElButton）
                title: '分配角色',
                onClick: () => showRoleDialog(row)
              }),
              h(ArtButtonTable, {
                type: 'delete',
                onClick: () => deleteUser(row)
              })
            ])
        }
```

> ⚠️ `ArtButtonTable` 的实际 API 以现有用法为准。若它不支持自定义「分配角色」项，改用 `ElButton` 渲染（`h(ElButton, { size: 'small', onClick: ... }, () => '分配角色')`），并给该按钮挂 `v-auth="'sys:user:role'"`（见第三块）。操作列宽度从 120 调到 220。

script 区，引入弹窗 + 状态：

```ts
  import UserRoleDialog from './modules/user-role-dialog.vue'
  import { ElButton } from 'element-plus'

  const roleDialog = ref(false)
  const currentUserForRole = ref<{ id: number; username?: string } | undefined>(undefined)

  const showRoleDialog = (row: UserListItem) => {
    currentUserForRole.value = { id: row.id, username: row.username }
    roleDialog.value = true
  }
```

模板区，在 `<UserDialog .../>` 之后挂载：

```vue
    <!-- 分配角色弹窗 -->
    <UserRoleDialog
      v-model="roleDialog"
      :user-data="currentUserForRole"
      @success="refreshData"
    />
```

---

## 第三块：权限码全覆盖（前端 v-auth + 菜单模板 + 超管种子）

### 3.1 权限码清单（全量）

| 资源 | 权限码 | 含义 | 前端按钮位置 |
|------|--------|------|------|
| 用户 | `sys:user:add` | 新增 | 页头新增按钮（已挂） |
| 用户 | `sys:user:edit` | 编辑 | 操作列编辑 |
| 用户 | `sys:user:delete` | 删除 | 操作列删除 |
| 用户 | `sys:user:role` | 分配角色 | 操作列分配角色（第二块新增） |
| 角色 | `sys:role:add` | 新增 | 页头新增（已挂） |
| 角色 | `sys:role:edit` | 编辑 | 操作列编辑 |
| 角色 | `sys:role:delete` | 删除 | 操作列删除 |
| 角色 | `sys:role:perm` | 分配菜单 | 操作列菜单权限 |
| 菜单 | `sys:menu:add` | 新增 | 页头新增（已挂） |
| 菜单 | `sys:menu:edit` | 编辑/加子 | 操作列 |
| 菜单 | `sys:menu:delete` | 删除 | 操作列删除 |

> 命名沿用现有风格：`sys:资源:动作`（用户管理删除用 `del` 已成既定，统一用 `delete` 更规范，但为不破坏已建的 `sys:user:del` 模板记录，用户段保持 `sys:user:del`）。

### 3.2 前端各按钮挂 v-auth（修改点清单）

| 文件 | 位置 | 改动 |
|------|------|------|
| `user/index.vue` | 操作列编辑 | 外层包 `<ElButton v-auth="'sys:user:edit'">` 或用 ArtButtonTable 的权限属性（以组件支持为准） |
| `user/index.vue` | 操作列删除 | `v-auth="'sys:user:delete'"` |
| `user/index.vue` | 操作列分配角色 | `v-auth="'sys:user:role'"` |
| `role/index.vue` | ArtButtonMore 的 edit/delete/permission 项 | 各自挂权限码（ArtButtonMore 支持每项 `auth` 字段则用它；否则用 v-auth 包裹） |
| `menu/index.vue` | 操作列编辑/加子/删除 | 挂 `sys:menu:edit` / `sys:menu:delete` |

> ⚠️ `v-auth` 在 `mounted`/`updated` 移除 DOM（非隐藏）。`ArtButtonMore` 下拉项若在 render 后才挂载，需用其内置权限字段或改用函数式 `hasAuth()` 控制列表项。实施时以 `art-button-more` 组件 API 为准，必要时给该组件加 `auth` 支持。

### 3.3 菜单模板补按钮权限项

> 文件：`backend/sql/sys_menu_template.sql`
>
> 现状只有 `sys:user:add`/`sys:user:del`（11011/11012）两条按钮权限。补齐其余按钮项（type=2）。

追加（parent_id 对应各二级菜单）：

```sql
-- 用户管理按钮权限（补 edit/role；del 已有 11012，add 已有 11011）
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, visible, status, sort, permission, create_time) VALUES
  (11013, 0, 1101, '0,1001,1101', '编辑用户', 'sys:user:edit', 2, NULL, NULL, NULL, 1, 0, 3, 'sys:user:edit', NOW()),
  (11014, 0, 1101, '0,1001,1101', '分配角色', 'sys:user:role', 2, NULL, NULL, NULL, 1, 0, 4, 'sys:user:role', NOW());

-- 角色管理按钮权限（add/edit/del/perm，parent=1102）
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, visible, status, sort, permission, create_time) VALUES
  (11021, 0, 1102, '0,1001,1102', '新增角色', 'sys:role:add',   2, NULL, NULL, NULL, 1, 0, 1, 'sys:role:add', NOW()),
  (11022, 0, 1102, '0,1001,1102', '编辑角色', 'sys:role:edit',  2, NULL, NULL, NULL, 1, 0, 2, 'sys:role:edit', NOW()),
  (11023, 0, 1102, '0,1001,1102', '删除角色', 'sys:role:del',   2, NULL, NULL, NULL, 1, 0, 3, 'sys:role:del', NOW()),
  (11024, 0, 1102, '0,1001,1102', '分配菜单', 'sys:role:perm',  2, NULL, NULL, NULL, 1, 0, 4, 'sys:role:perm', NOW());

-- 菜单管理按钮权限（add 已在前端用 sys:menu:add；补 edit/delete，parent=1103）
INSERT INTO sys_menu (id, tenant_id, parent_id, ancestors, menu_name, menu_code, menu_type, path, component, icon, visible, status, sort, permission, create_time) VALUES
  (11031, 0, 1103, '0,1001,1103', '新增菜单', 'sys:menu:add',   2, NULL, NULL, NULL, 1, 0, 1, 'sys:menu:add', NOW()),
  (11032, 0, 1103, '0,1001,1103', '编辑菜单', 'sys:menu:edit',  2, NULL, NULL, NULL, 1, 0, 2, 'sys:menu:edit', NOW()),
  (11033, 0, 1103, '0,1001,1103', '删除菜单', 'sys:menu:delete', 2, NULL, NULL, NULL, 1, 0, 3, 'sys:menu:delete', NOW());
```

> 现有 11011(`sys:user:add`) / 11012(`sys:user:del`) 保留不动（编码用 `del`，与前端 ArtButtonMore 的 delete key 是前端内部 key、与权限码独立，不冲突）。

### 3.4 超管种子（修复 + 全量授权）

> 现状：新库 `sys_role`/`sys_user_role`/`sys_role_menu` 全空，admin 无角色 → permissions 永远空 → v-auth 把按钮全删。
>
> 补一个种子脚本（新库一次跑通），与步骤16 的种子缺失一并补：`backend/sql/seed-superadmin.sql`

```sql
-- ① 超管角色（tenant_id=0 平台租户）
INSERT INTO sys_role (id, tenant_id, role_name, role_code, status, remark, create_time)
VALUES (1, 0, '超级管理员', 'ADMIN', 0, '平台超管（全权限）', NOW())
ON DUPLICATE KEY UPDATE role_name = VALUES(role_name);

-- ② admin 关联超管角色（user_id 用实际值，示例占位）
INSERT INTO sys_user_role (id, tenant_id, user_id, role_id, create_time)
VALUES (UUID_SHORT(), 0, <替换为admin的user_id>, 1, NOW());

-- ③ 超管关联全部 tenant_id=0 菜单（含所有按钮权限码）
INSERT INTO sys_role_menu (id, tenant_id, role_id, menu_id, create_time)
SELECT UUID_SHORT(), 0, 1, id, NOW()
FROM sys_menu
WHERE tenant_id = 0 AND is_deleted = 0;
```

> 已有租户数据的库：③ 的 `SELECT` 会自动把 3.3 新增的按钮项也关联进去（因为都是 tenant_id=0）。跑完**重新登录**刷新 permissions。

---

## 4. 风险点 / 已知不一致（建议本次一并核对）

| # | 问题 | 影响 | 建议 |
|---|------|------|------|
| R1 | 前端 `fetchAssignMenusToRole` 用 `params` 传 `menuIds` 数组，后端 `@RequestBody AssignMenuDTO` | 角色分配菜单**可能已坏**（数组 query 序列化 + body 不匹配） | 改 `data: { menuIds }` |
| R2 | 前端 `fetchCreateUser`/`fetchUpdateUser`/`fetchDeleteUser` 用 `params`，后端对应接口若是 `@RequestBody` | 404/400 | 后端补接口时统一 `@RequestBody` + 前端改 `data`（本文档已对齐） |
| R3 | `ArtButtonMore`/`ArtButtonTable` 是否支持按项挂 `v-auth` | 影响 §3.2 落地方式 | 实施时先读组件 API，不支持的加 `auth` prop 或改函数式 `hasAuth()` |

---

## 5. 验证清单

### 5.1 后端
- [ ] `mvn -pl kunlun-auth -am compile` 通过
- [ ] Knife4j 用户分组出现 6 个新接口（详情/更新/删除/查角色/分配角色/重置密码）
- [ ] Postman：创建用户 → 更新 → 查角色(空) → 分配角色 → 查角色(返回id) → 重置密码 → 删除

### 5.2 前端
- [ ] 用户管理操作列出现「分配角色」按钮
- [ ] 点击弹穿梭框，右栏回显该用户已有角色
- [ ] 保存后用该用户登录，能拿到对应权限码
- [ ] 编辑/删除用户不再报错（接口已存在）
- [ ] 所有操作按钮受 v-auth 控制（无权限时消失）

### 5.3 权限码
- [ ] 菜单模板补齐按钮权限项
- [ ] 超管种子跑通，admin 重新登录后所有按钮可见
- [ ] 造一个无权限的角色，验证按钮按 v-auth 隐藏

---

## 6. 涉及文件清单

### 后端（新增/修改）
| 操作 | 文件 |
|------|------|
| 新增 | `model/dto/UserUpdateDTO.java` |
| 新增 | `model/dto/AssignRolesDTO.java` |
| 新增 | `model/dto/ResetPasswordDTO.java` |
| 修改 | `converter/UserConverter.java`（+1 方法） |
| 修改 | `service/UserService.java`（+3 方法） |
| 修改 | `service/impl/UserServiceImpl.java`（注入 + 3 方法） |
| 修改 | `controller/v1/UserController.java`（+6 接口、注入 roleService） |
| 修改 | `sql/sys_menu_template.sql`（补按钮项） |
| 新增 | `sql/seed-superadmin.sql`（超管种子） |

### 前端（新增/修改）
| 操作 | 文件 |
|------|------|
| 修改 | `src/api/system-manage.ts`（修正 params→data + 新增 2 个用户角色 API） |
| 新增 | `src/views/system/user/modules/user-role-dialog.vue` |
| 修改 | `src/views/system/user/index.vue`（操作列 + 弹窗接入） |
| 修改 | `src/views/system/role/index.vue`（按钮 v-auth） |
| 修改 | `src/views/system/menu/index.vue`（按钮 v-auth） |

---

## 7. 下一步预告

本补全完成后，RBAC 五张表的「增删改查 + 分配关系 + 权限码」全链路打通。之后：
- 步骤23 应用开通（sys_tenant_module）可不受影响继续推进
- 可选增强：角色管理「用户数」列 + 角色下用户列表（需后端加 `GET /v1/roles/{id}/users`）

---

## 8. 与「三 realm 权限体系」设计的关系

`dev/三realm权限体系-设计.md`（⬜ 待批准）是更大的权限架构演进：拆 `sys_user`/`tenant_user`/`c_user` 三表、权限码带 `platform:`/`tenant:`/`user:` 前缀、token 加 realm、`super_admin` 通配放行。

**本补全与三 realm 不冲突、可共存：**
- 本补全是**当前联调立即可用**的务实方案（让用户管理/角色分配/权限码现在就跑通），改动小、风险低；
- 三 realm 落地时，本补全的接口形态（用户 CRUD + 分配角色）可保留，仅需把权限码加前缀、用户表迁移，功能逻辑平移；
- 建议路径：**先批准本补全恢复联调能力**，三 realm 作为后续架构演进按其 §11 渐进推进。若你更想直接推进三 realm，则本补全可暂缓——但三 realm 工作量大，期间联调仍会卡在「用户没角色」问题。
