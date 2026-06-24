# Spring Security 引入方案（完全替换手写认证）

> 前置条件：步骤01-22 已完成（含 auth 手写认证 + 步骤22 Feign 跨服务）
> 完成标志：`mvn compile` + 登录/注册/鉴权全部走 Spring Security，自定义 AuthFilter/SecurityContext 废弃
> 归属模块：`kunlun-common-security`（核心改造）+ `kunlun-auth`（SecurityConfig/登录）+ 全项目（7 处 SecurityContext 引用改 SecurityUtils）
> 决策来源：用户选定「完全替换」—— Spring Security 全面接管，废弃自定义 SecurityContext，改用 SecurityContextHolder + LoginUser

> 📌 **文档状态（2026-06-24 核对）**：后续 `hotfix/hotfix01-auth循环依赖重构.md` 改了 UserDetailsServiceImpl（直连 UserMapper 断环）；白名单路径已演进至 `/v1` 前缀；LoginUser 字段名为 `realName`（非 userName）。以代码为准。

---

## 1. 背景与范围

### 1.1 现状（手写认证，未用框架）

```
JwtUtil（jjwt）           — 签发/解析 token
SecurityContext           — 自定义 InheritableThreadLocal（userId/userName/tenantId）
AuthFilter                — extends OncePerRequestFilter，白名单+解析token+权限检查
BCrypt（hutool）          — 密码加密
权限检查                   — AuthFilter.checkPermission 手写 URI→permission 比对
```

### 1.2 为什么要引入 Spring Security

```
1. 北极星需要 SSO + OAuth2 第三方登录（微信/钉钉/GitHub）→ Spring Security OAuth2 开箱即用，手写成本高
2. 方法级权限 @PreAuthorize、会话管理、CSRF、密码策略等开箱能力
3. 标准化 → 未来接网关（Phase 5）统一鉴权更顺
```

### 1.3 迁移范围：完全替换（用户选定）

```
Spring Security 接管：
  ✅ SecurityFilterChain（替换 AuthFilter 的白名单+拦截）
  ✅ JwtAuthenticationFilter（解析 token → LoginUser → SecurityContextHolder）
  ✅ UserDetailsService + LoginUser(UserDetails)（替换手写用户加载）
  ✅ BCryptPasswordEncoder（替换 hutool BCrypt）
  ✅ AuthenticationManager（登录认证）
  ✅ @EnableMethodSecurity + @PreAuthorize（替换手写 checkPermission，方法级权限）

废弃：
  ❌ AuthFilter（功能由 SecurityFilterChain + JwtFilter 替代）
  ❌ SecurityContext（功能由 SecurityUtils + SecurityContextHolder 替代）
  ❌ hutool BCrypt（用 BCryptPasswordEncoder）

新增：
  ✨ SecurityUtils — 封装 SecurityContextHolder 访问，提供 getUserId/getUserName/getTenantId
     → 同 SecurityContext 的方法签名 → 7 处引用只改 import，调用不变
```

### 1.4 SecurityContext 被全项目引用（9 处，迁移关键约束）

Grep `SecurityContext.` 共 9 个文件：

| 文件 | 模块 | 迁移动作 |
|------|------|---------|
| `AuthFilter.java` | auth | ❌ 废弃（SecurityFilterChain 替代） |
| `SecurityContext.java` | security | ❌ 废弃（SecurityUtils 替代） |
| `JwtUtil.java` | security | 改：setContextFromToken 不再设 SecurityContext |
| `UserController.java` | auth | 改 import → SecurityUtils |
| `AutoFillMetaObjectHandler.java` | mybatis | 改 import → SecurityUtils |
| `TenantLineHandlerImpl.java` | mybatis | 改 import → SecurityUtils |
| `AuditLogAspect.java` | log | 改 import → SecurityUtils |
| `RedisUtil.java` | cache | 改 import → SecurityUtils |
| `FeignContextInterceptor.java` | feign | 改 import → SecurityUtils + 接收端重建上下文 |

