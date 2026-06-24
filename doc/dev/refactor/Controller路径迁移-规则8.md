# Controller 路径迁移 — 落实规则8（类不抽父路径，方法写全路径）

> 前置条件：规则8 已写入 CLAUDE.md；现有 6 个 Controller 仍用旧式类级 `@RequestMapping("/xxx")`
> 完成标志：`mvn compile` 通过 + `grep @RequestMapping` 在 controller 包下 0 命中 + 所有接口 URL 与迁移前完全一致
> 归属模块：`kunlun-auth`（4 个 Controller）+ `kunlun-base`（2 个 Controller）
> 决策来源：用户要求「禁止类上 `@RequestMapping`，每个方法写全路径，便于定位接口」

> 📌 **文档状态（2026-06-24 核对）**：本文记录"去类级 @RequestMapping + 方法写全路径"为第一阶段；**路径后来又做 v1 版本化（/v1 前缀）+ 复数 + POST 化**（见 `refactor/API路径规范-POST化复数.md`），现行路径以代码为准。

---

## 1. 背景与范围

### 1.1 规则8 回顾

```
Controller 类上禁止 @RequestMapping("/xxx") 抽公共父路径；
每个方法的 @GetMapping/@PostMapping/@PutMapping/@DeleteMapping 直接写完整 URL 路径。
原因：类级父路径把完整 URL 拆成两半，定位接口要心算拼接；
      方法写全路径 → 点开方法一眼看到完整 URL → 定位/联调/排错都快。
```

### 1.2 现状：6 个 Controller 全部用旧式

```
每个 Controller 类上都有 @RequestMapping("/资源名")，方法注解只写后一半（或裸注解）：
  @RequestMapping("/auth")  + @PostMapping("/login")   → 完整 /auth/login 要心算拼
  @RequestMapping("/plan")  + @PostMapping               → 完整 /plan 要心算拼
```

| # | 文件 | 模块 | 类级父路径（待删） |
|---|------|------|---------------------|
| 1 | `AuthController.java` | auth | `/auth` |
| 2 | `UserController.java` | auth | `/user` |
| 3 | `RoleController.java` | auth | `/role` |
| 4 | `MenuController.java` | auth | `/menu` |
| 5 | `TenantController.java` | base | `/tenant` |
| 6 | `PlanController.java` | base | `/plan`（步骤21，未提交） |

### 1.3 迁移原则：只动注解、不改 URL

```
⚠️ 铁律：每个方法迁移后的完整 URL 必须与迁移前完全一致。
  改前 = 类级 @RequestMapping("/xxx") + 方法注解路径  → 拼成完整 URL
  改后 = 方法注解直接写这个完整 URL
  → URL 不变 → 前端调用 / SecurityConfig 白名单 / Feign / 接口契约 全部不受影响
```

---

## 2. 迁移设计

### 2.1 转换规则（机械、可逆）

```
对每个 Controller：
  ① 删除类上的 @RequestMapping("/xxx")
  ② 每个方法映射注解的 path 补成完整路径 = 原父路径 + 原方法路径
       裸注解（@PostMapping / @PutMapping）→ 补成 @PostMapping("/xxx") / @PutMapping("/xxx")
       半路径（@GetMapping("/{id}")）      → 补成 @GetMapping("/xxx/{id}")
  ③ 若 import 了显式 RequestMapping 且不再使用 → 删该 import（仅 AuthController / UserController）
  ④ @RestController / @Tag / @RequiredArgsConstructor 保持不动（@Tag 是 Swagger 分组，非路径）
```

### 2.2 为什么不抽父路径

```
改前 grep 只能看到前缀：
  @RequestMapping("/plan")          ← 只知道前缀，不知道有哪些接口、各自完整 URL 是什么
  @GetMapping("/{id}")              ← 这到底是 /plan/{id} 还是 /tenant/{id}？要回类上看

改后方法自解释：
  @GetMapping("/plan/{id}")         ← 完整 URL 一眼看到，定位接口直接 grep 命中
  @PostMapping("/plan/{id}/modules")
```

---

## 3. 完整改动（逐 Controller：类级删除 + 方法路径改前→改后）

### 3.1 AuthController（auth）

**类级**：删除 `@RequestMapping("/auth")`
**import**：删除 `import org.springframework.web.bind.annotation.RequestMapping;`（改后无引用）

| 方法 | 改前 | 改后 |
|------|------|------|
| register | `@PostMapping("/register")` | `@PostMapping("/auth/register")` |
| login | `@PostMapping("/login")` | `@PostMapping("/auth/login")` |

