# CLAUDE.md — 昆仑后端项目规范与全局手册

> 本文件是 Claude 在本项目中工作的行为准则和项目规范。
> 每次 Claude 开始工作时必须先读取此文件，遵守所有规则。

---

## ⚠️ 核心工作规则（最高优先级）

### 规则1：先生成文档，禁止直接改代码

```
工作流程：
  用户提出需求 → Claude 生成开发步骤文档 → 用户批准 → Claude 才能改代码

禁止：
  ❌ 直接创建/修改 Java 代码文件
  ❌ 直接创建/修改 pom.xml
  ❌ 直接创建/修改任何项目文件

允许：
  ✅ 生成开发步骤文档（backend/doc/dev/ 目录下）
  ✅ 生成规划文档、分析文档
  ✅ 回答用户问题、解释概念
  ✅ 用户明确说"执行03文档"或"批准执行"后 → 才能改代码
```

### 规则2：渐进式开发，不提前规划未存在的模块

```
禁止：
  ❌ 在 <modules> 中写入尚未创建的目录（Maven会报错）
  ❌ 在 <dependencyManagement> 中写入尚未创建的内部模块
  ❌ 一次性规划所有Phase的所有模块

允许：
  ✅ 建一个模块 → 加一行 <module> → 验证 mvn compile → 再建下一个
  ✅ 第三方版本号可以在 properties 中提前声明（声明≠引入，无害）
  ✅ 文档中可以预告下一步做什么，但不实际创建文件
```

---

## 项目概览

- **项目名**：昆仑（Kunlun）校园 SaaS 平台
- **技术栈**：Java 17 + Spring Boot 3.3.6 + MyBatis-Plus + Maven 多模块
- **架构思想**：底座提供通用能力 → 项目只写业务 → 自动获得 SaaS 特性
- **当前阶段**：Phase 2 已完成，Phase 3 进行中（SaaS核心）
- **当前步骤**：步骤01-22已完成（Phase1共享库 + Phase2认证服务 + Phase3 SaaS核心：base骨架/租户CRUD/MapStruct + 套餐体系 + 租户注册/跨服务初始化管理员）。下一步：步骤23 应用开通

---

## 模块命名规范

### 前缀：统一 kunlun-（共享库 kunlun-common-*，服务 kunlun-*）

```
共享库（不是微服务，是包依赖）：
  kunlun-common-core         → 统一响应/异常/常量
  kunlun-common-security     → JWT/权限/租户上下文
  kunlun-common-mybatis      → MyBatis-Plus配置/tenant_id拦截器
  kunlun-common-cache        → Redis封装/租户隔离key
  kunlun-common-log          → 审计日志AOP
  kunlun-common-swagger      → Knife4j配置
  kunlun-common-feign        → Feign拦截器
  kunlun-common-event        → 事件桥接

服务（可独立运行的 Spring Boot 应用）：
  kunlun-auth        → 认证权限服务
  kunlun-base        → SaaS核心服务
  kunlun-platform    → 平台支撑服务
  kunlun-gateway             → API网关
  kunlun-server              → 本地联调启动器
```

### 包名规范

```
共享库包名：  com.kunlun.common.xxx
  例如：com.kunlun.common.core.response.Result
  例如：com.kunlun.common.core.exception.BizAssert

服务包名：    com.kunlun.xxx
  例如：com.kunlun.auth.controller.AuthController
  例如：com.kunlun.base.service.TenantService

⚠️ 注意：不要写成 com.kunlun.kunlun（重复），正确是 com.kunlun
```

### 服务模块 model 包规范

```
每个服务模块的 model 类按职责分 4 个子包，放在 model/ 下：

com.kunlun.auth.model/
├── entity/     ← 持久化模型（extends BaseEntity, @TableName, ORM注解）
│   └── User
├── dto/        ← 操作入参（创建/修改 → @Valid + @NotBlank 校验）
│   ├── RegisterDTO
│   └── RoleCreateDTO
├── criteria/   ← 查询入参（列表/搜索 → @Query 自动拼条件）
│   └── UserCriteria extends BaseCriteria<User>
└── vo/         ← 输出响应（给前端看，筛选字段）
│   ├── LoginVO
│   └ UserInfoVO

4 包职责对照：
  entity   → "数据和数据库对应"  → 只有 @TableName/@TableId 等 ORM 注解
  dto      → "前端告诉后端做什么" → @Valid + @NotBlank/@Size 校验注解
  criteria → "前端告诉后端查什么" → @Query(type=EQ/LIKE/BETWEEN) 自动拼条件
  vo       → "后端告诉前端结果"  → 无校验注解，可有 @JsonIgnore 筛选字段

⚠️ 不该有第 5 种包：
  param 和 dto 本质相同（都是入参，都用 @Valid）→ 合在 dto 里
  不单独建 param 包 → 多一层名字但机制完全相同 → 过度拆分
  Converter 不进 model → 是服务层设施，放 com.kunlun.xxx.converter（与 controller/service/mapper 平级）
  基类 BaseConverter 在 kunlun-common-mybatis（和 BaseEntity/BaseCriteria 同模块）

⚠️ model 类不能散落在服务包外面：
  禁止 com.kunlun.auth.dto.RegisterDTO（dto 包直接挂在服务包下）
  正确 com.kunlun.auth.model.dto.RegisterDTO（model 包统一管理）

⚠️ 每个 model 类只属于一个子包：
  User 只在 entity/，RegisterDTO 只在 dto/，UserCriteria 只在 criteria/
  禁止同一个类出现在多个子包 → 职责唯一

⚠️ entity 里不放校验注解和查询注解：
  Entity 是纯持久化模型 → 只管"数据是什么"
  校验注解 → 放 dto（操作入参）
  查询注解 → 放 criteria（查询入参）
  Entity 上只有 ORM 注解（@TableName, @TableId, @TableField, @TableLogic）
```

---

## POM 规范

### 父 POM 规则

```
1. packaging=pom（父POM不是程序，是目录声明）
2. 继承 spring-boot-starter-parent（拿到200+版本管理）
3. <modules> 只写当前存在的目录，建一个模块加一行
4. <dependencyManagement> 锁版本，子模块引用时不写version
5. <dependencies> 只放所有子模块都用的（Lombok、Test）
6. 不需要 spring-boot-maven-plugin（父POM不打包成可执行jar）
7. spring-cloud-dependencies 必须加 version + type=pom + scope=import
```

