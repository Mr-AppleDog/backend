# Spring Security 原理与昆仑项目实践

> 本文分三部分：① 先讲 Spring Security 本身是什么、核心组件、一次请求的认证授权流程；② 再讲昆仑后端项目里具体怎么用的（登录链路 + 请求链路 + 逐文件讲解）；③ 最后评估"是不是最佳实践"，列出做得对的、可商榷的、改进建议。
>
> 阅读前置：了解 JWT 基本结构（Header/Payload/Signature）、Spring Boot 基础。
> 对象：刚接触 Spring Security、想把项目里的安全代码看懂的开发者。

---

## 第一部分：Spring Security 是什么

### 1.1 它解决两个问题：认证（你是谁）+ 授权（你能干什么）

- **认证（Authentication）**：验证身份。账号密码登录、token 校验都属认证。结果是"我知道你是 userId=1 的张三"。
- **授权（Authorization）**：验证权限。你已经认证了，但你能不能调"删除用户"接口？这由授权决定。

Spring Security 把这两件事都用**过滤器链**统一处理——这是它最核心的设计：所有请求先过一条 `SecurityFilterChain`，链上的过滤器分别负责"解析 token、设上下文、查白名单、判权限、处理异常"，最后才到你的 Controller。

### 1.2 核心组件一句话清单

| 组件 | 作用 | 记忆点 |
|------|------|--------|
| `SecurityFilterChain` | 一条过滤器链，请求必经 | "门岗队列" |
| `SecurityContextHolder` | 存"当前登录用户"的容器（ThreadLocal） | "谁在场的公告板" |
| `Authentication` | 认证对象，含 principal/credentials/authorities | "一次登录的结果" |
| `AuthenticationManager` | 认证入口，authenticate(auth) 触发认证 | "认证总调度" |
| `AuthenticationProvider` | 实际干认证的（用户名密码校验在这） | "认证执行者" |
| `UserDetailsService` | 按用户名加载用户（DB 查库在这） | "查用户的资料员" |
| `UserDetails` | 用户信息载体（密码、状态、权限） | "用户档案" |
| `PasswordEncoder` | 密码哈希/校验（BCrypt） | "密码管家" |
| `GrantedAuthority` | 一个权限标识（如 `sys:user:add`） | "一张权限票" |
| `AuthenticationEntryPoint` | 未认证时怎么响应（401） | "没登录怎么办" |
| `AccessDeniedHandler` | 已认证但无权限时怎么响应（403） | "没权限怎么办" |

### 1.3 一次请求的完整流程

```
请求进来
  │
  ▼
SecurityFilterChain（过滤器链，顺序敏感）
  │
  ├─ ① DisableCsrf / CORS / SessionManagement(STATELESS)   配置类过滤器
  ├─ ② JwtAuthenticationFilter                              ← 我们写的：解析 token
  │      取 Authorization: Bearer xxx
  │      解析 → 构造 LoginUser(UserDetails)
  │      new UsernamePasswordAuthenticationToken(loginUser, null, authorities)
  │      SecurityContextHolder.getContext().setAuthentication(auth)   ← 设上下文
  │      （解析失败不抛异常，不设上下文，继续往下走）
  ├─ ③ AuthorizationFilter                                  ← Spring 自带：判权限
  │      看 SecurityFilterChain 配的 authorizeHttpRequests 规则：
  │        /v1/auth/login  permitAll        → 放行
  │        anyRequest().authenticated()      → 检查上下文有没有认证
  │        没认证 → 调 AuthenticationEntryPoint → 401
  ├─ ④ 到 Controller 方法
  │      @PreAuthorize("@perm.has('tenant:user:add')")      ← 方法级授权（AOP）
  │      不通过 → 抛 AccessDeniedException → @RestControllerAdvice 兜底 → 403
  └─ ⑤ Controller 执行
        业务里 SecurityUtils.getLoginUser() 从 SecurityContextHolder 取当前用户
```

两个关键点先记住：

1. **上下文是核心**：`JwtAuthenticationFilter` 只负责"把当前用户塞进 `SecurityContextHolder`"，不负责判权限。判权限是后面 `AuthorizationFilter` 和 `@PreAuthorize` 的事。**职责分离**。
2. **401 和 403 是两个地方产生的**：401（未认证）在过滤器链层由 `AuthenticationEntryPoint` 产生；403（无权限）在方法层由 `@PreAuthorize` 抛 `AccessDeniedException`，再由 `@RestControllerAdvice` 兜底。项目里 `AccessDeniedExceptionHandler` 的注释把这个讲得很清楚。