### 3.2 UserController（auth）

**类级**：删除 `@RequestMapping("/user")`
**import**：删除 `import org.springframework.web.bind.annotation.RequestMapping;`（改后无引用）

| 方法 | 改前 | 改后 |
|------|------|------|
| listUsers | `@GetMapping("/list")` | `@GetMapping("/user/list")` |
| getUserInfo | `@GetMapping("/info")` | `@GetMapping("/user/info")` |

### 3.3 RoleController（auth）

**类级**：删除 `@RequestMapping("/role")`
**import**：通配符 `import org.springframework.web.bind.annotation.*;`，无需改

| 方法 | 改前 | 改后 |
|------|------|------|
| createRole | `@PostMapping` | `@PostMapping("/role")` |
| updateRole | `@PutMapping("/{id}")` | `@PutMapping("/role/{id}")` |
| deleteRole | `@DeleteMapping("/{id}")` | `@DeleteMapping("/role/{id}")` |
| getRole | `@GetMapping("/{id}")` | `@GetMapping("/role/{id}")` |
| listRoles | `@GetMapping("/list")` | `@GetMapping("/role/list")` |
| getRoleMenuIds | `@GetMapping("/{id}/menus")` | `@GetMapping("/role/{id}/menus")` |
| assignMenus | `@PostMapping("/assignMenus")` | `@PostMapping("/role/assignMenus")` |
| assignRoleToUser | `@PostMapping("/assignUser")` | `@PostMapping("/role/assignUser")` |

> ⚠️ `createRole` 用裸 `@PostMapping` → 改后 `/role`；`assignMenus` 是 `/role/assignMenus` → 路径不撞。
> 同理 `updateRole`(PUT /role/{id}) 与 `getRole`(GET /role/{id}) HTTP 方法不同 → 不冲突。

### 3.4 MenuController（auth）

**类级**：删除 `@RequestMapping("/menu")`
**import**：通配符，无需改

| 方法 | 改前 | 改后 |
|------|------|------|
| createMenu | `@PostMapping` | `@PostMapping("/menu")` |
| updateMenu | `@PutMapping("/{id}")` | `@PutMapping("/menu/{id}")` |
| deleteMenu | `@DeleteMapping("/{id}")` | `@DeleteMapping("/menu/{id}")` |
| getMenu | `@GetMapping("/{id}")` | `@GetMapping("/menu/{id}")` |
| listMenus | `@GetMapping("/list")` | `@GetMapping("/menu/list")` |
| getMenuTree | `@GetMapping("/tree")` | `@GetMapping("/menu/tree")` |

### 3.5 TenantController（base）

**类级**：删除 `@RequestMapping("/tenant")`
**import**：通配符，无需改

| 方法 | 改前 | 改后 |
|------|------|------|
| createTenant | `@PostMapping` | `@PostMapping("/tenant")` |
| updateTenant | `@PutMapping` | `@PutMapping("/tenant")` |
| suspendTenant | `@PostMapping("/{id}/suspend")` | `@PostMapping("/tenant/{id}/suspend")` |
| resumeTenant | `@PostMapping("/{id}/resume")` | `@PostMapping("/tenant/{id}/resume")` |
| getTenant | `@GetMapping("/{id}")` | `@GetMapping("/tenant/{id}")` |
| listTenants | `@GetMapping("/list")` | `@GetMapping("/tenant/list")` |

> ⚠️ `createTenant`(POST /tenant) 与 `updateTenant`(PUT /tenant) 同路径不同方法 → 与改前一致，不冲突。

### 3.6 PlanController（base，步骤21 未提交）

**类级**：删除 `@RequestMapping("/plan")`
**import**：通配符，无需改

| 方法 | 改前 | 改后 |
|------|------|------|
| createPlan | `@PostMapping` | `@PostMapping("/plan")` |
| updatePlan | `@PutMapping` | `@PutMapping("/plan")` |
| deletePlan | `@DeleteMapping("/{id}")` | `@DeleteMapping("/plan/{id}")` |
| getPlan | `@GetMapping("/{id}")` | `@GetMapping("/plan/{id}")` |
| listPlans | `@GetMapping("/list")` | `@GetMapping("/plan/list")` |
| assignModules | `@PutMapping("/{id}/modules")` | `@PutMapping("/plan/{id}/modules")` |

---

## 4. 设计要点与影响

### 4.1 URL 不变 → 零外部影响

