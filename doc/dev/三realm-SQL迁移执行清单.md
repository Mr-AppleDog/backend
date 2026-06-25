# 三 realm SQL 迁移执行清单（B + G 停服窗口）

> 📌 **文档性质**：操作清单（规则1 允许的文档）。**不是新需求**，是把已写但未应用的 SQL 跑到 DB，让库与代码对应。
>
> **起因**：B 的 SQL（`migration-three-realm-B.sql`+`seed-superadmin.sql`）代码已写但**未应用到 DB**（记忆记录）；G 的 `migration-three-realm-G.sql` 同样未跑。Java 已指向 `tenant_role`/`tenant_user_role`/`tenant_role_menu` + 无 `tenant_id` 的 `sys_role` 等 → **未迁移的库一旦启服务 auth 立即崩**。本清单汇总停服执行步骤。
>
> **关联**：H 端到端验证（`三realm权限体系-H-端到端验证.md`）的硬前置。

---

## 1. 待执行 SQL 清单

| 顺序 | 文件 | 作用 | 状态 |
|------|------|------|------|
| 0 | `sql/migration-three-realm.sql` | **A-2**：`sys_user` 拆 `tenant_user`/`sys_user`(无 tenant_id) + `c_user` 占位 | ✅ 已执行（A-2 回归通过） |
| 1 | `sql/migration-three-realm-B.sql` | **B**：`sys_role`/`sys_user_role`/`sys_role_menu` 分池（RENAME `tenant_*` + 新建 `sys_*` 平台表 + 迁平台数据） | ⬜ 待执行 |
| 2 | `sql/seed-superadmin.sql` | **B**：平台超管角色（`sys_role`）+ admin 关联（`sys_user_role`）+ 全菜单授权（`sys_role_menu`） | ⬜ 待执行（重写版，适配新平台表无 tenant_id） |
| 3 | `sql/migration-three-realm-G.sql` | **G**：菜单模板补"我的租户"(`tenant:tenant:list`)/"套餐查看"(`tenant:plan:list`) + 已注册租户复制 + `tenant_admin` 关联 | ⬜ 待执行 |

> **依赖链**：A-2(已跑) → B(1→2) → G(3)。B 依赖 A-2（`sys_user` 已拆，平台 admin 在新 `sys_user`，`sys_user_role.user_id` 关联不断）；G 依赖 B（`tenant_role_menu` 表已建）。

---

## 2. 停服执行步骤

```
1. 停服务：gateway(8010) / auth(8081) / base(8082) 全停
2. 备份 DB（必做，B 的 RENAME 不可回滚）：
     mysqldump -u<user> -p<pwd> kunlun > kunlun_backup_$(date +%Y%m%d).sql
3. 按 1→2→3 顺序执行：
     mysql -u<user> -p<pwd> kunlun < sql/migration-three-realm-B.sql
     mysql -u<user> -p<pwd> kunlun < sql/seed-superadmin.sql
     mysql -u<user> -p<pwd> kunlun < sql/migration-three-realm-G.sql
4. 跑校验 SQL（§3），确认迁移结果
5. 启服务：base → auth → gateway（或一起启）
6. 冒烟（§4）
```

> ⚠️ **B 的 SQL 不可重跑**（`RENAME TABLE` 后原表不存在，重跑报错）→ 出问题靠 §2 备份回滚。G 的 SQL 幂等（`NOT EXISTS` 跳过），可重跑。

---

## 3. 迁移结果校验 SQL

执行完 1→2→3 后，跑以下校验（预期结果对照）：

### 3.1 B 分池校验

```sql
-- 平台角色表：应有 super_admin（无 tenant_id）
SELECT id, role_name, role_code FROM sys_role;
-- 预期：1 行 super_admin

-- 租户角色表：不应有平台角色（tenant_id IS NULL/0 为空）
SELECT role_code FROM tenant_role WHERE tenant_id IS NULL OR tenant_id = 0;
-- 预期：空

-- 平台 用户-角色：admin 关联 super_admin
SELECT ur.user_id, ur.role_id, r.role_code
  FROM sys_user_role ur JOIN sys_role r ON r.id = ur.role_id
  JOIN sys_user u ON u.id = ur.user_id WHERE u.username = 'admin';
-- 预期：admin → super_admin

-- 平台 角色-菜单：super_admin 关联全部平台菜单模板
SELECT COUNT(*) FROM sys_role_menu WHERE role_id = 1;
-- 预期：= sys_menu(tenant_id=0) 菜单数
```