> ⚠️ 关键设计：SecurityUtils 提供与 SecurityContext 完全相同的静态方法签名（getUserId/getUserName/getTenantId），内部从 SecurityContextHolder 取 LoginUser。→ 7 处引用只需改 import 类名，方法调用代码不变 → 改动可控。

---

## 2. 迁移设计

### 2.1 整体架构

```
请求进入
  → SecurityFilterChain（Spring Security）
      ├─ JwtAuthenticationFilter（自定义，加在 UsernamePasswordAuthenticationFilter 前）
      │    ├─ 解析 Authorization Header → JwtUtil.parseToken
      │    ├─ 构造 LoginUser(userId/userName/tenantId + authorities)
      │    └─ SecurityContextHolder.setContext(authentication)
      └─ authorizeExchange
           ├─ permitAll：/auth/login, /auth/register, /internal/**, /doc.html, /swagger-ui...
           └─ authenticated：其余需登录

登录 POST /auth/login
  → AuthenticationManager.authenticate(usernamePasswordToken)
      ├─ UserDetailsService.loadUserByUsername(username)
      │    ├─ 查 sys_user（含 tenantId）
      │    └─ 查用户 permissions → LoginUser.authorities
      └─ BCryptPasswordEncoder.matches（替换手写 BCrypt.checkpw）
  → 认证成功 → JwtUtil.generateToken → 返回 token

业务代码取上下文
  → SecurityUtils.getUserId() → 内部 SecurityContextHolder → LoginUser.getUserId()
  → SecurityUtils.getTenantId() → LoginUser.getTenantId()
  → 被 AutoFill/TenantInterceptor/AuditLog/Redis/Feign 复用
```

### 2.2 核心组件一览

| 组件 | 位置 | 职责 |
|------|------|------|
| `LoginUser` | kunlun-common-security | implements UserDetails，含 userId/userName/tenantId + authorities |
| `SecurityUtils` | kunlun-common-security | 静态工具，从 SecurityContextHolder 取 LoginUser（替换 SecurityContext） |
| `JwtAuthenticationFilter` | kunlun-common-security | OncePerRequestFilter，解析 token 设 SecurityContextHolder |
| `SecurityConfig` | kunlun-auth | SecurityFilterChain + BCryptPasswordEncoder + AuthenticationManager |
| `UserDetailsServiceImpl` | kunlun-auth | loadUserByUsername → 查 user + permissions → LoginUser |
| `JwtUtil`（改） | kunlun-common-security | generateToken/parseToken 保留，setContextFromToken 改为供 filter 用 |
| `AuthErrorCode`（改） | kunlun-auth | 补 401/403 相关错误码 |

---

## 3. 完整代码

### ============ kunlun-common-security 改造 ============

### 3.1 pom.xml — 加 spring-security 依赖

> 在 security 模块 dependencies 加

```xml
        <!-- Spring Security — 认证/授权框架（替换手写 AuthFilter）-->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-security</artifactId>
        </dependency>
```

### 3.2 LoginUser.java — 新增（UserDetails 实现）