### 1.4 关键扩展点（项目用到的）

Spring Security 不强制你用它的默认实现，留了几个口子：

- **自定义 `UserDetails`**：你的用户字段多，继承它造一个 `LoginUser`。
- **自定义 `UserDetailsService`**：你的用户不在它默认那张表，实现 `loadUserByUsername` 自己查库。
- **自定义 `OncePerRequestFilter`**：你用 JWT 不用 session，写个过滤器解析 token 设上下文。
- **自定义 `AuthenticationEntryPoint` / `AccessDeniedHandler`**：前后端分离要返回 JSON 不是 HTML。
- **自定义 SpEL Bean 做方法级授权**：`@PreAuthorize("@perm.has('xxx')")` 里的 `@perm` 就是一个 Bean，方法里你自己写判权限逻辑。

昆仑项目把这五个口子全用上了，第二部分逐个讲。

---

## 第二部分：项目里怎么用的

### 2.1 分层与文件清单

安全代码分三处：

```
① 共享层 kunlun-common-security（auth/base 都依赖）
   ├── context/LoginUser.java          ← UserDetails 实现（用户档案）
   ├── context/SecurityUtils.java      ← 从 SecurityContextHolder 取当前用户
   ├── context/Realm.java              ← 三 realm 枚举（PLATFORM/TENANT/USER）
   ├── util/JwtUtil.java               ← token 签发/解析（@Component，密钥来自 yml）
   ├── filter/JwtAuthenticationFilter.java  ← 解析 token → 设上下文
   ├── access/PermissionChecker.java   ← @Component("perm")，@PreAuthorize("@perm.has") 入口
   ├── handler/AccessDeniedExceptionHandler.java  ← @PreAuthorize 拒绝时兜底 403
   └── constant/SecurityConstant.java  ← Header 名/Token 前缀/JWT claim 键名

② 认证服务 kunlun-auth（管登录）
   ├── config/SecurityConfig.java      ← SecurityFilterChain + PasswordEncoder + AuthenticationManager
   ├── controller/v1/AuthController.java        ← /v1/auth/login、/platform/login、/register
   ├── service/UserDetailsServiceImpl.java      ← loadUserByUsername 按 realm 分流查库
   └── service/impl/TenantUserServiceImpl.java  ← doLogin：防暴力破解 + authenticate + 签 token

③ SaaS 服务 kunlun-base（只解析 token，不做登录）
   └── config/SecurityConfig.java      ← SecurityFilterChain（同 auth 但无登录组件）

④ 网关 kunlun-gateway（边缘鉴权，不依赖 common-security，WebFlux 栈）
   └── filter/AuthGlobalFilter.java    ← 验签 token + 注入 X-User-* 头
```

注意一条**栈隔离**红线：`common-security` 是 Servlet 栈（spring-security），网关是 WebFlux 栈（spring-cloud-gateway），两套安全体系不能混用。所以网关不依赖 `common-security`，自带一套 `GatewayJwtUtil/GatewayResponse/GatewayConstant`，但 claim/header 名与下游逐字节对齐。

### 2.2 登录链路（认证：你是谁）

以租户登录 `POST /v1/auth/login` 为例，从请求到拿到 token：

