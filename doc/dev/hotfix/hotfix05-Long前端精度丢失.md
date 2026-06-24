# hotfix05 — Long 雪花 ID 前端精度丢失

> 类型：联调修补（hotfix，不占主序列编号）
> 状态：⬜ 待批准执行
> 前置：RBAC 补全（assign-roles 接口联调时暴露）

---

## 1. 现象

调用分配角色接口返回「用户不存在」：

```
POST /auth/v1/users/2069632769516601300/assign-roles   body {"roleIds":[1]}
→ {"code":1001,"msg":"用户不存在","data":null}
```

注意 URL 里的 id 是 `20696327695166013**00**`，而库里 admin 真实 `user_id` 是 `20696327695166013**46**` —— 末尾 `1346` 变成了 `1300`。

## 2. 根因

**JavaScript Number 精度丢失，不是后端 assign-roles 的 bug。**

- `Number.MAX_SAFE_INTEGER = 9007199254740991`（16 位，约 9×10¹⁵）
- 雪花 ID `2069632769516601346`（19 位，约 2×10¹⁸）**远超安全整数范围**
- JS 用 IEEE 754 双精度浮点表示 Number → 超出 2^53 后精度丢失 → `...1346` 被舍成 `...1300`
- 后端默认 Jackson 把 `Long` 序列化成 **JSON 数字** → 前端 `JSON.parse` 解析成 Number → 丢精度 → 前端拿丢精度的 id 调接口 → 后端 `getById(...1300)` 查不到 → `USER_NOT_FOUND`

链路：`后端 Long → JSON 数字 → 前端 JSON.parse → Number(丢精度) → 用错 id 调接口 → 用户不存在`

**影响范围**：所有雪花 id 经前端中转的地方都坏 —— 列表返回的 `id`（row.id 已经是错的）、编辑/删除/分配角色/分配菜单路径里的 `{id}`。只是 RBAC 补全第一次实际传 id 才暴露。

## 3. 修复方案

**后端把 `Long` 全局序列化成 `String`** → JSON 里 id 是字符串 → 前端不丢精度。

### 3.1 后端 — 新建 JacksonConfig（kunlun-common-core）

> 路径：`kunlun-common/kunlun-common-core/src/main/java/com/kunlun/common/core/config/JacksonConfig.java`
>
> 放 common-core：全局共享，auth/base 等所有服务受益；common-core 已有 `starter-web`（optional，含 jackson）。

```java
package com.kunlun.common.core.config;

import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Jackson 全局序列化配置 — Long → String
 *
 * ⚠️ 为什么：雪花ID（如 2069632769516601346）超过 JS Number.MAX_SAFE_INTEGER(9007199254740991)
 *    → 前端 JSON.parse 把大数字解析成 Number 时精度丢失（末尾被改）
 *    → 前端用丢精度的 ID 调接口 → 后端找不到 → "用户不存在"
 *    → 把 Long 序列化成 String，前端拿到字符串不丢精度
 *
 * ⚠️ 只影响序列化（响应）：Long → "2069632769516601346"（字符串）
 *    反序列化（请求）不受影响：前端传 "1" 或 1，Jackson 都能转成 Long
 */
@Configuration
public class JacksonConfig {

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer jacksonLongToStringCustomizer() {
        return builder -> {
            SimpleModule module = new SimpleModule();
            // Long（包装类型，实体字段多为 Long）+ long（基本类型）都转 String
            module.addSerializer(Long.class, ToStringSerializer.instance);
            module.addSerializer(Long.TYPE, ToStringSerializer.instance);
            builder.modules(module);
        };
    }
}
```

### 3.2 注册进 AutoConfiguration.imports

> 文件：`kunlun-common/kunlun-common-core/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`
>
> 现有内容是 GlobalExceptionHandler + ValidationExceptionHandler。追加一行。

```
com.kunlun.common.core.exception.GlobalExceptionHandler
com.kunlun.common.core.exception.ValidationExceptionHandler
com.kunlun.common.core.config.JacksonConfig
```

> 服务启动类（KunlunAuthApplication 等）在 `com.kunlun.{module}`，默认扫描不含 `com.kunlun.common.*`，共享 Bean 靠 imports 注册 —— 和现有 GlobalExceptionHandler 同机制。

### 3.3 前端 — 类型适配（可选，方案B）

> **方案A（只改后端 3.1+3.2）即可恢复联调**：前端 TS 类型仍声明 `id: number`，但运行时拿到 string —— 拼路径 `${id}`、传 body 都正常，TS 编译也通过（TS 不知道运行时实际是 string）。**最快恢复，先做这个。**
>
> 方案B（规范，可选后续）：把前端类型对齐成 string，避免「声明 number 实际 string」的不精确。改动点：
> - `types/api/api.d.ts`：`UserListItem.id/tenantId`、`RoleListItem.id/tenantId`、`MenuTreeNode.id/parentId`、`Auth.LoginResponse.userId/tenantId`、`Auth.UserInfo.userId/tenantId` → `string`
> - `api/system-manage.ts`：各 `id: number` 参数 → `string | number`；`fetchGetUserRoles` 返回 `(string|number)[]`；`fetchAssignRolesToUser` 的 `roleIds` → `(string|number)[]`
> - `user-role-dialog.vue`：`selectedRoleIds` ref → `(string|number)[]`
> - `user/index.vue`：`currentUserForRole` 的 `id` → `string | number`
>
> 页面里 `row.id` 用于拼路径/传参的地方**不用改**（`${id}` 接受 string/number，api 函数签名改 `string|number` 后自动兼容）。

## 4. 验证

1. 后端 `mvn -pl kunlun-common/kunlun-common-core -am compile` 通过
2. 重启 auth 服务，调 `GET /v1/users/list` → 响应里 `id` 是**字符串**（`"id":"2069632769516601346"`）而非数字
3. 前端重新登录（刷新拿新 token/数据），用户列表 id 不再丢精度
4. 调 `POST /v1/users/{真实id}/assign-roles` `{"roleIds":["1"]}` → 成功（不再「用户不存在」）
5. 编辑/删除用户、分配菜单等所有 id 传参恢复正常

## 5. 涉及文件

| 操作 | 文件 |
|------|------|
| 新增 | `kunlun-common-core/.../config/JacksonConfig.java` |
| 修改 | `kunlun-common-core/.../META-INF/spring/...AutoConfiguration.imports`（+1 行） |
| 可选 | 前端 `types/api/api.d.ts`、`api/system-manage.ts`、`user-role-dialog.vue`、`user/index.vue`（方案B） |

## 6. 备注

- 与「三 realm 权限体系」的 `@perm` 超管通配/接口打码**无关**，纯序列化层修复，互不影响。
- 网关（kunlun-gateway）是 WebFlux + 透传，不自己序列化业务 id（响应体透传下游），无需改。
