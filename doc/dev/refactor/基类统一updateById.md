# refactor — 基类统一 updateById（融会贯通 JPA 范式）

> 类型：重构（架构层）。改基类 + 8 service + 2 关联表补 Converter，共约 16 处

> 📌 **文档状态（2026-06-24 核对）**：✅ 与当前代码一致，改动已全量落地（BaseServiceImpl abstract + getConverter + updateById(id,patch)；8 个 ServiceImpl 实现；MenuConverter 无 toUpdateEntity）。

## 1. 目标
在 `BaseServiceImpl` 落地 JPA 版 `updateById(id, entity)` 范式：
```
查 existing → clone(patch) → partialUpdate 非空覆盖 → updateById 持久化 → 返回 clone
```
所有 service 的 update 走这一个基类方法，统一规范。

## 2. 设计（适配 MyBatis-Plus，避开泛型障碍）

### 2.1 泛型障碍怎么避开
`BaseConverter<D, E>` 的 `partialUpdate(E, E)` 只用 **E**，不用 D。所以基类 `updateById(id, patchEntity)` 接收 **Entity**（非 DTO），`getConverter().partialUpdate(patch, existing)` 可调，D（CreateDTO vs UpdateDTO）不参与 → 泛型障碍消失。

### 2.2 UpdateDTO 怎么转 Entity
service 层各自把 DTO 转 Entity 传基类：
- 用 CreateDTO 的（menu/role）：`Converter.toEntity(createDto)`（已有）
- 用 UpdateDTO 的（tenant/plan）：Converter 加 `toEntity(UpdateDTO)` 重载（MapStruct 支持同名重载）

### 2.3 错误码（简化：固定通用码）
基类用固定 `ResultCode.NOT_FOUND`，**不**加 abstract notFoundErrorCode（子类不提供）。代价：前端收到 NOT_FOUND 无法区分是哪个业务对象不存在，但换来子类少实现一个方法。menu/tenant/plan 原来的业务码（MENU_NOT_FOUND 等）在 update 路径不再使用，其他路径仍用。

## 3. 基类完整代码

### 3.1 `BaseServiceImpl`（变 abstract）
```java
package com.kunlun.common.mybatis.service;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.kunlun.common.core.exception.BizAssert;
import com.kunlun.common.core.response.ResultCode;
import com.kunlun.common.mybatis.converter.BaseConverter;
import org.springframework.transaction.annotation.Transactional;

import java.io.Serializable;

public abstract class BaseServiceImpl<M extends BaseMapper<T>, T> extends ServiceImpl<M, T> implements BaseService<T> {

    /** 子类提供 Converter（partialUpdate/clone 用） */
    public abstract BaseConverter<?, T> getConverter();

    /**
     * 统一更新 — 融会贯通 JPA 版 updateById，适配 MyBatis-Plus
     * 查 existing → clone(patch) 防污染 → partialUpdate 非空覆盖 → updateById 持久化 → 返回 clone
     *
     * ⚠️ updateById(Serializable, T) 两参，与 MyBatis-Plus IService.updateById(T) 单参重载，不冲突
     * ⚠️ 内部 updateById(updated) 调单参（MyBatis-Plus），不递归
     * ⚠️ 未找到用固定 ResultCode.NOT_FOUND（简化，子类不再提供 notFoundErrorCode）
     */
    @Transactional(rollbackFor = Exception.class)
    public T updateById(Serializable id, T patch) {
        T before = getById(id);
        BizAssert.notNull(before, ResultCode.NOT_FOUND);
        BaseConverter<?, T> c = getConverter();
        T updated = c.partialUpdate(c.clone(patch), before);
        updateById(updated);
        return c.clone(updated);
    }
}
```

## 4. 改动清单（约 16 处）

