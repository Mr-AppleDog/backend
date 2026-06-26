# hotfix08 — 登录模型重构：account（邮箱/手机号）全局唯一，去掉 tenantCode

> 📌 **文档性质**：可执行开发步骤文档（规则1「文档先行」）。**用户批准后才能改代码**。
>
> ✅ **已执行（2026-06-25）**：后端 + DB + 前端全部落地，`mvn compile` BUILD SUCCESS，`vue-tsc` 无新增报错（仅 menuTransformer/menu-dialog 4 个预存）。执行中对文档三处修正：① `Validator` 实际包 `cn.hutool.core.lang`（非 §5/§8 写的 `cn.hutool.core.util`，据 hutool-all-5.8.34 jar + javap 实测 `isMobile/isEmail(CharSequence):boolean`）；② §4 migration SQL 用 information_schema 守卫真幂等（MySQL 无 DROP/ADD INDEX IF EXISTS）+ `IF` 处理空串（`COALESCE` 不处理空串）；③ RegisterDTO email 由 `@Email` 改 `@Pattern` 允空（`@Email` 对空串校验失败，无法表达"可选"，与"phone/email 至少一个"冲突）。详见 CLAUDE.md 变更记录。
>
> **所属**：三 realm 登录模型演进。修订 D 阶段（`/v1/auth/platform/login` + 租户登录带 tenantCode）+ hotfix06（租户登录页 tenantCode 字段）——**回退 tenantCode 分流**，改用 account 全局唯一登录。
>
> **决策（已与用户确认）**：
> - 登录标识 = **account（邮箱或手机号）**，跨 `sys_user`+`tenant_user` **全局唯一**（一个 account 全网一个账号，不跨租户多账号）
> - **都支持**：登录页一个 account 输入框，用户输手机号或邮箱都行，后端按格式判断查 phone 或 email
> - **平台也统一**：`sys_user`（admin）也用 account 登录
> - **username 降为可重复的显示名**，不参与登录、不唯一
> - **保留双登录入口**（`/v1/auth/platform/login` + `/v1/auth/login`，都改 `account+password`），不合并单入口（复用 hotfix06 双登录页结构 + 平台/租户产品分入口）
>
> **前置**：A-2/B/D/G/hotfix06/hotfix07 已落地（`sys_user`/`tenant_user` 两表、`UserDetailsServiceImpl.loadPlatform/loadTenant`、双登录页、`SysUserService`/`PlatformUserController` 均就位）。
>
> **规模**：大（动认证核心 + DB 约束 + 数据迁移 + 前端登录页）。后端 1 新建 + 6 改 + 2 DTO 改；前端 2 登录页 + api + i18n；DB migration + seed。

---

## 0. 定位与根因

### 0.1 为什么要改

D 阶段租户登录要 `tenantCode`，因为 `tenant_user.username` 是**租户内唯一**（不同租户可重名 `admin`），登录只传 username 会查多条，必须靠 tenantCode 定位租户。

但用户反馈：**租户用户不该输租户编码**。改用 account（邮箱/手机号）天然全局唯一作登录标识 → 登录按 account 全局查一条，命中记录的 tenantId 即定租户 → **tenantCode 彻底不需要**。username 降为可重复的显示名。

### 0.2 代价（用户已接受）

account 全局唯一 → **同一手机号/邮箱全网只能一个账号**，一个人不能在多个租户（学校）各有账号（如跨校任教的老师）。校园场景一校一租户、老师单校任职，可接受。

### 0.3 回退说明

| 被回退/改动的既有设计 | 现状 | 重构后 |
|---|---|---|
| D 阶段 `loadTenant(tenantCode, username)` | tenantCode→tenantId→(tenantId,username) 查 | `loadTenant(account)`：按 account 全局查 tenant_user 取 tenantId |
| D 阶段 principal `tenant::tenantCode::username` | 三段拼 | `tenant::account`（两段） |
| D 阶段 `TenantLookupMapper.selectIdByCode` | 按 tenantCode 查 tenantId | **废弃**（不再需要 tenantCode→tenantId） |
| hotfix06 租户登录页 tenantCode 输入框 | 必填 | **删除**，改 account 输入框 |
| `tenant_user.uk_tenant_username(tenant_id,username)` / `sys_user.uk_username` | username 唯一约束 | **删**，改 `uk_phone`/`uk_email` 全局唯一 |
| `TenantLoginDTO.tenantCode+username` / `PlatformLoginDTO.username` | username 登录 | 改 `account` |

### 0.4 不变项

- 双登录入口 `/v1/auth/platform/login` + `/v1/auth/login` 保留（body 改 account+password）
- 平台/租户双登录页保留（字段改 account，租户页去 tenantCode）
- `username` 字段保留（作显示名，仍 NOT NULL，但不唯一、不参与登录）
- C 端 `c_user`（Phase 7）不在本次范围；account 全局唯一范围暂限 sys_user+tenant_user

