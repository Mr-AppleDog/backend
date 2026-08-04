# SpEL 表达式

> 学习笔记。回答一个问题：为什么 `@PreAuthorize("@perm.has('tenant:menu:delete')")` 里能写这种"像代码"的字符串、Spring 又是怎么在运行时把它算出 true/false 的。答案就是 **SpEL**。

---

## 1. 一句话定义

**SpEL = Spring Expression Language**，Spring 框架自带的**表达式语言**。

它能在一串字符串里写"访问属性、调方法、引用 Bean、做运算、走条件"，Spring 在**运行时**把这串字符串当表达式**求值**出一个结果。

```
"@perm.has('tenant:menu:delete')"   ← 一串字符串（写在注解里）
        ↓ Spring 运行时求值
        true / false                  ← 算出一个值
```

## 2. 为什么需要它——注解只能放常量，SpEL 让注解"活"起来

Java 注解的参数**只能是编译期常量**（字符串字面量、基本类型、枚举、Class）。你**没法**在注解里写 `if`、调方法、访问 Spring 容器里的 Bean——注解在编译期就定死了。

但很多场景需要在注解里表达"运行时才知道的逻辑"：

| 场景 | 注解 | 运行时才知道什么 |
|---|---|---|
| 方法权限 | `@PreAuthorize` | "当前用户"有没有权限——要等请求来了才知道 |
| 缓存 key | `@Cacheable(key=...)` | key 取决于"方法参数"——调用时才知道 |
| 注入值 | `@Value` | 值要从配置或其他 Bean 算出来——启动时才知道 |
| 条件装配 | `@Conditional` | 满不满足条件要看环境——启动时才知道 |

SpEL 就是填这个空的：**注解里写一串 SpEL 字符串，Spring 在运行时把字符串当表达式求值**，于是注解就能用上运行时的对象和值了。

> 没有 SpEL，`@PreAuthorize` 这种注解根本无法表达"看当前用户权限"——注解写不了代码，只能靠 SpEL 这层"字符串 → 运行时求值"的桥梁。

## 3. 核心三件套

| 组件 | 作用 |
|---|---|
| `ExpressionParser` | 把表达式**字符串**解析成 `Expression` 对象（语法树） |
| `EvaluationContext` | 求**值上下文**：里面放着根对象、变量、以及 Bean 解析器。求值时"从哪取对象"就靠它 |
| `BeanResolver` | 上下文里的一个零件，专门把 `@beanName` 解析成 Spring 容器里的 Bean 实例 |

最小用法（脱离任何注解，纯 API）：

```java
ExpressionParser parser = new SpelExpressionParser();

// 1. 最简单：字面量 + 方法调用
Expression exp = parser.parseExpression("'hello'.concat(' world').toUpperCase()");
String val = exp.getValue(String.class);   // "HELLO WORLD"

// 2. 配上下文：让它能取对象、能 @bean
StandardEvaluationContext context = new StandardEvaluationContext(someRootObject);
context.setVariable("name", "张三");
parser.parseExpression("#name.length()").getValue(context, Integer.class);   // 2

// 3. 配 BeanResolver：让 @perm 能解析
context.setBeanResolver(new BeanFactoryResolver(applicationContext));
Boolean ok = parser.parseExpression("@perm.has('tenant:menu:delete')")
                    .getValue(context, Boolean.class);
```

第 3 段就是 `@PreAuthorize` 在做的事——只不过 Spring Security 帮你把 parser、context、BeanResolver 都配好了，你只在注解里写表达式字符串。

## 4. 语法速查

| 类别 | 写法 | 例子 |
|---|---|---|
| 字符串 | 单引号 `'...'`（**不是双引号**） | `'tenant:menu:delete'` |
| 数字 / 布尔 / null | 字面量 | `123` `true` `null` |
| 属性访问 | `.` | `user.name` |
| 方法调用 | `.` + `()` | `list.size()` |
| **Bean 引用** | **`@beanName`** | `@perm` |
| 类型引用 | `T(全限定名)` | `T(java.lang.Math).PI` |
| 变量引用 | `#变量名` | `#userId` `#result` `#root` |
| 算术 | `+ - * / %` | `#price * #qty` |
| 比较 / 逻辑 | `== != > <` `and or not` `&& || !` | `#age > 18 and #vip` |
| 三元条件 | `a ? b : c` | `#n > 0 ? #n : 0` |
| Elvis（空值兜底） | `a ?: b` | `#name ?: '匿名'`（name 为 null 取匿名） |
| 安全导航 | `a?.b` | `user?.name`（user 为 null 不抛错，返回 null） |
| 正则 | `matches` | `#phone matches '^1\d{10}$'` |
| 集合取元素 | `[下标]` / `['键']` | `list[0]` `map['key']` |
| 集合过滤 | `.?[条件]` | `list.?[# > 10]`（留大于10的） |
| 集合投影 | `.[属性]`... 实际 `.![属性]` | `users.![name]`（取所有 name） |

## 5. Spring 里哪里用到 SpEL

