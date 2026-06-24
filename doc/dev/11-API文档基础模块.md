# 步骤11 — API 文档基础模块（Knife4j / OpenAPI3）

> 前置条件：步骤10已完成（log 模块编译通过）
> 完成标志：`mvn compile` 编译通过，Knife4jConfig / SwaggerConstant 全部可用
> 📌 **文档状态（2026-06-24 核对）**：本文为步骤11 撰写快照。与当前代码基本一致（Knife4jConfig / SwaggerConstant 吻合），无重大漂移

---

## 1. 本步骤做什么

建第 6 个共享库 `kunlun-common-swagger`：基于 Knife4j 4.5.0（OpenAPI3 + Spring Boot3），让每个服务模块自动获得在线 API 文档 + 调试界面（`/doc.html`），并预置全局 JWT 授权（文档里点一下"Authorize"就能带 Token 调试，不用手动塞 Header）。

```
kunlun-common/
└── kunlun-common-swagger/                              ← 新建整个模块
    ├── pom.xml                                           ← 新建
    └── src/main/java/com/kunlun/common/swagger/
        ├── config/
        │   └── Knife4jConfig.java                       ← 新建：OpenAPI Bean（文档元信息 + 全局授权）
        └── constant/
            └── SwaggerConstant.java                     ← 新建：文档标题/版本/描述常量
```

外部 POM 同样改三处（和 cache/log 一样的套路）：
```
backend/pom.xml                          ← 修改：dependencyManagement 加 swagger 模块声明
backend/kunlun-common/pom.xml            ← 修改：modules 加 swagger + dependencyManagement 加 swagger
```

---

## 2. 为什么 swagger 依赖 core + security？

```
依赖 core：项目惯例（所有共享库引 core，统一 Result/IErrorCode）
依赖 security：Knife4j 要定义"全局授权 Header"
  → 授权 Header 名 = "Authorization" → 已在 SecurityConstant.HEADER_AUTHORIZATION 定义
  → 复用它 → 零魔法值（规则3）+ 不重复定义同一个常量（规则5：常量跟着模块走，谁的职责谁定义）

⚠️ 不重复定义：
  Authentication Header 名只该有一个出处 → SecurityConstant.HEADER_AUTHORIZATION
  swagger 要用 → 依赖 security 引用它，不在 swagger 里再写一个 "Authorization"

依赖链：
  core ← security ← swagger     ← 本次新增
  core ← security ← mybatis / cache / log
  swagger 和 mybatis/cache/log 是"兄弟" → 单向 → 不循环 ✅
```

---

## 3. POM 变更 — 三处

### 3.1 父 POM — `backend/pom.xml`

⚠️ **knife4j 版本已经声明好了！**
父 POM 早就声明了 `knife4j-openapi3-jakarta-spring-boot-starter 4.5.0`（在 properties 的 `knife4j.version` + dependencyManagement）。
所以这里**只在 dependencyManagement 加 swagger 内部模块声明**，knife4j 版本不用再动。

在 `<dependencyManagement>` 的 log 声明后新增：

```xml
<!--			kunlun-common-swagger — Knife4j API 文档（本次新增） -->
<dependency>
    <groupId>com.kunlun</groupId>
    <artifactId>kunlun-common-swagger</artifactId>
    <version>${project.version}</version>
</dependency>
```

### 3.2 聚合层 POM — `backend/kunlun-common/pom.xml`

`<modules>` 加一行：

```xml
<modules>
    <module>kunlun-common-core</module>
    <module>kunlun-common-security</module>
    <module>kunlun-common-mybatis</module>
    <module>kunlun-common-cache</module>
    <module>kunlun-common-log</module>
    <module>kunlun-common-swagger</module>          <!-- 新增 -->
</modules>
```

`<dependencyManagement>` 加一条（加在 log 声明之后，和 3.1 一样只新增一条）：

```xml
<!-- kunlun-common-swagger -->
<dependency>
    <groupId>com.kunlun</groupId>
    <artifactId>kunlun-common-swagger</artifactId>
    <version>${project.version}</version>
</dependency>
```