### 子模块 POM 规则

```
1. <parent> 必须指向自己的父POM，不能直接指向 Spring Boot
2. 只写 <artifactId>，groupId和version从爹继承
3. 引用第三方依赖时不写version，从爹的dependencyManagement取
4. Lombok/Test 不需要在子模块写（从爹的通用dependencies自动继承）
5. 共享库模块（kunlun-common-*）不需要 spring-boot-maven-plugin
6. 服务模块（kunlun-auth等）才需要 spring-boot-maven-plugin
```

### 继承链

```
Spring Boot Parent → 父POM(demo) → 子模块
  子模块的 parent 指向自己的父POM
  父POM的 parent 指向 Spring Boot
  不能跳过自己的父POM直接认 Spring Boot 当爹
```

---

## 代码规范

### 规则3：零魔法值 — 所有code和msg必须来自枚举或常量定义

```java
// ❌ 禁止：裸数字、裸字符串（魔法值）
Result.fail(401, "未登录")                           // 裸数字 + 裸字符串
BizAssert.notNull(user, "用户不存在")                 // 裸字符串
BizAssert.notNull(user, ResultCode.NOT_FOUND, "请先登录") // 裸字符串覆盖
Result.success("自定义消息", data)                    // 裸字符串

// ✅ 正确：全部来自枚举定义
Result.fail(ResultCode.UNAUTHORIZED)                  // IErrorCode枚举
Result.fail(AuthErrorCode.USER_NOT_FOUND)             // 业务模块枚举
BizAssert.notNull(user, AuthErrorCode.USER_NOT_FOUND) // 枚举自带code+msg
Result.success(data)                                  // success硬编码200，不需要枚举

// 需要不同消息？→ 加新枚举值，不传裸字符串
// AuthErrorCode.USER_NOT_FOUND_IN_TENANT(1002, "该租户下用户不存在")
```

### SUCCESS 不属于 IErrorCode

```
IErrorCode 是"错误码接口"，SUCCESS(200) 是"成功码" → 语义不同

规则：
  ❌ SUCCESS 不放在 ResultCode 枚举里
  ✅ Result.success() 直接硬编码 200 + "操作成功"
  ✅ ResultCode 只包含错误码（4xx / 5xx / 6xx）
  ✅ 枚举只管错误，成功永远是200不需要枚举管理
```

### 规则4：禁止手写判空逻辑，必须使用 Hutool 或 Objects 工具类

```java
// ❌ 禁止：手写判空（容易漏边界情况，代码不美观）
if (obj != null) { ... }
if (str != null && !str.trim().isEmpty()) { ... }
if (collection != null && !collection.isEmpty()) { ... }
if (map != null && !map.isEmpty()) { ... }
if (a != null && a.equals(b)) { ... }

// ✅ 正确：使用 Hutool 工具类或 Objects
ObjectUtil.isNotEmpty(obj)          // 代替 obj != null
StrUtil.isNotBlank(str)             // 代替 str != null && !str.trim().isEmpty()
CollUtil.isNotEmpty(collection)     // 代替 collection != null && !collection.isEmpty()
MapUtil.isNotEmpty(map)             // 代替 map != null && !map.isEmpty()
Objects.equals(a, b)               // 代替 a != null && a.equals(b)

对照表：
  手写判断                          →  工具类
  obj != null                       →  ObjectUtil.isNotEmpty(obj)
  str != null && !str.trim().isEmpty() → StrUtil.isNotBlank(str)
  collection != null && !collection.isEmpty() → CollUtil.isNotEmpty(collection)
  map != null && !map.isEmpty()     →  MapUtil.isNotEmpty(map)
  a != null && a.equals(b)          →  Objects.equals(a, b)
```

### 断言：使用 BizAssert，只接受 IErrorCode 枚举

```java
// ❌ 禁止：手写判断+抛异常、裸字符串
if (user == null) {
    throw new BaseException(ResultCode.NOT_FOUND, "用户不存在");  // 裸字符串
}
BizAssert.notNull(user, "用户不存在");                            // 裸字符串

// ✅ 正确：BizAssert + IErrorCode枚举
BizAssert.notNull(user, AuthErrorCode.USER_NOT_FOUND);
BizAssert.isTrue(amount > 0, SaasErrorCode.AMOUNT_INVALID);
BizAssert.isFalse(order.isPaid(), AuthErrorCode.ORDER_ALREADY_PAID);
BizAssert.equals(pwd, dbPwd, AuthErrorCode.PASSWORD_WRONG);
```

### 异常：必须继承 BaseException，只接受 IErrorCode

```java
// ❌ 禁止
throw new RuntimeException("出错了");                            // 裸异常+裸字符串
throw new BaseException(ResultCode.NOT_FOUND, "用户不存在");      // 裸字符串

// ✅ 正确
throw new BaseException(ResultCode.NOT_FOUND);                   // IErrorCode枚举
throw new BaseException(AuthErrorCode.USER_NOT_FOUND);           // 业务模块枚举
// 各模块定义自己的异常子类：
// throw new AuthException(AuthErrorCode.USER_NOT_FOUND);
```

### IErrorCode 统一接口体系

```
IErrorCode 接口（统一契约）
  ├── getCode() → int
  └── getMsg()  → String

实现者：
  ├── ResultCode     implements IErrorCode  ← kunlun-common-core（通用错误码，不含SUCCESS）
  ├── AuthErrorCode  implements IErrorCode  ← kunlun-auth（1000-1099段）
  ├── SaasErrorCode  implements IErrorCode  ← kunlun-base（1100-1199段）
  └── PlatformErrorCode implements IErrorCode ← kunlun-platform（1200-1299段）

使用者（全部接受 IErrorCode）：
  ├── BizAssert.notNull(obj, IErrorCode)
  ├── BaseException(IErrorCode)
  ├── Result.fail(IErrorCode)
  └── GlobalExceptionHandler → Result.fail(errorCode)

→ 不管传哪种枚举，只要实现了 IErrorCode，都能用
→ 新模块加新枚举，只要 implements IErrorCode 就接入，不用改其他代码
```

### 规则5：常量跟着模块走，不创建万能 CommonConstant