| 注解 | SpEL 用在哪 | 例子 |
|---|---|---|
| `@Value` | `#{ }` 里 | `@Value("#{systemProperties['user.home']}")` |
| `@PreAuthorize` / `@PostAuthorize` | value 直接是 SpEL | `@PreAuthorize("@perm.has('xxx')")` |
| `@PreFilter` / `@PostFilter` | 过滤表达式 | `@PostFilter("hasRole('admin') or filterObject.owner==#auth.name")` |
| `@Cacheable` / `@CacheEvict` | `key` 属性 | `@Cacheable(key = "#id")` |
| `@Conditional` / `@ConditionalOnExpression` | 条件 | `@ConditionalOnExpression("#{${cache.enabled:true}}")` |

> 注意 `#{}` 的差异：`@Value` 里 SpEL 包在 `#{ }` 里；而 `@PreAuthorize` / `@Cacheable` 的属性**直接就是 SpEL**，不包 `#{}`——这是各注解的属性约定。

## 6. 本项目实战：拆 `@PreAuthorize("@perm.has('tenant:menu:delete')")`

```
@perm.has('tenant:menu:delete')
└─┬──┘ └┬┘ └────────┬────────┘
  │     │            │
  │     │            └─ 单引号字符串字面量，作为参数传入
  │     └─ 调该方法
  └─ SpEL「引用 Bean」语法：取容器里名为 "perm" 的 Bean
        ← 对应 PermissionChecker 上的 @Component("perm")
```

运行时求值流程：

1. Spring Security 的 AOP 切面拦截到带 `@PreAuthorize` 的方法，读出表达式字符串。
2. 用 `MethodSecurityExpressionHandler` 解析这串 SpEL：
   - `@perm` → 上下文里的 `BeanResolver`（`BeanFactoryResolver`）→ `applicationContext.getBean("perm")` → 拿到 `PermissionChecker` 实例。
   - `.has('tenant:menu:delete')` → 调它的 `has(String)` 方法（`PermissionChecker.java:43`）。
3. `has()` 内部从 `SecurityContextHolder` 取当前 `LoginUser`（filter 提前放好的），超管通配 / `permissions.contains(...)`，返回 boolean。
4. 切面拿到 boolean：`true` 放行执行方法，`false` 抛 `AccessDeniedException` → 403。

**关键**：`@perm` 这个字符串能变成真的调 Bean，就是靠求值上下文里配的 `BeanResolver`。没有它，`@perm` 只是死字符串。

## 7. 对比：`@perm.has(...)` vs `hasRole('admin')`

`@PreAuthorize` 里除了 `@perm.has(...)`，还能直接写 `hasRole('admin')` / `hasAuthority('xxx')` / `isAuthenticated()` 等——这些**不需要 `@bean`**，因为求值上下文的**根对象**是 Spring Security 提供的 `MethodSecurityExpressionRoot`，它自带这些方法。

```
hasRole('admin')           ← 根对象自带的方法（Spring Security 提供）
@perm.has('tenant:menu:')  ← 自定义 Bean 的方法（项目自己写）
```

本项目用 `@perm.has(...)` 而不是 `hasAuthority(...)`，是因为要塞进"三 realm 通配 + 权限码命中"这套自定义逻辑（若依的 `@ss.hasPermi` 同理）。等价于：在 Spring Security 根对象之外，再挂一个自己的校验 Bean。

## 8. 几个容易卡的点

- **`@` 是引用 Bean，不是注解**：SpEL 里 `@perm` 的 `@` 是"取名为 perm 的 Bean"的语法前缀，和 Java 的 `@Override` 那种注解 `@` 毫无关系。这是最常见的误解。
- **字符串用单引号**：`'tenant:menu:delete'`，不是双引号。SpEL 字符串标准是单引号。
- **`@PreAuthorize` 的 value 直接是 SpEL，不包 `#{}`**：别写成 `@PreAuthorize("#{@perm.has(...)}")`，那是 `@Value` 的写法。
- **方法参数能拿到**：`@PreAuthorize` 里可用 `#参数名` 访问方法实参（如 `@PreAuthorize("@perm.has(#dto.code)")`），靠 Spring Security 注册的方法参数名发现器。
- **求值靠上下文，不是凭空**：`@perm` 能解析、`#参数` 能取，都是因为 Spring Security 给求值器配好了上下文。脱离这个上下文（比如自己 `new SpelExpressionParser()` 不配 BeanResolver），`@perm` 就解析不出来。

## 9. 一句话收束

SpEL = 给注解用的"运行时迷你脚本语言"。它让原本只能放死常量的注解，能在运行时访问 Bean、调方法、做判断——`@PreAuthorize` 之所以能写 `@perm.has(...)`，本质就是 Spring 把这串字符串丢给 SpEL 求值器，求值器靠上下文里的 BeanResolver 把 `@perm` 变成真 Bean、调 `has`、拿回 boolean。

---

## 参考

- [Spring Framework Reference — Core Technologies / SpEL](https://docs.spring.io/spring-framework/reference/core/expressions.html)（官方，语法全表）
- 本项目实例：`kunlun-common/kunlun-common-security/.../access/PermissionChecker.java`（`@Component("perm")` + `has`）、`kunlun-auth/.../config/SecurityConfig.java`（`@EnableMethodSecurity` 开启注解求值）
