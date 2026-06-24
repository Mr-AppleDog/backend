# 步骤05 — kunlun-common-mybatis 模块骨架

> 前置条件：步骤03修订版完成，core模块已定型
> 完成标志：`mvn compile` 编译通过，mybatis模块能被Maven正确识别

> 📌 **文档状态（2026-06-24 核对）**：本文为步骤05 撰写快照。代码此后经多轮重构（Spring Security 迁移 / 规则8 v1化 / 规则6 QueryBuilder / 规则7 MapStruct+基类 updateById / API POST化复数，见 `refactor/`、`hotfix/`），下列点已与代码不符，以代码为准：
> - MybatisPlusConfig 现注入 TenantLineHandlerImpl + TenantLineInnerInterceptor（步骤08加，租户→分页顺序），不再只配 PaginationInnerInterceptor
> - pom 现多 kunlun-common-security 依赖（审计/租户拦截器需 SecurityUtils）、mybatis-plus-jsqlparser（3.5.3+拆出）、mapstruct（BaseConverter 基类注解）
> - 目录树现多 constant/MybatisConstant、service/BaseService+BaseServiceImpl、converter/BaseConverter、criteria/BaseCriteria+QueryBuilder 等后续步骤追加的类

---

## 1. 本步骤做什么

创建 kunlun-common-mybatis 模块的骨架 — 目录结构 + pom.xml + MyBatis-Plus基础配置。

```
kunlun-common/
└── kunlun-common-mybatis/                ← 新增模块
    ├── pom.xml                            ← 子模块POM
    └── src/main/java/com/kunlun/common/mybatis/
        └── config/
            └── MybatisPlusConfig.java      ← MyBatis-Plus全局配置（分页插件）
    └── src/main/resources/
    └── src/test/java/com/kunlun/common/mybatis/
```

---

## 2. 为什么下一个是 mybatis 模块？

```
依赖顺序：

core（已完成）  → 被所有模块依赖
mybatis（本次）  → 被所有有数据库的服务依赖
security（下一步）→ 被认证服务依赖

mybatis 比 security 更优先，因为：
  1. BaseEntity 是所有实体的基类 → 写任何实体之前必须有BaseEntity
  2. 租户拦截器是SaaS隔离的运行时基础 → 写任何Service之前必须有拦截器
  3. BaseService 是所有Service的基类 → 写任何业务逻辑之前必须有BaseService

没有 mybatis 模块 → 后面的 auth/base/service 都没法写实体和Service
```

---

## 3. mybatis 模块依赖谁？

```
kunlun-common-mybatis 依赖：
  └── kunlun-common-core    ← 用 Result / IErrorCode（异常体系）
  └── mybatis-plus           ← ORM框架
  └── spring-boot-starter    ← Spring Boot基础

不依赖：
  ❌ kunlun-common-security  ← security还没建，不能依赖未存在的模块
  ❌ kunlun-common-cache     ← 缓存模块还没建
```

---

## 4. pom.xml

文件：`kunlun-common/kunlun-common-mybatis/pom.xml`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 
         https://maven.apache.org/xsd/maven-4.0.0.xsd">

    <modelVersion>4.0.0</modelVersion>

    <!-- parent 指向 kunlun-common 聚合层 -->
    <parent>
        <groupId>com.kunlun</groupId>
        <artifactId>kunlun-common</artifactId>
        <version>0.0.1-SNAPSHOT</version>
    </parent>

    <artifactId>kunlun-common-mybatis</artifactId>
    <name>kunlun-common-mybatis</name>
    <description>数据层基础 — BaseEntity / BaseService / 租户拦截器 / 分页配置</description>

    <dependencies>
        <!-- 依赖 core 模块 — 用 Result / IErrorCode / BizAssert 等 -->
        <!-- version 不写，从爹的 dependencyManagement 取 -->
        <dependency>
            <groupId>com.kunlun</groupId>
            <artifactId>kunlun-common-core</artifactId>
        </dependency>

        <!-- MyBatis-Plus — ORM框架 -->
        <!-- version 不写，从父POM的 dependencyManagement 取 -->
        <dependency>
            <groupId>com.baomidou</groupId>
            <artifactId>mybatis-plus-spring-boot3-starter</artifactId>
        </dependency>
    </dependencies>

</project>
```

### pom.xml 要点

```
1. parent 指向 kunlun-common（和 core 模块一样的爹）
2. 只写 artifactId，groupId和version从爹继承
3. kunlun-common-core 不写version → 从父POM的dependencyManagement取
4. mybatis-plus 不写version → 从父POM的dependencyManagement取
5. 不需要 spring-boot-starter → core 已经通过继承链有了
6. 不需要 spring-boot-maven-plugin → 这是共享库不是可运行服务
```

---

## 5. 需要更新哪些现有 POM？

### 5.1 kunlun-common/pom.xml — 加模块和依赖管理

当前 kunlun-common/pom.xml 的 `<modules>` 已经有 core 和 security，需要加 mybatis：

```xml
<modules>
    <module>kunlun-common-core</module>
    <module>kunlun-common-security</module>
    <module>kunlun-common-mybatis</module>     ← 新增
