# hotfix06 — 登录页拆分（平台管理员 / 租户）

> 类型：联调修复（前端）· 三 realm 验证暴露
> 所属：三 realm 权限体系 · 端到端验证阶段
> 前置：后端三 realm 地基已落地（`AuthController` 已有 `/v1/auth/login`(租户) + `/v1/auth/platform/login`(平台) 两个接口；`UserDetailsServiceImpl` 按 principal 前缀 `platform::` / `tenant::tenantCode::` 路由）

---

## 0. 问题现象与根因

### 现象
前端走 `http://localhost:3006/auth/v1/auth/login`，POST `{"username":"Admin","password":"123456"}`，返回：
```json
{"code":1003,"msg":"用户名或密码错误","data":null}
```

### 根因
后端 `UserDetailsServiceImpl.loadUserByUsername(principal)` 按 principal 前缀分 realm 路由：
- `platform::{username}` → 查 `sys_user`（平台用户）
- `tenant::{tenantCode}::{username}` → 查 `tenant_user`（租户用户）

`TenantUserServiceImpl.login` / `loginPlatform` 分别拼这两种 principal。**但当前前端只有一个登录页**，统一打租户口 `/v1/auth/login`（`TenantLoginDTO`，需 `tenantCode`），只传 `username/password`：
- realm 路由对不上 → 认证失败 → `doLogin` catch `AuthenticationException` → 统一抛 `USERNAME_OR_PASSWORD_WRONG(1003)`。
- 即便 `admin` 在 `sys_user` 里（密码是 `123456` 的 BCrypt，经注册接口创建后被 A-2 迁表），走错接口也登不上。

### 后端契约（已就绪，本 hotfix 不动后端）
| 接口 | DTO | 入参 | realm |
|---|---|---|---|
| `POST /v1/auth/login` | `TenantLoginDTO` | `tenantCode + username + password` | TENANT |
| `POST /v1/auth/platform/login` | `PlatformLoginDTO` | `username + password` | PLATFORM |

两个接口都返回同一 `LoginVO`（`token/userId/userName/tenantId/realm`），`realm` 由 `buildLoginVO` 统一回填。

---

## 1. 目标与设计决策

### 目标
1. 现有登录页 `views/auth/login/index.vue` → **改为平台管理员登录页**，剔除一切租户/C端兼容代码（演示账号选择器 admin/teacher/student、`Account` 类型、`setupAccount`、`formData.account`），单一职责只做平台登录。
2. 新建 `views/auth/tenant-login/index.vue` → **租户登录页**，表单含 `租户编码 + 账号 + 密码`。
3. 前端默认入口改为租户登录页（SaaS 主入口是租户用户；管理员走单独 URL `/auth/login` 直接访问）。

### 已确认决策（AskUserQuestion）
- **默认跳转**：未登录访问受保护页 / 退出登录 → 跳**租户登录页** `/auth/tenant-login`。
- **管理员页演示账号选择器**：**移除**选择器（teacher/student 属租户/C端角色，违反单一职责），保留 `admin/123456` 预填方便联调。

### 不动
- 后端（接口契约已就绪）。
- `LoginLeftView` / `AuthTopBar` / `style.css` 共享组件（两个登录页复用）。
- 忘记密码页（mock，保持原样）。
- 注册页仅改一行"去登录"链接指向（见 §9）。

---

## 2. 改动清单

| # | 文件 | 改动 |
|---|---|---|
| 1 | `src/api/auth.ts` | `fetchLogin`→`fetchTenantLogin`（加 `tenantCode`）+ 新增 `fetchPlatformLogin` |
| 2 | `src/types/api/api.d.ts` | `LoginParams` 拆为 `TenantLoginParams` + `PlatformLoginParams` |
| 3 | `src/router/routesAlias.ts` | 新增 `TenantLogin = '/auth/tenant-login'` |
| 4 | `src/router/routes/staticRoutes.ts` | 新增 `TenantLogin` 静态路由 |
| 5 | `src/views/auth/login/index.vue` | 重构为平台管理员登录页（去选择器、预填 admin/123456、调平台接口） |
| 6 | `src/views/auth/tenant-login/index.vue` | 新建租户登录页 |
| 7 | `src/store/modules/user.ts` | `logOut` 跳 `TenantLogin` + 修 redirect 判空（用 `RoutesAlias` 取代硬编码 `/login`） |
| 8 | `src/router/guards/beforeEach.ts` | `handleLoginStatus` 放行含 `TenantLogin`、未登录重定向到 `TenantLogin` |
| 9 | `src/views/auth/register/index.vue` | "去登录"链接 `Login`→`TenantLogin`（注册是租户自助注册） |
| 10 | `src/locales/langs/zh.json` + `en.json` | 加租户页/互链文案 key；删已废弃的 `login.roles` 块 |

