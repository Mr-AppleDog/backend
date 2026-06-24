# 步骤19 — kunlun-base 服务骨架 + 租户 CRUD

> 前置条件：步骤01-18 全部已完成（8共享库 + auth认证服务完整 + 防暴力破解）
> 完成标志：`mvn compile` 编译通过 + Tenant CRUD 接口可访问（Swagger 可见）
> 归属模块：`kunlun-base`（SaaS 核心服务 — 租户/组织/字典/配置/数据权限）

> 📝 **修订记录（2026-06-22）**：
> - 编译错误：Tenant 补 `TableField` import；TenantServiceImpl 补 `java.util.List` import；3.1 节 isNull 已在步骤18加入（重复定义会报 duplicate method）→ 改为"无需修改 BizAssert"。
> - 逻辑修正：suspendTenant 错误码语义（过期租户不再误报"已暂停"）→ 拆 `isFalse(SUSPENDED)` + `isTrue(NORMAL)` + 新增 `TENANT_STATUS_INVALID(1105)`；resumeTenant 用 `isTrue(未过期)` 取代 `isTrue(false,...)` 反模式。
> - 健壮性：`TenantUpdateDTO.expireTime` 由 String 改为 `LocalDateTime` + `@JsonFormat`，避免格式不符时直接 500。
> - 补说明：唯一键 `uk_tenant_code` 与逻辑删除的陷阱（本步无删除接口故安全，加删除接口时须处理）；删除 3.21 过时的"list+filter"注释；明确非 TRIAL 许可证 `expireTime=null`=永久有效。

> 📌 **文档状态（2026-06-24 核对）**：本文为步骤19 撰写快照。代码此后经多轮重构（规则8 v1化 / 规则6 QueryBuilder / 规则7 MapStruct+基类 updateById / API POST化复数 / Spring Security，见 `refactor/`、`hotfix/`），下列点已与代码不符，以代码为准：
> - TenantController 移至 `controller.v1` 子包，路径 `/v1/tenants`（复数 + POST 化）
> - createTenant 改用 `QueryBuilder.build(criteria)` + `TenantConverter.INSTANCE.toEntity(dto)`（非裸 QueryWrapper + 手写 setter）
> - updateTenant 改用基类 `updateById(id, toEntity(dto))`（非 9 个 if-setter）
> - listTenants 改用 `@QueryOrder` + Converter 集合版 `toVO(list)`（非 `wrapper.orderByDesc`）
> - `toTenantVO` 手写 17 行已删（Converter 接管）
> - CorsConfig.java 已删（网关统一 CORS）
> - Tenant / TenantCreateDTO / TenantCriteria 新增 `planId` 字段
> - SaasErrorCode 扩增 1106 + 1110-1114 段；包路径 `enums`（非 `constant`）

---

## 1. 本步骤做什么

建 kunlun-base 服务模块骨架 + 实现 Tenant 租户 CRUD。

```
为什么租户是最先要建的？
  ❌ TenantLineHandlerImpl 引用的 sys_tenant 表还不存在 → 租户拦截器虽然代码写好了，但没有数据表
  ❌ 没有 sys_tenant 表 → 没有租户数据 → 整个 SaaS 多租户体系跑不起来
  ❌ 平台管理员（SUPER_TENANT_ID=0）无法管理租户 → 无法开通新学校

解决后：
  ✅ sys_tenant 表存在 → 租户拦截器正常工作 → 多租户体系真正生效
  ✅ 平台管理员可以管理租户（创建/更新/暂停/恢复，不提供硬删除）→ 开通新学校、暂停/过期管理
  ✅ kunlun-base 服务骨架就位 → 后续步骤（Org/Dict/Config）在此基础上渐进添加

目录结构变化：

backend/
├── pom.xml                                   ← 修改：加 <module>kunlun-base</module>
├── kunlun-common/
│   └── kunlun-common-core/
│       └── BizAssert.java                     ← 本步不改（isNull 已在步骤18加入）
├── kunlun-base/                               ← 新增：整个服务模块
│   ├── pom.xml                                ← 新增：服务模块 POM
│   └── src/
│       ├── main/
│       │   ├── java/com/kunlun/base/
│       │   │   ├── KunlunBaseApplication.java ← 新增：启动类
│       │   │   ├── config/
│       │   │   │   └── CorsConfig.java        ← 新增：跨域配置
│       │   │   ├── constant/
│       │   │   │   └── BaseConstant.java      ← 新增：模块常量
│       │   │   ├── enums/
│       │   │   │   ├── SaasErrorCode.java     ← 新增：1100-1199段错误码
│       │   │   │   ├── TenantStatus.java      ← 新增：租户状态枚举
│       │   │   │   └── LicenseType.java       ← 新增：许可证类型枚举
│       │   │   ├── exception/
│       │   │   │   ├── SaasException.java     ← 新增：模块异常
│       │   │   │   └── SaasExceptionHandler.java ← 新增：异常处理器
│       │   │   ├── model/
│       │   │   │   ├── entity/
│       │   │   │   │   └── Tenant.java        ← 新增：租户实体
│       │   │   │   ├── dto/
│       │   │   │   │   ├── TenantCreateDTO.java ← 新增
│       │   │   │   │   └── TenantUpdateDTO.java ← 新增
│       │   │   │   ├── criteria/
│       │   │   │   │   └── TenantCriteria.java  ← 新增
│       │   │   │   └── vo/
│       │   │   │   │   └── TenantVO.java       ← 新增
│       │   │   ├── mapper/
│       │   │   │   └── TenantMapper.java       ← 新增
│       │   │   ├── service/
│       │   │   │   ├── TenantService.java      ← 新增
│       │   │   │   └── impl/
│       │   │   │       └── TenantServiceImpl.java ← 新增
│       │   │   └── controller/
│       │   │       └── TenantController.java   ← 新增
│       │   └── resources/
│       │       └── application.yml             ← 新增：服务配置
│       └── test/                               ← 暂不建（联调测试）
│
└── sql/
    └── sys_tenant.sql                          ← 新增：建表 SQL
```

---

## 2. 为什么做