```
原则：每个常量归自己的职责模块，不存在 CommonConstant 这种"什么都往里塞"的类

  认证常量 → SecurityConstant（kunlun-common-security模块）
    HEADER_AUTHORIZATION = "Authorization"
    HEADER_USER_ID = "X-User-Id"
    TOKEN_PREFIX = "Bearer "

  数据库常量 → MybatisConstant（kunlun-common-mybatis模块）
    HEADER_TENANT_ID = "X-Tenant-Id"
    TENANT_ID_FIELD = "tenant_id"
    DELETE_FLAG_FIELD = "is_deleted"
    SUPER_TENANT_ID = 0L
    DEFAULT_PAGE_SIZE = 10
    DEFAULT_PAGE_NUM = 1

  core 模块 → 不放任何常量类，不放任何枚举，不放任何基类
    只有 Result / IErrorCode / ResultCode / 异常体系
```

### 规则6：查询构建只能经 QueryBuilder 这一个入口，禁止裸构造 QueryWrapper

```
原生 MyBatis-Plus 的查询条件构建（QueryWrapper / LambdaQueryWrapper / UpdateWrapper）
在业务层（Service/Controller）只有一个合法入口：QueryBuilder.build(criteria)
所有条件、排序都通过 Criteria 的 @Query / @QueryOrder 注解声明 → QueryBuilder 统一生成

禁止（裸构造 + 字符串字段名链式，无论拼几个条件）：
  ❌ getOne(new QueryWrapper<Tenant>().eq("tenant_code", dto.getTenantCode()))
  ❌ list(new LambdaQueryWrapper<User>().eq(User::getUsername, name))
  ❌ remove(new QueryWrapper<RoleMenu>().eq("role_id", roleId))

禁止（在 QueryBuilder 返回的 wrapper 上手写条件/排序绕过注解）：
  ❌ QueryWrapper<Menu> w = QueryBuilder.build(criteria);
     w.in("id", menuIds);            // 应在 Criteria 加 @Query(type=IN) 字段
     w.isNotNull("permission");      // 应在 Criteria 加 @Query(type=IS_NOT_NULL) 字段
     w.orderByDesc("create_time");    // 应在 Criteria 类上加 @QueryOrder 注解
     list(w);

禁止（字段投影 .select() — 查询必须返回完整 Entity）：
  ❌ wrapper.select("permission");   // 只查一列 → Entity 其他字段全 null，是"半个 Entity"
  ❌ wrapper.select("id", "name");   // 同理
  原因：Entity 是表的完整映射，查出来就该是整行，不该出现缺字段的半成品对象
        字段筛选是表现层职责 → 由 VO 负责（model/vo 包"后端告诉前端结果，筛选字段"）
        查回完整 Entity → 在 VO 转换时挑字段，不在 SQL 层 .select() 挑
  ✅ List<Menu> menus = list(QueryBuilder.build(criteria));  // 查回完整 Entity
     menus.stream().map(Menu::getPermission).collect(...); // 需要哪个字段直接取

唯一允许（先建 Criteria → 交给 QueryBuilder → 直接用返回的 wrapper 查）：
  ✅ TenantCriteria criteria = new TenantCriteria();
     criteria.setTenantCode(dto.getTenantCode());
     getOne(QueryBuilder.build(criteria));

原则：
  字段名只出现在 Entity 的 @TableName/@TableField 和 Criteria 的 @Query 注解里
  Service/Controller 不出现任何 .eq("字段名",...) / .in("字段名",...) / .orderByXxx("字段名") / .select("字段名") 调用
  需要新查询条件 → 在对应 Criteria 加字段 + @Query 注解，不在调用处硬编码
  QueryBuilder 不支持的场景 → 修改/增强 QueryBuilder，禁止在调用处手写 wrapper 链式绕过
  查询返回必须是完整 Entity → 禁止 .select() 字段投影，字段筛选交给 VO 层

QueryBuilder 当前已支持的能力（别误以为不支持而手写）：
  @Query(type=...)  EQ / NE / LIKE / LIKE_LEFT / LIKE_RIGHT / BETWEEN / IN / GE / LE / GT / LT / IS_NULL / IS_NOT_NULL
  @QueryOrder       类注解，可重复 → ORDER BY（多字段排序写多个 @QueryOrder）
  → IN、IS_NOT_NULL、排序都已有，无需也不能在 wrapper 上手补
```

### 规则7：对象映射必须用 MapStruct，禁止手写逐字段 setter

```
禁止手写 vo.setXxx(e.getXxx()) 逐字段映射 → 用 MapStruct Converter 接口

禁止：
  ❌ TenantVO vo = new TenantVO();
     vo.setId(tenant.getId());
     vo.setTenantName(tenant.getTenantName());
     // ... 一堆 setter
  ❌ 更新场景一堆 if (isNotEmpty(dto.getXxx)) entity.setXxx(...) → 用 toUpdateEntity 一行覆盖

允许：
  ✅ TenantVO vo = TenantConverter.INSTANCE.toVO(tenant);
  ✅ List<TenantVO> vos = TenantConverter.INSTANCE.toVO(tenantList);  // 集合版
  ✅ TenantConverter.INSTANCE.toUpdateEntity(dto, tenant);          // 非空字段覆盖

Converter 接口规范：
  位置 → 各服务包下 converter/（com.kunlun.xxx.converter），与 controller/service/mapper 平级
  基类 → extends BaseConverter<D, E>（kunlun-common-mybatis）
         继承 toEntity/toDto + 集合版 + partialUpdate + clone/cloneList 共 7 个方法
  命名 → XxxConverter（对应 Entity 名）— 不能叫 BaseMapper（与 MyBatis-Plus 撞名）
  调用 → 静态单例 INSTANCE（每个子 Converter 自己声明，基类不写）
  基类只管 DTO↔Entity → VO 转换由子类按场景自由声明（toVO / toTreeVO / toLoginVO ...）
  更新场景 → DTO→Entity 用子类 toUpdateEntity(D, @MappingTarget E) + @BeanMapping(IGNORE)
  字段映射 → 同名直接拷贝，不同名用 @Mapping(source, target) 声明
  辅助逻辑 → @AfterMapping（映射后补字段，如初始化空 list）

职责边界 — Converter 只做纯数据搬运，不做业务逻辑：
  ✅ 同名字段拷贝、@Mapping 字段不同名、@AfterMapping 初始化、partialUpdate 非空覆盖
  ❌ 密码加密（BCrypt）→ Service 调完 Converter 再覆盖 password
  ❌ 默认值（status=0）→ @AfterMapping 或 Service 补
  ❌ 计算字段（ancestors 按 parentId 算）→ Service 算完 set 进去
  ❌ 聚合字段（roles/permissions 子查询）→ Service 查完 set 进 VO
  ❌ 非实体字段（token 来自 JWT）→ Service 生成后 set

基类 BaseConverter<D, E> 约束（MapStruct 机制）：
  只绑 DTO↔Entity，不绑 VO（一个 Entity 多种 VO，绑进基类是伪复用）
  BaseConverter 不加 @Mapper（只是方法声明契约，不生成实现）
  BaseConverter 不写 INSTANCE（泛型接口，无法 getMapper）
  → 子 Converter 各写 INSTANCE + @Mapper，继承的方法由子 Impl 实现

原则：
  Converter 无状态、无依赖 → 用 INSTANCE 静态调用，不注册成 Bean
  某个 Converter 需注入其他 Bean 时 → 改 componentModel = "spring" + @Autowired
  改 Entity/VO/DTO 字段 → Converter 自动跟进（同名无需改，不同名漏改编译期报错，类型安全）
```

