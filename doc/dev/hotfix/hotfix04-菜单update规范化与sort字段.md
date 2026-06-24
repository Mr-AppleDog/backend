# hotfix04 — 菜单 update 规范化 + sort 字段补全

> 类型：hotfix（菜单更新 sort 不生效修复）。改后端 5 个文件，对齐规则7 + tenant 写法

> 📌 **文档状态（2026-06-24 核对）**：⚠️ 部分落地——sort 字段 + Controller 清理已落地；**`toUpdateEntity` 方案后被 `refactor/基类统一updateById` 取代**（改基类 updateById+partialUpdate），sort 字段添加仍有效。

## 1. 现象
编辑菜单排序，`PUT /v1/menu/1001`（sort=3）返回成功，但 `GET /v1/menu/tree` 返回 sort 仍是旧值 1 —— **sort 没更新**。

## 2. 根因（两个问题叠加）
### 2.1 MenuCreateDTO 缺 sort 字段
前端发了 `sort:3`，但 `MenuCreateDTO` 只有 parentId/menuName/menuCode/menuType/path/component/icon/visible/permission —— **没有 sort**。Spring `@RequestBody` 反序列化丢弃未知字段（sort 被丢），`toEntity(dto)` 生成的 `menu.sort=null`（TreeEntity.sort 是 Integer 包装类型）。

### 2.2 update 不符合规则7
`MenuController.updateMenu` 直接在 Controller 里：
```java
Menu menu = MenuConverter.INSTANCE.toEntity(dto);   // 新建 entity，缺字段→null
menu.setId(id);
menuService.updateById(menu);   // NOT_NULL 策略跳过 null → sort 不更新
```
- 用 `toEntity`（创建用）而非 `toUpdateEntity`（更新用）
- 逻辑在 Controller 不在 Service
- 对照规范：`TenantServiceImpl.updateTenant` 走 `getById → toUpdateEntity(dto, existing) → updateById`（非空覆盖、null 跳过保留原值），在 Service 层

`updateById` 的 NOT_NULL 策略 + `menu.sort=null` → sort 被跳过 → 不更新。

## 3. 修复方案（对齐 tenant 写法）
1. `MenuCreateDTO` 加 `sort` 字段
2. `MenuConverter` 加 `toUpdateEntity(DTO, @MappingTarget Menu)` + `@BeanMapping(IGNORE)`（非空覆盖、null 跳过）
3. `MenuService` 加 `updateMenu(Long id, MenuCreateDTO dto)`
4. `MenuServiceImpl` 实现：`getById` 查 existing → `toUpdateEntity` 覆盖 → `updateById`
5. `MenuController.updateMenu` 改为调 `menuService.updateMenu(id, dto)`，移除 Controller 里的 toEntity/updateById

## 4. 改动清单（5 个文件）

### 文件1：`MenuCreateDTO.java`（加 sort 字段）
在 `visible` 字段后加：
```java
    /** 排序号 — 数字越小越靠前 */
    private Integer sort;
```

### 文件2：`MenuConverter.java`（加 toUpdateEntity）
import 区加：
```java
import org.mapstruct.BeanMapping;
import org.mapstruct.NullValuePropertyMappingStrategy;
```
接口体内加（在 `toTreeVO` 后）：
```java
    /**
     * 更新 — DTO 非空字段覆盖到已有 Menu（规则7：更新场景用 toUpdateEntity）
     * @BeanMapping(IGNORE) → source 为 null 的字段不覆盖 target（保留原值，如 ancestors/status/createBy）
     */
    @BeanMapping(NullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void toUpdateEntity(MenuCreateDTO dto, @MappingTarget Menu menu);
```

### 文件3：`MenuService.java`（接口加方法）
```java
    /** 更新菜单/权限 — 非空字段覆盖（规则7） */
    void updateMenu(Long id, MenuCreateDTO dto);
```

### 文件4：`MenuServiceImpl.java`（实现 updateMenu）
在 `createMenu` 后加：
```java
    @Override
    public void updateMenu(Long id, MenuCreateDTO dto) {
        Menu menu = getById(id);
        BizAssert.notNull(menu, AuthErrorCode.MENU_NOT_FOUND);
        // 非空字段覆盖到已有 entity（@BeanMapping IGNORE → null 跳过，保留 ancestors/status 等原值）
        MenuConverter.INSTANCE.toUpdateEntity(dto, menu);
        updateById(menu);
    }
```
（MenuCreateDTO/Menu/AuthErrorCode/BizAssert 均已在 import 中）

### 文件5：`MenuController.java`（改调 service）
`updateMenu` 方法改为：
```java
    @Operation(summary = "更新菜单/权限")
    @AuditLog(module = "菜单", value = "更新菜单", type = OperationType.UPDATE)
    @PutMapping("/v1/menu/{id}")
    public Result<Void> updateMenu(@PathVariable Long id, @Valid @RequestBody MenuCreateDTO dto) {
        menuService.updateMenu(id, dto);
        return Result.success();
    }
```
并删除不再使用的 import：`com.kunlun.auth.converter.MenuConverter`、`com.kunlun.auth.model.entity.Menu`（Controller 其他方法未用）。

## 5. 验证
1. 后端 auth 重新编译启动
2. 前端菜单管理 → 编辑「系统管理」改 sort=3 → 保存
3. `GET /v1/menu/tree` → 系统管理 sort=3 ✅（不再是 1）
4. 改其他字段（menuName/icon/visible）→ 均生效；ancestors/status 等未传字段保留原值（不被清空）

## 6. 范围说明
- 本次只规范 menu 的 update（对齐规则7 + tenant）
- RoleController/UserController 若 update 也是 Controller 直接 toEntity+updateById，存在同类问题，后续可一并规范（本次不动，避免扩大）
- menuCode 更新时是否允许改（tenant 的 tenantCode 不可改）—— 当前 MenuCreateDTO 含 menuCode 且更新会覆盖，如需锁定 menuCode 不可改，后续单独处理