---

## 1. 前置条件

- ✅ `sys_user`/`tenant_user` 两表就位，均有 `phone`/`email`/`username` 字段（A-2/B）
- ✅ `UserDetailsServiceImpl.loadPlatform/loadTenant` 按 realm 路由（D）
- ✅ 双登录页就位（hotfix06）：`login/index.vue`（平台）、`tenant-login/index.vue`（租户）
- ✅ `SysUserService`/`SysUserServiceImpl`/`TenantUserService`/`TenantUserServiceImpl` 就位（B/hotfix07）
- ✅ DB：`sys_user.uk_username`（全局唯一）、`tenant_user.uk_tenant_username(tenant_id,username)`（租户内唯一）、phone/email 无唯一约束

---

## 2. 改动总览

| 类别 | 文件 | 动作 |
|------|------|------|
| DB | `sql/migration-hotfix08-account.sql` | 新建：sys_user/tenant_user 删 username 唯一 + 加 phone/email 全局唯一 |
| DB | `sql/seed-superadmin.sql` | 改：admin 补 phone/email（作登录 account） |
| 工具 | `AccountUniquenessChecker.java` | 新建：@Component，注入 SysUserMapper+TenantUserMapper，查两表 account 全局唯一 |
| DTO | `TenantLoginDTO.java` | 改：去 tenantCode+username → `account+password` |
| DTO | `PlatformLoginDTO.java` | 改：username → `account+password` |
| DTO | `RegisterDTO.java` | 改：phone/email 至少一个必填（account 来源）；username 仍必填（显示名）但去唯一性注释 |
| Criteria | `SysUserCriteria.java` | 加 `email` EQ（登录按 email 查） |
| Criteria | `TenantUserCriteria.java` | 加 `email` EQ（登录按 email 查） |
| 认证 | `UserDetailsServiceImpl.java` | `loadPlatform(account)`/`loadTenant(account)` 按 account 格式查 phone/email；principal 改 `realm::account` |
| Service | `TenantUserServiceImpl.java` | `register`：account 全局查重（AccountUniquenessChecker）+ setTenantId(SecurityUtils.getTenantId()) 修既有 bug |
| Service | `SysUserServiceImpl.java` | `createUser`：account 全局查重（AccountUniquenessChecker） |
| Service | `TenantUserService.java` | `login(TenantLoginDTO)` 签名随 DTO（内部取 account） |
| Controller | `AuthController.java` | 登录接口签名随 DTO（body 改 account+password） |
| 前端 | `login/index.vue` | formData `username` → `account`，调 `fetchPlatformLogin({account,password})` |
| 前端 | `tenant-login/index.vue` | 删 tenantCode 字段，formData `username`→`account`，调 `fetchTenantLogin({account,password})` |
| 前端 | `api/auth.ts` | `fetchPlatformLogin`/`fetchTenantLogin` 参数 username→account |
| 前端 | `types/api/api.d.ts` | `PlatformLoginParams`/`TenantLoginParams` 改 account（去 tenantCode） |
| 前端 | `locales/langs/zh.json`+`en.json` | placeholder.tenantCode 删/改 account 占位文案 |
| 废弃 | `TenantLookupMapper.java` | 不再使用（保留文件不删，避免破坏编译；标记 @Deprecated） |

---

## 3. 为什么这么做（设计原因）

### 3.1 为什么 account 全局唯一能去 tenantCode

`tenant_user` 内 `phone`/`email` 全局唯一（跨所有租户不重）→ 登录按 account 查 tenant_user 命中**唯一一条**记录 → 该记录的 `tenant_id` 即用户所属租户。不再需要用户前端提供租户线索。这是把"租户内唯一 username + 租户线索"换成"全局唯一 account + 自动定租户"。

### 3.2 为什么 phone/email 都加全局唯一约束（不只应用层查重）

DB 单表 UNIQUE 是**并发双保险**：应用层 `AccountUniquenessChecker` 查两表→存在重名才报错，但两请求并发都可能查到"不存在"→都插入。DB UNIQUE 兜底，第二个插入抛 DuplicateKeyException → GlobalExceptionHandler 转 `ACCOUNT_EXISTS`。跨表（sys_user 的 phone 和 tenant_user 的 phone 不重）仍靠应用层查两表（DB 跨表唯一做不到，除非触发器/单独 account 表，过度）。

### 3.3 为什么用 Hutool Validator 判断 account 格式

`cn.hutool.core.util.Validator.isMobile(s)`/`isEmail(s)` 现成正则，不重复造轮子（规则4 用工具类）。account 是手机号→查 phone 字段；是邮箱→查 email 字段；都不是→直接报"账号格式错误"，不查库。

