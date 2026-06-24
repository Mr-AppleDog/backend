# 网关模块 kunlun-gateway — 统一入口 / 路由转发 / 边缘鉴权 / CORS

> **性质**：联调前置步骤（Phase 5 基础设施），不占用主序列 23–28 的产品功能编号。
> 可随时执行：为前后端联调提供统一入口；建一个模块、加一行 `<module>`、验证。
>
> **状态**：⬜ 待批准执行（当前仅为文档，未改任何代码）

> 📌 **文档状态（2026-06-24 核对）**：✅ 与代码一致（Spring Cloud Gateway、模块前缀路由、AuthGlobalFilter、globalcors 均落地）。

---

## 0. 为什么现在需要网关

到目前为止，前端只能分别直连后端两个服务：

```
前端(localhost:3006) ──► http://localhost:8081  (kunlun-auth  登录/注册/用户/角色/菜单)
                     └─► http://localhost:8082  (kunlun-base  租户/套餐)
```

痛点：
1. **前端要记两套 baseURL**，跨域要在每个服务各配一遍 CORS。
2. **没有统一鉴权入口**：非法 token 要打到下游服务才被各自的 `JwtAuthenticationFilter` 挡掉，多一跳。
3. **将来服务会越加越多**（platform / 各业务模块），前端地址表会失控。

引入网关后，前端只认一个地址。URL 用「模块名前缀」区分转发到哪个服务，网关按前缀路由后**剥掉前缀**，下游收到的仍是它原本的 `/v1/...`：

```
前端 :3006 ──► http://localhost:8010/{模块前缀}/v1/...
                      │ 按模块前缀路由 + StripPrefix 剥前缀 + 边缘鉴权 + CORS
                      ├─► /auth/v1/...  → 剥 /auth → 8081 (auth)：login/register、user/role/menu
                      └─► /base/v1/...  → 剥 /base → 8082 (base)：tenant/plan
```

例：`GET /auth/v1/menu/tree` → 网关剥掉 `/auth` → 转发 `GET http://localhost:8081/v1/menu/tree`。
新增服务时只需加一条 `/新模块/**` 路由，**不再逐个资源枚举**。

---

## 1. 前置条件

| 项 | 要求 | 现状 |
|----|------|------|
| 父 POM 的 Spring Cloud BOM | 已 import | ✅ `spring-cloud-dependencies 2023.0.3`（`pom.xml:28,90-96`） |
| jjwt 版本管理 | 父 POM depMgmt 已锁 | ✅ `jjwt.version=0.12.6`（`pom.xml:29`） |
| Lombok / Hutool | 所有模块自动继承 | ✅ 根 `<dependencies>` 已含（`pom.xml:188-197`） |
| auth / base 服务可启动 | 端口 8081 / 8082 | ✅（步骤14/19） |
| 三服务 JWT 密钥一致 | `jwt.secret` 逐字符相同 | ✅（步骤22 已统一） |
| 公开路径已知 | 登录/注册免 token | ✅ `/v1/auth/login`、`/v1/auth/register`、`/v1/tenant/register` |

**无注册中心**：项目当前是「Feign 直连模式」（base 用 `http://localhost:8081` 调 auth，见 `kunlun-base/.../application.yml` 与文档12）。本步网关同样用**写死下游地址**的路由（`uri: http://localhost:8081`），不引入 Nacos。
将来上注册中心时，只需把 `uri` 改成 `lb://kunlun-auth`（服务名），是一处配置改动，不影响本步结构。

---

## 2. 本步骤做什么（目录结构变化）

新建顶层模块 `kunlun-gateway`，根 POM `<modules>` 加一行：

```
backend/
├── pom.xml                      ← +1 行 <module>kunlun-gateway</module>
└── kunlun-gateway/              ← 【新建】
    ├── pom.xml
    └── src/main/
        ├── java/com/kunlun/gateway/
        │   ├── KunlunGatewayApplication.java   ← 启动类
        │   ├── constant/GatewayConstant.java   ← header/claim/白名单/错误码常量
        │   ├── model/GatewayResponse.java       ← 镜像 Result 的 {code,msg,data}
        │   ├── util/GatewayJwtUtil.java         ← jjwt 解析验签（不签发）
        │   └── filter/AuthGlobalFilter.java     ← GlobalFilter 边缘鉴权 + 注入身份头
        └── resources/
            └── application.yml                 ← 8010 端口 + 路由 + globalcors + jwt.secret
```