---

## 3. `src/api/auth.ts`（完整替换）

```ts
import request from '@/utils/http'

/**
 * 租户用户登录（对齐后端 POST /v1/auth/login，TenantLoginDTO）
 * @param params { tenantCode, username, password }
 * @returns { token, userId, userName, tenantId, realm }
 */
export function fetchTenantLogin(params: Api.Auth.TenantLoginParams) {
  return request.post<Api.Auth.LoginResponse>({
    url: '/auth/v1/auth/login',
    params
  })
}

/**
 * 平台管理员登录（对齐后端 POST /v1/auth/platform/login，PlatformLoginDTO）
 * @param params { username, password }
 * @returns { token, userId, userName, tenantId, realm }
 */
export function fetchPlatformLogin(params: Api.Auth.PlatformLoginParams) {
  return request.post<Api.Auth.LoginResponse>({
    url: '/auth/v1/auth/platform/login',
    params
  })
}

/**
 * 获取当前用户信息（对齐后端 GET /v1/users/me）
 * @returns 用户信息 { userId, userName, loginName, tenantId, roles, permissions }
 */
export function fetchGetUserInfo() {
  return request.get<Api.Auth.UserInfo>({
    url: '/auth/v1/users/me'
  })
}
```

> 说明：`request` 对 POST 会把 `params` 自动搬到 `data`（`utils/http/index.ts:174-181`），故 `@RequestBody` 能收到。两个登录函数返回同一 `LoginResponse`（`realm` 字段供 `setRealm` 分流角色接口）。

---

## 4. `src/types/api/api.d.ts`（`Auth` 命名空间段替换）

把原 `LoginParams` 替换为两个入参类型，`LoginResponse` 不变：

```ts
  /** 认证类型 */
  namespace Auth {
    /** 租户登录入参（对齐后端 TenantLoginDTO） */
    interface TenantLoginParams {
      /** 租户编码（定位租户，tenant_user 按 (tenantId, username) 唯一） */
      tenantCode: string
      username: string
      password: string
    }

    /** 平台登录入参（对齐后端 PlatformLoginDTO） */
    interface PlatformLoginParams {
      username: string
      password: string
    }

    /** 登录响应（对齐后端 LoginVO；userId/tenantId 为字符串 — 后端 Long→String 序列化，hotfix05） */
    interface LoginResponse {
      token: string
      userId: string
      userName: string
      tenantId: string
      /**
       * 用户域（platform/tenant/user）
       * 后端 LoginVO.realm 是 Realm 枚举，Jackson 默认序列化为大写 PLATFORM/TENANT/USER；
       * 前端 setRealm 时 toUpperCase() 归一，比对一律用大写（规避 token 小写 vs VO 大写不一致）
       */
      realm: string
    }

    /** 用户信息（对齐后端 UserInfoVO；userId/tenantId 为字符串） */
    interface UserInfo {
      userId: string
      userName: string
      loginName: string
      tenantId: string
      roles: string[]
      permissions: string[]
      email?: string
      avatar?: string
    }
  }
```

---

## 5. `src/router/routesAlias.ts`（加一行）

```ts
export enum RoutesAlias {
  Layout = '/index/index',       // 布局容器
  Login = '/auth/login',         // 管理员（平台）登录页
  TenantLogin = '/auth/tenant-login' // 租户登录页（默认入口）
}
```

---

## 6. `src/router/routes/staticRoutes.ts`（加一段）

在 `Login` 路由后追加：

```ts
  {
    path: '/auth/tenant-login',
    name: 'TenantLogin',
    component: () => import('@views/auth/tenant-login/index.vue'),
    meta: { title: 'menus.tenantLogin.title', isHideTab: true }
  },
```

---