### 3.2 B 超管 seed 校验

```sql
-- admin 用户在 sys_user（平台表，无 tenant_id）
SELECT id, username, real_name FROM sys_user WHERE username = 'admin';
-- 预期：1 行（若 0 行，说明 A-2 没把 tenant_id=0 的 admin 迁过来，查 A-2）

-- super_admin 角色存在
SELECT role_code, status FROM sys_role WHERE role_code = 'super_admin';
-- 预期：1 行 status=0
```

### 3.3 G 菜单补授校验

```sql
-- 模板有双准入租户码菜单
SELECT menu_code, permission FROM sys_menu
  WHERE tenant_id = 0 AND menu_code IN ('tenant:my', 'tenant:plans') AND is_deleted = 0;
-- 预期：2 行（tenant:my → tenant:tenant:list；tenant:plans → tenant:plan:list）

-- 每个已注册租户都复制了这两条
SELECT tenant_id, menu_code FROM sys_menu
  WHERE menu_code IN ('tenant:my', 'tenant:plans') AND is_deleted = 0
  ORDER BY tenant_id, menu_code;
-- 预期：每租户 2 行（tenant_id=0 模板 + 每个租户 2 行）

-- 每个租户的 tenant_admin 关联了这两条菜单
SELECT r.tenant_id, r.role_code, m.menu_code
  FROM tenant_role_menu rm
  JOIN tenant_role r ON r.id = rm.role_id
  JOIN sys_menu m ON m.id = rm.menu_id
  WHERE r.role_code = 'tenant_admin' AND m.menu_code IN ('tenant:my', 'tenant:plans');
-- 预期：每租户 2 行
```

---

## 4. 启服务冒烟

启 base → auth → gateway，跑两个登录确认链路通：

```bash
# 平台登录（admin，密码以库内 hash 对应的明文为准，联调期间常用 admin/admin）
curl -X POST http://localhost:8010/auth/v1/auth/platform/login \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"<明文密码>"}'
# 预期：200，body { token, userId, userName, tenantId:null, realm:"platform" }

# 租户登录（用已有租户的 tenantCode + 租户管理员）
curl -X POST http://localhost:8010/auth/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"tenantCode":"<租户编码>","username":"<租户管理员>","password":"<明文密码>"}'
# 预期：200，body { ..., tenantId:<N>, realm:"tenant" }
```

> 两个登录都 200 + realm 正确 → SQL 迁移成功、登录分流（D）通。若 auth 启动报错（查 `tenant_role` 不存在等）→ B 的 SQL 没跑或跑错库。
> realm 字段应为**小写** `platform`/`tenant`（G 的 `Realm @JsonValue` 统一）。

冒烟通过后，进入 **H 端到端验证**（`三realm权限体系-H-端到端验证.md`）做全链路准入回归。

---

## 5. 回滚

若迁移后服务崩或校验不过：

```bash
# 停服务 → 恢复备份 → 启服务（恢复到 A-2 后、B/G 前状态）
mysql -u<user> -p<pwd> kunlun < kunlun_backup_<date>.sql
```

> B 的 `RENAME TABLE` 不可逆（不能把 `tenant_role` RENAME 回 `sys_role` 再跑），只能靠备份恢复。**务必先备份**（§2 步骤 2）。

---

## 6. 常见问题

1. **auth 启动报 `tenant_role` 表不存在** → B 的 `migration-three-realm-B.sql` 没跑，或跑错库。确认 `USE kunlun;` + 顺序 1 在前。
2. **admin 登录 401（用户不存在）** → `sys_user` 没有 admin（A-2 没把 `tenant_id=0` 的 admin 迁过来）→ 查 A-2 的 `migration-three-realm.sql` 是否执行，或 `SELECT username, tenant_id FROM tenant_user WHERE username='admin'`（若 admin 还在 tenant_user 且 tenant_id=0，A-2 迁移漏了）。
3. **admin 登录 200 但 permissions 空** → `seed-superadmin.sql` 没跑（`sys_role`/`sys_user_role`/`sys_role_menu` 无超管关联）→ 跑步骤 2。
4. **租户用户访问 `/v1/tenants/list` 403** → G 的菜单补授没跑（`tenant_admin` 无 `tenant:tenant:list` 码）→ 跑步骤 3 + 校验 §3.3。
5. **realm 字段大写 `PLATFORM`** → `Realm @JsonValue` 没生效（编译没过或缓存）→ 确认 G 代码已编译进 jar + 重启服务。