```java
package com.kunlun.common.security.context;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

/**
 * 登录用户 — Spring Security 的 UserDetails 实现
 *
 * 替换原自定义 SecurityContext 的角色：
 *   原 SecurityContext 存 userId/userName/tenantId（ThreadLocal）
 *   → 现存入 SecurityContextHolder.authentication.principal = LoginUser
 *   → SecurityUtils 从 SecurityContextHolder 取 LoginUser
 *
 * ⚠️ authorities = 用户权限标识列表（sys:user:add 等）
 *   → @PreAuthorize("hasAuthority('sys:user:add')") 用
 */
@Data
public class LoginUser implements UserDetails {

    private Long userId;
    private String userName;
    private Long tenantId;
    private String username;        // 登录账号（UserDetails 标准字段）

    @JsonIgnore
    private String password;        // 数据库密文（登录校验用，不序列化）

    private List<String> permissions;   // 原始权限标识（如 sys:user:add）
    private Integer status;             // 账号状态：0正常 1禁用

    @JsonIgnore
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        // permissions → SimpleGrantedAuthority
        if (permissions == null) {
            return List.of();
        }
        return permissions.stream()
                .map(SimpleGrantedAuthority::new)
                .toList();
    }

    @JsonIgnore
    @Override
    public String getPassword() { return password; }

    @Override
    public String getUsername() { return username; }

    @JsonIgnore
    @Override
    public boolean isAccountNonExpired() { return true; }

    @JsonIgnore
    @Override
    public boolean isAccountNonLocked() { return true; }

    @JsonIgnore
    @Override
    public boolean isCredentialsNonExpired() { return true; }

    @JsonIgnore
    @Override
    public boolean isEnabled() { return status == null || status == 0; }
}
```

### 3.3 SecurityUtils.java — 新增（替换 SecurityContext）

```java
package com.kunlun.common.security.context;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 安全工具 — 从 SecurityContextHolder 取当前登录用户（替换原自定义 SecurityContext）
 *
 * ⚠️ 方法签名与原 SecurityContext 完全一致（getUserId/getUserName/getTenantId）
 *   → 全项目引用点只需改 import（SecurityContext → SecurityUtils），调用不变
 *
 * ⚠️ 无登录场景（系统初始化/Feign 内部调用未带 token）→ getLoginUser 返回 null → 各 get 返回 null
 *   → 和原 SecurityContext 行为一致（无上下文返回 null）
 */
public class SecurityUtils {

    /** 取当前 LoginUser（无登录返回 null） */
    public static LoginUser getLoginUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return null;
        }
        Object principal = auth.getPrincipal();
        return principal instanceof LoginUser ? (LoginUser) principal : null;
    }

    public static Long getUserId() {
        LoginUser u = getLoginUser();
        return u == null ? null : u.getUserId();
    }

    public static String getUserName() {
        LoginUser u = getLoginUser();
        return u == null ? null : u.getUserName();
    }

    public static Long getTenantId() {
        LoginUser u = getLoginUser();
        return u == null ? null : u.getTenantId();
    }
}
```

### 3.4 JwtUtil.java — 改 setContextFromToken

> generateToken/parseToken 不变。setContextFromToken 改为返回 LoginUser（供 JwtAuthenticationFilter 用，不再设自定义 SecurityContext）

```java
    /**
     * 从 Token 解析出 LoginUser（供 JwtAuthenticationFilter 构造认证信息）
     *
     * ⚠️ 改造点：原方法设自定义 SecurityContext → 现改为返回 LoginUser
     *   → 由 JwtAuthenticationFilter 设入 SecurityContextHolder
     *
     * ⚠️ authorities(permissions) 不从 token 取 → token 只存 userId/userName/tenantId
     *   → permissions 由 filter 调 UserDetailsService 加载（或登录时已加载，filter 时重查）
     */
    public LoginUser parseToLoginUser(String token) {
        Claims claims = parseToken(token);
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(claims.get(SecurityConstant.CLAIM_USER_ID, Long.class));
        loginUser.setUserName(claims.get(SecurityConstant.CLAIM_USER_NAME, String.class));
        loginUser.setTenantId(claims.get(SecurityConstant.CLAIM_TENANT_ID, Long.class));
        loginUser.setUsername(claims.getSubject());
        return loginUser;
    }
```

> 删除原 `setContextFromToken`（设 SecurityContext 的逻辑）。generateToken 签名不变（仍 userId/userName/tenantId）。

### 3.5 JwtAuthenticationFilter.java — 新增