## 7. `src/views/auth/login/index.vue`（完整替换 — 平台管理员登录页）

要点：去 `ElSelect` 账号选择器、去 `accounts`/`setupAccount`/`Account`/`AccountKey`/`formData.account`/`onMounted(setupAccount)`；预填 `admin/123456` 直接写进 `reactive` 初值；调 `fetchPlatformLogin`；底部"租户入口"链接到 `TenantLogin`；去掉"注册"链接（平台管理员不自注册）。

```vue
<!-- 平台管理员登录页（/auth/login） -->
<template>
  <div class="flex w-full h-screen">
    <LoginLeftView />

    <div class="relative flex-1">
      <AuthTopBar />

      <div class="auth-right-wrap">
        <div class="form">
          <h3 class="title">{{ $t('login.title') }}</h3>
          <p class="sub-title">{{ $t('login.subTitle') }}</p>
          <ElForm
            ref="formRef"
            :model="formData"
            :rules="rules"
            :key="formKey"
            @keyup.enter="handleSubmit"
            style="margin-top: 25px"
          >
            <ElFormItem prop="username">
              <ElInput
                class="custom-height"
                :placeholder="$t('login.placeholder.username')"
                v-model.trim="formData.username"
              />
            </ElFormItem>
            <ElFormItem prop="password">
              <ElInput
                class="custom-height"
                :placeholder="$t('login.placeholder.password')"
                v-model.trim="formData.password"
                type="password"
                autocomplete="off"
                show-password
              />
            </ElFormItem>

            <!-- 拖拽验证 -->
            <div class="relative pb-5 mt-6">
              <div
                class="relative z-[2] overflow-hidden select-none rounded-lg border border-transparent tad-300"
                :class="{ '!border-[#FF4E4F]': !isPassing && isClickPass }"
              >
                <ArtDragVerify
                  ref="dragVerify"
                  v-model:value="isPassing"
                  :text="$t('login.sliderText')"
                  textColor="var(--art-gray-700)"
                  :successText="$t('login.sliderSuccessText')"
                  progressBarBg="var(--main-color)"
                  :background="isDark ? '#26272F' : '#F1F1F4'"
                  handlerBg="var(--default-box-color)"
                />
              </div>
              <p
                class="absolute top-0 z-[1] px-px mt-2 text-xs text-[#f56c6c] tad-300"
                :class="{ 'translate-y-10': !isPassing && isClickPass }"
              >
                {{ $t('login.placeholder.slider') }}
              </p>
            </div>

            <div class="flex-cb mt-2 text-sm">
              <ElCheckbox v-model="formData.rememberPassword">{{
                $t('login.rememberPwd')
              }}</ElCheckbox>
              <RouterLink class="text-theme" :to="{ name: 'ForgetPassword' }">{{
                $t('login.forgetPwd')
              }}</RouterLink>
            </div>

            <div style="margin-top: 30px">
              <ElButton
                class="w-full custom-height"
                type="primary"
                @click="handleSubmit"
                :loading="loading"
                v-ripple
              >
                {{ $t('login.btnText') }}
              </ElButton>
            </div>

            <div class="mt-5 text-sm text-gray-600">
              <RouterLink class="text-theme" :to="{ name: 'TenantLogin' }">{{
                $t('login.toTenantLogin')
              }}</RouterLink>
            </div>
          </ElForm>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
  import AppConfig from '@/config'
  import { useUserStore } from '@/store/modules/user'
  import { useI18n } from 'vue-i18n'
  import { HttpError } from '@/utils/http/error'
  import { fetchPlatformLogin } from '@/api/auth'
  import { ElNotification, type FormInstance, type FormRules } from 'element-plus'
  import { useSettingStore } from '@/store/modules/setting'

  defineOptions({ name: 'Login' })

  const settingStore = useSettingStore()
  const { isDark } = storeToRefs(settingStore)
  const { t, locale } = useI18n()
  const formKey = ref(0)

  // 监听语言切换，重置表单
  watch(locale, () => {
    formKey.value++
  })

  const dragVerify = ref()

  const userStore = useUserStore()
  const router = useRouter()
  const route = useRoute()
  const isPassing = ref(false)
  const isClickPass = ref(false)

  const systemName = AppConfig.systemInfo.name
  const formRef = ref<FormInstance>()

  // 预填平台超管联调账号（选择器已剔除，单一职责只做平台登录）
  const formData = reactive({
    username: 'admin',
    password: '123456',
    rememberPassword: true
  })

  const rules = computed<FormRules>(() => ({
    username: [{ required: true, message: t('login.placeholder.username'), trigger: 'blur' }],
    password: [{ required: true, message: t('login.placeholder.password'), trigger: 'blur' }]
  }))

  const loading = ref(false)

  // 登录
  const handleSubmit = async () => {
    if (!formRef.value) return

    try {
      const valid = await formRef.value.validate()
      if (!valid) return

      if (!isPassing.value) {
        isClickPass.value = true
        return
      }

      loading.value = true

      // 平台登录（对齐 PlatformLoginDTO：username + password）
      const { username, password } = formData
      const { token, realm } = await fetchPlatformLogin({ username, password })

      if (!token) {
        throw new Error('Login failed - no token received')
      }

      // 存储 token + 登录状态 + realm（角色接口按 realm 分流）
      userStore.setToken(token)
      userStore.setLoginStatus(true)
      userStore.setRealm(realm)

      showLoginSuccessNotice()

      const redirect = route.query.redirect as string
      router.push(redirect || '/')
    } catch (error) {
      if (error instanceof HttpError) {
        // http 拦截器已统一弹错
      } else {
        console.error('[Login] Unexpected error:', error)
      }
    } finally {
      loading.value = false
      resetDragVerify()
    }
  }

  const resetDragVerify = () => {
    dragVerify.value.reset()
  }

  const showLoginSuccessNotice = () => {
    setTimeout(() => {
      ElNotification({
        title: t('login.success.title'),
        type: 'success',
        duration: 2500,
        zIndex: 10000,
        message: `${t('login.success.message')}, ${systemName}!`
      })
    }, 1000)
  }
</script>

<style scoped>
  @import './style.css';
</style>

<style lang="scss" scoped>
  :deep(.el-select__wrapper) {
    height: 40px !important;
  }
</style>
```