### 规则8：Controller 不抽类级父路径，每个方法写全路径（含 /v1 版本前缀）

```
禁止在 Controller 类上加 @RequestMapping("/xxx") 抽取公共父路径；
每个接口方法的映射注解（@GetMapping/@PostMapping/@PutMapping/@DeleteMapping）必须直接写完整 URL 路径。

为什么：
  类级父路径把一个接口的完整 URL 拆成两半（类上一半 + 方法上一半），
  定位接口时要心算拼接，grep @RequestMapping("/plan") 也只能看到前缀、看不到完整接口；
  方法上直接写全路径 → 点开任意方法一眼看到完整 URL → 定位/联调/排错都快。

禁止：
  ❌ @RequestMapping("/plan")              ← 类级父路径（公共前缀）
     public class PlanController {
         @PostMapping                      ← 裸注解，路径靠类前缀拼接
         @GetMapping("/{id}")              ← 只有后一半，完整 URL 要拼 /plan + /{id}
         @GetMapping("/list")
         @PutMapping("/{id}/modules")
     }

允许：
  ✅ public class PlanController {                  ← 类上只有 @RestController/@Tag/@RequiredArgsConstructor，无 @RequestMapping
         @PostMapping("/v1/plan")                   ← 完整 URL（含版本前缀）直接写在方法上
         @GetMapping("/v1/plan/{id}")               ← 一眼看到完整路径
         @GetMapping("/v1/plan/list")
         @PutMapping("/v1/plan/{id}/modules")
     }

版本化（v1 前缀 + 版本子包）：
  Controller 按版本分包子：com.kunlun.{module}.controller.v1（前端 HTTP API）
  每个方法路径加版本前缀：/v1/资源/...（如 /v1/plan、/v1/auth/login）
  扩 v2 时：新建 controller.v2 子包 + 方法路径改 /v2/...（v1 保留、新旧并存，前端按需切版本）
  RPC（Feign 远程调用）接口：放 controller.rpc 子包，路径走 /internal/**，不参与 v1/v2 版本管理
  跨服务 Feign 契约：新建独立模块 kunlun-{提供方}-api（顶层 jar 库，只放契约接口 + DTO，依赖 common-core + spring-web）
    继承式契约（单一事实源）：契约接口 XxxApi 声明 @PostMapping("/internal/...")；
      调用方 FeignClient extends XxxApi + @FeignClient → 继承注解；
      提供方 Controller implements XxxApi + @RestController → 实现注解
    → 路径/入参/返回定义在一处，两侧不漂移；实现方法的 @RequestBody 需保留（参数注解不继承）
    调用方服务引契约 + common-feign（openfeign starter）；提供方服务只引契约（不需 openfeign）
  版本前缀影响 SecurityConfig：permitAll 白名单要同步带前缀（如 /v1/auth/login）
  SecurityConfig/JwtAuthenticationFilter 的 Bean 发现：common-security 的 @Component（JwtUtil/JwtAuthenticationFilter）
    靠该模块 AutoConfiguration.imports 注册（服务包扫描不到 com.kunlun.common.security.*）→ 新加的共享 @Component 必须登记进该清单

原则：
  Controller 类上不写 @RequestMapping，只留 @RestController/@Tag/@RequiredArgsConstructor
  方法映射注解的 path 永远是完整路径（含版本前缀 + 资源名，如 /v1/plan、/v1/auth/login、/v1/tenant/list）
  改某个接口路径 → 只改那个方法的注解，不影响同 Controller 其他接口
  路径前缀一致是巧合不是约束 → 不为"省几个字"牺牲"一眼能定位完整 URL"
  ✅ 历史迁移已完成：6 个 Controller 已从类级 @RequestMapping 迁到方法级全路径，并 v1 化（controller.v1 子包 + /v1 路径）
```

### 各模块单一职责

```
kunlun-common-core          → 只管 Result / IErrorCode / 异常体系（API约定）
kunlun-common-mybatis       → 只管 BaseEntity / BaseService / 租户拦截器 / 数据库常量 / 状态枚举 / BaseCriteria / QueryBuilder / BaseConverter
kunlun-common-security      → 只管 JWT / ThreadLocal / 认证常量
kunlun-common-cache         → 只管 Redis / 缓存常量
kunlun-common-log           → 只管 @AuditLog / AOP
kunlun-common-swagger       → 只管 Knife4j配置
kunlun-common-feign         → 只管 Feign拦截器
kunlun-common-event         → 只管 Spring Event / MQ桥接

核心原则：
  每个模块只负责一件事（单一职责）
  常量跟着职责走，不创建跨职责的常量类
  枚举跟着职责走，状态枚举在mybatis，错误码在core/各模块
  基类跟着职责走，BaseEntity在mybatis，BaseService在mybatis
```

```
200         = 成功                    → 硬编码在Result.success()中，不在枚举里
400-405     = HTTP客户端错误           → ResultCode
500-503     = HTTP服务端错误           → ResultCode（FAIL=500, INTERNAL_ERROR=500）
600-699     = 通用业务错误             → ResultCode
1000-1099   = 认证模块专属             → AuthErrorCode（kunlun-auth 中定义）
1100-1199   = SaaS模块专属             → SaasErrorCode（kunlun-base 中定义）
1200-1299   = 平台模块专属             → PlatformErrorCode（kunlun-platform 中定义）
1300-1399   = 各业务模块专属           → 各模块自定义
```