```
前端 POST /v1/auth/login  { account: "13800138000", password: "123456" }
  │  （经网关：AuthGlobalFilter 白名单放行，不验 token）
  ▼
AuthController.login(TenantLoginDTO dto)                          [auth/controller/v1/AuthController.java:46]
  │
  ▼
TenantUserServiceImpl.login(dto)                                  [auth/service/impl/TenantUserServiceImpl.java:105]
  │  拼 principal = "tenant::" + account      ← 关键：把 realm 编码进 principal 字符串
  ▼
doLogin(principal, password)                                      [:124]
  │
  ├─ 1. 防暴力破解：Redis 查 failKey 计数，超阈值抛 ACCOUNT_LOCKED
  │
  ├─ 2. authenticationManager.authenticate(
  │        new UsernamePasswordAuthenticationToken(principal, password))
  │     │
  │     ▼  Spring Security 内部（DaoAuthenticationProvider）
  │     UserDetailsServiceImpl.loadUserByUsername("tenant::13800138000")   [auth/service/UserDetailsServiceImpl.java:57]
  │       │  split("::", 2) → realm=TENANT, account=13800138000
  │       │  Hutool Validator.isMobile → 查 phone 列
  │       │  loadTenant(account) → tenantUserMapper 按 phone 查 tenant_user
  │       │  buildLoginUser → 设 realm/userId/tenantId/password(密文)/status
  │       │  loadRolesAndPermissions → TenantRoleService 查角色 + MenuService 查权限码
  │       └─ 返回 LoginUser（含 permissions）
  │     │
  │     ▼  Provider 用 BCryptPasswordEncoder.matches(明文, 密文) 校验密码
  │     │  失败 → AuthenticationException → doLogin catch → 记失败计数 + 抛 USERNAME_OR_PASSWORD_WRONG
  │     └─ 成功 → 返回 Authentication，principal 就是 LoginUser
  │
  ├─ 3. 清零失败计数（Redis）
  │
  └─ 4. jwtUtil.generateToken(realm, userId, userName, tenantId, userType, permissions)
        │  把 realm/userType/permissions 全塞进 token 的 claims   [common-security/JwtUtil.java:73]
        └─ 返回 token
  │
  ▼
buildLoginVO(token, loginUser) → LoginVO{ token, userId, userName, tenantId, realm }
  │
  ▼
Result.success(loginVO) → 前端
```

**登录链路用到的 Spring Security 能力**：

1. `AuthenticationManager`——`SecurityConfig` 里 `config.getAuthenticationManager()` 暴露的 Bean（[auth/config/SecurityConfig.java:49](../../kunlun-auth/src/main/java/com/kunlun/auth/config/SecurityConfig.java)）。
2. `UserDetailsService`——`UserDetailsServiceImpl` 实现它，Spring 自动发现并喂给 `DaoAuthenticationProvider`。
3. `PasswordEncoder`——`BCryptPasswordEncoder`，注册和登录校验都用它（`:44`）。
4. `UsernamePasswordAuthenticationToken`——标准认证令牌，但 principal 塞的是 `"realm::account"` 而不是裸 username。**这是项目的技巧用法**，见第三部分评估。

### 2.3 请求链路（鉴权：你能干什么）

登录拿到 token 后，后续调 `/v1/platform/users/list`（需 `platform:user:list` 权限）：

```
前端 GET /v1/platform/users/list  Authorization: Bearer <token>
  │
  ▼
网关 AuthGlobalFilter                                              [gateway/filter/AuthGlobalFilter.java:53]
  ├─ 不在白名单 → 取 Authorization 头 → GatewayJwtUtil.parse 验签
  │   失败 → 401 JSON（在网关层挡掉，不转发下游）
  └─ 成功 → 用 h.set() 覆盖注入 X-User-Id / X-User-Name / X-Tenant-Id 头 + 透传 token
     （⚠️ 下游目前不读这些头，仍自己解析 token —— 见第三部分"双重解析"）
  │
  ▼ （网关 StripPrefix 剥 /base 前缀，转发到 base 8082）
下游 base 的 SecurityFilterChain
  │
  ├─ JwtAuthenticationFilter                                       [common-security/filter/JwtAuthenticationFilter.java:37]
  │    取 Authorization 头 → jwtUtil.parseToLoginUser(token)
  │    → LoginUser（含 realm/userType/permissions）
  │    → new UsernamePasswordAuthenticationToken(loginUser, null, loginUser.getAuthorities())
  │    → SecurityContextHolder.getContext().setAuthentication(auth)   ← 设上下文
  │
  ├─ AuthorizationFilter
  │    /v1/platform/users/list 不在 permitAll → anyRequest().authenticated()
  │    上下文有认证 → 放行
  │
  ▼
PlatformUserController.listUsers                                  [auth/controller/v1/PlatformUserController.java:42]
  │  @PreAuthorize("@perm.has('platform:user:list')")   ← 方法级授权（AOP 先于方法体）
  │
  ▼  PermissionChecker.has("platform:user:list")                   [common-security/access/PermissionChecker.java:43]
  │   1. 取 SecurityUtils.getLoginUser()
  │   2. realm==PLATFORM && userType==super_admin → 通配放行 true
  │   3. 否则看 permissions.contains("platform:user:list")
  │   4. 不通过 → 抛 AccessDeniedException
  │
  ├─ 不通过 → AccessDeniedExceptionHandler.handleAccessDenied → Result.fail(FORBIDDEN)   [common-security/handler/...]
  └─ 通过 → 执行 sysUserService.listUsers(...)
```

