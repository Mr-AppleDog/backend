# 步骤01 — 项目骨架与父 POM

> 前置条件：无（从空白 backend 目录开始）
> 完成标志：`mvn compile` 编译通过
>
> 🔧 **文档修订声明（2026-06-24 核对）**
> 本文为步骤01 撰写初版快照，保留以记录搭建脉络。**正文 §3/§4 的 POM 代码为初版值，与当前代码不符**，动手时一律以代码为准。
>
> **正文与代码差异**（以代码为准）：
> - 父POM §3：正文 `groupId=org.example / artifactId=demo / Spring Boot 4.1.0 / spring-cloud 2025.0.0 / knife4j-openapi4` → 实际 `com.kunlun / backend / 3.3.6 / 2023.0.3 / knife4j-openapi3`（knife4j artifact=openapi3 对应 OpenAPI 3 规范）
> - 父POM modules §3：正文只写 `kunlun-common/kunlun-common-core` → 实际根POM 写 `<module>kunlun-common</module>`（聚合层）+ `kunlun-auth-api`/`kunlun-auth`/`kunlun-base`/`kunlun-gateway` 共 5 个
> - 父POM §3：正文无 `<build>` → 实际有 `maven-compiler-plugin` + annotationProcessorPaths（lombok → lombok-mapstruct-binding → mapstruct-processor，规则7 MapStruct 用）
> - 父POM dependencies §3：正文 lombok + test → 实际 lombok + hutool-all（test 由 Spring Boot parent 管，不在根显式声明）
> - 子模块POM §4：正文 `parent=demo` + `../../pom.xml`、依赖 hutool-all → 实际 `parent=kunlun-common`（**三层结构：root → kunlun-common 聚合层 → core**）、依赖 `spring-boot-starter-web(optional)` + `spring-boot-starter-validation(optional)`
>
> 最新代码：`pom.xml`、`kunlun-common/pom.xml`、`kunlun-common/kunlun-common-core/pom.xml`。

---

## 1. 本步骤做什么

搭建 Maven 多模块项目的骨架 — 一个父 POM + 第一个子模块。

```
backend/
├── pom.xml                              ← 父POM（packaging=pom，不是程序，是目录声明）
├── kunlun-common/
│   └── kunlun-common-core/
│       ├── pom.xml                      ← 子模块POM（parent指向你自己的父POM）
│       └── src/
│           └── main/java/com/kunlun/common/core/
│           └── main/resources/
│           └── test/java/com/kunlun/common/core/
```

---

## 2. 父 POM 概念速记

### 父 POM 的 6 个板块

| 板块 | 作用 | 类比 |
|------|------|------|
| 基本信息 | groupId / artifactId / version / packaging=pom | 户口本：我叫什么 |
| parent 继承 | 继承 spring-boot-starter-parent | 认 Spring Boot 当爹，拿到200+版本号 |
| properties | 集中声明第三方版本号 | 便签纸：酱油¥15.9、盐¥3.5 |
| modules | 只写当前存在的子目录 | 花名册：我有这几个孩子 |
| dependencyManagement | 锁版本号，子模块引用时不写version | 超市价格标签 |
| dependencies | 实际引入，子模块自动继承 | 家里必需品（米、盐） |

### 两个关键区别

```
dependencyManagement = 价格标签 → 声明了版本但不引入，子模块不写dependency就没有
dependencies = 购物车 → 实际引入，子模块自动继承

dependencyManagement 里放：不是每个模块都用的（MyBatis-Plus、JWT、Knife4j等）
dependencies 里放：每个模块都用的（Lombok、Test）
```

### 继承链

```
Spring Boot Parent          ← 管了200+版本号
       ↓ 继承
你的父POM (demo)             ← 加了自定义版本 + dependencyManagement + 通用dependencies
       ↓ 继承
子模块 (kunlun-common-core)  ← 同时拿到上面两层所有东西

⚠️ 子模块的 parent 必须指向你自己的父POM，不能直接指向Spring Boot！
   否则父POM的 dependencyManagement 和 dependencies 子模块继承不到
```

---

## 3. 父 POM 内容