**同时改动 2 个现有文件**（删除各自冗余的 CORS 配置，网关统一接管 CORS）：
- `kunlun-auth/src/main/java/com/kunlun/auth/config/CorsConfig.java` ← 删除
- `kunlun-base/src/main/java/com/kunlun/base/config/CorsConfig.java` ← 删除

> 为什么删：见 §3.3（CORS 单一职责）。删除是安全的——前端走网关（8010，网关发 CORS 头）；直连 8081/8082 调试用 Postman（不需要 CORS）；knife4j 同源访问也不需要 CORS。

---

## 3. 关键设计决策（为什么这么设计）

### 3.1 网关基于 WebFlux/Reactive，**不依赖任何 kunlun-common-***

Spring Cloud Gateway 基于 **WebFlux（Netty，响应式）**，而项目现有的：
- `common-security` → 依赖 `spring-boot-starter-web` + `spring-boot-starter-security`（**Servlet 体系**）
- `common-core` → `GlobalExceptionHandler` 用了 `@RestControllerAdvice`（**引用 spring-web**）

> Web（Servlet/Tomcat）与 WebFlux（Reactive/Netty）**不能共存**于一个 Spring Boot 应用，否则启动报错。

所以网关：
- ❌ **不依赖** `common-security`、`common-core`（任一都会拖入 Servlet 依赖）
- ❌ **不依赖** `spring-boot-starter-web`（gateway starter 已自带 webflux/netty）
- ✅ 所需能力**在网关内自带最小实现**：
  - JWT 解析 → `GatewayJwtUtil`（用 jjwt 直连，逻辑等价 `JwtUtil.parseToken`）
  - 响应体 → `GatewayResponse`（镜像 `Result` 的 JSON 结构）
  - 常量 → `GatewayConstant`（遵循规则5「常量跟着模块走」）

这是网关与业务服务**唯一的根本差异**：业务服务是 Servlet 栈，网关是 Reactive 栈。代码里通过「自带最小实现」隔离这个差异，不污染共享层。

### 3.2 鉴权策略：边缘校验 + token 原样透传

```
请求 ──► 网关解析验签 token
            ├─ 失败(无token/非法/过期) → 直接 401 JSON（在网关挡掉，不打到下游）
            └─ 成功 → 注入 X-User-Id/X-User-Name/X-Tenant-Id 头 + 原样透传 token ──► 下游
```

- **token 原样透传**（不剥离）：下游 `auth/base` 的 `JwtAuthenticationFilter` 仍会自己解析 token 设 `SecurityContext` → **下游零改动即可联调**。
- **注入身份头是前瞻性的**：当下游将来改为「信任网关」（不再自解析 token）时，直接读这些头即可，届时可剥离 token。当前二者并存、互不影响。

> 为什么用 `GlobalFilter` 而不是 Spring Security？网关是 Reactive，Spring Security 的 Servlet 过滤器链不适用；`GlobalFilter` 是 Spring Cloud Gateway 的原生扩展点，最契合「边缘鉴权」。

### 3.3 CORS：网关单一接管，删除下游各自配置

现状：`auth`、`base` 各有一个 `CorsConfig`（`WebMvcConfigurer`）。引入网关后，前端只走 8010，CORS 应**只在网关层做一次**。

> 若不删：网关 globalcors 加一份 CORS 响应头 + 下游 CorsConfig 又加一份 → 浏览器看到**重复的 `Access-Control-Allow-Origin`** → 跨域报错。

所以本步删除两个下游 `CorsConfig`，网关 `globalcors` 成为**唯一 CORS 权威**。这是「单一职责」的正确终态。

> 不想动 auth/base 的备选（文档不采用）：在路由上加 `RemoveRequestHeader=Origin`，让下游看不到 `Origin` 头从而不发 CORS 头。能用但不够直白，留个 ` CorsConfig` 在下游也是死配置，故首选删除。