```java
package com.kunlun.common.security.filter;

import com.kunlun.common.security.constant.SecurityConstant;
import com.kunlun.common.security.context.LoginUser;
import com.kunlun.common.security.util.JwtUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * JWT 认证过滤器 — 解析 token → LoginUser → SecurityContextHolder
 *
 * ⚠️ 替换原 AuthFilter 的 token 解析部分
 * ⚠️ 白名单/权限检查由 SecurityFilterChain 接管（本 filter 只管"解析+设上下文"）
 * ⚠️ permissions(authorities) 加载：本 filter 暂只从 token 取 userId/userName/tenantId
 *   → authorities 为空 → 方法级 @PreAuthorize 需要时再加载（见 3.7）
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String authHeader = request.getHeader(SecurityConstant.HEADER_AUTHORIZATION);

        if (authHeader != null && authHeader.startsWith(SecurityConstant.TOKEN_PREFIX)) {
            String token = authHeader.substring(SecurityConstant.TOKEN_PREFIX_LENGTH);
            try {
                LoginUser loginUser = jwtUtil.parseToLoginUser(token);

                // 可选：在此加载 permissions（查库/缓存）→ loginUser.setPermissions(...)
                // 本方案暂不在此加载，@PreAuthorize 需要时由 UserDetailsService 在登录时已加载进 token 外
                // 简化：authorities 为空，靠 SecurityFilterChain 的 authenticated 控制访问

                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(loginUser, null, loginUser.getAuthorities());
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (Exception e) {
                log.warn("JWT 解析失败: {}", e.getMessage());
                // 不设上下文 → 后续 SecurityFilterChain 按"未认证"处理 → 401
            }
        }

        filterChain.doFilter(request, response);
    }
}
```

### 3.6 SecurityContext.java — 废弃（删除或标 @Deprecated）

> 迁移完成后删除 `SecurityContext.java`（功能由 SecurityUtils 替代）

### ============ kunlun-auth 改造 ============

### 3.7 auth/pom.xml — 加 spring-security（security 模块已传递，但 auth 直接用 @PreAuthorize 等需显式）

> auth 依赖 kunlun-common-security（已传 spring-security），无需额外加。若要用 @EnableMethodSecurity 注解，security 模块传递即可。

### 3.8 UserDetailsServiceImpl.java — 新增

```java
package com.kunlun.auth.service;

import com.kunlun.auth.mapper.UserMapper;
import com.kunlun.auth.model.entity.Menu;
import com.kunlun.auth.model.entity.Role;
import com.kunlun.auth.model.entity.User;
import com.kunlun.common.security.context.LoginUser;
import com.kunlun.common.core.exception.BizAssert;
import com.kunlun.auth.enums.AuthErrorCode;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.auth.model.criteria.UserCriteria;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Spring Security 用户加载 — 登录认证 + JwtFilter 加载权限时用
 *
 * ⚠️ 登录时 AuthenticationManager 调此 loadUserByUsername → 查 user + permissions → LoginUser
 *   → BCryptPasswordEncoder 校验密码 → 认证成功
 */
@Service
@RequiredArgsConstructor
public class UserDetailsServiceImpl implements UserDetailsService {

    private final UserService userService;
    private final RoleService roleService;
    private final MenuService menuService;
    private final UserMapper userMapper;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        // 查用户（租户内唯一，但登录时无租户上下文 → 暂按 username 查，多租户登录需带租户标识，见 4.3）
        UserCriteria criteria = new UserCriteria();
        criteria.setUsername(username);
        User user = userService.getOne(QueryBuilder.build(criteria));
        BizAssert.notNull(user, AuthErrorCode.USERNAME_OR_PASSWORD_WRONG);

        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(user.getId());
        loginUser.setUserName(user.getRealName());
        loginUser.setTenantId(user.getTenantId());
        loginUser.setUsername(user.getUsername());
        loginUser.setPassword(user.getPassword());     // 密文，供 BCryptPasswordEncoder 校验
        loginUser.setStatus(user.getStatus());

        // 加载权限标识 → authorities
        List<Role> roles = roleService.getUserRoles(user.getId());
        if (!roles.isEmpty()) {
            List<Long> roleIds = roles.stream().map(Role::getId).toList();
            List<String> permissions = menuService.getPermissionCodesByRoleIds(roleIds);
            loginUser.setPermissions(permissions);
        }

        return loginUser;
    }
}
```