文件：`backend/pom.xml`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 
         https://maven.apache.org/xsd/maven-4.0.0.xsd">

    <modelVersion>4.0.0</modelVersion>

    <groupId>org.example</groupId>
    <artifactId>demo</artifactId>
    <version>0.0.1-SNAPSHOT</version>
    <packaging>pom</packaging>
    <name>Kunlun SaaS Platform</name>
    <description>校园SaaS平台底座</description>

    <!-- 继承 Spring Boot — 只在父POM认这个爹 -->
    <parent>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-parent</artifactId>
        <version>4.1.0</version>
        <relativePath/>
    </parent>

    <!-- 版本号备忘 — Spring Boot没管的第三方版本写在这里 -->
    <properties>
        <java.version>17</java.version>
        <maven.compiler.source>17</maven.compiler.source>
        <maven.compiler.target>17</maven.compiler.target>
        <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>

        <mybatis-plus.version>3.5.9</mybatis-plus.version>
        <knife4j.version>4.5.0</knife4j.version>
        <hutool.version>5.8.34</hutool.version>
        <mapstruct.version>1.6.3</mapstruct.version>
        <jjwt.version>0.12.6</jjwt.version>
        <lombok.version>1.18.36</lombok.version>
    </properties>

    <!-- 模块列表 — 只写当前存在的目录！建一个模块加一行 -->
    <modules>
        <module>kunlun-common/kunlun-common-core</module>
    </modules>

    <!-- 版本管理 — 锁版本，子模块引用时不写version -->
    <dependencyManagement>
        <dependencies>
            <!-- Spring Cloud BOM -->
            <dependency>
                <groupId>org.springframework.cloud</groupId>
                <artifactId>spring-cloud-dependencies</artifactId>
                <version>2025.0.0</version>
                <type>pom</type>
                <scope>import</scope>
            </dependency>

            <!-- 内部模块互引 -->
            <dependency>
                <groupId>org.example</groupId>
                <artifactId>kunlun-common-core</artifactId>
                <version>${project.version}</version>
            </dependency>

            <!-- 第三方 -->
            <dependency>
                <groupId>com.baomidou</groupId>
                <artifactId>mybatis-plus-spring-boot3-starter</artifactId>
                <version>${mybatis-plus.version}</version>
            </dependency>
            <dependency>
                <groupId>io.jsonwebtoken</groupId>
                <artifactId>jjwt-api</artifactId>
                <version>${jjwt.version}</version>
            </dependency>
            <dependency>
                <groupId>io.jsonwebtoken</groupId>
                <artifactId>jjwt-impl</artifactId>
                <version>${jjwt.version}</version>
                <scope>runtime</scope>
            </dependency>
            <dependency>
                <groupId>io.jsonwebtoken</groupId>
                <artifactId>jjwt-jackson</artifactId>
                <version>${jjwt.version}</version>
                <scope>runtime</scope>
            </dependency>
            <dependency>
                <groupId>cn.hutool</groupId>
                <artifactId>hutool-all</artifactId>
                <version>${hutool.version}</version>
            </dependency>
            <dependency>
                <groupId>org.mapstruct</groupId>
                <artifactId>mapstruct</artifactId>
                <version>${mapstruct.version}</version>
            </dependency>
            <dependency>
                <groupId>org.mapstruct</groupId>
                <artifactId>mapstruct-processor</artifactId>
                <version>${mapstruct.version}</version>
                <scope>provided</scope>
            </dependency>
            <dependency>
                <groupId>com.github.xiaoymin</groupId>
                <artifactId>knife4j-openapi4-jakarta-spring-boot-starter</artifactId>
                <version>${knife4j.version}</version>
            </dependency>
        </dependencies>
    </dependencyManagement>

    <!-- 通用依赖 — 所有子模块自动继承 -->
    <dependencies>
        <dependency>
            <groupId>org.projectlombok</groupId>
            <artifactId>lombok</artifactId>
            <scope>provided</scope>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-test</artifactId>
            <scope>test</scope>
        </dependency>
    </dependencies>

</project>
```

---

## 4. 子模块 POM 内容

文件：`backend/kunlun-common/kunlun-common-core/pom.xml`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 
         https://maven.apache.org/xsd/maven-4.0.0.xsd">

    <modelVersion>4.0.0</modelVersion>

    <!-- ⭐ parent 指向你自己写的父POM，不是Spring Boot -->
    <parent>
        <groupId>org.example</groupId>
        <artifactId>demo</artifactId>
        <version>0.0.1-SNAPSHOT</version>
        <relativePath>../../pom.xml</relativePath>
    </parent>

    <!-- 子模块只写 artifactId，groupId和version从爹继承 -->
    <artifactId>kunlun-common-core</artifactId>
    <name>kunlun-common-core</name>
    <description>底座地基 — 统一响应、异常体系、常量枚举</description>

    <dependencies>
        <!-- Hutool工具库 — version从爹的dependencyManagement取 -->
        <dependency>
            <groupId>cn.hutool</groupId>
            <artifactId>hutool-all</artifactId>
        </dependency>
    </dependencies>

</project>
```

### 子模块 POM 要点

```
1. parent 指向你的 demo 父POM（不是 Spring Boot）
2. 只写 artifactId，不写 groupId 和 version（从爹继承）
3. dependencies 里引用第三方时不写 version（从爹的 dependencyManagement 取）
4. Lombok 和 Test 不写在这里（从爹的通用 dependencies 自动继承）
```

---

## 5. 为什么 packaging=pom？

| | packaging=pom | packaging=jar（默认） |
|---|---|---|
| 父POM用 | ✅ 正确 — 父POM只是目录声明，不是程序 | ❌ 不行 — Maven以为你要打包成jar |
| 子模块用 | ❌ 不行 — 子模块要有实际代码 | ✅ 正确 — 打包成jar供其他模块引用 |

父 POM = 总目录（不是一本书） → `packaging=pom`
子模块 = 实际代码包（一本书） → 不写 packaging，默认 `jar`

---

## 6. 验证

```bash
cd backend
mvn compile
```

看到 `BUILD SUCCESS` → 骨架搭对了，可以继续步骤02。