### 3.4 路由：按「模块前缀」路由 + StripPrefix 剥离前缀

前端 URL 用**模块名作前缀**（`/auth`、`/base`）告诉网关「这个请求该转给哪个服务」，网关按前缀路由，再用 `StripPrefix=1` **剥掉前缀**，下游收到的仍是它原本的 `/v1/...` 路径——下游零改动。

```
前端 /auth/v1/menu/tree   ──► Path=/auth/** + StripPrefix=1 ──► 8081 /v1/menu/tree
前端 /base/v1/tenant/list  ──► Path=/base/**  + StripPrefix=1 ──► 8082 /v1/tenant/list
```

为什么不沿用「按资源路径枚举」（`Path=/v1/auth/**`、`/v1/tenant/**`、`/v1/plan/**`）：
- 枚举式：每加一个资源都要改网关路由，且要记哪个资源属哪个服务 → 路由表越来越长。
- 模块前缀式：**每加一个服务只加一条路由**（`Path=/新模块/**`），前端按模块归类，清晰可扩展。

> ⚠️ RBAC 当前位置：`/v1/user`、`/v1/role`、`/v1/menu`（步骤14–16 落在 `kunlun-auth`）物理上和登录/注册同属 8081，
> 所以它们走 `/auth/v1/...` 前缀。将来若把 RBAC 拆到独立 `kunlun-platform`/系统模块，前端只把这几个接口前缀
> 从 `/auth` 改成 `/platform`，网关加一条 `/platform/**` 路由即可——这正是模块前缀路由的可扩展性。
>
> 小瑕疵：登录/注册下游路径是 `/v1/auth/login`（AuthController 资源段含 auth），加前缀后前端是 `/auth/v1/auth/login`，
> "auth" 出现两次。要消除需改 AuthController 路径（下游改动，非本步范围），本步保持下游零改动。

### 3.5 `/internal/**` 不路由

`/internal/**` 是**服务间 Feign 内部调用**（base → auth 的 `/internal/tenant/init`），走的是 base 直连 `http://localhost:8081`，**不经过网关**。网关只暴露客户端用的 `/v1/**`。所以路由表里不出现 `/internal/**`。

### 3.5 零魔法值 / 常量跟着模块走（规则3、规则5）

网关内的 header 名、claim 名、token 前缀、白名单、错误码全部定义在 `GatewayConstant`。
**关键约束**：header 名（`X-User-Id` 等）和 claim 名（`userId` 等）是网关与下游服务之间的**线上协议**，必须与 `common-security.SecurityConstant`、`common-mybatis.MybatisConstant` **逐字节相同**，否则下游读不到。`GatewayConstant` 里逐行标注了对齐关系。

---

## 4. 完整代码

### 4.1 `kunlun-gateway/pom.xml`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
	xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
	<modelVersion>4.0.0</modelVersion>

	<!-- ⚠️ 服务的 parent 指向 backend（和 auth/base 一样，独立可运行服务） -->
	<parent>
		<groupId>com.kunlun</groupId>
		<artifactId>backend</artifactId>
		<version>0.0.1-SNAPSHOT</version>
	</parent>

	<artifactId>kunlun-gateway</artifactId>
	<name>kunlun-gateway</name>
	<description>API 网关 — 统一入口 / 路由转发 / 边缘鉴权 / CORS</description>

	<dependencies>
		<!-- ===== Spring Cloud Gateway（基于 WebFlux/Reactive） ===== -->
		<!-- version 不写，来自父 POM import 的 spring-cloud-dependencies 2023.0.3 -->
		<!-- gateway starter 已自带 spring-boot-starter-webflux + netty，无需再引 webflux -->
		<dependency>
			<groupId>org.springframework.cloud</groupId>
			<artifactId>spring-cloud-starter-gateway</artifactId>
		</dependency>

		<!-- ===== JWT — token 解析验签（jjwt 三件套，version 从父 POM depMgmt 取） ===== -->
		<dependency>
			<groupId>io.jsonwebtoken</groupId>
			<artifactId>jjwt-api</artifactId>
		</dependency>
		<dependency>
			<groupId>io.jsonwebtoken</groupId>
			<artifactId>jjwt-impl</artifactId>
			<scope>runtime</scope>
		</dependency>
		<dependency>
			<groupId>io.jsonwebtoken</groupId>
			<artifactId>jjwt-jackson</artifactId>
			<scope>runtime</scope>
		</dependency>

		<!-- ===== Lombok / Hutool 不写：从根 POM <dependencies> 自动继承 ===== -->

		<!-- ❌ 不依赖 spring-boot-starter-web（与 WebFlux 冲突） -->
		<!-- ❌ 不依赖任何 kunlun-common-*（保持纯 Reactive，零 Servlet；详见文档 §3.1） -->
	</dependencies>

	<!-- ⚠️ 服务模块要打包成可执行 jar，必须加 spring-boot-maven-plugin -->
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

