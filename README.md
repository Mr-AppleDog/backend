# 昆仑（Kunlun）后端

昆仑校园 SaaS 平台后端。采用「底座 + 业务」分层架构：共享层提供通用能力（统一响应/异常、JWT、租户隔离、缓存、审计日志、API 文档等），业务服务只写业务代码即可自动获得 SaaS 特性。

## 技术栈

- Java 17
- Spring Boot 3.3.6
- Spring Cloud 2023.0.3（Gateway / WebFlux）
- MyBatis-Plus 3.5.9
- Knife4j（OpenAPI 3）4.5.0
- Hutool 5.8.34
- MapStruct 1.6.3
- JJWT 0.12.6
- Maven 多模块

## 模块结构

```
backend/
├── pom.xml                  父 POM（packaging=pom，继承 spring-boot-starter-parent）
├── kunlun-common/           共享层（8 个库，非微服务，被各服务依赖）
│   ├── kunlun-common-core        统一响应/异常/常量（Result / IErrorCode / BizAssert / BaseException）
│   ├── kunlun-common-security    JWT / ThreadLocal 上下文 / 认证常量
│   ├── kunlun-common-mybatis      MyBatis-Plus 配置 / 租户拦截器 / BaseEntity / BaseService / QueryBuilder / BaseConverter
│   ├── kunlun-common-cache        Redis 封装 / 租户隔离 key
│   ├── kunlun-common-log          审计日志 AOP（@AuditLog）
│   ├── kunlun-common-swagger      Knife4j 配置
│   ├── kunlun-common-feign        Feign 拦截器
│   └── kunlun-common-event        Spring Event 桥接
├── kunlun-auth-api/         认证服务 Feign 契约（跨服务调用共用，只放接口 + DTO）
├── kunlun-auth/             认证服务（端口 8081）：登录 / 注册 / JWT / RBAC
├── kunlun-base/             SaaS 核心服务（端口 8082）：租户 / 套餐
└── kunlun-gateway/          API 网关（端口 8010，Spring Cloud Gateway / WebFlux）
```

## 架构思想

**底座提供通用能力 → 业务服务只写业务 → 自动获得 SaaS 特性**（多租户、审计、权限、API 文档…）。

- **产品形态**：应用市场平台——租户注册 → 应用市场 → 开通应用 → 独立应用运行。
- **权限体系**：三 realm（平台域 / 租户域）。token 携带 `realm / userType / permissions`，`@PreAuthorize` + `PermissionChecker` 统一鉴权。
- **多租户**：MyBatis-Plus 租户拦截器自动隔离 `tenant_id`，平台域走超管租户（`tenant_id=0`）。
- **服务间调用**：Feign 契约独立成 `kunlun-*-api` 模块，继承式契约（接口声明路径注解，调用方 `extends`、提供方 `implements`，单一事实源）。

## 快速开始

前置：JDK 17、Maven 3.6+、MySQL 8、Redis。

```bash
# 编译全部模块
mvn clean compile

# 打包（跳过测试）
mvn clean package -DskipTests
```

按需启动服务（端口）：网关 `8010` / 认证 `8081` / SaaS 核心 `8082`。数据库脚本见 `sql/`（表结构迁移、菜单模板、超管种子）。

## 文档

开发步骤文档位于 `doc/dev/`，编号顺序 = 搭建顺序 = 阅读顺序；总索引见 `doc/dev/00-阅读指南.md`。

项目规范与全局手册见 `CLAUDE.md`。

## 当前进度

- Phase 1 共享层（8 库）✅
- Phase 2 认证服务 ✅
- Phase 3 SaaS 核心 进行中（步骤 22 已完成，下一步：步骤 23 应用开通）

> 本仓库为持续迭代中的工程底座，部分业务模块仍在搭建。