> 注：`:deep(.el-select__wrapper)` 样式选择器已无对应组件，可一并删除（保留无害，本 hotfix 保留以缩小 diff，后续清理可删）。

---

## 8. `src/views/auth/tenant-login/index.vue`（新建 — 租户登录页）

复用 `LoginLeftView` / `AuthTopBar` / `../login/style.css`；表单 `租户编码 + 账号 + 密码`；调 `fetchTenantLogin`；底部保留"注册"链接（租户自助注册）+ "管理员入口"链接到 `Login`。无预填（租户编码/账号因租户而异）。

```vue
<!-- 租户登录页（/auth/tenant-login，默认入口） -->
<template>
  <div class="flex w-full h-screen">
    <LoginLeftView />

    <div class="relative flex-1">
      <AuthTopBar />

      <div class="auth-right-wrap">
        <div class="form">
          <h3 class="title">{{ $t('login.tenantTitle') }}</h3>
          <p class="sub-title">{{ $t('login.tenantSubTitle') }}</p>
          <ElForm
            ref="formRef"
            :model="formData"
            :rules="rules"
            :key="formKey"
            @keyup.enter="handleSubmit"
            style="margin-top: 25px"
          >
            <ElFormItem prop="tenantCode">
              <ElInput
                class="custom-height"
                :placeholder="$t('login.placeholder.tenantCode')"
                v-model.trim="formData.tenantCode"
              />
            </ElFormItem>
            <ElFormItem prop="username">
              <ElInput
                class="custom-height"
                :placeholder="$t('login.placeholder.username')"
                v-model.trim="formData.username"
              />
            </ElFormItem>
            <ElFormItem prop="password">
              <ElInput
                class="custom-height"
                :placeholder="$t('login.placeholder.password')"
                v-model.trim="formData.password"
                type="password"
                autocomplete="off"
                show-password
              />
            </ElFormItem>

            <!-- 拖拽验证 -->
            <div class="relative pb-5 mt-6">
              <div
                class="relative z-[2] overflow-hidden select-none rounded-lg border border-transparent tad-300"
                :class="{ '!border-[#FF4E4F]': !isPassing && isClickPass }"
              >
                <ArtDragVerify
                  ref="dragVerify"
                  v-model:value="isPassing"
                  :text="$t('login.sliderText')"
                  textColor="var(--art-gray-700)"
                  :successText="$t('login.sliderSuccessText')"
                  progressBarBg="var(--main-color)"
                  :background="isDark ? '#26272F' : '#F1F1F4'"
                  handlerBg="var(--default-box-color)"
                />
              </div>
              <p
                class="absolute top-0 z-[1] px-px mt-2 text-xs text-[#f56c6c] tad-300"
                :class="{ 'translate-y-10': !isPassing && isClickPass }"
              >
                {{ $t('login.placeholder.slider') }}
              </p>
            </div>

            <div class="flex-cb mt-2 text-sm">
              <ElCheckbox v-model="formData.rememberPassword">{{
                $t('login.rememberPwd')
              }}</ElCheckbox>
              <RouterLink class="text-theme" :to="{ name: 'ForgetPassword' }">{{
                $t('login.forgetPwd')
              }}</RouterLink>
            </div>

            <div style="margin-top: 30px">
              <ElButton
                class="w-full custom-height"
                type="primary"
                @click="handleSubmit"
                :loading="loading"
                v-ripple
              >
                {{ $t('login.btnText') }}
              </ElButton>
            </div>

            <div class="mt-5 text-sm text-gray-600">
              <span>{{ $t('login.noAccount') }}</span>
              <RouterLink class="text-theme" :to="{ name: 'Register' }">{{
                $t('login.register')
              }}</RouterLink>
            </div>

            <div class="mt-2 text-sm text-gray-600">
              <RouterLink class="text-theme" :to="{ name: 'Login' }">{{
                $t('login.toAdminLogin')
              }}</RouterLink>
            </div>
          </ElForm>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
  import AppConfig from '@/config'
  import { useUserStore } from '@/store/modules/user'
  import { useI18n } from 'vue-i18n'
  import { HttpError } from '@/utils/http/error'
  import { fetchTenantLogin } from '@/api/auth'
  import { ElNotification, type FormInstance, type FormRules } from 'element-plus'
  import { useSettingStore } from '@/store/modules/setting'

  defineOptions({ name: 'TenantLogin' })

  const settingStore = useSettingStore()
  const { isDark } = storeToRefs(settingStore)
  const { t, locale } = useI18n()
  const formKey = ref(0)

  watch(locale, () => {
    formKey.value++
  })

  const dragVerify = ref()

  const userStore = useUserStore()
  const router = useRouter()
  const route = useRoute()
  const isPassing = ref(false)
  const isClickPass = ref(false)

  const systemName = AppConfig.systemInfo.name
  const formRef = ref<FormInstance>()

  const formData = reactive({
    tenantCode: '',
    username: '',
    password: '',
    rememberPassword: true
  })

  const rules = computed<FormRules>(() => ({
    tenantCode: [{ required: true, message: t('login.placeholder.tenantCode'), trigger: 'blur' }],
    username: [{ required: true, message: t('login.placeholder.username'), trigger: 'blur' }],
    password: [{ required: true, message: t('login.placeholder.password'), trigger: 'blur' }]
  }))

  const loading = ref(false)

  const handleSubmit = async () => {
    if (!formRef.value) return

    try {
      const valid = await formRef.value.validate()
      if (!valid) return

      if (!isPassing.value) {
        isClickPass.value = true
        return
      }

      loading.value = true

      // 租户登录（对齐 TenantLoginDTO：tenantCode + username + password）
      const { tenantCode, username, password } = formData
      const { token, realm } = await fetchTenantLogin({ tenantCode, username, password })

      if (!token) {
        throw new Error('Login failed - no token received')
      }

      userStore.setToken(token)
      userStore.setLoginStatus(true)
      userStore.setRealm(realm)

      showLoginSuccessNotice()

      const redirect = route.query.redirect as string
      router.push(redirect || '/')
    } catch (error) {
      if (error instanceof HttpError) {
        // http 拦截器已统一弹错
      } else {
        console.error('[TenantLogin] Unexpected error:', error)
      }
    } finally {
      loading.value = false
      resetDragVerify()
    }
  }

  const resetDragVerify = () => {
    dragVerify.value.reset()
  }

  const showLoginSuccessNotice = () => {
    setTimeout(() => {
      ElNotification({
        title: t('login.success.title'),
        type: 'success',
        duration: 2500,
        zIndex: 10000,
        message: `${t('login.success.message')}, ${systemName}!`
      })
    }, 1000)
  }
</script>

<style scoped>
  @import '../login/style.css';
</style>
```