**逐段解释**：
- `<parent>` 指向 `backend`（和 auth/base 一致），不是聚合层 `kunlun-common`。
- `spring-cloud-starter-gateway`：不写 version（从 spring-cloud BOM 取）；它自带 webflux+netty，所以**绝不能再加** `spring-boot-starter-web`。
- `jjwt` 三件套：和 `common-security` 用同一套（api 编译期 / impl+jackson 运行期）。
- 不写 Lombok/Hutool：根 POM 的 `<dependencies>` 里已有 `lombok` + `hutool-all`（`pom.xml:188-197`），所有子模块自动继承。
- `spring-boot-maven-plugin`：服务模块要打成可执行 jar。

### 4.2 `KunlunGatewayApplication.java`

```java
package com.kunlun.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 昆仑 API 网关启动类
 *
 * ⚠️ 网关是 WebFlux/Reactive 应用，靠 gateway starter 自动装配，无需任何额外注解：
 *   - 不需要 @MapperScan（网关不连数据库）
 *   - 不需要 @EnableFeignClients（网关不发起 Feign 调用，只做路由转发）
 *   - 不需要 @ComponentScan（默认扫启动类所在包 com.kunlun.gateway，覆盖 filter/util/model）
 */
@SpringBootApplication
public class KunlunGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(KunlunGatewayApplication.class, args);
    }
}
```

### 4.3 `constant/GatewayConstant.java`

```java
package com.kunlun.gateway.constant;

/**
 * 网关常量 — header 名 / token 前缀 / JWT claim 名 / 鉴权白名单 / 网关层错误码
 *
 * ⚠️ 为什么网关自己定义常量，不复用 common-security 的 SecurityConstant？
 *   common-security 是 Servlet 体系（依赖 spring-boot-starter-web/security），
 *   网关基于 WebFlux 不能依赖它（详见文档 §3.1）。遵循规则5「常量跟着模块走」，网关自带常量。
 *
 * ⚠️ 【线上协议】header 名 / claim 名必须与下游逐字节相同，否则下游读不到：
 *   HEADER_*  对齐 common-security.SecurityConstant（X-User-Id/X-User-Name）
 *             对齐 common-mybatis.MybatisConstant（X-Tenant-Id）
 *   CLAIM_*   对齐 common-security.SecurityConstant（userId/userName/tenantId）
 */
public final class GatewayConstant {

    private GatewayConstant() {
    }

    // ===== HTTP Header（与下游逐字节对齐）=====
    public static final String HEADER_AUTHORIZATION = "Authorization"; // ← 对齐 SecurityConstant
    public static final String HEADER_USER_ID       = "X-User-Id";     // ← 对齐 SecurityConstant
    public static final String HEADER_USER_NAME     = "X-User-Name";   // ← 对齐 SecurityConstant
    public static final String HEADER_TENANT_ID     = "X-Tenant-Id";   // ← 对齐 MybatisConstant
    public static final String TOKEN_PREFIX         = "Bearer ";       // ← 对齐 SecurityConstant

    // ===== JWT Claim（签发方 auth 写这些 key，网关按这些 key 读）=====
    public static final String CLAIM_USER_ID   = "userId";
    public static final String CLAIM_USER_NAME = "userName";
    public static final String CLAIM_TENANT_ID = "tenantId";

    // ===== 鉴权白名单（网关入口路径，含模块前缀；网关在 StripPrefix 前匹配）=====
    // ⚠️ 下游 SecurityConfig permitAll 是「剥离前缀后」的 /v1/...；网关白名单是「剥离前」的 /模块/v1/...，二者要对应
    public static final String[] WHITELIST = {
        "/auth/v1/auth/login",      // 登录（公开）
        "/auth/v1/auth/register",   // 注册（公开）
        "/base/v1/tenant/register"  // 租户自助注册（公开）
    };

    // ===== 网关层错误码（镜像 Result 的 JSON 结构，不依赖 common-core）=====
    public static final int    CODE_UNAUTHORIZED = 401;
    public static final String MSG_UNAUTHORIZED   = "未登录或token无效";
}
```