### 3.3 新模块 POM — `backend/kunlun-common/kunlun-common-swagger/pom.xml`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
	xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
	<modelVersion>4.0.0</modelVersion>

	<!-- parent 指向 kunlun-common 聚合层（和其他共享库同一个爹） -->
	<parent>
		<groupId>com.kunlun</groupId>
		<artifactId>kunlun-common</artifactId>
		<version>0.0.1-SNAPSHOT</version>
	</parent>

	<!-- 子模块只写 artifactId，groupId和version从爹继承 -->
	<artifactId>kunlun-common-swagger</artifactId>
	<name>kunlun-common-swagger</name>
	<description>API文档基础 — Knife4j / OpenAPI3 配置 / 全局 JWT 授权</description>

	<dependencies>
		<!-- 依赖 core 模块 — 用 Result / IErrorCode 等 -->
		<!-- version 不写，从聚合层 dependencyManagement 取 -->
		<dependency>
			<groupId>com.kunlun</groupId>
			<artifactId>kunlun-common-core</artifactId>
		</dependency>

		<!-- 依赖 security 模块 — SecurityConstant.HEADER_AUTHORIZATION（授权 Header 名） -->
		<!-- version 不写，从聚合层 dependencyManagement 取 -->
		<dependency>
			<groupId>com.kunlun</groupId>
			<artifactId>kunlun-common-security</artifactId>
		</dependency>

		<!-- Knife4j — OpenAPI3 文档（Spring Boot3/jakarta 版） -->
		<!-- version 不写，从父 POM 的 dependencyManagement 取（knife4j.version=4.5.0） -->
		<!-- 这个 starter 自带 springdoc + web 依赖，不用再单独引 springdoc -->
		<dependency>
			<groupId>com.github.xiaoymin</groupId>
			<artifactId>knife4j-openapi3-jakarta-spring-boot-starter</artifactId>
		</dependency>
	</dependencies>

</project>
```

```
变更后 swagger 模块依赖：
  ├── kunlun-common-core                              ← Result / IErrorCode
  ├── kunlun-common-security                          ← SecurityConstant（授权 Header 名）
  └── knife4j-openapi3-jakarta-spring-boot-starter   ← OpenAPI/Info/SecurityScheme 等模型 + web
       └──（间接带入）springdoc-openapi + spring-boot-starter-web

⚠️ 不用单独引 springdoc / web：
  knife4j-openapi3-jakarta starter 会传递带入 springdoc 和 web
  → 引一个 starter 就够，少踩依赖冲突
```

---

## 4. SwaggerConstant.java — 文档常量

文件：`src/main/java/com/kunlun/common/swagger/constant/SwaggerConstant.java`

```java
package com.kunlun.common.swagger.constant;

/**
 * API 文档常量 — Knife4j/OpenAPI 的文档元信息
 *
 * 常量跟着职责走（规则5）：
 *   这个类只放"API 文档相关"的常量（标题/描述/版本）
 *   授权 Header 名 → 复用 SecurityConstant.HEADER_AUTHORIZATION（不在这里重复定义）
 *
 * ⚠️ 为什么标题/版本要抽成常量？
 *   OpenAPI Bean 里要用 → 业务里可能也要展示版本号 → 抽常量统一管理
 *   → 改文档标题只改一处，不散落在代码里
 */
public final class SwaggerConstant {

    /** 文档标题 */
    public static final String DOC_TITLE = "昆仑 SaaS 平台 API";

    /** 文档描述 */
    public static final String DOC_DESCRIPTION = "昆仑校园 SaaS 平台后端接口文档";

    /** 文档版本 */
    public static final String DOC_VERSION = "1.0.0";

    /** 授权方案名 — Knife4j 全局授权的标识（SecurityScheme 的 key，和 Header 名一致） */
    public static final String SECURITY_SCHEME = "Authorization";

    // ===== 禁止实例化 =====

    private SwaggerConstant() {
    }
}
```

### 逐段解释

```
DOC_TITLE / DOC_DESCRIPTION / DOC_VERSION
  → OpenAPI 的 info 块（文档顶部显示的标题/描述/版本）
  → 抽常量 → 改文档名只改一处