```
1. SaaS 的核心 = 多租户 → sys_tenant 是最底层的数据表 → 必须先建
   → 当前 TenantLineHandlerImpl 已经写好 → 但缺少数据表 → "有枪没子弹"

2. 租户拦截器如何工作？
   每条 SQL → TenantLineHandlerImpl 自动加 WHERE tenant_id = ?
   → sys_tenant 是 IGNORE_TENANT_TABLE → 不被拦截 → 平台管理员能看所有租户
   → 其他所有表都被拦截 → 租户间数据隔离

3. Tenant 实体的特殊性：
   sys_tenant 表 没有 tenant_id 列！
   → 因为它就是"定义租户的表" → sys_tenant.id 就是其他表里用的 tenant_id 值
   → 如果 sys_tenant 也有 tenant_id → "租户隔离自己" → 没意义

4. Auth vs Base 边界：
   auth 管"认证"（你是谁 → 登录/JWT/RBAC）
   base 管"组织"（你属于哪里 → 租户/组织/字典/配置）
   → User 留在 auth → base 不碰 User 表
   → 未来 auth 的 User 表加 org_id → 引用 base 的 sys_org → 跨服务关联
   → 当前阶段两个服务共享同一个 kunlun 数据库 → 不需要 Feign → 直接读
```

---

## 3. 每个文件的完整代码

### 3.1 BizAssert.java — 本步无需修改（isNull 已在步骤18加入）

> ⚠️ 初稿曾计划在本步给 `BizAssert` 新增 `isNull()` 方法用于唯一性检查。
> 但 `isNull()` 在**步骤18**（commit 2077fef，登录防暴力破解）就已经加进去了，
> 且注释里举的例子就是 `SaasErrorCode.TENANT_CODE_EXISTS` —— 和本步用法完全一致。
> → 照初稿再加一遍会产生 **duplicate method 编译错误**。
> → 本步直接复用现有的 `BizAssert.isNull(existing, errorCode)`，**不动 BizAssert**。
>
> 本步用到的断言方法（均已存在，无需新增）：
>   - `BizAssert.isNull(existing, TENANT_CODE_EXISTS)` — 编码未被占用（existing 为 null 才通过）
>   - `BizAssert.notNull(tenant, TENANT_NOT_FOUND)` — 租户存在
>   - `BizAssert.isFalse(suspended, TENANT_SUSPENDED)` — 已暂停则不重复暂停
>   - `BizAssert.isTrue(normal, TENANT_STATUS_INVALID)` — 仅 NORMAL 可暂停
>   - `BizAssert.isTrue(未过期, TENANT_EXPIRED)` — 恢复前校验未过期

### 3.2 根 pom.xml — 加 kunlun-base 模块

> 只加一行 `<module>`，其余不变

```xml
<modules>
    <module>kunlun-common</module>
    <module>kunlun-auth</module>
    <module>kunlun-base</module>          <!-- ← 新增 -->
</modules>
```

### 3.3 kunlun-base/pom.xml — 服务模块 POM

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
	xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
	<modelVersion>4.0.0</modelVersion>

	<!-- ⚠️ 服务的 parent 指向 backend（和 auth 同模式） -->
	<parent>
		<groupId>com.kunlun</groupId>
		<artifactId>backend</artifactId>
		<version>0.0.1-SNAPSHOT</version>
	</parent>

	<artifactId>kunlun-base</artifactId>
	<name>kunlun-base</name>
	<description>SaaS核心服务 — 租户/组织/字典/配置/数据权限</description>

	<dependencies>
		<!-- ===== 6 个共享库（version 不写，从父 POM depMgmt 取） ===== -->
		<dependency>
			<groupId>com.kunlun</groupId>
			<artifactId>kunlun-common-core</artifactId>
		</dependency>
		<dependency>
			<groupId>com.kunlun</groupId>
			<artifactId>kunlun-common-security</artifactId>
		</dependency>
		<dependency>
			<groupId>com.kunlun</groupId>
			<artifactId>kunlun-common-mybatis</artifactId>
		</dependency>
		<dependency>
			<groupId>com.kunlun</groupId>
			<artifactId>kunlun-common-cache</artifactId>
		</dependency>
		<dependency>
			<groupId>com.kunlun</groupId>
			<artifactId>kunlun-common-log</artifactId>
		</dependency>
		<dependency>
			<groupId>com.kunlun</groupId>
			<artifactId>kunlun-common-swagger</artifactId>
		</dependency>
		<!-- feign / event 本服务暂不用，按需再加 -->

		<!-- ===== Spring Web ===== -->
		<dependency>
			<groupId>org.springframework.boot</groupId>
			<artifactId>spring-boot-starter-web</artifactId>
		</dependency>

		<!-- ===== MySQL 驱动 ===== -->
		<dependency>
			<groupId>com.mysql</groupId>
			<artifactId>mysql-connector-j</artifactId>
			<scope>runtime</scope>
		</dependency>
	</dependencies>

	<!-- ⚠️ 服务模块必须加 spring-boot-maven-plugin -->
	<build>
		<plugins>
			<plugin>
				<groupId>org.springframework.boot</groupId>
				<artifactId>spring-boot-maven-plugin</artifactId>
			</plugin>
		</plugins>
	</build>
</project>
```

### 3.4 application.yml

```yaml
server:
  port: 8082                          # auth=8081, base=8082

spring:
  application:
    name: kunlun-base
  datasource:
    url: jdbc:mysql://localhost:3306/kunlun?useUnicode=true&characterEncoding=utf-8&serverTimezone=Asia/Shanghai
    username: root
    password: 123456
    driver-class-name: com.mysql.cj.jdbc.Driver
  data:
    redis:
      host: localhost
      port: 6379

mybatis-plus:
  mapper-locations: classpath*:/mapper/**/*.xml
  configuration:
    map-underscore-to-camel-case: true

knife4j:
  enable: true

springdoc:
  swagger-ui:
    path: /swagger-ui.html
  api-docs:
    path: /v3/api-docs
  packages-to-scan: com.kunlun.base.controller
  default-flat-param-object: true
```

> ⚠️ 注意：base 和 auth 共享同一个 MySQL 数据库 `kunlun`，只是端口不同（8082 vs 8081）

### 3.5 KunlunBaseApplication.java — 启动类

```java
package com.kunlun.base;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * kunlun-base 启动类 — SaaS 核心服务
 *
 * ⚠️ @MapperScan 只扫 base 模块的 mapper → 不扫 auth 的
 * ⚠️ 不需要 @ComponentScan → 共享库的 Bean 通过 AutoConfiguration.imports 自动发现
 */
@SpringBootApplication
@MapperScan("com.kunlun.base.mapper")
public class KunlunBaseApplication {