### 4.4 `model/GatewayResponse.java`

```java
package com.kunlun.gateway.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 网关层统一响应体 — 镜像 common-core.Result 的 JSON 结构 {code, msg, data}
 *
 * ⚠️ 为什么不复用 common-core.Result？
 *   common-core 的 GlobalExceptionHandler 引用了 spring-web（@RestControllerAdvice），
 *   拉进网关会带入 Servlet 类引用，与 WebFlux 冲突（详见文档 §3.1）。网关与所有
 *   kunlun-common-* 解耦 → 自带最小响应体，JSON 输出与 Result 逐字段一致，
 *   前端拦截器不区分响应来自网关还是业务服务。
 *
 * ⚠️ 字段顺序/类型/命名必须与 Result 完全相同（code:int / msg:String / data:Object）
 *   → 前端按统一契约解析。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class GatewayResponse<T> {

    private int code;
    private String msg;
    private T data;

    /** 失败响应（网关目前只用 fail） */
    public static <T> GatewayResponse<T> fail(int code, String msg) {
        return new GatewayResponse<>(code, msg, null);
    }
}
```

### 4.5 `util/GatewayJwtUtil.java`

```java
package com.kunlun.gateway.util;

import com.kunlun.gateway.constant.GatewayConstant;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

/**
 * 网关层 JWT 解析工具 — 只做「解析 + 验签」，不做签发（签发在 kunlun-auth）
 *
 * ⚠️ 为什么不复用 common-security.JwtUtil？
 *   同 GatewayConstant/GatewayResponse 的理由：common-security 是 Servlet 体系，
 *   网关是 Reactive，不能依赖（详见文档 §3.1）。本类用 jjwt 直接解析，
 *   逻辑与 JwtUtil.parseToken 等价。
 *
 * ⚠️ jwt.secret 必须与 kunlun-auth / kunlun-base 完全相同：
 *   签发方（auth）和校验方（网关）共用同一把 HMAC 密钥才能验签通过。
 *   三个 application.yml 的 jwt.secret 逐字符一致。
 */
@Component
public class GatewayJwtUtil {

    @Value("${jwt.secret}")
    private String secret;

    /**
     * 解析并验签 token
     *
     * @param token JWT 字符串（不含 "Bearer " 前缀）
     * @return Claims（含 userId / userName / tenantId）
     * @throws io.jsonwebtoken.JwtException token 非法 / 签名错误 / 已过期
     *                                       → 由 AuthGlobalFilter 捕获转 401
     */
    public Claims parse(String token) {
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        return Jwts.parser()
                .verifyWith(key)                  // 设置验签密钥
                .build()                          // 构建解析器
                .parseSignedClaims(token)         // 解析 + 验签（失败抛 JwtException）
                .getPayload();                     // 取 Payload（Claims）
    }

    // 占位：引用 GatewayConstant，避免 IDE 提示常量未使用（claim key 在 AuthGlobalFilter 用）
    @SuppressWarnings("unused")
    private static final String _CLAIM = GatewayConstant.CLAIM_USER_ID;
}
```

> 说明：`_CLAIM` 占位行仅为抑制"常量未使用"的编译告警；若觉得碍眼可删，`AuthGlobalFilter` 实际会用到这些 claim 常量，不影响编译。

### 4.6 `filter/AuthGlobalFilter.java`