---

## 文档体系规范

### 开发步骤文档

```
位置：backend/doc/dev/
命名：{步骤编号}-{内容简称}.md
编号顺序 = 搭建顺序 = 阅读顺序
每篇文档读完就能动手做，做完验证再读下一篇

已有文档：
  00-阅读指南.md                    ← 总索引
  01-项目骨架与父POM.md
  02-统一响应封装.md
  03-统一响应码与异常体系.md        ← 初版（已废弃，移至 dev/archive/）
  03-统一响应码与异常体系-修订版.md ← 当前待执行
```

### 生成新文档的规则

```
1. 新文档编号 = 当前最大编号 + 1（不跳号）
2. 文档内容必须包含：
   - 前置条件（依赖哪一步）
   - 本步骤做什么（目录结构变化）
   - 为什么做（设计原因）
   - 每个文件的完整代码
   - 代码逐段解释（面向新手）
   - 验证方式（mvn compile）
   - 下一步预告
3. 更新 00-阅读指南.md 的状态（✅已完成 / 🔵当前 / ⬜下一步）
```

---

## 当前项目状态

### 已完成的模块

```
backend/
├── pom.xml                              ← 父POM（packaging=pom，Spring Boot 3.3.6）
├── kunlun-auth-api/                      ← ✅ 认证服务 Feign 契约（步骤22 新增：TenantInitApi + DTO，base/auth 共用）
├── kunlun-common/                       ← ✅ Phase 1 共享层 8 库全部完成（步骤01-13）
│   ├── pom.xml                          ← 聚合层POM（packaging=pom）
│   ├── kunlun-common-core/              ←   Result/IErrorCode/ResultCode/BizAssert/BaseException/异常体系
│   ├── kunlun-common-security/         ←   JwtUtil/JwtAuthenticationFilter/SecurityUtils/SecurityConstant（步骤22 起 filter 进 AutoConfiguration.imports）
│   ├── kunlun-common-mybatis/          ←   MybatisPlusConfig/TenantLineHandler/BaseEntity/BaseService/MybatisConstant
│   │                                       + BaseCriteria/QueryBuilder（步骤17）/BaseConverter（步骤20）插队
│   ├── kunlun-common-cache/            ←   RedisConfig/RedisUtil/CacheConstant
│   ├── kunlun-common-log/              ←   @AuditLog/AuditLogAspect
│   ├── kunlun-common-swagger/          ←   Knife4jConfig
│   ├── kunlun-common-feign/            ←   FeignContextInterceptor
│   └── kunlun-common-event/            ←   BaseEvent/EventPublisher
├── kunlun-auth/                         ← ✅ Phase 2 认证服务完成（步骤14-18）+ 步骤22 RPC 侧
│   └── 登录/注册/JWT/SecurityConfig/BCrypt + RBAC四表CRUD + 权限拦截 + 防暴力破解 + controller.rpc/TenantInit（初始化管理员）
├── kunlun-base/                         ← ✅ Phase 3 SaaS 核心进行中（步骤19-22）
│   └── Tenant实体 + 租户CRUD + TenantConverter（MapStruct）+ 套餐体系(sys_plan/sys_plan_module)
│       + SecurityConfig + AuthFeignClient + 租户注册 + 套餐绑定/切换
└── kunlun-gateway/                      ← ✅ API 网关（联调前置，Spring Cloud Gateway/WebFlux，端口 8010）
    └── 模块前缀路由 /auth/**→8081、/base/**→8082（StripPrefix 剥前缀，下游收 /v1/** 零改动）+ AuthGlobalFilter 边缘 JWT 鉴权（token 透传 + 注入 X-User-Id/X-User-Name/X-Tenant-Id）+ globalcors 统一 CORS（删下游 CorsConfig）；不依赖任何 kunlun-common-*（Servlet/Reactive 栈隔离，自带 GatewayResponse/GatewayJwtUtil/GatewayConstant）
```

### 当前待执行的步骤

```
步骤23 — 应用开通（应用市场落地）
  所属阶段：Phase 3 SaaS核心
  前置：步骤22 租户注册 + 套餐绑定（已完成）
  目标：新建 sys_tenant_module（租户开通应用记录）；应用市场可开通列表查询；
        开通应用校验①套餐功能矩阵是否包含 ②配额余量 → 写 sys_tenant_module；
        套餐切换降级保护（应用维度）。北极星：应用市场「开通」动作落地
```

---

## 变更记录