    public static void main(String[] args) {
        SpringApplication.run(KunlunBaseApplication.class, args);
    }
}
```

### 3.6 CorsConfig.java — 跨域配置

```java
package com.kunlun.base.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * CORS 跨域配置 — 和 auth 模块同模式
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOriginPatterns("http://localhost:*")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .exposedHeaders("Authorization", "X-User-Id", "X-Tenant-Id")
                .allowCredentials(true)
                .maxAge(3600);
    }
}
```

### 3.7 BaseConstant.java — 模块常量

```java
package com.kunlun.base.constant;

/**
 * base 模块常量 — SaaS 核心相关配置
 *
 * 常量跟着模块走（CLAUDE.md 规则5）：
 *   租户/组织/字典相关的常量放这里
 *   不放 SecurityConstant（认证库）也不放 MybatisConstant（数据库库）
 */
public final class BaseConstant {

    // ===== 租户 =====

    /** 超级租户名称 — 平台管理租户 */
    public static final String SUPER_TENANT_NAME = "平台管理";

    /** 超级租户编码 — 全局唯一 */
    public static final String SUPER_TENANT_CODE = "PLATFORM";

    /** 默认租户用户配额 */
    public static final int DEFAULT_MAX_USERS = 100;

    /** 默认组织层级深度 — 学校→院系→班级 = 3层 */
    public static final int DEFAULT_MAX_ORG_DEPTH = 3;

    /** 试用许可证默认天数 */
    public static final int TRIAL_DAYS = 30;

    // ===== 禁止实例化 =====

    private BaseConstant() {
    }
}
```

### 3.8 TenantStatus.java — 租户状态枚举

```java
package com.kunlun.base.enums;

import lombok.Getter;

/**
 * 租户状态枚举
 *
 * ⚠️ 不是 IErrorCode → 这是业务状态，不是错误码
 * ⚠️ 和 OperationType 同级别 → 描述业务含义，不描述错误
 */
@Getter
public enum TenantStatus {

    NORMAL(0, "正常"),
    SUSPENDED(1, "暂停"),
    EXPIRED(2, "已过期");

    private final int value;
    private final String desc;

    TenantStatus(int value, String desc) {
        this.value = value;
        this.desc = desc;
    }
}
```

### 3.9 LicenseType.java — 许可证类型枚举

```java
package com.kunlun.base.enums;

import lombok.Getter;

/**
 * 许可证类型枚举 — 租户的付费等级
 *
 * ⚠️ 不是 IErrorCode → 是业务分类，不是错误
 */
@Getter
public enum LicenseType {

    TRIAL(0, "试用版"),
    STANDARD(1, "标准版"),
    PREMIUM(2, "高级版");

    private final int value;
    private final String desc;

    LicenseType(int value, String desc) {
        this.value = value;
        this.desc = desc;
    }
}
```

### 3.10 SaasErrorCode.java — 1100-1199段错误码

```java
package com.kunlun.base.enums;

import com.kunlun.common.core.response.IErrorCode;

/**
 * SaaS 模块错误码 — 1100-1199 段（CLAUDE.md 错误码分配）
 *
 * implements IErrorCode → 可被 Result.fail / BizAssert / BaseException 接受
 *
 * ⚠️ 规则3（零魔法值）：业务里所有 SaaS 相关错误都用这里的枚举，禁止裸字符串
 *
 * 1100-1109：租户相关
 * 1110-1119：组织相关（步骤20定义）
 * 1120-1129：字典相关（步骤21定义）
 * 1130-1139：配置/数据权限相关（步骤22定义）
 */
public enum SaasErrorCode implements IErrorCode {

    // ===== 租户 错误码 1100-1109 =====
    TENANT_NOT_FOUND(1100, "租户不存在"),
    TENANT_CODE_EXISTS(1101, "租户编码已存在"),
    TENANT_SUSPENDED(1102, "租户已暂停"),
    TENANT_EXPIRED(1103, "租户已过期"),
    TENANT_USER_QUOTA_EXCEEDED(1104, "租户用户数已达上限"),
    TENANT_STATUS_INVALID(1105, "租户状态异常，无法操作"),

    ;

    private final int code;
    private final String msg;

    SaasErrorCode(int code, String msg) {
        this.code = code;
        this.msg = msg;
    }

    @Override
    public int getCode() { return code; }

    @Override
    public String getMsg() { return msg; }
}
```

### 3.11 SaasException.java — 模块异常

```java
package com.kunlun.base.exception;

import com.kunlun.common.core.exception.BaseException;
import com.kunlun.common.core.response.IErrorCode;

/**
 * SaaS 模块异常 — extends BaseException
 *
 * 用法：throw new SaasException(SaasErrorCode.TENANT_NOT_FOUND);
 * → 被 SaasExceptionHandler 捕获 → 转成 Result.fail(errorCode) 返回前端
 *
 * ⚠️ 业务里通常用 BizAssert（断言），比手动 throw 更简洁
 *    → BizAssert.notNull(tenant, SaasErrorCode.TENANT_NOT_FOUND);
 *    → 只有需要"抛特定类型"时才用 SaasException
 */
public class SaasException extends BaseException {

    public SaasException(IErrorCode errorCode) {
        super(errorCode);
    }
}
```

### 3.12 SaasExceptionHandler.java — 异常处理器

```java
package com.kunlun.base.exception;

import com.kunlun.common.core.response.IErrorCode;
import com.kunlun.common.core.response.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * SaaS 模块异常处理器 — 和 AuthExceptionHandler 同模式
 *
 * ⚠️ @Order(Ordered.HIGHEST_PRECEDENCE)：
 *   SaasException extends BaseException → 两个 Handler 都能接
 *   → 优先级高的先匹配 → SaasExceptionHandler 先接
 *   → GlobalExceptionHandler 不会收到 SaasException
 *
 * ⚠️ HTTP 状态码映射：
 *   TENANT_SUSPENDED(1102) / TENANT_EXPIRED(1103) → HTTP 403 FORBIDDEN
 *   → 租户暂停/过期 → 请求被拒绝 → HTTP 语义是"禁止"
 *   → 其他 SaaS 异常 → HTTP 200 OK（业务错误码在 body 里）
 */