**这条链路里 Spring Security 干了三件事**：

1. `JwtAuthenticationFilter` 设上下文（认证态建立）。
2. `SecurityFilterChain` 的 `authorizeHttpRequests` 做 URL 级准入（`authenticated()`）。
3. `@PreAuthorize("@perm.has(...)")` 做方法级权限校验（细到按钮码）。

三层从粗到细，互不替代。

### 2.4 逐文件讲解

#### ① LoginUser —— UserDetails 实现

[common-security/context/LoginUser.java](../../kunlun-common/kunlun-common-security/src/main/java/com/kunlun/common/security/context/LoginUser.java)

```java
@Data
public class LoginUser implements UserDetails {
    private Realm realm;              // 三 realm：PLATFORM/TENANT/USER
    private Long userId;
    private String realName;
    private Long tenantId;            // 平台域为 null
    @JsonIgnore private String password;   // 密文，不序列化
    private String userType;          // 主角色码（super_admin 等），超管通配用
    private List<String> permissions; // 权限码列表
    private Integer status;           // 0正常 1禁用

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        // permissions → SimpleGrantedAuthority，供 hasAuthority() 用
        return permissions.stream()
            .filter(StrUtil::isNotBlank)
            .map(SimpleGrantedAuthority::new).toList();
    }
    @Override public boolean isEnabled() { return status == null || status == 0; }
    // 其余 isAccountNonExpired 等全返回 true
}
```

为什么要实现 `UserDetails`？因为 Spring Security 的 `AuthenticationManager` 认证完返回的 principal 必须是 `UserDetails` 类型，过滤器设上下文、`@PreAuthorize` 取权限都认这个接口。实现它 = 你的用户对象接入 Spring Security 体系。

**注意一处冗余**：`LoginUser` 既有 `permissions` 字段，又通过 `getAuthorities()` 派生 `SimpleGrantedAuthority`。项目里授权统一走 `@perm.has()`（读 `permissions`），不走 `hasAuthority()`（读 `authorities`），所以 `getAuthorities()` 实际备而不用。第三部分会提。

#### ② JwtUtil —— token 签发/解析

[common-security/util/JwtUtil.java](../../kunlun-common/kunlun-common-security/src/main/java/com/kunlun/common/security/util/JwtUtil.java)

```java
@Component
public class JwtUtil {
    @Value("${jwt.secret}")      private String secret;
    @Value("${jwt.expire-seconds}") private long expireSeconds;

    public String generateToken(Realm realm, Long userId, String userName,
                                Long tenantId, String userType, List<String> permissions) {
        return Jwts.builder()
            .subject(String.valueOf(userId))
            .claim(CLAIM_USER_ID, userId)
            .claim(CLAIM_USER_NAME, userName)
            .claim(CLAIM_TENANT_ID, tenantId)
            .claim(CLAIM_REALM, realm.value())          // 三 realm：realm 进 token
            .claim(CLAIM_USER_TYPE, userType)
            .claim(CLAIM_PERMISSIONS, permissions)       // ⚠️ 权限码列表进 token
            .issuedAt(now).expiration(expireDate)
            .signWith(key, Jwts.SIG.HS256).compact();
    }

    public LoginUser parseToLoginUser(String token) {
        Claims c = parseToken(token);   // 验签 + 解析
        LoginUser u = new LoginUser();
        u.setUserId(c.get(CLAIM_USER_ID, Long.class));
        u.setRealName(c.get(CLAIM_USER_NAME, String.class));
        u.setTenantId(c.get(CLAIM_TENANT_ID, Long.class));
        u.setRealm(Realm.valueOf(c.get(CLAIM_REALM, String.class).toUpperCase()));
        u.setUserType(c.get(CLAIM_USER_TYPE, String.class));
        u.setPermissions(c.get(CLAIM_PERMISSIONS, List.class));   // 请求级权限非空
        return u;
    }
}
```