---

## 9. `src/store/modules/user.ts`（`logOut` 段改两处）

新增 `RoutesAlias` 导入，`logOut` 跳 `TenantLogin`，redirect 判空用 `RoutesAlias` 取代硬编码 `/login`（原 `currentRoute.path !== '/login'` 永远成立，是历史脏数据）。

导入区加：
```ts
import { RoutesAlias } from '@/router/routesAlias'
```

`logOut` 改为：
```ts
    const logOut = () => {
      const currentUserId = info.value.userId
      if (currentUserId) {
        localStorage.setItem(StorageConfig.LAST_USER_ID_KEY, String(currentUserId))
      }

      info.value = {}
      isLogin.value = false
      isLock.value = false
      lockPassword.value = ''
      accessToken.value = ''
      realm.value = ''
      sessionStorage.removeItem('iframeRoutes')
      useMenuStore().setHomePath('')
      resetRouterState(500)

      // 当前已在任一登录页则不带 redirect，避免回环
      const currentRoute = router.currentRoute.value
      const onLoginPage =
        currentRoute.path === RoutesAlias.Login ||
        currentRoute.path === RoutesAlias.TenantLogin
      const redirect = !onLoginPage ? currentRoute.fullPath : undefined
      router.push({
        name: 'TenantLogin',
        query: redirect ? { redirect } : undefined
      })
    }
```