@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class SaasExceptionHandler {

    @ExceptionHandler(SaasException.class)
    public ResponseEntity<Result<Void>> handleSaasException(SaasException e) {
        IErrorCode errorCode = e.getErrorCode();
        int code = errorCode.getCode();

        // 1102=TENANT_SUSPENDED, 1103=TENANT_EXPIRED → HTTP 403
        // 其他 SaaS 异常 → HTTP 200（业务错误码在 body 里）
        HttpStatus httpStatus;
        if (code == 1102 || code == 1103) {
            httpStatus = HttpStatus.FORBIDDEN;
        } else {
            httpStatus = HttpStatus.OK;
        }

        log.warn("SaaS异常: code={}, msg={}", code, errorCode.getMsg());
        return ResponseEntity.status(httpStatus).body(Result.fail(errorCode));
    }
}
```

### 3.13 Tenant.java — 租户实体

> ⚠️ **最关键的设计点**：Tenant extends BaseEntity 但 **没有 tenant_id 字段**

```java
package com.kunlun.base.model.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.kunlun.base.enums.LicenseType;
import com.kunlun.base.enums.TenantStatus;
import com.kunlun.common.mybatis.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 租户实体 — SaaS 多租户的核心表
 *
 * ⚠️ 为什么 Tenant extends BaseEntity 但没有 tenantId 字段？
 *   sys_tenant 是"定义租户"的表 → 它的 id 就是其他表里用的 tenant_id 值
 *   → 如果 sys_tenant 也被租户拦截 → "租户隔离自己" → 没意义
 *   → MybatisConstant.IGNORE_TENANT_TABLE = "sys_tenant" → 租户拦截器跳过此表
 *   → 平台管理员(SUPER_TENANT_ID=0)能看到所有租户 → 这才对
 *
 * ⚠️ BaseEntity 的 tenantId 字段 → 在 Tenant 上用 @TableField(exist = false) 排除
 *   → 不会映射到数据库列 → 数据库表没有 tenant_id → 拦截器也不会给此表加 WHERE
 *
 * ⚠️ 字段设计原则：
 *   - 租户编码 tenantCode → 全局唯一（不同学校不能重名）
 *   - 配额(maxUsers/maxOrgDepth) → 直接放字段，不单独建 quota 表（当前只有2个配额值）
 *   - 许可证类型 licenseType → 用枚举值(TINYINT)，不建外键表（只有3个等级）
 *   - 状态 status → 用枚举值(TINYINT)：0=正常 1=暂停 2=过期
 *   - 过期时间 expireTime → DateTime，到期后自动标记 EXPIRED
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_tenant")
public class Tenant extends BaseEntity {

    /** 租户名称 — "清华大学"、"北京大学" */
    private String tenantName;

    /** 租户编码 — "TSINGHUA"、"PKU"，全局唯一 */
    private String tenantCode;

    /** 联系人姓名 — 租户管理员 */
    private String contactName;

    /** 联系人电话 */
    private String contactPhone;

    /** 自定义域名 — 如 tsinghua.kunlun.com（可选，用于 SaaS 路由） */
    private String domain;

    /** 许可证类型 — 0=试用 1=标准 2=高级（对应 LicenseType 枚举） */
    private Integer licenseType;

    /** 租户状态 — 0=正常 1=暂停 2=过期（对应 TenantStatus 枚举） */
    private Integer status;

    /** 过期时间 — 许可证到期日期 */
    private LocalDateTime expireTime;

    /** 用户配额 — 最大用户数 */
    private Integer maxUsers;

    /** 组织层级配额 — 最大组织深度（学校→院系→班级=3） */
    private Integer maxOrgDepth;

    /** 租户 Logo URL */
    private String logo;

    /** 备注 */
    private String remark;

    /**
     * ⚠️ BaseEntity 的 tenantId 字段 → 在 Tenant 上排除
     * sys_tenant 表不需要 tenant_id 列 → 它本身就是定义 tenant_id 的表
     */
    @TableField(exist = false)
    private Long tenantId;
}
```

> ⚠️ **解释 @TableField(exist = false)**：
> BaseEntity 定义了 `tenantId` 字段 → 所有继承 BaseEntity 的实体都有这个字段
> 但 Tenant 不需要它 → 用 `@TableField(exist = false)` 告诉 MyBatis-Plus "这个字段不映射到数据库列"
> → 数据库表 `sys_tenant` 不会有 `tenant_id` 列 → 租户拦截器也不会给此表加 `WHERE tenant_id=?`

### 3.14 TenantCreateDTO.java — 创建入参

```java
package com.kunlun.base.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 租户创建 DTO — 平台管理员创建新租户
 *
 * ⚠️ 所有校验注解都有中文 message → 校验失败时前端能看到具体提示
 */
@Data
public class TenantCreateDTO {

    /** 租户名称 — 如"清华大学" */
    @NotBlank(message = "租户名称不能为空")
    @Size(max = 100, message = "租户名称最长100字符")
    private String tenantName;

    /** 租户编码 — 如"TSINGHUA"，全局唯一 */
    @NotBlank(message = "租户编码不能为空")
    @Size(min = 2, max = 50, message = "租户编码长度2-50字符")
    @Pattern(regexp = "^[A-Z][A-Z0-9_]*$", message = "租户编码必须大写字母开头，只含大写字母/数字/下划线")
    private String tenantCode;

    /** 联系人姓名 */
    @NotBlank(message = "联系人不能为空")
    @Size(max = 50, message = "联系人最长50字符")
    private String contactName;

    /** 联系人电话 */
    @NotBlank(message = "联系电话不能为空")
    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "联系电话格式不正确")
    private String contactPhone;

    /** 自定义域名（可选） */
    private String domain;

    /** 许可证类型 — 0=试用 1=标准 2=高级（默认试用） */
    private Integer licenseType;

    /** 用户配额（默认100） */
    private Integer maxUsers;

    /** 组织层级配额（默认3） */
    private Integer maxOrgDepth;

    /** 备注 */
    private String remark;
}
```

### 3.15 TenantUpdateDTO.java — 更新入参

```java
package com.kunlun.base.model.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 租户更新 DTO — 平台管理员修改租户信息
 *
 * ⚠️ 更新时 tenantCode 不可改（租户编码是全局唯一标识 → 改编码会破坏引用关系）
 * ⚠️ 只改可变字段：名称/联系人/配额/许可证类型/状态/域名/备注
 */
@Data
public class TenantUpdateDTO {

    /** 租户ID — 必传 */
    @NotNull(message = "租户ID不能为空")
    private Long id;

    /** 租户名称 */
    @Size(max = 100, message = "租户名称最长100字符")
    private String tenantName;

    /** 联系人姓名 */
    @Size(max = 50, message = "联系人最长50字符")
    private String contactName;

    /** 联系人电话 */
    @Size(max = 20, message = "联系电话最长20字符")
    private String contactPhone;

    /** 自定义域名 */
    private String domain;