```java
package com.kunlun.gateway.filter;

import cn.hutool.core.util.StrUtil;
import cn.hutool.core.util.ArrayUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kunlun.gateway.constant.GatewayConstant;
import com.kunlun.gateway.model.GatewayResponse;
import com.kunlun.gateway.util.GatewayJwtUtil;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

/**
 * 网关全局鉴权过滤器 — 边缘鉴权（在请求转发到下游服务之前校验 JWT）
 *
 * 职责：
 *   1. OPTIONS 预检 + 白名单（登录/注册） → 直接放行
 *   2. 取 Authorization 头 → 解析验签 token → 失败返回 401 JSON（在网关层挡掉非法请求）
 *   3. 成功 → 注入 X-User-Id / X-User-Name / X-Tenant-Id 身份头，并原样透传 token
 *
 * ⚠️ token 原样透传（不剥离）：下游 auth/base 的 JwtAuthenticationFilter 仍自解析 token，
 *   这样下游零改动即可联调。注入的身份头为「前瞻性」：将来下游信任网关后直接读这些头。
 *
 * ⚠️ 零魔法值：header/claim/白名单/错误码全部来自 GatewayConstant（规则3/规则5）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuthGlobalFilter implements GlobalFilter, Ordered {

    private final GatewayJwtUtil jwtUtil;
    private final ObjectMapper objectMapper;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();

        // 1. OPTIONS 预检直接放行（globalcors 已处理 CORS，双保险）
        if (request.getMethod() == HttpMethod.OPTIONS) {
            return chain.filter(exchange);
        }

        // 2. 白名单放行（登录/注册等公开路径）
        if (isWhitelisted(path)) {
            return chain.filter(exchange);
        }

        // 3. 取 Authorization 头，判断 "Bearer " 前缀
        String authHeader = request.getHeaders().getFirst(GatewayConstant.HEADER_AUTHORIZATION);
        if (StrUtil.isBlank(authHeader) || !authHeader.startsWith(GatewayConstant.TOKEN_PREFIX)) {
            return unauthorized(exchange, GatewayConstant.MSG_UNAUTHORIZED);
        }
        String token = authHeader.substring(GatewayConstant.TOKEN_PREFIX.length());

        // 4. 解析验签 token → 失败转 401
        Claims claims;
        try {
            claims = jwtUtil.parse(token);
        } catch (JwtException e) {
            log.warn("网关鉴权失败 path={}, err={}", path, e.getMessage());
            return unauthorized(exchange, GatewayConstant.MSG_UNAUTHORIZED);
        }

        // 5. 成功 → 注入身份头并放行（token 原样透传，下游继续自解析）
        String userId   = String.valueOf(claims.get(GatewayConstant.CLAIM_USER_ID));
        String tenantId = String.valueOf(claims.get(GatewayConstant.CLAIM_TENANT_ID));
        String userName = claims.get(GatewayConstant.CLAIM_USER_NAME, String.class);

        ServerHttpRequest.Builder builder = request.mutate()
                .header(GatewayConstant.HEADER_USER_ID, userId)
                .header(GatewayConstant.HEADER_TENANT_ID, tenantId);
        if (StrUtil.isNotBlank(userName)) {
            builder.header(GatewayConstant.HEADER_USER_NAME, userName);
        }

        return chain.filter(exchange.mutate().request(builder.build()).build());
    }

    /** 在路由转发之前完成鉴权（数字越小越早执行） */
    @Override
    public int getOrder() {
        return -100;
    }

    // ===== 内部方法 =====

    /** 白名单精确匹配（公开路径少，精确比正则更可控） */
    private boolean isWhitelisted(String path) {
        if (ArrayUtil.isEmpty(GatewayConstant.WHITELIST)) {
            return false;
        }
        for (String white : GatewayConstant.WHITELIST) {
            if (path.equals(white)) {
                return true;
            }
        }
        return false;
    }

    /** 返回 401 JSON（结构同下游 Result.fail） */
    private Mono<Void> unauthorized(ServerWebExchange exchange, String msg) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        GatewayResponse<Void> body = GatewayResponse.fail(GatewayConstant.CODE_UNAUTHORIZED, msg);
        String json;
        try {
            json = objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            // 极端情况兜底（objectMapper 序列化失败），手写同结构 JSON
            json = "{\"code\":401,\"msg\":\"" + msg + "\",\"data\":null}";
        }
        DataBuffer buffer = response.bufferFactory().wrap(json.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }
}
```