### 3.9 SecurityConfig.java — 新增（auth 模块）

```java
package com.kunlun.auth.config;

import com.kunlun.common.security.filter.JwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Spring Security 配置 — 替换原手写 AuthFilter
 *
 * ⚠️ 白名单（permitAll）：/auth/login, /auth/register, /internal/**, swagger
 *   → 原 AuthFilter.WHITE_LIST 迁移到这里
 * ⚠️ 权限：本步先到 authenticated（登录即可），方法级 @PreAuthorize 后续逐步标注
 * ⚠️ 无状态（STATELESS）：JWT 不用 session
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity   // 开启 @PreAuthorize
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();   // 替换 hutool BCrypt
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())                    // JWT 无状态，关 CSRF
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // 白名单（原 AuthFilter.WHITE_LIST）
                .requestMatchers(
                    "/auth/login",
                    "/auth/register",
                    "/internal/**",        // 步骤22 Feign 内部接口
                    "/doc.html",
                    "/swagger-ui/**",
                    "/v3/api-docs/**",
                    "/webjars/**",
                    "/favicon.ico"
                ).permitAll()
                .anyRequest().authenticated()               // 其余需登录
            )
            // JWT 过滤器加在 UsernamePasswordAuthenticationFilter 前
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
```

### 3.10 UserServiceImpl.login — 改用 AuthenticationManager

> login 改造：用 AuthenticationManager 认证（替换手写 BCrypt.checkpw）。防暴力破解 Redis 计数保留。

```java
    // 新增注入
    private final org.springframework.security.authentication.AuthenticationManager authenticationManager;

    @Override
    public LoginVO login(LoginDTO dto) {
        // ===== 1. 防暴力破解：检查锁定（保留原逻辑）=====
        String failKey = AuthConstant.LOGIN_FAIL_KEY_PREFIX + dto.getUsername();
        Object failCountObj = redisUtil.getWithTenant(failKey);
        long failCount = ObjectUtil.isNull(failCountObj) ? 0 : Long.parseLong(failCountObj.toString());
        BizAssert.isTrue(failCount < AuthConstant.LOGIN_FAIL_MAX_COUNT, AuthErrorCode.ACCOUNT_LOCKED);

        // ===== 2. Spring Security 认证（替换手写 BCrypt.checkpw）=====
        try {
            org.springframework.security.authentication.UsernamePasswordAuthenticationToken authToken =
                    new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                            dto.getUsername(), dto.getPassword());
            org.springframework.security.core.Authentication authentication = authenticationManager.authenticate(authToken);

            // 认证成功 → principal 是 LoginUser
            com.kunlun.common.security.context.LoginUser loginUser =
                    (com.kunlun.common.security.context.LoginUser) authentication.getPrincipal();

            // 登录成功 → 清零失败计数
            redisUtil.deleteWithTenant(failKey);

            // ===== 3. 签发 JWT =====
            String token = jwtUtil.generateToken(loginUser.getUserId(), loginUser.getUserName(), loginUser.getTenantId());

            LoginVO vo = UserConverter.INSTANCE.toLoginVO(/* 原 user 字段需从 loginUser 或重查 */ );
            vo.setToken(token);
            return vo;
        } catch (org.springframework.security.core.AuthenticationException e) {
            // 认证失败 → 记录失败
            recordLoginFail(failKey);
            throw new BaseException(AuthErrorCode.USERNAME_OR_PASSWORD_WRONG);
        }
    }
```