---

## 10. `src/router/guards/beforeEach.ts`（`handleLoginStatus` 段）

放行条件加 `TenantLogin`，未登录重定向到 `TenantLogin`：

```ts
function handleLoginStatus(
  to: RouteLocationNormalized,
  userStore: ReturnType<typeof useUserStore>,
  next: NavigationGuardNext
): boolean {
  // 已登录或访问任一登录页或静态路由，直接放行
  if (
    userStore.isLogin ||
    to.path === RoutesAlias.Login ||
    to.path === RoutesAlias.TenantLogin ||
    isStaticRoute(to.path)
  ) {
    return true
  }

  // 未登录且访问需要权限的页面，跳转到租户登录页（默认入口）并携带 redirect
  userStore.logOut()
  next({
    name: 'TenantLogin',
    query: { redirect: to.fullPath }
  })
  return false
}
```

> `RoutesAlias` 已在本文件导入（`import { RoutesAlias } from '../routesAlias'`），无需新增导入。

---

## 11. `src/views/auth/register/index.vue`（一行）

`toLogin` 跳转目标 `Login` → `TenantLogin`（注册是租户自助注册，回租户登录页）：

```ts
  const toLogin = () => {
    setTimeout(() => {
      router.push({ name: 'TenantLogin' })
    }, REDIRECT_DELAY)
  }
```

> 注册页本身仍是 mock（未接真实 API，租户自助注册实际走 base 服务 `POST /v1/tenant/register`，见步骤22文档），本 hotfix 不动其表单逻辑，仅修正回链。

---

## 12. i18n：`src/locales/langs/zh.json` + `en.json`

`login` 块：删 `roles`（随选择器一起废弃），加租户页标题/副标题、`tenantCode` 占位、两个互链文案。

### zh.json `login` 段（替换 `roles` 块为下列、`placeholder` 加 `tenantCode`）
```json
  "login": {
    "leftView": { ... 保持不变 ... },
    "title": "欢迎回来",
    "subTitle": "输入您的账号和密码登录",
    "placeholder": {
      "tenantCode": "请输入租户编码",
      "username": "请输入账号",
      "password": "请输入密码",
      "slider": "请拖动滑块完成验证"
    },
    "sliderText": "按住滑块拖动",
    "sliderSuccessText": "验证成功",
    "rememberPwd": "记住密码",
    "forgetPwd": "忘记密码",
    "btnText": "登录",
    "noAccount": "还没有账号？",
    "register": "注册",
    "toAdminLogin": "管理员入口",
    "toTenantLogin": "租户入口",
    "tenantTitle": "租户登录",
    "tenantSubTitle": "输入租户编码、账号和密码登录",
    "success": { ... 保持不变 ... }
  }
```