**逐段解释**：
- `implements GlobalFilter, Ordered`：Spring Cloud Gateway 的全局过滤器；`getOrder()=-100` 确保在转发前执行。
- `request.getMethod() == HttpMethod.OPTIONS`：预检放行。`globalcors` 本来就拦 OPTIONS，这里双保险。
- `isWhitelisted`：精确匹配白名单（公开路径就 3 个，精确比正则可控）。
- `jwtUtil.parse(token)`：失败抛 `JwtException`（含过期 `ExpiredJwtException`），统一 catch 转 401。
- `request.mutate().header(...)`：往下游请求注入身份头；token 不动，下游 `JwtAuthenticationFilter` 继续解析。
- `unauthorized`：HTTP 401 + JSON `{"code":401,"msg":"…","data":null}`，与下游 `Result.fail(ResultCode.UNAUTHORIZED)` 同构。

### 4.7 `resources/application.yml`

```yaml
server:
  port: 8010                          # 网关统一入口端口（前端只认这一个地址）

spring:
  application:
    name: kunlun-gateway

  cloud:
    gateway:
      # ===== 路由规则（直连模式：无注册中心，写死下游地址） =====
      # 将来上 Nacos：把 uri 改成 lb://kunlun-auth / lb://kunlun-base（服务名）即可
      # 按「模块前缀」路由 + StripPrefix=1 剥掉前缀（详见 §3.4）
      # 将来上 Nacos：把 uri 改成 lb://kunlun-auth / lb://kunlun-base（服务名）即可
      routes:
        - id: auth-service                                # 认证模块（登录/注册/用户/角色/菜单）
          uri: http://localhost:8081
          predicates:
            - Path=/auth/**                               # 前端 /auth/v1/** → 剥离 /auth → /v1/**
          filters:
            - StripPrefix=1                               # 剥掉第 1 段（模块名）

        - id: base-service                                # SaaS 核心模块（租户/套餐）
          uri: http://localhost:8082
          predicates:
            - Path=/base/**                               # 前端 /base/v1/** → 剥离 /base → /v1/**
          filters:
            - StripPrefix=1
          # ⚠️ /internal/** 不路由：服务间 Feign 直连（base→auth），不走网关

      # ===== 全局 CORS（网关单一接管，下游 CorsConfig 已删除） =====
      globalcors:
        cors-configurations:
          '[/**]':
            allowedOriginPatterns: "http://localhost:*"   # 允许本地前端开发服务器
            allowed-methods:                               # 允许的 HTTP 方法
              - GET
              - POST
              - PUT
              - DELETE
              - OPTIONS
            allowed-headers: "*"                          # 允许所有请求头（含 Authorization）
            allow-credentials: true                       # 允许携带 Cookie / Authorization
            max-age: 3600                                  # 预检缓存 1 小时

# ===== JWT（必须与 kunlun-auth / kunlun-base 逐字符一致，网关才能验签） =====
jwt:
  secret: kunlun-auth-jwt-secret-key-2026-saas-platform
```

**逐段解释**：
- `port: 8010`：网关入口，避开 auth(8081)/base(8082)。
- `routes`：两条路由，`Path` 断言按模块前缀（`/auth/**`、`/base/**`）匹配；`StripPrefix=1` 剥掉前缀段后转发到 8081/8082，下游收到 `/v1/...` 原路径、零改动。
- `globalcors`：响应式 CORS，前端跨域访问网关时由它统一返回 CORS 头（替代被删的下游 CorsConfig）。
- `jwt.secret`：与 auth/base 完全相同（步骤22 已统一为 `kunlun-auth-jwt-secret-key-2026-saas-platform`）。

### 4.8 根 POM 改动（`backend/pom.xml`）

`<modules>` 增加 1 行（建好模块目录后再加，避免 Maven 报模块不存在）：

```xml
	<modules>
		<module>kunlun-common</module>
		<module>kunlun-auth-api</module>
		<module>kunlun-auth</module>
		<module>kunlun-base</module>
		<module>kunlun-gateway</module>          <!-- ← 新增 -->
	</modules>
```

### 4.9 删除下游冗余 CORS（2 个文件）