    /** 许可证类型 */
    private Integer licenseType;

    /** 租户状态 */
    private Integer status;

    /** 用户配额 */
    private Integer maxUsers;

    /** 组织层级配额 */
    private Integer maxOrgDepth;

    /** 过期时间 — JSON 格式 yyyy-MM-dd HH:mm:ss */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime expireTime;

    /** 备注 */
    private String remark;

    /** 租户 Logo URL */
    private String logo;
}
```

### 3.16 TenantCriteria.java — 查询条件

```java
package com.kunlun.base.model.criteria;

import com.kunlun.base.model.entity.Tenant;
import com.kunlun.common.mybatis.annotation.Query;
import com.kunlun.common.mybatis.criteria.BaseCriteria;
import com.kunlun.common.mybatis.enums.QueryType;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 租户查询条件 — 平台管理员搜索租户
 *
 * ⚠️ extends BaseCriteria<Tenant> + @Query注解 → QueryBuilder自动拼条件
 * ⚠️ sys_tenant 是 IGNORE_TENANT_TABLE → 查询不受租户隔离 → 平台管理员看全部
 */
@Data
@EqualsAndHashCode(callSuper = false)
public class TenantCriteria extends BaseCriteria<Tenant> {

    /** 租户名称模糊搜索 */
    @Query(type = QueryType.LIKE)
    private String tenantName;

    /** 租户编码精确搜索 */
    @Query(type = QueryType.EQ)
    private String tenantCode;

    /** 状态筛选 — 0=正常 1=暂停 2=过期 */
    @Query(type = QueryType.EQ)
    private Integer status;

    /** 许可证类型筛选 */
    @Query(type = QueryType.EQ)
    private Integer licenseType;

    /** 联系人模糊搜索 */
    @Query(type = QueryType.LIKE)
    private String contactName;
}
```

### 3.17 TenantVO.java — 输出视图

```java
package com.kunlun.base.model.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 租户输出 VO — 给前端看的租户信息
 *
 * ⚠️ 无校验注解（VO 是输出，不需要校验）
 * ⚠️ 不暴露审计字段（前端不需要 createBy/updateBy 等）
 */
@Data
public class TenantVO {

    private Long id;
    private String tenantName;
    private String tenantCode;
    private String contactName;
    private String contactPhone;
    private String domain;
    private Integer licenseType;
    private Integer status;
    private LocalDateTime expireTime;
    private Integer maxUsers;
    private Integer maxOrgDepth;
    private String logo;
    private String remark;
    private LocalDateTime createTime;
}
```

### 3.18 TenantMapper.java

```java
package com.kunlun.base.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kunlun.base.model.entity.Tenant;
import org.apache.ibatis.annotations.Mapper;

/**
 * 租户 Mapper — 和 auth 模块同模式
 */
@Mapper
public interface TenantMapper extends BaseMapper<Tenant> {
}
```

### 3.19 TenantService.java

```java
package com.kunlun.base.service;

import com.kunlun.base.model.criteria.TenantCriteria;
import com.kunlun.base.model.dto.TenantCreateDTO;
import com.kunlun.base.model.dto.TenantUpdateDTO;
import com.kunlun.base.model.entity.Tenant;
import com.kunlun.base.model.vo.TenantVO;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.mybatis.service.BaseService;

/**
 * 租户服务接口
 */
public interface TenantService extends BaseService<Tenant> {

    /** 创建租户 → 返回新租户ID */
    Long createTenant(TenantCreateDTO dto);

    /** 更新租户信息 */
    void updateTenant(TenantUpdateDTO dto);

    /** 暂停租户 → 禁止该租户所有用户访问 */
    void suspendTenant(Long tenantId);

    /** 恢复租户 → 从暂停恢复为正常 */
    void resumeTenant(Long tenantId);

    /** 分页查询租户列表（平台管理员用） */
    PageResult<TenantVO> listTenants(TenantCriteria criteria, int pageNum, int pageSize);

    /** 查询租户详情 */
    TenantVO getTenantDetail(Long id);
}
```

### 3.20 TenantServiceImpl.java — 租户服务实现

```java
package com.kunlun.base.service.impl;

import cn.hutool.core.util.ObjectUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.kunlun.base.constant.BaseConstant;
import com.kunlun.base.enums.LicenseType;
import com.kunlun.base.enums.SaasErrorCode;
import com.kunlun.base.enums.TenantStatus;
import com.kunlun.base.mapper.TenantMapper;
import com.kunlun.base.model.criteria.TenantCriteria;
import com.kunlun.base.model.dto.TenantCreateDTO;
import com.kunlun.base.model.dto.TenantUpdateDTO;
import com.kunlun.base.model.entity.Tenant;
import com.kunlun.base.model.vo.TenantVO;
import com.kunlun.base.service.TenantService;
import com.kunlun.common.core.exception.BizAssert;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.common.mybatis.service.BaseServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 租户服务实现
 *
 * ⚠️ sys_tenant 是 IGNORE_TENANT_TABLE → 所有查询不受租户隔离 → 平台管理员看全部
 * ⚠️ Tenant 实体的 tenantId 字段用 @TableField(exist=false) → 不映射到数据库
 */
@Service
@RequiredArgsConstructor
public class TenantServiceImpl extends BaseServiceImpl<TenantMapper, Tenant> implements TenantService {

    @Override
    public Long createTenant(TenantCreateDTO dto) {
        // 检查租户编码唯一性（全局唯一，不受租户隔离）
        // ⚠️ 用 getOne() + BizAssert.isNull() → 语义清晰："这个编码有没有已被占用"
        // ⚠️ 不用 lambdaQuery().eq().count() → 语义不对（问"有多少条"而不是"有没有")
        // ⚠️ 不用 lambdaQuery().eq().exists() → 链式查询统一用 QueryWrapper
        Tenant existing = getOne(new QueryWrapper<Tenant>()
                .eq("tenant_code", dto.getTenantCode()));
        BizAssert.isNull(existing, SaasErrorCode.TENANT_CODE_EXISTS);

        Tenant tenant = new Tenant();
        tenant.setTenantName(dto.getTenantName());
        tenant.setTenantCode(dto.getTenantCode());
        tenant.setContactName(dto.getContactName());
        tenant.setContactPhone(dto.getContactPhone());
        tenant.setDomain(dto.getDomain());
        tenant.setLicenseType(ObjectUtil.isNull(dto.getLicenseType()) ? LicenseType.TRIAL.getValue() : dto.getLicenseType());
        tenant.setStatus(TenantStatus.NORMAL.getValue());
        tenant.setMaxUsers(ObjectUtil.isNull(dto.getMaxUsers()) ? BaseConstant.DEFAULT_MAX_USERS : dto.getMaxUsers());
        tenant.setMaxOrgDepth(ObjectUtil.isNull(dto.getMaxOrgDepth()) ? BaseConstant.DEFAULT_MAX_ORG_DEPTH : dto.getMaxOrgDepth());
        tenant.setRemark(dto.getRemark());

        // 试用版 → 过期时间 = 创建后30天
        // ⚠️ 标准版/高级版不设 expireTime → null = 永久有效（付费版按合同期，由平台手动续期）
        if (ObjectUtil.equal(tenant.getLicenseType(), LicenseType.TRIAL.getValue())) {
            tenant.setExpireTime(LocalDateTime.now().plusDays(BaseConstant.TRIAL_DAYS));
        }

        save(tenant);
        return tenant.getId();
    }