### en.json `login` 段（对应英文）
```json
  "login": {
    "leftView": { ... 保持不变 ... },
    "title": "Welcome back",
    "subTitle": "Please enter your account and password to login",
    "placeholder": {
      "tenantCode": "Please enter tenant code",
      "username": "Please enter your account",
      "password": "Please enter your password",
      "slider": "Please slide to verify"
    },
    "sliderText": "Please slide to verify",
    "sliderSuccessText": "Verification successful",
    "rememberPwd": "Remember password",
    "forgetPwd": "Forgot password",
    "btnText": "Login",
    "noAccount": "No account yet?",
    "register": "Register",
    "toAdminLogin": "Admin Login",
    "toTenantLogin": "Tenant Login",
    "tenantTitle": "Tenant Login",
    "tenantSubTitle": "Enter tenant code, account and password to login",
    "success": { ... 保持不变 ... }
  }
```

> `menus.tenantLogin.title`（静态路由 meta.title）按现有惯例可加可不加——`menus.login.title` 已有"登录"，`menus` 段加 `tenantLogin: { title: "租户登录" / "Tenant Login" }` 更规整。本 hotfix 在 `menus` 段补一条 `tenantLogin`。

---

## 13. 验证

### 前置
1. 后端 auth 服务**已用当前源码重新编译并启动**（确保 `/v1/auth/platform/login` 路由存在、`UserDetailsServiceImpl` principal 分流生效；若跑的是 realm 地基前的旧包，平台接口会 404、租户口缺 tenantCode 校验行为不一致）。
2. `sys_user` 有 `admin`（密码 `123456` 的 BCrypt）→ 执行过 `sql/migration-three-realm.sql`(A-2) + `sql/seed-superadmin.sql`（建超管角色 + 关联）。可用 `SELECT username FROM sys_user;` 核对。
3. 网关 8010 + auth 8081 + base 8082 起着；前端 vite 起（端口 3006）。

### 用例
| # | 操作 | 期望 |
|---|---|---|
| 1 | 浏览器开 `http://localhost:3006/auth/login` | 管理员登录页：无账号选择器，账号/密码预填 `admin`/`123456`，底部有"租户入口"链接 |
| 2 | 拖滑块 → 点登录 | 成功，返回 `realm=PLATFORM`，跳首页；按钮权限按平台超管全显 |
| 3 | 开 `http://localhost:3006/auth/tenant-login` | 租户登录页：3 个输入框（租户编码/账号/密码），底部"注册"+"管理员入口" |
| 4 | 填某租户的 `tenantCode + username + password` → 登录 | 成功，`realm=TENANT`，跳该租户首页 |
| 5 | 登录后点"退出登录" | 跳 `/auth/tenant-login` |
| 6 | 未登录直接访问 `/index/index` | 守卫重定向到 `/auth/tenant-login?redirect=/index/index` |
| 7 | 管理员页底部"租户入口" / 租户页底部"管理员入口" | 互链正确 |
| 8 | 错密码登录 | `1003 用户名或密码错误`，http 拦截器弹错，连续错超限 `1007 账号锁定` |

### 排错锚点
- 仍 1003：先确认打的接口对不对（管理员页应打 `/auth/v1/auth/platform/login`，浏览器 Network 看 Request URL）；再确认后端是不是当前源码的包（`/v1/auth/platform/login` 是否 404）；最后 `SELECT username, password FROM sys_user WHERE username='admin'` 看记录在不在、密码是不是 BCrypt 串。
- 平台用户 `tenantId` 为 null（`sys_user` 无 `tenant_id` 列）→ 前端 `LoginVO.tenantId` 为 null/空字符串，后续 `X-Tenant-Id` 头由网关按 token claim 注入，不影响平台跨租户查数据。

---

## 14. 下一步

- 租户自助注册页接真实 API（`POST /v1/tenant/register`，base 服务，步骤22）—— 当前注册页是 mock。
- 忘记密码页接真实流程（当前 mock）。
- C 端登录（`Realm.USER`，Phase 7）—— `UserDetailsServiceImpl` 已预留 `case USER -> throw ...未开放`。