| # | 文件 | 改动 |
|---|---|---|
| 1 | `BaseServiceImpl` | 变 abstract + 加 getConverter + updateById（§3.1） |
| 2 | `MenuServiceImpl` | 加 getConverter→MenuConverter；updateMenu 改 `updateById(id, MenuConverter.INSTANCE.toEntity(dto))` |
| 3 | `MenuConverter` | 删 toUpdateEntity（改用基类 partialUpdate，不再需要） |
| 4 | `RoleServiceImpl` | 加 getConverter→RoleConverter；**新增 updateRole(id, dto)**（从 Controller 移入）`updateById(id, RoleConverter.INSTANCE.toEntity(dto))` |
| 5 | `RoleService` 接口 | 加 `void updateRole(Long id, RoleCreateDTO dto)` |
| 6 | `RoleController` | updateRole 改调 `roleService.updateRole(id, dto)`（删 toEntity+setId+updateById） |
| 7 | `UserServiceImpl` | 加 getConverter→UserConverter（无 update） |
| 8 | `TenantServiceImpl` | 加 getConverter→TenantConverter；updateTenant 改 `updateById(dto.getId(), TenantConverter.INSTANCE.toEntity(dto))` |
| 9 | `TenantConverter` | 加 `Tenant toEntity(TenantUpdateDTO dto)` 重载 |
| 10 | `PlanServiceImpl` | 加 getConverter→PlanConverter；updatePlan 改 `updateById(dto.getId(), PlanConverter.INSTANCE.toEntity(dto))` |
| 11 | `PlanConverter` | 加 `Plan toEntity(PlanUpdateDTO dto)` 重载 |
| 12 | `PlanModuleServiceImpl` | 加 getConverter→PlanModuleConverter（无 update） |
| 13 | `UserRoleServiceImpl` | 加 getConverter→UserRoleConverter（关联表无 update） |
| 14 | `RoleMenuServiceImpl` | 加 getConverter→RoleMenuConverter |
| 15 | **新建** `UserRoleConverter` | `extends BaseConverter<UserRole, UserRole>`（D=E，关联表，满足 abstract） |
| 16 | **新建** `RoleMenuConverter` | `extends BaseConverter<RoleMenu, RoleMenu>`（D=E） |

## 5. 关联表 Converter（D=E，为满足 abstract）
```java
// UserRoleConverter.java（新建，kunlun-auth/converter）
@Mapper
public interface UserRoleConverter extends BaseConverter<UserRole, UserRole> {
    UserRoleConverter INSTANCE = Mappers.getMapper(UserRoleConverter.class);
}
```
RoleMenuConverter 同理。关联表无 update 场景，Converter 仅为满足 `abstract getConverter()`，不实际使用其方法。

## 6. 权衡与风险（请知悉）
1. **MyBatis-Plus `updateById(T)` 本身已是 NOT_NULL 非空更新**。本范式"查 existing + partialUpdate + updateById"功能等价但**多查一次 existing**。统一规范的代价。
2. **menu ancestors 不重算**：改 parentId 时 ancestors 不会联动更新（当前 updateMenu 也没处理，重构保持现状，属已知缺陷，不引入新问题）。若需处理，MenuServiceImpl 可 override updateById 补 ancestors 重算（本次不做）。
3. **关联表补 Converter**：UserRole/RoleMenu 无业务字段、无 update，建 D=E Converter 仅为满足 abstract，略别扭但无害。
4. **基类变 abstract**：所有现有 service 必须实现 `getConverter()`，否则编译失败（8 个 service 都要加）。已取消 notFoundErrorCode，子类只实现 getConverter。
5. **错误码简化**：基类用固定 `ResultCode.NOT_FOUND(404)`，前端收到 NOT_FOUND 无法区分业务对象（menu/tenant/plan 的 update 路径不再用业务码；其他路径仍用）。

## 7. 验证
1. 全量编译（auth + base，MapStruct 重新生成 ConverterImpl，含新增 toEntity 重载 + 关联表 Converter）
2. menu 编辑 sort/字段 → 生效（基类 updateById 走通）
3. tenant 编辑（不可改 tenantCode 验证：tenantCode 不变）
4. plan 编辑（planCode 不变）
5. role 编辑（原 Controller bug 修复：走 service 查 existing + 非空覆盖）

## 8. 范围说明
- 本次只统一 update 范式，不改 create/query/delete
- menu ancestors 重算、roleCode 不可改等增强留后续