> ⚠️ LoginVO 构造需 user 信息 → 认证后从 loginUser 取或重查 user（loginUser 已有 userId/userName/tenantId，LoginVO 需要的字段若 loginUser 够用则直接用，否则 getById 重查）。执行时按 LoginVO 实际字段定。

### 3.11 AuthFilter.java — 废弃（删除）

> 功能完全由 SecurityFilterChain + JwtAuthenticationFilter 替代。删除 AuthFilter.java。
> 原 AuthFilter 的 PERMISSION_SKIP_LIST / checkPermission 逻辑迁移：方法级权限后续用 @PreAuthorize 标注（本步先 authenticated）。

### 3.12 UserController.java — 改 import

> `SecurityContext.getUserId()` → `SecurityUtils.getUserId()`，import 改 `com.kunlun.common.security.context.SecurityUtils`

### ============ 全项目 7 处引用改 SecurityUtils ============

### 3.13 引用点统一改法

> 7 处（除 AuthFilter 废弃、SecurityContext 废弃）统一改动：import `SecurityContext` → `SecurityUtils`，方法调用不变（getUserId/getUserName/getTenantId 签名一致）

| 文件 | 改动 |
|------|------|
| `UserController.java`（auth） | import 改 SecurityUtils |
| `AutoFillMetaObjectHandler.java`（mybatis） | import 改 SecurityUtils |
| `TenantLineHandlerImpl.java`（mybatis） | import 改 SecurityUtils |
| `AuditLogAspect.java`（log） | import 改 SecurityUtils |
| `RedisUtil.java`（cache） | import 改 SecurityUtils |
| `FeignContextInterceptor.java`（feign） | import 改 SecurityUtils |
| `JwtUtil.java`（security） | setContextFromToken 改为 parseToLoginUser（见 3.4） |

### 3.14 Feign 接收端重建上下文（feign 模块增强）

> ⚠️ 当前 FeignContextInterceptor 是"发送端"（塞 header）。完全替换后，接收端（服务B）需从 header 重建 LoginUser → SecurityContextHolder。

> 简化：本步接收端重建暂留（JwtAuthenticationFilter 只解析 Authorization token，不解析 X-User-Id/X-Tenant-Id header）。完整 Feign 上下文穿透（服务B 从 header 重建）作为增强，文档标注——当前 base→auth 的 /internal 调用无登录上下文（auth 内部接口用入参 tenantId），暂不需要 header 重建。

---

## 4. 设计要点与影响

### 4.1 SecurityUtils 为什么和 SecurityContext 同签名

```
完全替换的难点：SecurityContext 被 7 处引用（AutoFill/TenantInterceptor/AuditLog/Redis/Feign/UserController/JwtUtil）
  → 若直接散用 SecurityContextHolder → 7 处都要改成 SecurityContextHolder.getContext().getAuthentication()... → 代码丑且易错

解法：SecurityUtils 封装 SecurityContextHolder 访问，提供和 SecurityContext 一样的方法
  → 7 处只需改 import（SecurityContext → SecurityUtils）
  → 方法调用 getUserId()/getUserName()/getTenantId() 不变
  → 改动 = 7 处 import 替换，机械且可控
```

### 4.2 权限模型迁移（渐进）

```
原 AuthFilter.checkPermission：从 URI 推导 permission（sys:user:add）→ 比对用户 permissions
  → 手写，且 PERMISSION_SKIP_LIST 放行部分路径

迁移后（渐进）：
  本步：SecurityFilterChain.anyRequest().authenticated() → 登录即可访问（不细粒度）
  后续：逐步给 Controller 方法标 @PreAuthorize("hasAuthority('sys:user:add')")
        → 配合 LoginUser.authorities（登录时 UserDetailsService 已加载 permissions）

⚠️ 本步权限"降级"为登录校验（原细粒度暂时不强制）→ 后续 @PreAuthorize 补齐
   → 影响：已登录用户能访问原需特定权限的接口（临时）→ 文档标注，逐步补 @PreAuthorize
```

