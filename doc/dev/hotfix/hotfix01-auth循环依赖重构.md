# hotfix01 — 认证服务 AuthenticationManager 循环依赖重构

> 类型：hotfix（联调启动阻塞修复），非正式开发步骤，不占用步骤编号（步骤23=应用开通不变）

> 📌 **文档状态（2026-06-24 核对）**：✅ 与代码一致，改动已落地（UserDetailsServiceImpl 直连 UserMapper）。

## 1. 前置条件
- 步骤22 已完成（Spring Security 迁移 + 跨服务初始化管理员）
- 启动 kunlun-auth 时报 Bean 循环依赖，启动失败

## 2. 现象
启动 kunlun-auth（8081）报：
```
The dependencies of some of the beans in the application context form a cycle:
   userServiceImpl → authenticationManager(SecurityConfig) → userDetailsServiceImpl → userServiceImpl
```

## 3. 根因
环上**每一跳都是 `@RequiredArgsConstructor` 生成的构造器注入**，Spring 三级缓存解决不了构造器循环依赖：

```
UserServiceImpl.login() 需要 AuthenticationManager 认证
   ↓（构造器注入）
SecurityConfig.authenticationManager(@Bean) 解析时需要 UserDetailsService
   ↓
UserDetailsServiceImpl.loadUserByUsername() 通过 UserService 查用户
   ↓（构造器注入 UserService）
回到 UserServiceImpl  ← 环闭合
```

**两个常见"配置解法"对本例都无效**（已排除）：
| 配置 | 是否有效 | 原因 |
|------|---------|------|
| `spring.main.lazy-initialization=true`（全局懒加载） | ❌ | 构造器注入在实例化时就要拿到对方，懒加载只推迟创建时机，推迟到用时照样卡死 |
| `spring.main.allow-circular-references=true` | ❌ | 三级缓存只对 setter/字段注入生效，构造器注入无解 |

## 4. 解法（方案3：彻底断环）
`UserDetailsServiceImpl` 不再依赖 `UserService`，直接注入 `UserMapper` 查用户。
环断点：`UserDetailsServiceImpl → UserMapper`（终止），不再回到 `UserServiceImpl`。

选这个方案的理由：
- `UserDetailsServiceImpl` 的职责就是"按用户名加载用户"，直连 mapper 天然合理（它本就是数据查询入口，不是业务编排）
- 不引入 `@Lazy` 代理、不破坏构造器注入风格、无运行期魔法
- 符合规则6：`userMapper.selectOne(QueryBuilder.build(criteria))` 仍走 QueryBuilder 单一入口
- 根治，而非"压住"循环

## 5. 改动（仅 1 个文件：`UserDetailsServiceImpl.java`）

3 处改动，其余不变：

1. **import**
   - 删：`import com.kunlun.auth.service.UserService;`
   - 加：`import com.kunlun.auth.mapper.UserMapper;`

2. **字段**
   - 删：`private final UserService userService;`
   - 加：`private final UserMapper userMapper;`
   - `roleService`、`menuService` 保留

3. **查询行**（`loadUserByUsername` 内）
   - 原：`User user = userService.getOne(QueryBuilder.build(criteria));`
   - 改：`User user = userMapper.selectOne(QueryBuilder.build(criteria));`

> 行为说明：`userService.getOne(wrapper)` 与 `userMapper.selectOne(wrapper)` 对"单条结果"行为一致（登录查询受 `uk_tenant_username` 唯一约束保证单条，属正常路径）。多租户登录的多同名用户兜底是步骤22 既有的简化项（代码注释"暂按 username 查"），本次 hotfix 不改变该简化。

## 6. 完整改后代码

```java
package com.kunlun.auth.service;

import com.kunlun.auth.mapper.UserMapper;
import com.kunlun.auth.model.criteria.UserCriteria;
import com.kunlun.auth.model.entity.Role;
import com.kunlun.auth.model.entity.User;
import com.kunlun.common.mybatis.criteria.QueryBuilder;
import com.kunlun.common.security.context.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Spring Security 用户加载 — 登录认证时由 AuthenticationManager 调用
 *
 * ⚠️ loadUserByUsername → 查 user + permissions → LoginUser(UserDetails)
 *   → BCryptPasswordEncoder 校验密码 → 认证成功 → principal=LoginUser
 * ⚠️ 用户不存在 → 抛 UsernameNotFoundException（Spring Security 标准）
 *   → AuthenticationManager 转 BadCredentialsException → login catch AuthenticationException
 *
 * ⚠️ 断环（hotfix01）：原注入 UserService 会与 UserServiceImpl→AuthenticationManager→本类 形成构造器循环依赖。
 *   本类职责就是"按用户名加载用户"，改为直连 UserMapper 查询，不再依赖 UserService，环断。
 *   selectOne(QueryBuilder.build(...)) 仍走规则6 单一入口。
 */
@Service
@RequiredArgsConstructor
public class UserDetailsServiceImpl implements UserDetailsService {

    private final UserMapper userMapper;
    private final RoleService roleService;
    private final MenuService menuService;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        // 查用户（多租户登录简化：暂按 username 查，见方案 4.3）
        UserCriteria criteria = new UserCriteria();
        criteria.setUsername(username);
        User user = userMapper.selectOne(QueryBuilder.build(criteria));
        if (user == null) {
            throw new UsernameNotFoundException("用户不存在: " + username);
        }

        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(user.getId());
        loginUser.setRealName(user.getRealName());
        loginUser.setTenantId(user.getTenantId());
        loginUser.setPassword(user.getPassword());     // 密文，供 BCryptPasswordEncoder 校验
        loginUser.setStatus(user.getStatus());

        // 加载权限标识 → authorities（@PreAuthorize 用）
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

## 7. 验证
重新启动 kunlun-auth（8081）：
- ✅ 无 `form a cycle` 报错
- ✅ 正常启动，日志出现 `Started AuthApplication`
- ✅ 后续 base 启动后，注册租户 → 登录链路正常