SECURITY_SCHEME = "Authorization"
  → SecurityScheme 的 key（Knife4j 内部用这个 key 关联授权配置和接口）
  → 和 Header 名一致（都用 "Authorization"）→ 直观
  → ⚠️ 注意：这里定义的是"方案 key"
    真正的 Header 名还是从 SecurityConstant.HEADER_AUTHORIZATION 取（不重复）
```

---

## 5. Knife4jConfig.java — OpenAPI 配置（核心）

文件：`src/main/java/com/kunlun/common/swagger/config/Knife4jConfig.java`

```java
package com.kunlun.common.swagger.config;

import com.kunlun.common.security.constant.SecurityConstant;
import com.kunlun.common.swagger.constant.SwaggerConstant;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Knife4j / OpenAPI3 配置 — 定义文档元信息 + 全局 JWT 授权
 *
 * ⚠️ 为什么要定义全局授权（SecurityScheme）？
 *   调试接口时，需要带 Token（JWT）才能访问受保护接口
 *   → 在文档右上角"Authorize"输入一次 Token → 后续所有接口自动带上
 *   → 不用每个接口手动塞 Authorization Header
 *
 *   SecurityScheme 定义"怎么传 Token"：
 *     type   = HTTP       → 用 HTTP Authorization 传
 *     scheme = bearer     → Bearer 方案（Bearer + 空格 + Token）
 *     in     = HEADER     → 放在 HTTP Header 里
 *     name   = Authorization（来自 SecurityConstant，不是魔法值）
 *
 * ⚠️ OpenAPI 的类都来自 io.swagger.v3.oas.models（springdoc 提供，knife4j starter 间接带入）
 *
 * ⚠️ @Bean OpenAPI：
 *   SpringBoot 启动时扫描到这个 Bean → Knife4j 用它生成文档
 *   → 每个服务模块只要依赖了 swagger 模块 → 自动获得这套文档配置
 */
@Configuration
public class Knife4jConfig {

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                // 1. 文档元信息（标题/描述/版本/联系人）
                .info(new Info()
                        .title(SwaggerConstant.DOC_TITLE)
                        .description(SwaggerConstant.DOC_DESCRIPTION)
                        .version(SwaggerConstant.DOC_VERSION)
                        .contact(new Contact().name("昆仑团队")))
                // 2. 全局授权方案：定义"怎么传 Token"
                .components(new Components()
                        .addSecuritySchemes(SwaggerConstant.SECURITY_SCHEME,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")          // OpenAPI 规范值：Bearer 方案
                                        .bearerFormat("JWT")       // Token 格式标识
                                        .in(SecurityScheme.In.HEADER)
                                        .name(SecurityConstant.HEADER_AUTHORIZATION)))  // Header 名用常量
                // 3. 全局应用授权：所有接口默认带这个授权（可被单个接口覆盖）
                .addSecurityItem(new SecurityRequirement()
                        .addList(SwaggerConstant.SECURITY_SCHEME));
    }
}
```

### 逐段解释

```
new OpenAPI() 的链式构造：
  .info(...)               → 文档信息块
  .components(...)         → 组件区（放 SecurityScheme 定义）
  .addSecurityItem(...)    → 声明"接口要用哪个授权方案"

SecurityScheme（授权方案定义）
  type(HTTP)     → 用 HTTP Authorization 头传
  scheme(bearer) → Bearer 方案（前端发 "Bearer xxx.yyy.zzz"）
  in(HEADER)     → 放在 Header
  name("Authorization") → Header 名（复用 SecurityConstant）

⚠️ scheme("bearer") 为什么是硬编码字符串？
  这是 OpenAPI 规范的固定取值（RFC 标准），不是业务魔法值
  规则3针对的是 Result code/msg 和业务字符串
  OpenAPI 规范值（bearer/http/header）硬编码是常规做法，全行业都这么写

⚠️ scheme("bearer") 和 SecurityConstant.TOKEN_PREFIX("Bearer ") 不一样：
  TOKEN_PREFIX = "Bearer "（大写B + 空格）→ 放进 HTTP Header 的前缀
  scheme("bearer") → OpenAPI 规范标识（小写、无空格）→ 两者用途不同，不能混用

SecurityRequirement().addList(key)
  → 把刚才定义的 SECURITY_SCHEME 应用到全局
  → 效果：文档里每个接口都显示一个"锁"图标 → 点 Authorize 输 Token → 全局生效