### 4.3 多租户登录（待解决）

```
现状：sys_user.username 租户内唯一（uk_tenant_xxx(tenant_id, username)）
  → 不同租户可有同名 username
  → 登录时无租户上下文 → loadUserByUsername(username) 可能查到多个 → 需带租户标识

本步简化：暂按 username 查（假设 username 全局唯一，或单租户测试）
  → 完整方案：登录接口带租户标识（tenantCode/domain）→ 查租户 → 带租户查 user
  → 留作增强（与步骤22 租户开通的 domain/tenantCode 联动）
```

### 4.4 步骤22 的 /internal 放行

```
步骤22 用 AuthFilter.WHITE_LIST 放行 /internal
  → 迁移后：SecurityFilterChain.permitAll("/internal/**")
  → 步骤22 的 AuthFilter 改动（加 /internal 白名单）失效（AuthFilter 废弃）
  → SecurityConfig 已含 /internal/** permitAll（见 3.9）→ 步骤22 不受影响
```

### 4.5 影响范围

```
新增（5 个）：LoginUser / SecurityUtils / JwtAuthenticationFilter / SecurityConfig / UserDetailsServiceImpl
废弃（2 个）：AuthFilter / SecurityContext
改造（8 个）：JwtUtil / UserServiceImpl.login / UserController / AutoFillMetaObjectHandler
            / TenantLineHandlerImpl / AuditLogAspect / RedisUtil / FeignContextInterceptor
依赖（1 个）：security 模块 pom 加 spring-boot-starter-security
```

---

## 5. 验证方式

### 5.1 编译验证

```bash
cd D:\my\Kunlun\backend
mvn compile   # 全量编译（涉及多模块）
```

### 5.2 功能验证

```bash
# 启动 kunlun-auth（8081）
# 1. 注册：POST /auth/register → 成功
# 2. 登录：POST /auth/login → 返回 token（走 AuthenticationManager + BCryptPasswordEncoder）
# 3. 带 token 访问需登录接口：GET /user/info → 200（JwtFilter 解析成功）
# 4. 不带 token 访问需登录接口 → 401（Spring Security 未认证）
# 5. 访问白名单：/auth/login、/internal/**、/doc.html → 无需 token
# 6. 验证 AutoFill：带 token 创建数据 → createBy/createByName 正确填充（SecurityUtils 取 LoginUser）
# 7. 验证租户隔离：带 token 查询 → 只返回本租户数据（TenantLineHandlerImpl 用 SecurityUtils.getTenantId）
```

### 5.3 迁移完整性检查

```
- Grep "SecurityContext"（排除 SecurityUtils）→ 应只剩废弃文件或 0 引用
- Grep "cn.hutool.crypto.digest.BCrypt" → 应 0 引用（改用 BCryptPasswordEncoder）
- AuthFilter.java 已删除
```

---

## 6. 风险与后续

```
1. 权限降级（4.2）：本步权限从细粒度降为登录校验 → 后续补 @PreAuthorize（逐步）
2. 多租户登录（4.3）：username 租户内唯一 → 完整登录需带租户标识 → 增强
3. Feign 接收端上下文重建（3.14）：服务B 从 header 重建 LoginUser → 增强
4. 后续北极星：SSO / OAuth2 第三方登录 → Spring Security OAuth2 直接接入（引入的初衷）
```

---

## 7. 执行顺序建议

```
① security 模块：加 spring-security 依赖 + 新建 LoginUser/SecurityUtils/JwtAuthenticationFilter + 改 JwtUtil
② auth 模块：新建 SecurityConfig/UserDetailsServiceImpl + 改 UserServiceImpl.login + 废弃 AuthFilter + 改 UserController
③ 全项目 7 处：import SecurityContext → SecurityUtils
④ 编译 + 功能验证
⑤ 废弃 SecurityContext.java（确认 0 引用后删除）
```