为什么是 `@Component` 而不是静态工具类？密钥和过期时间来自 `application.yml`，要 `@Value` 注入，所以得是 Bean。各服务引 `common-security` 后，各自 yml 配 `jwt.secret`/`jwt.expire-seconds` 即可，**但要求 auth 和 base 的 `jwt.secret` 必须一致**（同一个 token 两边都要解析）。

#### ③ JwtAuthenticationFilter —— 解析 token 设上下文

[common-security/filter/JwtAuthenticationFilter.java](../../kunlun-common/kunlun-common-security/src/main/java/com/kunlun/common/security/filter/JwtAuthenticationFilter.java)

```java
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtUtil jwtUtil;

    @Override
    protected void doFilterInternal(HttpServletRequest request, ...) {
        String authHeader = request.getHeader(HEADER_AUTHORIZATION);
        if (authHeader != null && authHeader.startsWith(TOKEN_PREFIX)) {
            String token = authHeader.substring(TOKEN_PREFIX_LENGTH);
            try {
                LoginUser loginUser = jwtUtil.parseToLoginUser(token);
                UsernamePasswordAuthenticationToken auth =
                    new UsernamePasswordAuthenticationToken(loginUser, null, loginUser.getAuthorities());
                auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(auth);
            } catch (Exception e) {
                log.warn("JWT 解析失败: {}", e.getMessage());
                // 不设上下文 → 后续按未认证处理 → 401
            }
        }
        filterChain.doFilter(request, response);
    }
}
```

几个标准做法的点：

- 继承 `OncePerRequestFilter`：保证一次请求只过一次（Servlet 转发场景下不重复）。
- `addFilterBefore(this, UsernamePasswordAuthenticationFilter.class)`：插在表单登录过滤器前面（项目里不用表单登录，但位置是惯例）。
- 解析失败**不抛异常**：只是不设上下文，让后续 `AuthorizationFilter` 判"未认证"走 401。这是 JWT 无状态的标准写法。
- 第二参数 `null` 是 credentials：token 已验签，不需要密码了。

#### ④ SecurityConfig —— 过滤器链配置

[auth/config/SecurityConfig.java](../../kunlun-auth/src/main/java/com/kunlun/auth/config/SecurityConfig.java)（base 的几乎一样，少了登录组件）

```java
@Configuration
@EnableWebSecurity
@EnableMethodSecurity   // 开启 @PreAuthorize
@RequiredArgsConstructor
public class SecurityConfig {
    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final ObjectMapper objectMapper;

    @Bean public PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean public AuthenticationManager authenticationManager(AuthenticationConfiguration c) throws Exception {
        return c.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())                                   // JWT 无状态，关 CSRF
            .sessionManagement(s -> s.sessionCreationPolicy(STATELESS))     // 不建 session
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/v1/auth/login", "/v1/auth/platform/login",
                                 "/v1/auth/register", "/rpc/v1/**", swagger...).permitAll()
                .anyRequest().authenticated())
            .exceptionHandling(eh -> eh
                .authenticationEntryPoint((req, res, e) -> writeJson(res, 401, UNAUTHORIZED))     // 未认证
                .accessDeniedHandler((req, res, e) -> writeJson(res, 403, PERMISSION_DENIED))     // 无权限
            )
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
```

逐行：

- `@EnableWebSecurity`：启用 Spring Security（Spring Boot 自动装配的安全配置会被这份覆盖）。
- `@EnableMethodSecurity`：开 `@PreAuthorize`（不加这行，方法级注解不生效）。
- `csrf.disable` + `STATELESS`：REST + JWT 标配。CSRF 防的是 cookie session 的跨站请求伪造，用 token 不用 cookie，所以关掉。
- `permitAll` 白名单：登录/注册/RPC/swagger 放行，其余 `authenticated()`。
- `authenticationEntryPoint` / `accessDeniedHandler`：把 Spring 默认的 HTML 401/403 页改成 JSON `Result`（前后端分离必须改）。
- base 的 `SecurityConfig` **没有** `PasswordEncoder`/`AuthenticationManager`/`UserDetailsService`——因为 base 不做登录，只解析 token。这是微服务分工：登录集中在 auth，base 只认 token。

#### ⑤ PermissionChecker —— @perm 方法级授权