    @Override
    public void updateTenant(TenantUpdateDTO dto) {
        Tenant tenant = getById(dto.getId());
        BizAssert.notNull(tenant, SaasErrorCode.TENANT_NOT_FOUND);

        // ⚠️ tenantCode 不可改 → 更新时不接收 tenantCode → 不会覆盖
        // 只更新非null字段 → 避免把已有值覆盖为null
        if (ObjectUtil.isNotEmpty(dto.getTenantName())) {
            tenant.setTenantName(dto.getTenantName());
        }
        if (ObjectUtil.isNotEmpty(dto.getContactName())) {
            tenant.setContactName(dto.getContactName());
        }
        if (ObjectUtil.isNotEmpty(dto.getContactPhone())) {
            tenant.setContactPhone(dto.getContactPhone());
        }
        if (ObjectUtil.isNotEmpty(dto.getDomain())) {
            tenant.setDomain(dto.getDomain());
        }
        if (ObjectUtil.isNotNull(dto.getLicenseType())) {
            tenant.setLicenseType(dto.getLicenseType());
        }
        if (ObjectUtil.isNotNull(dto.getMaxUsers())) {
            tenant.setMaxUsers(dto.getMaxUsers());
        }
        if (ObjectUtil.isNotNull(dto.getMaxOrgDepth())) {
            tenant.setMaxOrgDepth(dto.getMaxOrgDepth());
        }
        if (ObjectUtil.isNotEmpty(dto.getRemark())) {
            tenant.setRemark(dto.getRemark());
        }
        if (ObjectUtil.isNotEmpty(dto.getLogo())) {
            tenant.setLogo(dto.getLogo());
        }
        if (ObjectUtil.isNotNull(dto.getStatus())) {
            tenant.setStatus(dto.getStatus());
        }
        // expireTime 现在是 LocalDateTime（DTO 用 @JsonFormat 反序列化），无需再 parse
        if (ObjectUtil.isNotNull(dto.getExpireTime())) {
            tenant.setExpireTime(dto.getExpireTime());
        }

        updateById(tenant);
    }

    @Override
    public void suspendTenant(Long tenantId) {
        Tenant tenant = getById(tenantId);
        BizAssert.notNull(tenant, SaasErrorCode.TENANT_NOT_FOUND);

        Integer status = tenant.getStatus();
        // 已暂停 → 不重复操作（这里抛 TENANT_SUSPENDED 语义才准确：它确实已暂停）
        BizAssert.isFalse(ObjectUtil.equal(status, TenantStatus.SUSPENDED.getValue()),
                SaasErrorCode.TENANT_SUSPENDED);
        // 仅 NORMAL 可暂停；已过期等非正常态 → 状态异常（引导先续费）
        BizAssert.isTrue(ObjectUtil.equal(status, TenantStatus.NORMAL.getValue()),
                SaasErrorCode.TENANT_STATUS_INVALID);

        tenant.setStatus(TenantStatus.SUSPENDED.getValue());
        updateById(tenant);
    }

    @Override
    public void resumeTenant(Long tenantId) {
        Tenant tenant = getById(tenantId);
        BizAssert.notNull(tenant, SaasErrorCode.TENANT_NOT_FOUND);

        // 恢复前校验"未过期"：
        //   expireTime 为 null（永久有效）或 >= now → 可恢复
        //   expireTime < now → 已过期，需先续期（更新 expireTime）才能恢复
        // ⚠️ 把"可恢复"直接写成断言条件，不用 BizAssert.isTrue(false, ...) 那种"断言永假"的反模式
        BizAssert.isTrue(ObjectUtil.isNull(tenant.getExpireTime())
                        || !tenant.getExpireTime().isBefore(LocalDateTime.now()),
                SaasErrorCode.TENANT_EXPIRED);

        tenant.setStatus(TenantStatus.NORMAL.getValue());
        updateById(tenant);
    }

    @Override
    public PageResult<TenantVO> listTenants(TenantCriteria criteria, int pageNum, int pageSize) {
        QueryWrapper<Tenant> wrapper = QueryBuilder.build(criteria);
        wrapper.orderByDesc("create_time");

        IPage<Tenant> page = new Page<>(pageNum, pageSize);
        IPage<Tenant> result = page(page, wrapper);

        // Tenant → TenantVO（手动映射，未来可用 MapStruct）
        List<TenantVO> voList = result.getRecords().stream()
                .map(this::toTenantVO)
                .toList();

        return PageResult.of(voList, result.getTotal(), pageNum, pageSize);
    }

    @Override
    public TenantVO getTenantDetail(Long id) {
        Tenant tenant = getById(id);
        BizAssert.notNull(tenant, SaasErrorCode.TENANT_NOT_FOUND);
        return toTenantVO(tenant);
    }

    private TenantVO toTenantVO(Tenant tenant) {
        TenantVO vo = new TenantVO();
        vo.setId(tenant.getId());
        vo.setTenantName(tenant.getTenantName());
        vo.setTenantCode(tenant.getTenantCode());
        vo.setContactName(tenant.getContactName());
        vo.setContactPhone(tenant.getContactPhone());
        vo.setDomain(tenant.getDomain());
        vo.setLicenseType(tenant.getLicenseType());
        vo.setStatus(tenant.getStatus());
        vo.setExpireTime(tenant.getExpireTime());
        vo.setMaxUsers(tenant.getMaxUsers());
        vo.setMaxOrgDepth(tenant.getMaxOrgDepth());
        vo.setLogo(tenant.getLogo());
        vo.setRemark(tenant.getRemark());
        vo.setCreateTime(tenant.getCreateTime());
        return vo;
    }
}
```

### 3.21 TenantController.java — 租户 API

```java
package com.kunlun.base.controller;