```

---

## 6. application.yml 配置（放服务模块，不在本模块）

⚠️ Knife4j 的**增强配置**（开启文档、登录认证等）放**服务模块**的 `application.yml`（步骤14 kunlun-auth），不在 swagger 共享库里放 yml。
共享库只提供 `OpenAPI` Bean；各服务按需在 yml 里开关文档功能。

将来 kunlun-auth 的 `application.yml` 示例：

```yaml
# Knife4j 增强配置
knife4j:
  enable: true                # 开启 Knife4j 增强
  setting:
    language: zh_cn           # 界面中文

# SpringDoc / OpenAPI 路径配置
springdoc:
  swagger-ui:
    path: /swagger-ui.html    # Swagger UI 路径
  api-docs:
    path: /v3/api-docs        # OpenAPI JSON 路径
```

启动后访问 `http://localhost:端口/doc.html` → Knife4j 文档界面。

---

## 7. 使用示例（步骤14 认证服务里 Controller 会这样标）

```java
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "用户管理", description = "用户的增删改查")
@RestController
@RequestMapping("/user")
public class UserController {

    @Operation(summary = "新增用户")
    @AuditLog(module = "用户管理", value = "新增用户", type = OperationType.INSERT)
    @PostMapping
    public Result<Long> add(@RequestBody User user) {
        return Result.success(userService.save(user));
    }
}
```

- `@Tag` → Controller 的分组（文档左侧菜单）
- `@Operation` → 每个接口的说明（接口名、参数说明）
- 这些注解是 Knife4j starter 带来的（`io.swagger.v3.oas.annotations`），不用额外引依赖

---

## 8. 目录结构变化

```
执行步骤11后的完整目录：

backend/
├── pom.xml                                     ← 修改：dependencyManagement 加 swagger
└── kunlun-common/
    ├── pom.xml                                 ← 修改：modules 加 swagger + dependencyManagement 加 swagger
    ├── kunlun-common-core/                     （不变）
    ├── kunlun-common-security/                 （不变）
    ├── kunlun-common-mybatis/                  （不变）
    ├── kunlun-common-cache/                    （不变）
    ├── kunlun-common-log/                      （不变）
    └── kunlun-common-swagger/                 ← 新建整个模块
        ├── pom.xml
        └── src/main/java/com/kunlun/common/swagger/
            ├── config/
            │   └── Knife4jConfig.java
            └── constant/
                └── SwaggerConstant.java
```

---

## 9. 验证

创建/修改完所有文件后：

```bash
cd backend
mvn compile
```

看到 `BUILD SUCCESS` → 步骤11完成。

### 验证清单

```
✅ backend/pom.xml dependencyManagement 加了 swagger 声明（knife4j 版本不动）
✅ kunlun-common/pom.xml modules 加了 swagger
✅ kunlun-common/pom.xml dependencyManagement 加了 swagger
✅ kunlun-common-swagger/pom.xml 引了 core + security + knife4j（都不写 version）
✅ SwaggerConstant.java 编译通过
✅ Knife4jConfig.java 编译通过（OpenAPI / Info / SecurityScheme / Components 都能 import）
✅ 其他模块没被影响（core / security / mybatis / cache / log 编译仍通过）
```

⚠️ **运行期验证（本步骤不要求）：**
真正看到 `/doc.html` 文档界面，需要有 Spring Boot 应用启动 + 依赖了 swagger 模块的服务。Phase1 还没有可启动的服务，所以本步骤**只要求编译通过**。等步骤14 kunlun-auth 启动后，访问 `/doc.html` 就能看到文档。

---

## 10. 下一步预告

步骤12 — 服务调用基础模块：

- **kunlun-common-feign** — Feign 拦截器（服务间调用透传上下文）
  - `FeignAuthInterceptor` — 拦截 Feign 请求，把 SecurityContext 的 userId/userName/tenantId 透传到下游服务的 HTTP Header（X-User-Id / X-Tenant-Id 等）
  - 让"服务A调用服务B"时，B 也能拿到当前登录用户信息（SecurityContext 在 B 服务重建）
  - 这是 SaaS 多服务下"上下文穿透"的关键