[common-security/access/PermissionChecker.java](../../kunlun-common/kunlun-common-security/src/main/java/com/kunlun/common/security/access/PermissionChecker.java)

```java
@Component("perm")
public class PermissionChecker {
    public boolean has(String code) {
        LoginUser u = SecurityUtils.getLoginUser();
        if (ObjectUtil.isNull(u)) return false;
        if (u.getRealm() == PLATFORM && "super_admin".equals(u.getUserType())) return true;  // 超管通配
        return CollUtil.isNotEmpty(u.getPermissions()) && u.getPermissions().contains(code);
    }
    public boolean hasAny(String... codes) { /* 任一命中即放行，超管通配 */ }
}
```

`@PreAuthorize("@perm.has('platform:user:list')")` 里的 `@perm` 就是这个 Bean（`@Component("perm")` 的名字）。SpEL 里 `@xxx` 引用 Bean，调用其方法返回 boolean 决定放行。

为什么不用 Spring 自带的 `hasAuthority('platform:user:list')`？因为超管通配逻辑（`super_admin` 拥有全部权限，不依赖具体码）`hasAuthority` 表达不了——它只能精确匹配。自定义 Bean 把"超管通配 + 码命中"集中一处，逻辑清晰。注释里说明了这取代了设计文档里自相矛盾的 `PermissionEvaluator`/`hasAuthority` 双入口方案。

#### ⑥ SecurityUtils —— 取当前用户

[common-security/context/SecurityUtils.java](../../kunlun-common/kunlun-common-security/src/main/java/com/kunlun/common/security/context/SecurityUtils.java)

```java
public static LoginUser getLoginUser() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth == null || !auth.isAuthenticated()) return null;
    Object principal = auth.getPrincipal();
    return principal instanceof LoginUser ? (LoginUser) principal : null;
}
public static Long getTenantId() { ... }   // 业务里取当前租户隔离用
```

业务代码不直接碰 `SecurityContextHolder`，走这个工具类。无登录（系统初始化/Feign 未带 token）返回 null，和原自定义 SecurityContext 行为一致。

#### ⑦ AccessDeniedExceptionHandler —— 403 兜底

[common-security/handler/AccessDeniedExceptionHandler.java](../../kunlun-common/kunlun-common-security/src/main/java/com/kunlun/common/security/handler/AccessDeniedExceptionHandler.java)

```java
@RestControllerAdvice
public class AccessDeniedExceptionHandler {
    @ExceptionHandler(AccessDeniedException.class)
    public Result<Void> handleAccessDenied(AccessDeniedException e) {
        log.warn("权限拒绝: {}", e.getMessage());
        return Result.fail(ResultCode.FORBIDDEN);
    }
}
```

为什么 `SecurityConfig` 里已经有 `accessDeniedHandler` 还要这个？**分层不同**：

- `accessDeniedHandler` 在**过滤器链层**生效（URL 级 `authorizeHttpRequests` 拒绝时）。
- `@PreAuthorize` 是 **AOP 层**抛 `AccessDeniedException`，发生在 Controller 方法被调用时，**已经过了过滤器链**，过滤器链的 `accessDeniedHandler` 抓不到。必须用 `@RestControllerAdvice` 兜底。

这是个容易踩的坑，项目的注释和实现都正确处理了。

### 2.5 三 realm 怎么映射到 Spring Security

项目的"三 realm"（平台 `sys_user` / 租户 `tenant_user` / C 端 `c_user`）不是 Spring Security 的概念，是业务域划分。它通过三个地方接入 Spring Security：

1. **登录时**：`principal = "realm::account"`，`UserDetailsServiceImpl.loadUserByUsername` 解析 realm 后分流查不同的表（`loadPlatform`/`loadTenant`）。
2. **token 里**：`realm`/`userType`/`permissions` 三个 claim 存进 token，请求级 `parseToLoginUser` 还原。
3. **授权时**：`PermissionChecker.has` 读 `realm`+`userType` 判超管通配，读 `permissions` 判码命中。权限码本身也带 realm 前缀（`platform:user:list` / `tenant:user:list`），双准入用 `@perm.hasAny(...)`。

一句话：Spring Security 提供认证授权骨架，三 realm 是塞进 `UserDetails`/token/权限码里的业务语义。

---

## 第三部分：是不是最佳实践？