</modules>
```

同时在 `<dependencyManagement>` 加一条（让其他模块能引用 mybatis）：

```xml
<dependency>
    <groupId>com.kunlun</groupId>
    <artifactId>kunlun-common-mybatis</artifactId>
    <version>${project.version}</version>
</dependency>
```

### 5.2 父POM (backend/pom.xml) — dependencyManagement 加 mybatis

```xml
<dependency>
    <groupId>com.kunlun</groupId>
    <artifactId>kunlun-common-mybatis</artifactId>
    <version>${project.version}</version>
</dependency>
```

---

## 6. MybatisPlusConfig.java — 全局配置

文件：`src/main/java/com/kunlun/common/mybatis/config/MybatisPlusConfig.java`

```java
package com.kunlun.common.mybatis.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MyBatis-Plus 全局配置
 *
 * 目前只配置了分页插件，后续步骤会逐步加入：
 *   步骤09：TenantInterceptor（租户拦截器，SQL自动注入tenant_id）
 *   步骤09：乐观锁插件（并发更新保护）
 *
 * 用法：
 *   所有引入 kunlun-common-mybatis 的服务自动获得此配置
 *   Service 里直接用 PageHelper 或 MyBatis-Plus 的 page() 方法
 *   不需要每个服务自己配分页
 */
@Configuration
public class MybatisPlusConfig {

    /**
     * MyBatis-Plus 拦截器 — 统一管理所有插件
     *
     * 为什么用拦截器而不是直接加插件？
     *   MybatisPlusInterceptor 是一个"插件容器"
     *   可以往里面加多个 innerInterceptor（分页、租户、乐观锁等）
     *   以后加租户拦截器时，只需要在这里 addInnerInterceptor 即可
     *   不需要创建新的 @Bean
     */
    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();

        // 分页插件 — 所有查询的 page() 方法都需要这个
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));

        return interceptor;
    }
}
```

### 几个注解解释

```java
@Configuration              ← Spring注解，告诉Spring"这是一个配置类"
                              ← Spring启动时会自动扫描并加载里面的 @Bean

@Bean                       ← Spring注解，告诉Spring"这个方法返回的对象交给Spring管理"
                              ← Spring会调用 mybatisPlusInterceptor() 方法
                              ← 把返回的拦截器对象放进Spring容器
                              ← 其他地方需要时直接注入即可

DbType.MYSQL                ← MyBatis-Plus常量，告诉分页插件"数据库是MySQL"
                              ← MySQL的分页SQL是 LIMIT offset, size
                              ← 不同数据库分页SQL不同（Oracle用ROWNUM等）
```

### 分页插件的作用

```
没有分页插件时：
  mapper.selectPage(page, queryWrapper) → 报错！分页功能不可用

有了分页插件后：
  mapper.selectPage(page, queryWrapper) → 自动生成 LIMIT SQL
  → SELECT * FROM user WHERE tenant_id = 1 LIMIT 0, 10
  → 同时自动执行 COUNT 查询获取总条数
```

---

## 7. 包名为什么是 com.kunlun.common.mybatis？

```
包名规范：
  core 模块   → com.kunlun.common.core     ← 包名和模块名对应
  mybatis 模块 → com.kunlun.common.mybatis   ← 包名和模块名对应
  security 模块 → com.kunlun.common.security  ← 包名和模块名对应

规律：
  kunlun-common-{模块名} → com.kunlun.common.{模块名}

为什么不是 com.kunlun.common.mybatis.config？
  是的，就是这个结构：
  com.kunlun.common.mybatis.config   → 配置类
  com.kunlun.common.mybatis.entity  → 实体基类（步骤06加）
  com.kunlun.common.mybatis.mapper  → Mapper基类（步骤08加）
  com.kunlun.common.mybatis.service → Service基类（步骤08加）
  com.kunlun.common.mybatis.enums  → 枚举（步骤07加）
  com.kunlun.common.mybatis.constant → 常量（步骤06加）
```

---

## 8. 验证

创建完这些文件后：

```bash
cd backend
mvn compile
```

看到 `BUILD SUCCESS` 且日志里出现 `kunlun-common-mybatis` → 骨架搭对了。

---

## 9. 下一步预告

步骤06 会往 mybatis 模块里加核心内容：
- **MybatisConstant.java** — 数据库级常量（字段名、分页默认值、超级租户ID）
- **BaseEntity.java** — 通用实体基类（id / tenantId / createTime / updateTime / isDeleted）
  → 所有业务实体继承 BaseEntity 就自动拥有这些公共字段
  → 不用每个实体都手写 create_time 等字段