import com.kunlun.base.model.criteria.TenantCriteria;
import com.kunlun.base.model.dto.TenantCreateDTO;
import com.kunlun.base.model.dto.TenantUpdateDTO;
import com.kunlun.base.model.vo.TenantVO;
import com.kunlun.base.service.TenantService;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.core.response.Result;
import com.kunlun.common.log.annotation.AuditLog;
import com.kunlun.common.log.enums.OperationType;
import com.kunlun.common.mybatis.constant.MybatisConstant;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 租户管理接口 — 平台管理员专用
 *
 * ⚠️ sys_tenant 是 IGNORE_TENANT_TABLE → 不受租户隔离 → 平台管理员能看到所有租户
 * ⚠️ 当前没有权限拦截 → 后续在 base 模块加 BaseFilter → 只允许 SUPER_TENANT_ID=0 访问
 * ⚠️ 不提供"删除"接口 → 租户停用走 suspend（逻辑停用、数据保留可恢复），避免误删整个租户
 */
@Tag(name = "租户管理", description = "平台管理员创建/管理租户")
@RestController
@RequestMapping("/tenant")
@RequiredArgsConstructor
public class TenantController {

    private final TenantService tenantService;

    @Operation(summary = "创建租户")
    @AuditLog(module = "租户", value = "创建租户", type = OperationType.INSERT)
    @PostMapping
    public Result<Long> createTenant(@Valid @RequestBody TenantCreateDTO dto) {
        return Result.success(tenantService.createTenant(dto));
    }

    @Operation(summary = "更新租户")
    @AuditLog(module = "租户", value = "更新租户", type = OperationType.UPDATE)
    @PutMapping
    public Result<Void> updateTenant(@Valid @RequestBody TenantUpdateDTO dto) {
        tenantService.updateTenant(dto);
        return Result.success();
    }

    @Operation(summary = "暂停租户")
    @AuditLog(module = "租户", value = "暂停租户", type = OperationType.UPDATE)
    @PostMapping("/{id}/suspend")
    public Result<Void> suspendTenant(@PathVariable Long id) {
        tenantService.suspendTenant(id);
        return Result.success();
    }

    @Operation(summary = "恢复租户")
    @AuditLog(module = "租户", value = "恢复租户", type = OperationType.UPDATE)
    @PostMapping("/{id}/resume")
    public Result<Void> resumeTenant(@PathVariable Long id) {
        tenantService.resumeTenant(id);
        return Result.success();
    }

    @Operation(summary = "查询租户详情")
    @GetMapping("/{id}")
    public Result<TenantVO> getTenant(@PathVariable Long id) {
        return Result.success(tenantService.getTenantDetail(id));
    }

    @Operation(summary = "分页查询租户列表")
    @GetMapping("/list")
    public Result<PageResult<TenantVO>> listTenants(TenantCriteria criteria,
                                                     @RequestParam(defaultValue = MybatisConstant.DEFAULT_PAGE_NUM + "") int pageNum,
                                                     @RequestParam(defaultValue = MybatisConstant.DEFAULT_PAGE_SIZE + "") int pageSize) {
        return Result.success(tenantService.listTenants(criteria, pageNum, pageSize));
    }
}
```

> getTenant() 直接委托 `getTenantDetail(id)` → 内部 `getById + BizAssert.notNull + toTenantVO`，清晰高效（详见 4.4）。

### 3.22 sys_tenant.sql — 建表 SQL

```sql
-- 建库（如果不存在）
CREATE DATABASE IF NOT EXISTS kunlun DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE kunlun;