```
迁移只改注解写法，不改任何完整 URL：
  /auth/register、/auth/login、/user/list、/user/info
  /role、/role/{id}、/role/list、/role/assignMenus、/role/assignUser ...
  /menu、/menu/{id}、/menu/list、/menu/tree
  /tenant、/tenant/{id}、/tenant/list、/tenant/{id}/suspend、/tenant/{id}/resume
  /plan、/plan/{id}、/plan/list、/plan/{id}/modules
全部与迁移前一一对应 → 接口契约不变。
```

### 4.2 受影响的代码：仅 6 个 Controller 文件

```
改动范围严格限定在 6 个 Controller：
  - 删类级 @RequestMapping（6 处）
  - 方法注解 path 补全（共 30 个方法）
  - 删 unused import RequestMapping（仅 AuthController / UserController 2 处）

不涉及：Service / Mapper / DTO / VO / Entity / Converter / SecurityConfig / Feign / 前端
```

### 4.3 SecurityConfig 白名单不受影响（关键确认）

```
kunlun-auth/config/SecurityConfig.java 的 permitAll 白名单含：
  "/auth/login"、" /auth/register"、"/internal/**"、swagger 路径
迁移后 AuthController 的 login/register 完整 URL 仍是 /auth/login、/auth/register
  → 白名单继续生效，登录/注册仍免鉴权放行
  → 无需改 SecurityConfig
```

### 4.4 @Tag / @RestController / @RequiredArgsConstructor 保留

```
@Tag(name=...)        → Swagger 接口分组（按 name 分组，非 URL），保留
@RestController       → 声明 Controller + 返回 JSON，保留
@RequiredArgsConstructor → Lombok 构造注入，保留
只有 @RequestMapping("/xxx") 这一行是"路径前缀" → 删
```

### 4.5 import 清理（2 处）

```
AuthController / UserController 原显式 import 了 RequestMapping：
  import org.springframework.web.bind.annotation.RequestMapping;
删类级 @RequestMapping 后该 import 不再被引用 → 删除（避免 unused import 警告）
另 4 个 Controller 用通配符 import ...annotation.*; → 不涉及
```

---

## 5. 验证方式

### 5.1 编译验证

```bash
cd D:\my\Kunlun\backend
mvn compile -pl kunlun-auth,kunlun-base -am   # 编译 auth + base（及其依赖）
# 或全量：mvn compile
```

### 5.2 规则符合性检查

```bash
# controller 包下不应再有类级 @RequestMapping
grep -rn "@RequestMapping" kunlun-auth/src/main/java/com/kunlun/auth/controller \
                          kunlun-base/src/main/java/com/kunlun/base/controller
# 期望：0 命中

# 无 unused import（AuthController/UserController 不再 import RequestMapping）
grep -n "import.*RequestMapping" \
  kunlun-auth/src/main/java/com/kunlun/auth/controller/AuthController.java \
  kunlun-auth/src/main/java/com/kunlun/auth/controller/UserController.java
# 期望：0 命中
```

### 5.3 URL 等价性抽查

```
启动 kunlun-auth（8081）+ kunlun-base，确认旧 URL 仍可访问：
  POST /auth/register       → 200（白名单放行）
  POST /auth/login          → 200（白名单放行）
  GET  /user/info           → 200（带 token）
  GET  /menu/tree           → 200（带 token）
  POST /tenant              → 200（创建租户）
  GET  /plan/list           → 200（套餐列表）
→ 完整 URL 与迁移前一致即通过
```

### 5.4 Swagger 文档抽查

```
访问 /doc.html → 各接口路径应与迁移前一致（@Tag 分组不变、URL 不变）
→ 证明迁移未破坏接口契约
```

---

## 6. 风险与后续

```
1. URL 误改风险 → 用 3.x 改前→改后表逐条核对，每条都要"父路径+方法路径"拼起来等于改后值
2. unused import 漏删 → 5.2 的 grep 兜底（AuthController/UserController 必删 RequestMapping import）
3. 步骤21 PlanController 尚未提交 → 与本迁移一起改动，仍属未提交状态，不影响已提交代码
4. 后续新建 Controller → 直接按规则8 写（类上无 @RequestMapping，方法写全路径），无需再迁移
```

---

## 7. 执行顺序建议

```
① auth 模块 4 个 Controller：AuthController → UserController → RoleController → MenuController
② base 模块 2 个 Controller：TenantController → PlanController
③ 每个文件：删类级 @RequestMapping → 方法注解补全路径 →（仅 auth 两个）删 unused import
④ mvn compile 验证
⑤ grep 确认 controller 包下 0 个 @RequestMapping
⑥ 启动抽查 URL 等价性
```