| 日期 | 变更内容 |
|------|----------|
| 2026-06-17 | 创建 CLAUDE.md，确立"文档先行、代码后行"工作规则 |
| 2026-06-17 | 完成步骤03初版：ResultCode枚举、BizAssert断言、BaseException、GlobalExceptionHandler |
| 2026-06-17 | 确立模块前缀规范：kunlun-*（共享库），campus-*（服务） |
| 2026-06-17 | 确立包名规范：com.kunlun（不重复） |
| 2026-06-17 | 审查03修订：SUCCESS不属于IErrorCode，ResultCode删掉SUCCESS，success硬编码200 |
| 2026-06-17 | 审查03修订：禁止手写判空逻辑，必须使用 Hutool/Objects 工具类 |
| 2026-06-17 | 审查03修订：零魔法值，BizAssert/BaseException/Result只接受IErrorCode，删掉裸字符串方法 |
| 2026-06-18 | 完成步骤04-13：mybatis/cache/log/swagger/feign/event，Phase 1 共享层 8 库就位 |
| 2026-06-18 | 修正 knife4j：openapi4→openapi3（无 openapi4，按 OpenAPI 规范命名）；配阿里云 Maven 镜像 |
| 2026-06-18 | 服务命名统一 kunlun-*（废弃 campus-*）：kunlun-auth/base/platform/gateway/server |
| 2026-06-22 | 架构修正：Root POM补kunlun-common-core dependencyManagement；ResultCode INTERNAL_ERROR改为501；HEADER_TENANT_ID移到MybatisConstant；sys_tenant提取为IGNORE_TENANT_TABLE常量；SecurityContext改InheritableThreadLocal；core web依赖改optional；8共享模块加AutoConfiguration.imports；doc/ 6文档合并为架构总览.md；step-04旧版标注废弃；doc/加README.md索引 |
| 2026-06-22 | 执行步骤14：建kunlun-auth认证服务（AuthController/UserService/AuthFilter/AuthErrorCode/BCrypt密码加密/JWT签发）；Root POM加kunlun-auth module；启动类用@MapperScan不再需要@ComponentScan（靠AutoConfiguration.imports） |
| 2026-06-22 | 执行步骤15：参数校验框架（core加validation optional + ValidationExceptionHandler + LoginDTO/RegisterDTO加校验注解 + AuthController加@Valid） |
| 2026-06-22 | CLAUDE.md新增规则：服务模块model包规范（model/entity/dto/criteria/vo四包，entity不放校验/查询注解） |
| 2026-06-22 | 生成步骤17文档：QueryBuilder条件查询构建器（@Query注解 + QueryType枚举 + BaseCriteria<T>基类 + QueryBuilder.build(criteria)工具类 → 归kunlun-common-mybatis模块） |
| 2026-06-22 | CLAUDE.md新增规则6：查询构建只能经 QueryBuilder.build() 单一入口；禁止裸构造 QueryWrapper + .eq() 链式，也禁止在返回的 wrapper 上手写 .in()/.orderBy()/.isNotNull()；不支持的场景须增强 QueryBuilder，不在调用处绕过 |
| 2026-06-22 | 规则6补充：禁止 .select() 字段投影，查询必须返回完整 Entity，字段筛选交给 VO 层 |
| 2026-06-22 | 步骤20：引入 MapStruct，新增规则7（对象映射必须用 Converter）；BaseConverter<D,E> 基类归 kunlun-common-mybatis（toEntity/toDto+集合+partialUpdate+clone）；父POM 加 maven-compiler-plugin annotationProcessorPaths（lombok→binding→mapstruct-processor）；4 个子 Converter 替换所有手写 setter 映射；TenantServiceImpl.updateTenant 9个if→toUpdateEntity |
| 2026-06-23 | 校正进度标注：① 编号体系统一以实际 dev 文档为准（14认证/15校验/16RBAC/17QueryBuilder/18防暴力/19base/20MapStruct）；② 阶段重新划分——插入 Phase 4「通用后台」（组织架构树/字典/数据权限），原 Phase 4/5/6 顺延为 Phase 5/6/7，DataScope 并入 Phase 4 步骤27；③ 同步校正 00-阅读指南.md / 架构总览.md / CLAUDE.md 三处滞后的阶段定位与步骤状态（此前均停留在「Phase1完成/准备进Phase2」，实际已推进至步骤20） |
| 2026-06-23 | 将产品形态「应用市场平台」写入架构总览作为北极星：§1 新增「产品形态：应用市场平台」子标题（租户注册→应用市场→开通应用→独立应用运行 流程图 + 关键设计）；§3 业务模块注释改 Phase 7 + 补商城/博客示例；Phase 7 段呼应产品形态并补应用市场前端缺失项 |
| 2026-06-23 | CLAUDE.md新增规则8：Controller 不抽类级父路径，每个方法写全路径（禁止类上 @RequestMapping("/xxx")，方法注解直接写完整 URL，便于一眼定位接口）；历史 6 个 Controller 仍用旧式，待逐步迁移（仅动注解、不改 URL） |
| 2026-06-23 | 执行规则8迁移：6 个 Controller 去类级 @RequestMapping、方法注解写全路径（URL 不变）；并引入 API 版本管理：Controller 移入 controller.v1 子包、方法路径加 /v1 前缀（/v1/auth/login 等），SecurityConfig 白名单同步改 /v1/auth/login、/v1/auth/register；RPC 接口预留 controller.rpc 子包（步骤22），不参与 v1 版本 |
| 2026-06-23 | 完成步骤21：租户套餐体系（sys_plan + sys_plan_module 功能矩阵 + Plan/PlanModule CRUD + 套餐分配模块）；SaasErrorCode 套餐段 1110-1119；00-阅读指南 步骤21 标记 ✅ |
| 2026-06-23 | 完成步骤22：租户注册 + 套餐绑定。新建 kunlun-auth-api 共享 Feign 契约模块（TenantInitApi + TenantInitDTO，继承式契约：base AuthFeignClient extends / auth TenantInitController implements）；base 落地 SecurityConfig（修复迁移后被锁 + 套餐接口取当前租户）+ AuthFeignClient + 租户自助注册（POST /v1/tenant/register，建租户无套餐→Feign 调 auth 建管理员/ADMIN角色/复制菜单模板）+ 套餐绑定/切换（/v1/plan/subscribe、/v1/plan/change，登录后取 SecurityUtils.getTenantId）；auth 侧 TenantInitServiceImpl 复制菜单模板（局部 ancestorsMap 维护树形 ancestors）；common-security AutoConfiguration.imports 补注册 JwtAuthenticationFilter（迁移时漏，auth/base 都依赖）；base application.yml 加 jwt.secret（须与 auth 一致）+ feign url；步骤22 拆出步骤23 应用开通、24 配额，原 23-27 顺延为 25-28；CLAUDE.md 规则8 补「跨服务 Feign 契约模块 + 继承式契约 + 共享 @Component 进 AutoConfiguration.imports」约定 |
| 2026-06-23 | 文档校对：步骤22 文档与代码对齐——补 §3.7 jwt 密钥块、新增 §3.7b AutoConfiguration.imports 注册 filter Bean、§3.24 copyTemplateMenus 实例字段改局部 ancestorsMap（线程安全）、§3.9 去多余 import、§3.15 List.of()、§3.22 注释、§4.2/§1.4 配套前提说明、§5 验证清单；00-阅读指南 步骤21/22 标记 ✅ + 23-28 顺延；CLAUDE.md 当前步骤/模块树/变更记录同步 |
| 2026-06-24 | 执行网关模块 kunlun-gateway（联调前置 ✅）：Spring Cloud Gateway（WebFlux，端口 8010）。按「模块前缀」路由 `/auth/**`→8081、`/base/**`→8082 + `StripPrefix=1` 剥前缀（下游收 `/v1/...` 零改动；`/internal/**` 服务间 Feign 不走网关）；`AuthGlobalFilter` 边缘 JWT 鉴权（token 透传 + h.set 注入 X-User-Id/X-User-Name/X-Tenant-Id 防伪造，白名单 /auth/v1/auth/login 等）+ `globalcors` 统一 CORS、删 auth/base 各自 CorsConfig。网关不依赖任何 kunlun-common-*（Servlet/Reactive 栈隔离）→ 自带 GatewayResponse/GatewayJwtUtil/GatewayConstant（header/claim 与下游逐字节对齐，StrUtil 用 core.util）；编译通过；00-阅读指南「联调前置步骤」分区标记 ✅ |
| 2026-06-24 | 前后端对接-网关版（前端走网关 ✅）：前端 `D:\my\Kunlun\frontend` 改为统一经网关 8010——api url 加模块前缀 `/auth/v1/...`（auth.ts 2 处 + system-manage.ts 16 处）；vite proxy 从 `/v1/xxx` 直连 8081/8082 改为 `/auth`、`/base` → 网关 8010；.env.development 加 `VITE_GATEWAY_URL`。网关剥前缀后下游收 `/v1/...` 零改动；详见 `doc/dev/前后端对接-网关版.md` |
| 2026-06-24 | 联调修复①（前后端打通，直连方式）：①认证服务 AuthenticationManager 构造器循环依赖（hotfix01，UserDetailsServiceImpl 改直连 UserMapper 断环；确认 spring.main.lazy-initialization / allow-circular-references 对构造器循环均无效）；②前端 v1 接口对齐（auth.ts + system-manage.ts 路径加 /v1 前缀，字段已对齐 LoginVO/UserInfoVO；vite.config proxy 改 /v1 前缀按服务分流 auth→8081 / tenant·plan→8082 直连；.env.development 加 VITE_API_BASE_URL；与网关 8010 统一入口二选一，联调走直连验证通过） |
| 2026-06-24 | 联调修复②（菜单路由/图标）：①菜单路由生成报错（hotfix02，sys_menu_template.sql 二级 path 去前导 /、component 加前导 / 对齐前端 ComponentLoader 拼接约定；apps 保留 + 前端建 apps/plan、apps/market 占位页）；②菜单图标不显示（hotfix03，icon 由裸 Element Plus 名改 Iconify ri:xxx 格式对齐前端 ArtSvgIcon 渲染，menu-dialog 图标字段文本输入→新建 icon-picker.vue 图标选择器组件经 ArtForm slot 接入）。3 篇 hotfix 文档落 backend/doc/dev/，联调全链路走通 |
| 2026-06-24 | 执行 RBAC 补全（dev/RBAC补全-用户角色分配与权限码.md ✅）：后端 UserController 补 6 接口（详情 GET /v1/users/{id}、更新 /update、删除 /delete、查角色 GET /v1/users/{id}/roles、批量分配角色 POST /v1/users/{id}/assign-roles 全量覆盖、重置密码 /reset-password）+ UserUpdateDTO/AssignRolesDTO/ResetPasswordDTO + UserConverter 加 partialUpdate(UserUpdateDTO,User) + UserService/UserServiceImpl 加 updateUser/assignRoles(先删后建全量覆盖)/resetPassword（注入 UserRoleService）；前端 system-manage.ts 修正 params→data 对齐 @RequestBody（含 fetchAssignMenusToRole 的 menuIds 数组）+ 新建 user-role-dialog.vue 穿梭框 + user/index 操作列改 ArtButtonMore（分配角色/编辑/删除）+ ArtButtonTable 加 auth prop（hasAuth 渲染，向后兼容）+ role/menu 按钮挂权限码；数据 sys_menu_template.sql 补全用户/角色/菜单全部按钮权限项 + 新建 sql/seed-superadmin.sql（自适应补按钮 + 建超管角色 + admin 关联 + 全菜单授权，幂等）。修复「用户管理编辑/删除调坏接口」「缺分配角色入口」「权限码只挂 3 个新增按钮」三缺口 |
| 2026-06-24 | 执行三 realm 权限体系「地基阶段」（设计文档 §0 落地节奏，不占主序列）：补设计文档遗漏的请求级权限加载——token 带 realm/userType/permissions（改 JwtUtil generateToken/parseToLoginUser，修 JwtAuthenticationFilter 重建 LoginUser.permissions 永空致 @PreAuthorize 全空转）；超管通配改 @Component("perm") PermissionChecker（has() 内 PLATFORM+super_admin 通配，化解设计文档 §4 PermissionEvaluator 与 §5 hasAuthority 入口矛盾，登记进 common-security AutoConfiguration.imports）；base SecurityConfig 补 @EnableMethodSecurity；auth/base 11 个 Controller 打 @PreAuthorize("@perm.has('tenant:\|platform:...')")；LoginUser 加 realm/userType、新建 Realm 枚举、SecurityConstant 加 CLAIM_REALM/USER_TYPE/PERMISSIONS、UserDetailsServiceImpl 按 tenantId==0 判 PLATFORM 并设 userType=主角色码、LoginVO 加 realm；菜单模板 permission sys:→tenant: 前缀 + 二级菜单补 list 码 + MenuServiceImpl.getPermissionCodesByRoleIds 去掉 menuType=2 限制（页面级码与按钮码统一加载进 permissions）+ 新建 sql/migration-realm-foundation.sql 同步已有库；前端 7 文件 v-auth/authMark/提示文案 同步 tenant:（动作词前后端一致 add/edit/del/role/perm/delete）。本阶段不动表结构/不拆表/不复制平台域（留后续阶段 A 拆三表迁移/B 平台域 Sys*/C BaseEntity 拆 TenantEntity/D 登录分流 platform/login+tenantCode） |
| 2026-06-25 | 执行 hotfix06（dev/hotfix/hotfix06-登录页拆分-平台与租户.md ✅）：三 realm 验证暴露登录 1003——前端单登录页打租户口 /v1/auth/login 只传 username/password（缺 tenantCode、realm 路由对不上）。前端拆双登录页（纯前端，不动后端契约）：① 现有 /auth/login 改平台管理员页（删 admin/teacher/student 演示账号选择器 + Account/setupAccount 单一职责、预填 admin/123456、改调 fetchPlatformLogin→/v1/auth/platform/login、删注册链接、加"租户入口"互链）；② 新建 /auth/tenant-login 租户登录页（tenantCode+username+password、调 fetchTenantLogin→/v1/auth/login、保留注册+管理员入口互链）；③ 默认入口改租户登录页（routesAlias 加 TenantLogin、staticRoutes 加路由、beforeEach handleLoginStatus 放行+重定向 TenantLogin、userStore.logOut 跳 TenantLogin 并修硬编码 /login 脏判空→RoutesAlias）；④ api/auth.ts fetchLogin→fetchTenantLogin+fetchPlatformLogin、api.d.ts LoginParams→TenantLoginParams+PlatformLoginParams；⑤ register "去登录"改指 TenantLogin；⑥ zh/en i18n 加 tenantTitle/tenantSubTitle/tenantCode 占位/互链文案 + menus.tenantLogin、删废弃 login.roles 块。vue-tsc 类型检查通过（4 个预存报错在 menuTransformer/menu-dialog 与本改动无关） |
| 2026-06-25 | 执行 hotfix07（dev/hotfix/hotfix07-平台端用户管理接口分流.md ✅）：修复平台管理员端用户管理走租户接口 /v1/users/list（查 tenant_user）看不到 admin 的 bug。根因=三 realm A-2 拆表时 UserController 随 User→TenantUser 改名归到租户域 + B §9.2 PlatformUserController 未落地 + 前端 fetchGetUserList 未分流。修复=落地 B §9.2：建 SysUserService/Impl + PlatformUserController(/v1/platform/users 查 sys_user，8 接口 platform:user:* 码) + SysUserCriteria 扩展列表搜索(username LIKE_RIGHT + usernameExact EQ 双字段，照 TenantUserCriteria) + SysUserConverter 改 extends BaseConverter<RegisterDTO,SysUser> + 加 partialUpdate(UserUpdateDTO,SysUser) + UserDetailsServiceImpl.loadProfile 改 setUsernameExact + 前端 system-manage.ts 加 userBase() 按 realm 分流(照 roleBase) + user-role-dialog 改 fetchGetRoleList；不动菜单模板/v-auth(平台超管 @perm 通配放行，与角色管理现状一致，G 阶段再分裂权限码前缀)；不动 UserController(继续查 tenant_user 作租户域，改名留停服窗口)；register 的 tenantId 注入既有问题留后。与用户确认走「两套 Controller」方向(设计文档 §2.4 Controller 分流)，不做同接口多态路由 |
| 2026-06-25 | 生成 hotfix08 开发步骤文档（dev/hotfix/hotfix08-登录模型重构-account全局唯一.md，⬜待批准）：登录模型重构——account(邮箱/手机号) 跨 sys_user+tenant_user 全局唯一登录，去掉 tenantCode，username 降为可重复显示名。决策(与用户确认)：account 全局唯一(一人一账号不跨租户)、都支持(后端 Hutool Validator 判格式查 phone/email)、平台也统一改 account、保留双登录入口。含 DB migration(sys_user/tenant_user 删 username 唯一+加 phone/email 全局唯一) + AccountUniquenessChecker(跨两表查重) + DTO(TenantLoginDTO/PlatformLoginDTO 改 account、RegisterDTO phone/email 至少一个) + Criteria 加 email + UserDetailsServiceImpl.loadPlatform/loadTenant 按 account 查(废弃 tenantCode→tenantId、TenantLookupMapper 标废弃) + register/createUser account 查重+修 register tenantId 注入既有 bug + AuthErrorCode ACCOUNT_REQUIRED/EXISTS(1065-1066) + 前端2登录页改 account 去租户页 tenantCode + api/i18n + seed admin 补 account。回退 D 阶段 tenantCode 分流 + hotfix06 租户页 tenantCode 字段；跨表唯一靠应用层查两表+DB单表UNIQUE兜底 |
| 2026-06-25 | 执行 hotfix08（dev/hotfix/hotfix08-登录模型重构-account全局唯一.md ✅）：account 全局唯一登录模型落地。后端：新建 AccountUniquenessChecker（@Component，跨 sys_user+tenant_user 查 account，Hutool Validator 判 phone/email）+ TenantLoginDTO/PlatformLoginDTO 改 account+password（去 tenantCode/username）+ RegisterDTO phone/email 均改 @Pattern 允空（支持"至少一个"；原 @Email 对空串校验失败，无法表达可选）+ SysUserCriteria/TenantUserCriteria 加 email EQ + AuthErrorCode ACCOUNT_REQUIRED/EXISTS(1065-1066) + UserDetailsServiceImpl loadPlatform/loadTenant 按 account 查（principal 三段→两段 realm::account，废弃 TenantLookupMapper 注入并标 @Deprecated）+ TenantUserServiceImpl.register/SysUserServiceImpl.createUser 改 account 查重 + login/loginPlatform principal 改 realm::account + register setTenantId(SecurityUtils.getTenantId())。DB：新建 migration-hotfix08-account.sql（sys_user/tenant_user 删 uk_username/uk_tenant_username + 加 uk_phone/uk_email 全局唯一 + admin 补 account；用 information_schema 守卫真幂等 + IF 处理空串）+ seed-superadmin.sql 加 ⑤ admin 补 account。前端：login/tenant-login 两页 username→account、租户页删 tenantCode、api/auth.ts params→data 对齐 @RequestBody + 类型 account、api.d.ts TenantLoginParams/PlatformLoginParams 改 account、zh/en i18n 加 placeholder.account 删 tenantCode + tenantSubTitle 去租户编码。修正文档两处：① Validator 实际包 cn.hutool.core.lang（非文档写的 core.util，据 hutool-all-5.8.34 jar + javap 实测 isMobile/isEmail(CharSequence):boolean）② migration SQL 真幂等（MySQL 无 DROP/ADD INDEX IF EXISTS）+ IF 处理空串（COALESCE 不处理空串）。mvn compile BUILD SUCCESS；vue-tsc 无新增报错（仅 menuTransformer/menu-dialog 4 个预存）。留注：register 仅被公开 /v1/auth/register（permitAll 无 SecurityContext）调用且前端注册页 mock 不调→实为死代码，setTenantId 在公开端点为 null（tenant_user.tenant_id NOT NULL 会抛），系 migration §⑤ 起既有缺陷非本次新增回归；user-dialog 已收 phone/email，createUser 现要求至少一个（皆空报 1065），"至少一个"前端校验按文档 §12.6 延后 |