**结论先说**：项目对 Spring Security 的使用**大部分符合官方推荐用法**，是一个合格、可上线的实践；但有几处属于"够用但非最优"的过渡态/权衡，按生产级标准还有明确改进空间。整体评价是**"良好实践 + 有清晰改进路径"**，严格意义上不算"最佳实践"。

### 3.1 做得对的地方（符合最佳实践）

1. **用标准组件而非全手写**：`UserDetails`/`AuthenticationManager`/`PasswordEncoder`/`SecurityFilterChain`/`OncePerRequestFilter` 全是 Spring Security 标准接口，没有自己造认证框架。维护者换人能看懂。
2. **BCryptPasswordEncoder**：行业标准密码哈希，带盐、慢哈希，抗彩虹表。比 MD5/SHA 强。
3. **STATELESS + csrf.disable**：REST + JWT 标配，不误开 session。
4. **自定义 EntryPoint/AccessDeniedHandler 返回 JSON**：前后端分离必须做的，项目做了。
5. **`@EnableMethodSecurity` + `@PreAuthorize`**：方法级授权是 Spring Security 推荐的细粒度方案。
6. **`JwtAuthenticationFilter` 解析失败不中断链**：JWT 无状态标准写法，不抛异常、靠后续未认证处理。
7. **`AccessDeniedExceptionHandler` 兜底 AOP 层 403**：正确理解了过滤器链层与方法层的分层，避免 `@PreAuthorize` 拒绝时掉进默认 501。
8. **登录失败统一返回 `USERNAME_OR_PASSWORD_WRONG`**：不区分"用户不存在/密码错"，防用户枚举攻击。安全意识在线。
9. **网关边缘鉴权**：在请求进下游前挡掉非法 token，下游少受攻击面，是 Edge/BFF 模式的合理实践。
10. **微服务分工清晰**：auth 管登录（有 `UserDetailsService`/`AuthenticationManager`/`PasswordEncoder`），base 只认 token（没有这些），职责不重。

### 3.2 可商榷的地方（偏离最佳实践 / 过渡态）

1. **网关与下游双重解析 token（最值得改）**  
   `AuthGlobalFilter` 验签后注入 `X-User-Id`/`X-User-Name`/`X-Tenant-Id` 头，但下游 `JwtAuthenticationFilter` **不读这些头**，而是重新解析 token。结果：①每个下游都重复一遍验签 ②网关和所有下游的 `jwt.secret` 必须一致 ③注入的身份头目前没人消费（代码注释自承"前瞻性，将来下游信任网关直接读头"）。  
   最佳实践是**二选一**：要么边缘鉴权 + 下游信任头（下游去掉 `JwtAuthenticationFilter`，改读 `X-User-Id` 头构造上下文），要么下游各自鉴权 + 网关只透传不验签。目前两边都做、又没闭环，是未完成的过渡态。

2. **token 携带 `permissions` 列表**  
   优点：请求级 `@perm.has` 直接命中，不查库。缺点：①token 体积大（权限码多时 payload 膨胀）②权限变更无法即时生效——改了角色/菜单，旧 token 仍带旧权限直到过期 ③payload 是 base64（非加密），前端能解出权限码列表（轻度信息泄露）。  
   生产级常见替代：短 access token（只存 userId）+ 权限放 Redis 缓存（改权限时失效缓存），或 access + refresh token 双令牌。

3. **无 refresh token**  
   token 过期就得重新输账号密码。体验差，且为避免频繁登录容易把 `expire-seconds` 调得很长（安全风险）。生产建议 access（短，如 30min）+ refresh（长，如 7d）双令牌。

4. **`principal = "realm::account"` 复用默认 `DaoAuthenticationProvider`**  
   把 realm 编码进 username 字符串，是为了复用 Spring 自带的用户名密码认证 Provider，少写自定义 `AuthenticationProvider`。能工作，但偏离"username 就是 username"的语义，`split("::", 2)` 这类字符串协议脆弱（account 里万一有 `::` 就崩——虽然手机号/邮箱不会）。更标准的做法是自定义 `AuthenticationToken` + 多个 `AuthenticationProvider`，或自定义 `AuthenticationUserDetailsService`。