### 3.4 为什么 username 仍 NOT NULL 但去唯一

username 降为显示名（前端展示"张三"），仍必填（用户得有显示名），但**可重复**（两个张三不冲突，登录靠 account 不靠 username）。去 DB UNIQUE 约束 + 去 register 查重。

### 3.5 为什么保留双登录入口（不合并单入口）

account 跨表全局唯一后，理论上可合并成单入口（后端查两表自动定 realm）。但保留双入口：① 复用 hotfix06 双登录页结构（改动小）；② 平台运营后台和租户后台产品上本就该分入口（不同系统）；③ 后端按入口预知 realm，少查一张表。替代方案（单入口）留后续可选。

### 3.6 为什么 register 要 setTenantId（修既有 bug）

`TenantUserServiceImpl.register` 现状 `save(user)` 时 user.tenantId 未 set → 建的 tenant_user.tenant_id=null（既有 bug，D 阶段只改了 loadTenant 的 criteria，没改 register）。本次 register 改用 account 登录模型，顺带修：`user.setTenantId(SecurityUtils.getTenantId())`（登录后建用户，SecurityUtils 有值）。

---

## 4. DB migration（新建）

**文件**：`sql\migration-hotfix08-account.sql`

```sql
-- ============================================================
-- hotfix08：登录模型改 account 全局唯一
-- sys_user / tenant_user：删 username 唯一约束 + 加 phone/email 全局唯一
-- ============================================================
-- 作用：username 降为可重复显示名；phone/email 升为全局唯一登录标识
-- 时机：停服窗口（DB + Java + 前端同步上线）
-- 前置：A-2/B 已执行（sys_user/tenant_user 两表就位）
-- 幂等：ALTER 加 IF NOT EXISTS（MySQL 8.0+）/ 用条件判断；下方用 DROP IF EXISTS
-- ============================================================

USE kunlun;

-- =========== sys_user（平台用户表，无 tenant_id） ===========
-- 删 username 全局唯一约束（username 降为可重复显示名）
ALTER TABLE sys_user DROP INDEX uk_username;

-- 加 phone 全局唯一（可空，UNIQUE 允许多 NULL → 未填 phone 的不冲突）
ALTER TABLE sys_user ADD UNIQUE KEY uk_phone (phone);

-- 加 email 全局唯一
ALTER TABLE sys_user ADD UNIQUE KEY uk_email (email);


-- =========== tenant_user（租户用户表，有 tenant_id） ===========
-- 删 (tenant_id, username) 租户内唯一约束
ALTER TABLE tenant_user DROP INDEX uk_tenant_username;

-- 加 phone 全局唯一（不带 tenant_id → 跨所有租户唯一）
ALTER TABLE tenant_user ADD UNIQUE KEY uk_phone (phone);

-- 加 email 全局唯一
ALTER TABLE tenant_user ADD UNIQUE KEY uk_email (email);


-- =========== 数据补全：admin 补 account（若 phone/email 为空） ===========
-- ⚠️ 登录改 account 后，admin 必须有 phone 或 email，否则登不了
--    若 admin 已有 phone/email 则跳过（WHERE 条件兜底）
UPDATE sys_user
SET phone = COALESCE(phone, '13800000000'),
    email = COALESCE(email, 'admin@kunlun.com')
WHERE username = 'admin' AND is_deleted = 0
  AND (phone IS NULL OR phone = '' OR email IS NULL OR email = '');


-- =========== 验证 ===========
-- SHOW INDEX FROM sys_user WHERE Key_name IN ('uk_phone','uk_email');   -- 应见 uk_phone/uk_email，无 uk_username
-- SHOW INDEX FROM tenant_user WHERE Key_name IN ('uk_phone','uk_email'); -- 应见 uk_phone/uk_email，无 uk_tenant_username
-- SELECT username, phone, email FROM sys_user WHERE username='admin';   -- admin 应有 phone/email
```

**逐段解释**：
- `sys_user`：`uk_username` 删（username 可重复）；`uk_phone`/`uk_email` 加（全局唯一，可空，UNIQUE 索引下多个 NULL 不冲突 → 只填了 email 没填 phone 的用户不冲突）。
- `tenant_user`：`uk_tenant_username(tenant_id,username)` 删；`uk_phone`/`uk_email` 加（**不带 tenant_id** → 跨租户全局唯一，这是去掉 tenantCode 的关键）。
- admin 补 account：`COALESCE` 保留已有值、只补空值；默认给 `13800000000`/`admin@kunlun.com`（联调用，生产改真实）。
- **跨表唯一**：DB 只保证单表内 phone/email 唯一；跨表（sys_user.phone 和 tenant_user.phone 不重）靠应用层 `AccountUniquenessChecker` 查两表（§5）。