-- 租户表 — SaaS 多租户的核心表
-- ⚠️ 此表没有 tenant_id 列！因为 sys_tenant.id 就是其他表里的 tenant_id 值
-- ⚠️ TenantLineHandlerImpl.ignoreTable("sys_tenant") → 此表不受租户隔离
CREATE TABLE IF NOT EXISTS sys_tenant (
    id              BIGINT       NOT NULL                 COMMENT '主键（雪花ID）= 其他表里的 tenant_id',
    tenant_name     VARCHAR(100) NOT NULL                 COMMENT '租户名称（如"清华大学"）',
    tenant_code     VARCHAR(50)  NOT NULL                 COMMENT '租户编码（如"TSINGHUA"），全局唯一',
    contact_name    VARCHAR(50)  DEFAULT NULL             COMMENT '联系人姓名',
    contact_phone   VARCHAR(20)  DEFAULT NULL             COMMENT '联系人电话',
    domain          VARCHAR(200) DEFAULT NULL             COMMENT '自定义域名（可选）',
    license_type    TINYINT      DEFAULT 0                COMMENT '许可证类型：0试用 1标准 2高级',
    status          TINYINT      DEFAULT 0                COMMENT '租户状态：0正常 1暂停 2过期',
    expire_time     DATETIME     DEFAULT NULL             COMMENT '许可证过期时间',
    max_users       INT          DEFAULT 100              COMMENT '用户配额（最大用户数）',
    max_org_depth   INT          DEFAULT 3                COMMENT '组织层级配额（最大深度：3=学校→院系→班级）',
    logo            VARCHAR(500) DEFAULT NULL             COMMENT '租户 Logo URL',
    remark          VARCHAR(200) DEFAULT NULL             COMMENT '备注',
    create_by       BIGINT       DEFAULT NULL             COMMENT '创建人ID',
    create_by_name  VARCHAR(50)  DEFAULT NULL             COMMENT '创建人姓名快照',
    create_time     DATETIME     DEFAULT NULL             COMMENT '创建时间',
    update_by       BIGINT       DEFAULT NULL             COMMENT '更新人ID',
    update_by_name  VARCHAR(50)  DEFAULT NULL             COMMENT '更新人姓名快照',
    update_time     DATETIME     DEFAULT NULL             COMMENT '更新时间',
    is_deleted      TINYINT      DEFAULT 0                COMMENT '逻辑删除：0未删 1已删',
    PRIMARY KEY (id),
    -- ⚠️ tenant_code 全局唯一（跨所有租户） → 没有 tenant_id 在唯一键里
    UNIQUE KEY uk_tenant_code (tenant_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='租户表';
```

> ⚠️ **和 auth 模块的 SQL 对比**：
> auth 的表唯一键是 `uk_tenant_xxx(tenant_id, xxx)` → 租户内唯一
> sys_tenant 的唯一键是 `uk_tenant_code(tenant_code)` → 全局唯一（没有 tenant_id）
>
> ⚠️ **唯一键与逻辑删除的陷阱（本步安全，加"删除"接口时必须处理）**：
> `uk_tenant_code(tenant_code)` 没带 `is_deleted`。本步**没有删除接口** → 所有行 `is_deleted=0` → 唯一键正常。
> 但未来一旦给租户加"删除"接口：删除某租户（`is_deleted→1`）后想用同 code 重建 →
> `getOne` 被 `@TableLogic` 过滤掉已删行 → 校验通过 → `save()` 触发唯一约束 → 抛 500（而非干净的 `TENANT_CODE_EXISTS`）。
> → 加删除接口时二选一：① 唯一键改为 `(tenant_code, is_deleted)`；② 删除时给 code 加墓碑后缀（如 `TSINGHUA__del_<id>`）。

---

## 4. 代码逐段解释（面向新手）

### 4.1 为什么 sys_tenant 表没有 tenant_id 列？

```
问：其他所有表都有 tenant_id → 为什么 sys_tenant 没有？

答：因为 sys_tenant 是"定义租户"的表，不是"被租户隔离"的业务表。

打个比方：
  sys_tenant 是"户籍登记簿" → 它记录每个城市（租户）的名称和编号
  sys_user 是"居民档案" → 每个居民属于一个城市 → 有城市编号（tenant_id）

  → 户籍登记簿不需要"属于哪个城市" → 它本身就是城市列表
  → sys_tenant.id 就是"城市编号" → 其他表的 tenant_id 引用 sys_tenant.id

这就是为什么 TenantLineHandlerImpl.ignoreTable("sys_tenant")：
  → 租户拦截器给所有表加 WHERE tenant_id=? → 但 sys_tenant 没有 tenant_id 列
  → 如果拦截器也拦截 sys_tenant → SQL 会报错（找不到 tenant_id 列）
  → 所以 sys_tenant 必须被忽略 → 平台管理员能看到所有租户
```

### 4.2 BaseEntity 的 tenantId 在 Tenant 上怎么处理？

```
问题：
  BaseEntity 有 tenantId 字段 → Tenant extends BaseEntity → Tenant 也有 tenantId
  → 但 sys_tenant 表不需要 tenant_id 列 → 怎么解决？

解决：
  @TableField(exist = false) → 告诉 MyBatis-Plus "这个字段不映射到数据库列"

  效果：
  ✅ Java 代码里 Tenant 对象有 tenantId 字段（继承来的）
  ✅ 数据库 sys_tenant 表没有 tenant_id 列（@TableField(exist=false) 排除了）
  ✅ MyBatis-Plus 不会在 INSERT/SELECT 中包含 tenant_id
  ✅ TenantLineHandlerImpl 跳过 sys_tenant → 不会给此表加 WHERE tenant_id=?
```

### 4.3 suspendTenant 和 resumeTenant 的逻辑

```
暂停租户：
  1. 检查租户存在 → BizAssert.notNull(tenant, TENANT_NOT_FOUND)
  2. 已暂停 → 不重复操作 → BizAssert.isFalse(status==SUSPENDED, TENANT_SUSPENDED)
     → 这里抛 TENANT_SUSPENDED 语义才对：它确实已暂停
  3. 仅 NORMAL 可暂停；已过期等非正常态 → BizAssert.isTrue(status==NORMAL, TENANT_STATUS_INVALID)
  4. 改 status=1 → updateById

恢复租户：
  1. 检查租户存在
  2. 校验"未过期" → BizAssert.isTrue(isNull(expireTime) || !expireTime.isBefore(now), TENANT_EXPIRED)
     → expireTime 为 null（永久有效）或未过期 → 可恢复
     → 过期租户需要先续费（更新 expireTime）才能恢复 → 不是简单"改状态就行"
  3. 改 status=0 → updateById

⚠️ 为什么暂停要拆成 isFalse(SUSPENDED) + isTrue(NORMAL) 两步，而不是一步 isTrue(NORMAL)？
  一步 isTrue(NORMAL, TENANT_SUSPENDED) 的老写法有 bug：过期租户（status=2）来暂停
  → 抛"租户已暂停"（错误，它其实是过期）。拆两步后：
  → 已暂停 → 报"已暂停"（准确）
  → 已过期 → 报"状态异常"（准确，引导先续费）

⚠️ 为什么恢复用 isTrue(未过期) 而不是 isTrue(false, ...)？
  isTrue(false, errorCode) 是"断言一个永假条件" → 反模式，等于绕路 throw。
  正确写法：把"可恢复"表达成断言条件 → isTrue(expireTime==null || 未过期) → 一眼看懂意图。
```

### 4.4 TenantController 的 getTenant 方法

```java
// 直接 getById + toTenantVO → 清晰高效
public Result<TenantVO> getTenant(@PathVariable Long id) {
    return Result.success(tenantService.getTenantDetail(id));
}
```

> getTenantDetail 内部：getById → BizAssert.notNull → toTenantVO → 一行一行映射

### 4.5 tenantCode 为什么全局唯一而不是租户内唯一？

```
问：auth 的 username 是租户内唯一 → 为什么 tenantCode 是全局唯一？

答：因为 tenantCode 是"学校标识" → 不是用户名 → 两个学校不能重名
  → 如果允许不同租户有相同 tenantCode → "TSINGHUA" 到底是清华还是别的学校？→ 混淆
  → 全局唯一 → 一看就知道是哪个学校 → 唯键 uk_tenant_code(tenant_code) 没有 tenant_id

---

## 5. 验证方式

### 5.1 编译验证

```bash
cd D:\my\Kunlun\backend
mvn compile -pl kunlun-base -am
```

### 5.2 建表 SQL

```bash
# 在 MySQL 中执行 sys_tenant.sql
mysql -u root -p123456 kunlun < sql/sys_tenant.sql
```

### 5.3 启动验证

```bash
# 启动 kunlun-base 服务
# 访问 Knife4j 文档：http://localhost:8082/doc.html
# 应能看到租户管理接口（创建/更新/暂停/恢复/列表）
```

---

## 6. 下一步预告

```
步骤20 — 组织架构树（sys_org）
  → Org extends TreeEntity → 学校/院系/班级三级树
  → 复用 MenuServiceImpl 的 buildTree 算法模式
  → orgCode 租户内唯一 + orgType(0=学校,1=院系,2=班级)
```