5. **`SecurityContextHolder` 用默认 `ThreadLocal` 策略**  
   代码里没有显式设 `MODE_INHERITABLETHREADLOCAL` 或注入 `SecurityContextHolderStrategy`。默认 `ThreadLocal` 策略下，**安全上下文不传播到子线程**——一旦用 `@Async`/`CompletableFuture`/并行流，子线程里 `SecurityUtils.getLoginUser()` 返回 null，租户隔离/权限全失效。当前同步链路没问题，但埋了异步雷。Spring Security 6 还推荐注入 `SecurityContextHolderStrategy` 而非静态调用 `SecurityContextHolder.getContext()`。

6. **`jwt.secret` 明文配在 yml 且多服务须一致**  
   密钥进 git 仓库是安全风险；多服务手动保持一致易漂移。建议环境变量/配置中心注入，且密钥不入库。生产应轮换密钥机制。

7. **`getAuthorities()` 与 `permissions` 双轨冗余**  
   `LoginUser` 既存 `permissions` 又派生 `authorities`，但授权统一走 `@perm.has`（读前者），`hasAuthority()`（读后者）从未使用。`getAuthorities()` 实际是"实现接口被迫实现"的死代码。可接受（接口要求），但要么删掉 `@perm` 改用 `hasAuthority`（让 authorities 有用），要么明确 `getAuthorities()` 仅占位、注释说明。

### 3.3 改进建议（按优先级）

| 优先级 | 项 | 建议 |
|--------|----|------|
| 高 | 双重解析 | 二选一：推荐"网关鉴权 + 下游信任 `X-User-*` 头"，下游 `JwtAuthenticationFilter` 改为读头构造上下文，去掉重复验签和密钥一致性约束 |
| 高 | 密钥管理 | `jwt.secret` 改环境变量/配置中心，不入 git；auth/base 共享同一密钥源 |
| 中 | 异步传播 | 显式配 `SecurityContextHolder` 策略为 `MODE_INHERITABLETHREADLOCAL`，或为线程池配 `DelegatingSecurityContextExecutor`；防异步链路租户隔离失效 |
| 中 | refresh token | 引入 access(短) + refresh(长) 双令牌，access 过期走 refresh 续签 |
| 中 | 权限时效 | 权限放 Redis（key=userId，改角色/菜单时失效），token 只存 userId，兼顾"不每请求查库"和"权限变更即时生效" |
| 低 | principal 协议 | 若 realm 分流长期存在，考虑自定义 `AuthenticationToken` + `AuthenticationProvider`，替掉 `"realm::account"` 字符串协议 |
| 低 | authorities 冗余 | 统一权限入口：要么全走 `hasAuthority`（删 `@perm`，超管通配用 `@PreAuthorize` 的 SpEL 或 `RoleHierarchy`），要么保留 `@perm` 并给 `getAuthorities()` 加占位注释 |

### 3.4 一句话总结

> 骨架是标准的（Spring Security 推荐组件全用对），业务语义（三 realm）接入方式合理，但 token 策略（带权限、无 refresh、双重解析）和密钥管理是"先跑通再优化"的产物。作为学习/演示项目足够好；上生产前，双重解析、密钥管理、异步传播三件事建议先补。

---

## 附录：快速定位清单

| 想看什么 | 看哪个文件 |
|----------|-----------|
| 登录怎么走 | `kunlun-auth/.../AuthController.java` → `TenantUserServiceImpl.doLogin` |
| 用户怎么查 | `kunlun-auth/.../UserDetailsServiceImpl.loadUserByUsername` |
| token 怎么签/解 | `kunlun-common-security/.../JwtUtil.java` |
| 请求怎么设上下文 | `kunlun-common-security/.../JwtAuthenticationFilter.java` |
| 白名单/401/403 | `kunlun-auth/.../config/SecurityConfig.java`、`kunlun-base/.../config/SecurityConfig.java` |
| 方法级权限怎么判 | `kunlun-common-security/.../access/PermissionChecker.java` |
| @PreAuthorize 拒绝怎么兜底 | `kunlun-common-security/.../handler/AccessDeniedExceptionHandler.java` |
| 业务里取当前用户 | `kunlun-common-security/.../context/SecurityUtils.java` |
| 网关边缘鉴权 | `kunlun-gateway/.../filter/AuthGlobalFilter.java` |
| 迁移历史（原 AuthFilter → Spring Security） | `doc/dev/refactor/认证框架迁移-SpringSecurity.md` |