> ⚠️ 执行前检查现有数据：`SELECT username, phone, email FROM sys_user;` + `SELECT username, phone, email FROM tenant_user;`。若有用户 phone 和 email 都为空，需先补（否则加 UNIQUE 后登录无 account）。`ADD UNIQUE KEY` 前若已有重复 phone/email 会失败，先去重。

---

## 5. AccountUniquenessChecker 工具（新建）

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\service\AccountUniquenessChecker.java`

```java
package com.kunlun.auth.service;

import cn.hutool.core.util.Validator;
import com.kunlun.auth.mapper.SysUserMapper;
import com.kunlun.auth.mapper.TenantUserMapper;
import com.kunlun.auth.model.entity.SysUser;
import com.kunlun.auth.model.entity.TenantUser;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * account 全局唯一检查器 — 跨 sys_user + tenant_user 两表查 account 是否已存在
 *
 * ⚠️ account = 邮箱或手机号，跨两表全局唯一（一个 account 全网一个账号）
 *    DB 单表 UNIQUE 只保证表内唯一；跨表唯一靠本检查器查两表（并发兜底靠 DB UNIQUE 抛 DuplicateKeyException）
 *
 * ⚠️ 只依赖 Mapper（不依赖 Service），避免循环依赖
 *    register/createUser 调 exists(account) 做查重
 *
 * ⚠️ account 格式判断用 Hutool Validator（规则4 工具类）：
 *    isMobile → 查 phone 字段；isEmail → 查 email 字段；都不是 → 调用方应提前校验格式
 */
@Component
@RequiredArgsConstructor
public class AccountUniquenessChecker {

    private final SysUserMapper sysUserMapper;
    private final TenantUserMapper tenantUserMapper;

    /**
     * account 是否已存在（跨两表）
     * @param account 手机号或邮箱
     * @return true=已存在（不可注册）
     */
    public boolean exists(String account) {
        // 按 account 格式选查询字段（裸构造 QueryWrapper 仅限本工具内部，规则6 单一入口豁免：跨表无对应 Criteria）
        QueryWrapper<SysUser> sysWrapper = new QueryWrapper<>();
        QueryWrapper<TenantUser> tenantWrapper = new QueryWrapper<>();
        if (Validator.isMobile(account)) {
            sysWrapper.eq("phone", account);
            tenantWrapper.eq("phone", account);
        } else {
            // 调用方保证 account 是邮箱（RegisterDTO/登录已校验格式）
            sysWrapper.eq("email", account);
            tenantWrapper.eq("email", account);
        }
        // 两表各查一条（count 存在即重复）
        return sysUserMapper.selectCount(sysWrapper) > 0
                || tenantUserMapper.selectCount(tenantWrapper) > 0;
    }
}
```

**逐段解释**：
- `@Component` 注入 `SysUserMapper`+`TenantUserMapper`（只依赖 Mapper，不循环依赖）。
- `exists(account)`：Hutool `Validator.isMobile` 判断格式 → 查 phone 或 email → 两表各 `selectCount` > 0 即已存在。
- **规则6 豁免说明**：本工具跨两表查 account，无对应单一 Entity 的 Criteria，用裸 `QueryWrapper.eq`。这是规则6 的合法例外（跨表无 Criteria 可绑），在注释标明。业务层 Service/Controller 仍走 QueryBuilder+Criteria，不受影响。

> 替代实现：若不想裸构造 QueryWrapper，可给 `SysUserCriteria`/`TenantUserCriteria` 各加 `phone`/`email` 字段（§7 已加），用 `QueryBuilder.build` 查。本工具为跨两表统一逻辑，用裸 wrapper 更紧凑。两种皆可，文档选裸 wrapper。

---

## 6. DTO 改造

### 6.1 `TenantLoginDTO.java`（改）

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\model\dto\TenantLoginDTO.java`

```java
package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 租户登录入参 — account + password（hotfix08：去 tenantCode，改 account 全局唯一登录）
 *
 * ⚠️ account = 邮箱或手机号，跨 sys_user+tenant_user 全局唯一 → 不再需要 tenantCode 定位租户
 *    后端按 account 格式判断查 phone/email，命中 tenant_user 取 tenantId
 */
@Data
public class TenantLoginDTO {

    /** 账号 — 邮箱或手机号（全局唯一，定位用户+租户） */
    @NotBlank(message = "账号不能为空")
    private String account;

    /** 密码 — 不能为空，长度5-20 */
    @NotBlank(message = "密码不能为空")
    @Size(min = 5, max = 20, message = "密码长度必须在5-20之间")
    private String password;
}
```

### 6.2 `PlatformLoginDTO.java`（改）

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\model\dto\PlatformLoginDTO.java`

```java
package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 平台登录入参 — account + password（hotfix08：username 改 account，与租户统一模型）
 * account = 邮箱或手机号，sys_user 全局唯一
 */