- 删 `kunlun-auth/src/main/java/com/kunlun/auth/config/CorsConfig.java`
- 删 `kunlun-base/src/main/java/com/kunlun/base/config/CorsConfig.java`

删除后两服务启动正常（CORS 已无引用），前端走网关 8010 获得统一 CORS。

---

## 5. 验证方式

### 5.1 编译

```bash
cd D:/my/Kunlun/backend
mvn -q clean compile        # 全量编译，确认网关模块 + 下游改动无编译错误
```
预期：`BUILD SUCCESS`。

### 5.2 启动（三个进程）

按顺序启动（各自是独立 Spring Boot 应用）：
1. `kunlun-auth`（8081）
2. `kunlun-base`（8082）
3. `kunlun-gateway`（8010）

启动类分别是 `KunlunAuthApplication` / `KunlunBaseApplication` / `KunlunGatewayApplication`。

### 5.3 联调验证清单（用网关 8010，全部走网关）

| # | 操作 | 预期 |
|---|------|------|
| 1 | `POST http://localhost:8010/auth/v1/auth/login`（账号密码） | 200，返回 `Result{code:200, data:{token}}`，网关剥 `/auth` → 8081 `/v1/auth/login` |
| 2 | `GET http://localhost:8010/auth/v1/user/info` **不带** Authorization | 401，`{"code":401,"msg":"未登录或token无效","data":null}`（网关挡） |
| 3 | `GET http://localhost:8010/auth/v1/user/info` 带 `Authorization: Bearer <步骤1的token>` | 200，返回用户信息 |
| 4 | `GET http://localhost:8010/base/v1/tenant/list` 带合法 token | 200，剥 `/base` → 路由到 8082 `/v1/tenant/list` |
| 5 | 前端 `localhost:3006` 用 axios/fetch 调 `localhost:8010` | 无跨域报错，预检 OPTIONS 通过 |

- 验证 #2 的 401 **来自网关**（下游没收到请求）→ 边缘鉴权生效。
- 验证 #5 跨域通过 → globalcors + 删除下游 CorsConfig 生效。

---

## 6. 不在本步范围（明确边界）

- ❌ **不引入注册中心（Nacos）**：直连模式够联调用；上注册中心是后续「服务发现」步骤。
- ❌ **不聚合 knife4j 到网关**：各服务文档仍各自访问（8081/8082 的 `/doc.html`）；网关聚合文档是后续可选增强。
- ❌ **不做限流/熔断**：网关只做路由 + 鉴权 + CORS；限流（Redis）等后续按需加。
- ❌ **不改下游的 JWT 解析逻辑**：token 原样透传，下游零改动（§3.2）。

---

## 7. 下一步预告

- **步骤23 应用开通**（主序列继续）：`sys_tenant_module` + 应用市场开通校验（本网关不阻塞它）。
- **可选增强**：网关聚合 knife4j、接入 Nacos 服务发现、网关层限流（Redis Token Bucket）。

---

## 附：影响面汇总（执行时改动的文件）

| 类型 | 文件 | 动作 |
|------|------|------|
| 新增 | `backend/pom.xml` | 改：`<modules>` 加 1 行 |
| 新增 | `kunlun-gateway/pom.xml` | 建文件 |
| 新增 | `kunlun-gateway/.../KunlunGatewayApplication.java` | 建文件 |
| 新增 | `kunlun-gateway/.../constant/GatewayConstant.java` | 建文件 |
| 新增 | `kunlun-gateway/.../model/GatewayResponse.java` | 建文件 |
| 新增 | `kunlun-gateway/.../util/GatewayJwtUtil.java` | 建文件 |
| 新增 | `kunlun-gateway/.../filter/AuthGlobalFilter.java` | 建文件 |
| 新增 | `kunlun-gateway/.../resources/application.yml` | 建文件 |
| 删除 | `kunlun-auth/.../config/CorsConfig.java` | 删（CORS 收归网关） |
| 删除 | `kunlun-base/.../config/CorsConfig.java` | 删（CORS 收归网关） |
| 文档 | `doc/dev/00-阅读指南.md` | 改：登记本步骤 |
| 文档 | `CLAUDE.md` | 改：模块树 +1、变更记录 |