@Data
public class PlatformLoginDTO {

    /** 账号 — 邮箱或手机号（全局唯一） */
    @NotBlank(message = "账号不能为空")
    private String account;

    @NotBlank(message = "密码不能为空")
    @Size(min = 5, max = 20, message = "密码长度必须在5-20之间")
    private String password;
}
```

### 6.3 `RegisterDTO.java`（改）

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\model\dto\RegisterDTO.java`

```java
package com.kunlun.auth.model.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 注册入参（hotfix08：account 模型）
 *
 * ⚠️ account = phone 或 email（至少一个必填，作登录标识，全局唯一）
 *    username 仍必填（显示名），但可重复（不查重、不唯一）
 *    「phone/email 至少一个」在 Service 层 BizAssert 校验（注解难表达"至少一个"）
 */
@Data
public class RegisterDTO {

    /** 用户名 — 显示名，可重复（不参与登录） */
    @NotBlank(message = "用户名不能为空")
    @Size(min = 3, max = 20, message = "用户名长度必须在3-20之间")
    private String username;

    /** 密码 */
    @NotBlank(message = "密码不能为空")
    @Size(min = 5, max = 20, message = "密码长度必须在5-20之间")
    private String password;

    /** 姓名 */
    @NotBlank(message = "姓名不能为空")
    private String realName;

    /** 手机号 — 可选（但与 email 至少一个必填，作 account） */
    @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;

    /** 邮箱 — 可选（但与 phone 至少一个必填，作 account） */
    @Email(message = "邮箱格式不正确")
    private String email;
}
```

**逐段解释**：去 username 的 `@Pattern(字母数字下划线)`（显示名可任意）；phone/email 保持格式校验；"至少一个必填"在 Service `BizAssert.isTrue(StrUtil.isNotBlank(phone)||StrUtil.isNotBlank(email), ACCOUNT_REQUIRED)`。

---

## 7. Criteria 加 email EQ

### 7.1 `SysUserCriteria.java`（加 email）

在现有字段后加：

```java
    /** 邮箱精确匹配（登录按 email 查） */
    @Query(type = QueryType.EQ)
    private String email;
```

（phone EQ 已有，hotfix07 加的；email 补齐。username LIKE_RIGHT + usernameExact EQ 不变。）

### 7.2 `TenantUserCriteria.java`（加 email）

在现有字段后加：

```java
    /** 邮箱精确匹配（登录按 email 查） */
    @Query(type = QueryType.EQ)
    private String email;
```

（phone EQ 已有；email 补齐。tenantId/usernameExact 内部字段不变。）

---

## 8. UserDetailsServiceImpl 改造（核心）

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\service\UserDetailsServiceImpl.java`

`loadPlatform`/`loadTenant` 改按 account 查；`loadUserByUsername` principal 解析改两段；废弃 tenantCode 路径。

### 8.1 `loadUserByUsername`（principal 解析改两段）

```java
    @Override
    public UserDetails loadUserByUsername(String principal) throws UsernameNotFoundException {
        // principal 格式（hotfix08）：platform::{account} 或 tenant::{account}
        // （D 阶段三段 tenant::tenantCode::username 废弃）
        String[] parts = principal.split("::", 2);
        if (parts.length < 2) {
            throw new UsernameNotFoundException("无效的登录凭证格式");
        }
        Realm realm;
        try {
            realm = Realm.valueOf(parts[0].toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new UsernameNotFoundException("无效的登录凭证格式");
        }

        return switch (realm) {
            case PLATFORM -> loadPlatform(parts[1]);      // account
            case TENANT   -> loadTenant(parts[1]);          // account
            case USER     -> throw new UsernameNotFoundException("C端登录未开放（Phase 7）");
        };
    }
```

### 8.2 `loadPlatform(account)`（按 account 查 sys_user）

```java
    /**
     * 平台登录：按 account 查 sys_user（hotfix08：account=邮箱/手机号，全局唯一）
     * account 格式判断用 Hutool Validator → 查 phone 或 email
     */
    private LoginUser loadPlatform(String account) {
        SysUserCriteria c = new SysUserCriteria();
        if (Validator.isMobile(account)) {
            c.setPhone(account);
        } else {
            c.setEmail(account);
        }
        SysUser u = sysUserMapper.selectOne(QueryBuilder.build(c));
        if (u == null) {
            throw new UsernameNotFoundException("用户不存在");
        }
        return buildLoginUser(u, Realm.PLATFORM, null);
    }
```

### 8.3 `loadTenant(account)`（按 account 查 tenant_user，取 tenantId）

```java
    /**
     * 租户登录：按 account 查 tenant_user（hotfix08：account 全局唯一，命中即定租户，取 tenantId）
     * 不再需要 tenantCode→tenantId（TenantLookupMapper 废弃）
     */
    private LoginUser loadTenant(String account) {
        TenantUserCriteria c = new TenantUserCriteria();
        if (Validator.isMobile(account)) {
            c.setPhone(account);
        } else {
            c.setEmail(account);
        }
        TenantUser u = tenantUserMapper.selectOne(QueryBuilder.build(c));
        if (u == null) {
            throw new UsernameNotFoundException("用户不存在");
        }
        return buildLoginUser(u, Realm.TENANT, u.getTenantId());
    }
```

### 8.4 注入调整 + import

- 删 `TenantLookupMapper` 注入（废弃）+ 其 import
- 加 `import cn.hutool.core.util.Validator;`
- `TenantUserServiceImpl.doLogin` 拼 principal 改 `"tenant::" + dto.getAccount()`（原 `"tenant::" + tenantCode + "::" + username`）；`loginPlatform` 改 `"platform::" + dto.getAccount()`

**逐段解释**：
- principal 从三段（`tenant::tenantCode::username`）简化为两段（`tenant::account`）——`split("::", 2)` 限两段，account 本身不含 `::`。
- `loadPlatform`/`loadTenant`：Hutool `Validator.isMobile` 判断 → set `phone` 或 `email` criteria → `QueryBuilder.build` 查 → `selectOne`（account 全局唯一，命中一条）。
- `loadTenant` 取 `u.getTenantId()` 作 LoginUser.tenantId（不再从 tenantCode lookup）。
- `TenantLookupMapper` 不再注入（保留文件标 @Deprecated，避免破坏其他可能的引用）。

---

## 9. register/createUser 改造（account 查重 + tenantId 注入）

### 9.1 `TenantUserServiceImpl.register`（改）

```java
    @Override
    public Long register(RegisterDTO dto) {
        // account 至少一个（phone/email）— Service 层校验（注解难表达"至少一个"）
        BizAssert.isTrue(StrUtil.isNotBlank(dto.getPhone()) || StrUtil.isNotBlank(dto.getEmail()),
                AuthErrorCode.ACCOUNT_REQUIRED);

        // account 全局查重（跨 sys_user+tenant_user 两表）
        String account = StrUtil.isNotBlank(dto.getPhone()) ? dto.getPhone() : dto.getEmail();
        BizAssert.isFalse(accountUniquenessChecker.exists(account), AuthErrorCode.ACCOUNT_EXISTS);

        // username 不再查重（可重复显示名）

        // Converter 同名字段拷贝，password 加密 + status + tenantId 由 Service 补（规则7）
        TenantUser user = TenantUserConverter.INSTANCE.toEntity(dto);
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setStatus(0);
        user.setTenantId(SecurityUtils.getTenantId());   // ⚠️ 修既有 bug：register 未 set tenantId
        save(user);
        return user.getId();
    }
```

- 注入加 `private final AccountUniquenessChecker accountUniquenessChecker;` + `import cn.hutool.core.util.StrUtil;` + `import com.kunlun.auth.service.AccountUniquenessChecker;`（同包，无需 import）+ `import com.kunlun.common.security.context.SecurityUtils;`（已 import）。
- `AuthErrorCode.ACCOUNT_REQUIRED`/`ACCOUNT_EXISTS` 需新增（§10）。

### 9.2 `SysUserServiceImpl.createUser`（改）

```java
    @Override
    public Long createUser(RegisterDTO dto) {
        BizAssert.isTrue(StrUtil.isNotBlank(dto.getPhone()) || StrUtil.isNotBlank(dto.getEmail()),
                AuthErrorCode.ACCOUNT_REQUIRED);

        // account 全局查重（跨两表）
        String account = StrUtil.isNotBlank(dto.getPhone()) ? dto.getPhone() : dto.getEmail();
        BizAssert.isFalse(accountUniquenessChecker.exists(account), AuthErrorCode.ACCOUNT_EXISTS);

        // username 不再查重（原 usernameExact 查重删）

        SysUser user = SysUserConverter.INSTANCE.toEntity(dto);
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setStatus(0);
        // sys_user 无 tenantId（平台域），不 set
        save(user);
        return user.getId();
    }
```

- 注入加 `private final AccountUniquenessChecker accountUniquenessChecker;`。
- 删原 `usernameExact` 查重段（username 可重复）。

---

## 10. AuthErrorCode 加 account 段

**文件**：`kunlun-auth\src\main\java\com\kunlun\auth\enums\AuthErrorCode.java`

加两个码（1065-1066 段，G 阶段 realm 段 1060-1064 之后）：

```java
    ACCOUNT_REQUIRED(1065, "手机号或邮箱至少填写一个"),
    ACCOUNT_EXISTS(1066, "该手机号或邮箱已被注册"),
```

- `USERNAME_EXISTS` 保留（register 可能仍用，或后续删；本次 register 改 account 查重后不再调 USERNAME_EXISTS，但保留枚举不破坏其他引用）。

---

## 11. AuthController + TenantUserService（签名随 DTO）

### 11.1 `AuthController`（登录接口 body 随 DTO 改）

`login`/`platformLogin` 方法签名不变（仍 `@RequestBody TenantLoginDTO`/`PlatformLoginDTO`），DTO 内部字段改了 account 即可，Controller 无代码改动。`register` 同理（`RegisterDTO` 改了字段）。

> Controller 无需改代码，DTO 字段变更自动反映到接口契约。

### 11.2 `TenantUserService.login`/`loginPlatform`（内部取 account）

```java
    @Override
    public LoginVO login(TenantLoginDTO dto) {
        String principal = "tenant::" + dto.getAccount();   // 改：原 tenantCode + "::" + username
        return doLogin(principal, dto.getPassword());
    }

    @Override
    public LoginVO loginPlatform(PlatformLoginDTO dto) {
        String principal = "platform::" + dto.getAccount();  // 改：原 username
        return doLogin(principal, dto.getPassword());
    }
```

`doLogin` 不变（principal 带 realm::account，`loadUserByUsername` 解析）。

---

## 12. 前端改造

### 12.1 平台登录页 `login/index.vue`（username→account）

```typescript
// formData 改（预填 account 而非 username）
const formData = reactive({
  account: 'admin@kunlun.com',   // 改：原 username:'admin'；用 admin 的 email 作 account（或手机号）
  password: '123456',
  rememberPassword: true
})

const rules = computed<FormRules>(() => ({
  account: [{ required: true, message: t('login.placeholder.account'), trigger: 'blur' }],
  password: [{ required: true, message: t('login.placeholder.password'), trigger: 'blur' }]
}))

// handleSubmit 改
const { account, password } = formData
const { token, realm } = await fetchPlatformLogin({ account, password })
```

template 的 `prop="username"` + `v-model="formData.username"` 改 `prop="account"` + `v-model="formData.account"`，placeholder 改 `login.placeholder.account`。

### 12.2 租户登录页 `tenant-login/index.vue`（删 tenantCode，username→account）

```typescript
// formData 改（删 tenantCode，username→account）
const formData = reactive({
  account: '',
  password: '',
  rememberPassword: true
})

const rules = computed<FormRules>(() => ({
  account: [{ required: true, message: t('login.placeholder.account'), trigger: 'blur' }],
  password: [{ required: true, message: t('login.placeholder.password'), trigger: 'blur' }]
}))

// handleSubmit 改
const { account, password } = formData
const { token, realm } = await fetchTenantLogin({ account, password })
```

template：**删 `ElFormItem prop="tenantCode"` 整块**（tenantCode 输入框）；`prop="username"`→`prop="account"`，v-model/placeholder 同步。

### 12.3 `api/auth.ts`（参数 username→account）

```typescript
export function fetchTenantLogin(data: { account: string; password: string }) {
  return request.post<...>({ url: '/auth/v1/auth/login', data })
}
export function fetchPlatformLogin(data: { account: string; password: string }) {
  return request.post<...>({ url: '/auth/v1/auth/platform/login', data })
}
```

### 12.4 `types/api/api.d.ts`

```typescript
interface TenantLoginParams { account: string; password: string }
interface PlatformLoginParams { account: string; password: string }
```
（删 `tenantCode`/`username`）

### 12.5 i18n（zh.json/en.json）

- 加 `login.placeholder.account`：zh `"请输入手机号或邮箱"` / en `"Phone or Email"`
- 删 `login.placeholder.tenantCode`（租户页不再用）
- `login.placeholder.username` 保留（用户管理页新增用户仍用 username 显示名字段，非登录）

### 12.6 用户管理 `user-dialog.vue`（新建用户 account 必填）

`user-dialog.vue` 新建用户表单：phone/email 至少一个必填（前端校验提示"手机号或邮箱至少填一个，作为登录账号"），username 仍必填（显示名，可重复）。fetchCreateUser 传字段不变（RegisterDTO 已有 phone/email/username）。前端加一个"至少一个"的自定义校验。

> 本节前端 user-dialog 改动较小（加 account 至少一个校验提示），可不阻塞登录重构主线，留作 §12 附注。

---

## 13. 验证

```
1. 停服，执行 sql/migration-hotfix08-account.sql（改约束 + admin 补 account）
2. 按 §5-11 改/建后端 Java + §12 改前端
3. mvn -f D:/my/Kunlun/backend/pom.xml compile -q   → BUILD SUCCESS
4. 前端 vue-tsc 类型检查通过
5. 启动 gateway + auth + base + 前端 vite
6. 平台登录页输入 admin@kunlun.com / 123456 → 登录成功，realm=platform
   → 后端 SQL: SELECT ... FROM sys_user WHERE email = 'admin@kunlun.com'（或 phone）✅
7. 租户登录页输入 租户用户的手机号或邮箱 / 密码 → 登录成功（不输 tenantCode）
   → SQL: SELECT ... FROM tenant_user WHERE phone = ?（命中一条，取 tenant_id）✅
8. 注册新用户：phone 或 email 至少一个 + 全局不重 → 成功；重复 account → 报 ACCOUNT_EXISTS(1066)
9. username 重复：两个用户同名"张三" → 都能建（username 不查重）✅
10. 越权/隔离：租户用户登录后查 tenant_user 带 tenant_id 隔离不变
```

### 13.1 回归

```
✅ 平台超管 @perm 通配放行不变（token realm/userType 不变）
✅ 用户管理 list/CRUD（hotfix07 两套 Controller）不受影响（account 改的是登录，非用户管理 CRUD）
✅ 角色管理分流不变
✅ /v1/users/me 返回 UserInfoVO 不变（getUserInfo 按 realm 分流未动）
```

---

## 14. 风险

1. **DB 约束改需停服**：`DROP INDEX uk_username` + `ADD UNIQUE KEY uk_phone/uk_email` 期间若有无 account 的历史用户，加 UNIQUE 可能失败（重复或空值冲突）。执行前必须检查并补数据（§4 末尾）。`admin` 补 account 是关键（否则平台登录不了）。
2. **跨表唯一有并发窗口**：`AccountUniquenessChecker.exists` 查两表→并发请求可能都查到"不存在"→都插入。DB 单表 UNIQUE 兜底（第二个插入抛 DuplicateKeyException），但跨表（一个插 sys_user 一个插 tenant_user 同 phone）DB 兜不住——应用层查两表已大幅降低概率，极端并发仍可能漏。可接受（校园场景低并发），严格场景加分布式锁或单独 account 表。
3. **principal 两段解析向后兼容**：旧 token（三段 `tenant::tenantCode::username`）在新 `split("::",2)` 下 `parts[1]` 含 `tenantCode::username` 整体作 account → 查不到 → 登录失败。**用户需重新登录**（旧 token 过期自然替换），或 hotfix 上线前清旧 token。可接受（hotfix 窗口）。
4. **`TenantLookupMapper` 废弃但不删**：保留文件标 `@Deprecated`，避免破坏其他引用（若有）。后续可删。`selectIdByCode` 不再被调。
5. **account 格式判断边界**：Hutool `Validator.isMobile` 按中国手机号正则；若未来支持国际号需调整。邮箱用 `isEmail`。非手机非邮箱的 account 直接查 email（查不到报用户不存在），建议登录前前端校验格式。
6. **`USERNAME_EXISTS` 枚举保留**：register 改 account 查重后不再调 `USERNAME_EXISTS`，但保留枚举（其他引用/未来用）。不删避免编译破坏。
7. **回退 D 阶段 + hotfix06**：D 文档（`三realm权限体系-D-登录分流.md`）的 tenantCode 分流方案被本 hotfix 修订；hotfix06 租户登录页 tenantCode 字段被删。两文档需在"后续落地"区标注"hotfix08 修订"。CLAUDE.md 变更记录已记。

---

## 15. 下一步预告

- **C 端 c_user 登录**（Phase 7）：c_user 也用手机号，account 全局唯一范围要扩到 c_user（或 c_user 独立手机号池）。
- **单独 account 表**（可选）：若跨表唯一并发成为问题，抽 `sys_account(account, realm, user_id)` 单表全局唯一，所有登录查它。重构级，留后。
- **单入口登录**（可选）：account 跨表全局唯一后，可合并 platform/login + tenant/login 为单 /v1/auth/login，后端查两表自动定 realm。简化前端，但合并双登录页。
- **`TenantLookupMapper` 清理**：确认无引用后删除文件 + Mapper xml。

---

## 16. 执行批准

本文件为**开发步骤文档**（规则1）。**用户批准后**方可按 §4 执行 SQL（停服）+ 按 §5-11 改/建后端 + §12 改前端 + §13 验证。规模大、动认证核心 + DB 约束，建议停服窗口执行。未批准前不改任何代码/SQL。

> ✅ **已执行（2026-06-25）**。执行修正见文首「已执行」段。遗留项（非本次回归）：register 仅被公开 `/v1/auth/register`（permitAll 无 SecurityContext）调用、前端注册页 mock 不调 → 实为死代码，`setTenantId(SecurityUtils.getTenantId())` 在公开端点为 null（tenant_user.tenant_id NOT NULL 会抛），系 migration-three-realm §⑤ 起既有缺陷；user-dialog "phone/email 至少一个"前端校验按 §12.6 延后。
