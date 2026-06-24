# 步骤20 — MapStruct 对象映射（DTO↔Entity↔VO）

> **前置条件**：步骤19（kunlun-base 租户 CRUD）已完成
> **本步骤做什么**：引入 MapStruct，用编译期生成的 Converter 接口替代手写逐字段 setter 映射；抽 `BaseConverter<D, E>` 基类收敛 DTO↔Entity 通用转换（含集合版、部分更新、深拷贝）
> **为什么做**：手写 `vo.setXxx(e.getXxx())` 逐字段映射枯燥、易漏字段、改字段要同步改映射；MapStruct 编译期生成实现，类型安全、零运行时开销、改字段自动跟进；基类复用 DTO↔Entity 转换，避免每个 Converter 重复声明

> 📌 **文档状态（2026-06-24 核对）**：本文为步骤20 撰写快照。代码此后经多轮重构（规则7 基类 updateById / 步骤22 跨服务 DTO / 步骤16-18 RBAC Converter，见 `refactor/`），下列点已与代码不符，以代码为准：
> - 7 个 Converter `@Mapper` 加 `unmappedTargetPolicy=IGNORE, unmappedSourcePolicy=IGNORE`（-A 选项被 javac 丢弃）
> - TenantConverter / PlanConverter 的 `toUpdateEntity` 已删除（改为 `toEntity(UpdateDTO)` + 基类 `updateById` + `partialUpdate`，见 `refactor/基类统一updateById`）
> - UserConverter 新增 `toEntity(TenantInitDTO)`（步骤22 跨服务初始化管理员）
> - TenantConverter 新增 `toEntity(TenantRegisterDTO)`（步骤22 租户注册）
> - 实际 Converter 共 8 个（doc 仅列 4；新增 RoleConverter / MenuConverter / UserRoleConverter / RoleMenuConverter）

---

## 一、设计决策（先定方向再动手）

### 1.1 Converter 接口放哪个包

```
com.kunlun.base/
├── controller/   TenantController
├── service/      TenantService / TenantServiceImpl
├── mapper/       TenantMapper（MyBatis-Plus Mapper）
├── converter/    TenantConverter（MapStruct）  ← 本步骤新增
└── model/
    ├── entity/   Tenant
    ├── dto/      TenantCreateDTO / TenantUpdateDTO
    ├── criteria/ TenantCriteria
    └── vo/       TenantVO
```

**`converter/` 挂在服务包下，与 controller/service/mapper 平级，不进 model 包。**

理由：
- model 包严格保持 4 个子包（entity/dto/criteria/vo），CLAUDE.md「不该有第 5 种包」措辞不变
- Converter 是「服务层设施」（像 Service 一样依赖 Entity/DTO/VO 做转换），不是「数据模型」
- 各服务独立自己的 Converter（`com.kunlun.auth.converter`、`com.kunlun.base.converter`），因为映射的 Entity/VO 不同，无法共享

### 1.2 BaseConverter 为什么是两参数 <D, E>，不绑 VO

```
✅ BaseConverter<D, E>  → 只管 DTO ↔ Entity 这对最规整的转换
   toEntity(D dto)              → DTO → Entity（创建/更新场景）
   toDto(E entity)              → Entity → DTO（反向）
   toEntity(List<D>) / toDto(List<E>)  → 集合版（高频场景）
   partialUpdate(E, @MappingTarget E)  → 部分更新（非空字段覆盖）
   clone(E) / cloneList(List<E>)        → 深拷贝（按需）

❌ BaseConverter<D, E, V> → 三参数把 VO 绑进基类，是伪复用
   原因：一个 Entity 往往对应多种 VO（User → LoginVO + UserInfoVO；Area → AreaDto + RpcAreaDto）
        基类只能绑死一个 VO，其余 VO 还是子类各写 → V 复用价值被稀释，泛型签名却变复杂
```

**两参数的设计原则**：
- DTO↔Entity 高度规整（同名字段拷贝 + 少量默认值）→ 适合基类收敛，含单体 + 集合 + 部分更新 + 深拷贝
- VO 转换千差万别（字段筛选、不同名、聚合字段、多 VO）→ 各 Converter 按场景自由声明 `toVO`/`toTreeVO`/`toLoginVO`/`toUserInfoVO`，不进基类
- 和真实项目对齐（`AreaMapper extends BaseMapper<AreaDto, Area>` 就是两参数 + 集合/更新/拷贝）

### 1.3 规则7：对象映射必须用 MapStruct，禁止手写逐字段 setter

新增 CLAUDE.md 规则7（详见第八章）：

```
禁止手写 vo.setXxx(e.getXxx()) 逐字段映射 → 用 MapStruct Converter 接口
  ❌ TenantVO vo = new TenantVO(); vo.setId(tenant.getId()); vo.setTenantName(...); ...
  ✅ TenantVO vo = TenantConverter.INSTANCE.toVO(tenant);
```

### 1.4 改造范围

| 位置 | 原写法 | 改造 |
|------|--------|------|
| `TenantServiceImpl.toTenantVO` | 17 行 setter | `TenantConverter.INSTANCE.toVO(tenant)`（子类自声明 toVO） |
| `TenantServiceImpl.listTenants` 集合映射 | `stream().map(toTenantVO).toList()` | `TenantConverter.INSTANCE.toVO(records)`（子类 toVO 集合版） |
| `TenantServiceImpl.createTenant` | `new Tenant()` + setter | `TenantConverter.INSTANCE.toEntity(dto)` + Service 补默认值（继承基类） |
| `MenuServiceImpl.toMenuTreeVO` | 13 行 setter | `MenuConverter.INSTANCE.toTreeVO(menu)` + `@AfterMapping` 初始化 children（子类自声明） |
| `MenuServiceImpl.createMenu` | `new Menu()` + setter | `MenuConverter.INSTANCE.toEntity(dto)` + Service 算 ancestors/status（继承基类） |
| `MenuController.updateMenu` | `new Menu()` + setter | `MenuConverter.INSTANCE.toEntity(dto)` + Service set id（继承基类） |
| `RoleServiceImpl.createRole` | `new Role()` + setter | `RoleConverter.INSTANCE.toEntity(dto)` + Service 补 status（继承基类） |
| `RoleController.updateRole` | `new Role()` + setter | `RoleConverter.INSTANCE.toEntity(dto)` + Service set id（继承基类） |
| `UserServiceImpl.register` | `new User()` + setter | `UserConverter.INSTANCE.toEntity(dto)` + Service 加密 password + status（继承基类） |
| `UserServiceImpl.login` | `new LoginVO()` + setter | `UserConverter.INSTANCE.toLoginVO(user)` + Service set token（子类自声明） |
| `UserServiceImpl.getUserInfo` | `new UserInfoVO()` + setter | `UserConverter.INSTANCE.toUserInfoVO(user)` + Service set roles/permissions（子类自声明） |

> ⚠️ 方法名约定：基类提供 `toEntity` / `toDto` + 集合版 + `partialUpdate` / `clone`（DTO↔Entity 及衍生）。VO 转换由子类按场景自由命名（`toVO`、`toTreeVO`、`toLoginVO`、`toUserInfoVO`），不强行统一 —— 因为 VO 场景各异，统一命名反而别扭。

---

## 二、BaseConverter 基类（复用核心）

### 2.1 为什么抽基类

不抽基类时，每个 Converter 都要重复写 `toEntity`、`toDto`、集合版、更新、拷贝等方法 —— 4 个 Converter 就是几十个重复声明。抽成 `BaseConverter<D, E>` 后：
- 子 Converter `extends BaseConverter<TenantCreateDTO, Tenant>` 一行就**继承**了 toEntity/toDto + 集合版 + partialUpdate + clone/cloneList 共 7 个方法，无需重复声明
- 真正的差异（各种 `toVO`、字段不同名 `@Mapping`、`@AfterMapping`、额外的 `toUpdateEntity`）才在子类写
- 新增模块的 Converter 只需继承 + 写自己特有的部分，复用率最大化

### 2.2 BaseConverter 接口

`kunlun-common-mybatis/src/main/java/com/kunlun/common/mybatis/converter/BaseConverter.java`：

```java
package com.kunlun.common.mybatis.converter;

import org.mapstruct.BeanMapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;
import org.mapstruct.control.DeepClone;

import java.util.List;

/**
 * 对象映射基类 — MapStruct Converter 的通用契约
 *
 * 泛型参数：
 *   D → DTO   操作入参（创建/修改）
 *   E → Entity 实体（持久化模型）
 *
 * ⚠️ 只管 DTO ↔ Entity 这对最规整的转换，不绑 VO：
 *   - toEntity / toDto：单体转换（创建/更新/反向）
 *   - 集合版：List 批量转换（高频场景，省 stream）
 *   - partialUpdate：部分更新（非空字段覆盖到已有 Entity，更新场景用）
 *   - clone / cloneList：深拷贝（编辑前快照、缓存对象拷贝等按需用）
 *   - VO 转换由子类按场景自由声明（toVO / toTreeVO / toLoginVO ...）
 *     → 一个 Entity 往往对应多种 VO，绑进基类是伪复用
 *
 * ⚠️ 子 Converter 写法：
 *   @Mapper
 *   public interface TenantConverter extends BaseConverter<TenantCreateDTO, Tenant> {
 *       TenantConverter INSTANCE = Mappers.getMapper(TenantConverter.class);
 *       // toEntity / toDto / 集合版 / partialUpdate / clone 已继承，无需重写
 *       // 只写自己特有的：toVO、toUpdateEntity、@Mapping、@AfterMapping
 *   }
 *
 * ⚠️ 关键约束（MapStruct 机制）：
 *   1. BaseConverter 不加 @Mapper —— 它只是方法声明的"契约"，不是映射器本身
 *      → MapStruct 只为加了 @Mapper 的具体子接口生成 Impl，不为泛型基类生成
 *   2. BaseConverter 不写 INSTANCE —— 它是泛型接口，Mappers.getMapper(BaseConverter.class)
 *      拿不到具体泛型实参会失败 → INSTANCE 只能在每个具体子 Converter 里各写一遍
 *   3. 子接口 extends BaseConverter 后，MapStruct 会在子 Impl 里实现继承来的所有方法
 *      → 调用 XxxConverter.INSTANCE.toEntity(dto) 正常工作
 *
 * ⚠️ 为什么放 kunlun-common-mybatis：
 *   和 BaseEntity / BaseCriteria 同模块 —— "基类跟职责走，基类在 mybatis"（CLAUDE.md 既有规范）
 *   基类用泛型 D/E 避开对具体 DTO 的依赖，不引入跨模块耦合
 *
 * ⚠️ 命名注意：不能叫 BaseMapper（与 MyBatis-Plus 的 BaseMapper 撞名）→ 用 BaseConverter
 */
public interface BaseConverter<D, E> {

    /**
     * DTO → Entity（创建场景）
     * 同名字段直接拷贝；默认值/加密/计算字段由 Service 调完后补充
     */
    E toEntity(D dto);

    /**
     * Entity → DTO（反向转换，偶有需要）
     * 同名字段直接拷贝；不同名字段由子类用 @Mapping 覆盖
     */
    D toDto(E entity);

    /**
     * DTO 集合 → Entity 集合（批量创建/批量校验场景）
     * 省去 stream().map(toEntity).toList() 的样板代码
     */
    List<E> toEntity(List<D> dtoList);

    /**
     * Entity 集合 → DTO 集合（批量查询输出场景）
     */
    List<D> toDto(List<E> entityList);

    /**
     * 部分更新 — 把 source 非空字段覆盖到 target（更新场景）
     * @BeanMapping(IGNORE) → source 为 null 的字段不覆盖 target（保留 target 原值）
     * @param source  来源对象（取其非空字段）
     * @param target  目标对象（已有 Entity，被原地修改）
     * @return 修改后的 target
     *
     * ⚠️ 这是 Entity → Entity 的部分更新；DTO → Entity 更新由子类自加 toUpdateEntity(D, @MappingTarget E)
     *    （因为 DTO 类型各异，基类泛型 D 无法直接覆盖到 E 的更新场景，子类按需声明）
     */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    E partialUpdate(E source, @MappingTarget E target);

    /**
     * 深拷贝（按需使用 — 编辑前快照、缓存对象拷贝等）
     * @BeanMapping(DeepClone) → 嵌套对象也复制，不是引用拷贝
     */
    @BeanMapping(mappingControl = DeepClone.class, nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    E clone(E source);

    /**
     * 集合深拷贝（按需使用）
     */
    @BeanMapping(mappingControl = DeepClone.class, nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    List<E> cloneList(List<E> source);
}
```

### 2.3 三个约束的详细解释

**约束1：基类不加 `@Mapper`**
MapStruct 的 `@Mapper` 是"请为我生成实现类"的指令。如果加在泛型 `BaseConverter<D, E>` 上，MapStruct 会困惑：`D`/`E` 是什么类型？没法生成。所以基类只是普通接口（契约），不加 `@Mapper`。MapStruct 只为加了 `@Mapper` 的具体子接口生成 Impl。

**约束2：基类不写 `INSTANCE`**
`Mappers.getMapper(XxxConverter.class)` 需要传一个**具体的** Mapper 接口 Class 对象。`BaseConverter.class` 是泛型未绑定的，`Mappers.getMapper(BaseConverter.class)` 会拿到一个无法正确映射类型的对象。所以 `INSTANCE` 必须在每个具体子 Converter 里声明：
```java
// 每个子 Converter 都要写这一行（唯一重复的地方，无法避免）
TenantConverter INSTANCE = Mappers.getMapper(TenantConverter.class);
```
这一行是 MapStruct 框架的硬性要求，4 个 Converter 各写一行，代价可接受。

**约束3：子接口继承方法会被正确实现**
MapStruct 处理子接口 `TenantConverter extends BaseConverter<TenantCreateDTO, Tenant>` 时，会把 `D=TenantCreateDTO, E=Tenant` 代入，为 `TenantConverterImpl` 生成 `toEntity`/`toDto`/集合版/`partialUpdate`/`clone`/`cloneList` 全部实现。调用 `TenantConverter.INSTANCE.toEntity(dto)` 完全正常。

### 2.4 各子 Converter 的继承关系总览

```
BaseConverter<D, E>                         ← kunlun-common-mybatis（不加 @Mapper，不写 INSTANCE）
    toEntity(D) / toDto(E) / 集合版
    partialUpdate(E, @MappingTarget E) / clone(E) / cloneList(List<E>)
        │
        ├── TenantConverter                 ← kunlun-base（加 @Mapper + INSTANCE）
        │   extends BaseConverter<TenantCreateDTO, Tenant>
        │   继承：toEntity/toDto/集合/partialUpdate/clone 全套
        │   自有：toVO(Tenant→TenantVO,单体+集合) / toUpdateEntity(TenantUpdateDTO, @MappingTarget Tenant)
        │
        ├── MenuConverter                   ← kunlun-auth（加 @Mapper + INSTANCE）
        │   extends BaseConverter<MenuCreateDTO, Menu>
        │   继承：toEntity/toDto/集合/partialUpdate/clone 全套
        │   自有：toTreeVO(Menu→MenuTreeVO) + @AfterMapping initChildren
        │
        ├── RoleConverter                   ← kunlun-auth（加 @Mapper + INSTANCE）
        │   extends BaseConverter<RoleCreateDTO, Role>
        │   继承：toEntity/toDto/集合/partialUpdate/clone 全套
        │   自有：无（Role 暂无 VO，纯继承）
        │
        └── UserConverter                   ← kunlun-auth（加 @Mapper + INSTANCE）
            extends BaseConverter<RegisterDTO, User>
            继承：toEntity/toDto/集合/partialUpdate/clone 全套
            自有：toLoginVO(User→LoginVO) + toUserInfoVO(User→UserInfoVO)
                 （User 有两种 VO，都在子类自由声明）
```

> ⚠️ 两参数的好处在 `UserConverter` 体现最明显：User 有两种 VO，两个都在子类自由声明，基类完全不用管 VO —— 如果用三参数 `<D,E,V>`，V 只能绑一个，另一个还得绕，别扭。两参数彻底没这个问题。

> ⚠️ 更新场景的两种处理：
> - **Entity→Entity 部分更新**（如编辑时 Entity 字段更新到另一 Entity）→ 基类 `partialUpdate(E, @MappingTarget E)` 直接用
> - **DTO→Entity 更新**（如 `updateRole(RoleCreateDTO, Role)`）→ DTO 类型各异，基类泛型覆盖不了 → 子类自加 `toUpdateEntity(D, @MappingTarget E)`，只在需要的 Converter 里加（Tenant 有 TenantUpdateDTO 就加）

---

## 三、父 POM 调整（注解处理器配置）

### 3.1 问题：MapStruct 必须配 annotationProcessorPaths

MapStruct 是**编译期代码生成**框架。光在 `dependencyManagement` 里声明 `mapstruct` + `mapstruct-processor` 依赖**不够**，必须让 `maven-compiler-plugin` 知道编译时跑哪些注解处理器。

而且本项目用 Lombok（`@Data` 生成 getter/setter），MapStruct 要读这些 getter/setter，**Lombok 必须在 MapStruct 之前跑**。否则 MapStruct 编译期看不到 Lombok 生成的 getter/setter，会报「找不到方法」。

### 3.2 父 POM 当前状态

父 POM 已经声明（步骤01 预留）：
```xml
<mapstruct.version>1.6.3</mapstruct.version>
...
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
```

但**没配 `maven-compiler-plugin` 的 `annotationProcessorPaths`** → 这是要补的。

### 3.3 父 POM 改动：加 build > plugins > maven-compiler-plugin

在父 POM `</dependencyManagement>` 之后、`<dependencies>` 之前，加 `<build>` 块：

```xml
<build>
    <plugins>
        <plugin>
            <groupId>org.apache.maven.plugins</groupId>
            <artifactId>maven-compiler-plugin</artifactId>
            <configuration>
                <source>${java.version}</source>
                <target>${java.version}</target>
                <annotationProcessorPaths>
                    <!-- 顺序重要：Lombok 先跑（生成 getter/setter）→ MapStruct 再跑（读 getter/setter 生成 Converter 实现） -->
                    <path>
                        <groupId>org.projectlombok</groupId>
                        <artifactId>lombok</artifactId>
                        <version>${lombok.version}</version>
                    </path>
                    <!-- Lombok-MapStruct 桥接：让 MapStruct 能感知 Lombok 生成的访问器 -->
                    <path>
                        <groupId>org.projectlombok</groupId>
                        <artifactId>lombok-mapstruct-binding</artifactId>
                        <version>0.2.0</version>
                    </path>
                    <path>
                        <groupId>org.mapstruct</groupId>
                        <artifactId>mapstruct-processor</artifactId>
                        <version>${mapstruct.version}</version>
                    </path>
                </annotationProcessorPaths>
            </configuration>
        </plugin>
    </plugins>
</build>
```

同时，`mapstruct-processor` 依赖的 `scope=provided` 可以保留（无害，双保险）。

### 3.4 子模块依赖

服务模块（kunlun-auth、kunlun-base）需要 MapStruct 注解（`@Mapper`、`@Mapping`），加依赖：

```xml
<!-- kunlun-auth/pom.xml 和 kunlun-base/pom.xml 的 <dependencies> 里加 -->
<dependency>
    <groupId>org.mapstruct</groupId>
    <artifactId>mapstruct</artifactId>
</dependency>
```

⚠️ `mapstruct-processor` 不需要在子模块写（annotationProcessorPaths 已在父 POM 配置，所有子模块继承）。

⚠️ `BaseConverter` 在 kunlun-common-mybatis，但 BaseConverter 用了 MapStruct 注解（`@BeanMapping`/`@MappingTarget`/`DeepClone`）→ **kunlun-common-mybatis 模块本身也要加 mapstruct 依赖**，否则编译报「程序包 org.mapstruct 不存在」。

```xml
<!-- kunlun-common-mybatis/pom.xml 的 <dependencies> 里也要加 -->
<dependency>
    <groupId>org.mapstruct</groupId>
    <artifactId>mapstruct</artifactId>
</dependency>
```

依赖 BaseConverter 的服务模块（kunlun-auth、kunlun-base）已通过依赖 kunlun-common-mybatis 间接获得 mapstruct，无需重复加。

---

## 四、TenantConverter（同名映射 + 第二种 DTO）

### 4.1 字段对应关系

`Tenant` 实体字段（除继承 BaseEntity 的）和 `TenantVO` 完全同名：
```
id, tenantName, tenantCode, contactName, contactPhone, domain,
licenseType, status, expireTime, maxUsers, maxOrgDepth, logo, remark, createTime
```

→ `toVO` 不需要任何 `@Mapping`，直接同源拷贝。

### 4.2 Converter 接口

`kunlun-base/src/main/java/com/kunlun/base/converter/TenantConverter.java`：

```java
package com.kunlun.base.converter;

import com.kunlun.base.model.dto.TenantCreateDTO;
import com.kunlun.base.model.dto.TenantUpdateDTO;
import com.kunlun.base.model.entity.Tenant;
import com.kunlun.base.model.vo.TenantVO;
import com.kunlun.common.mybatis.converter.BaseConverter;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;
import org.mapstruct.factory.Mappers;

import java.util.List;

/**
 * 租户对象映射 — Entity ↔ VO / DTO → Entity
 *
 * ⚠️ extends BaseConverter<TenantCreateDTO, Tenant>
 *    → toEntity/toDto/集合/partialUpdate/clone/cloneList 已从基类继承，无需重写
 *    → 本接口只写 Tenant 特有的：toVO（单体+集合）、toUpdateEntity
 *
 * ⚠️ MapStruct 在编译期生成 TenantConverterImpl（实现这些方法，含继承来的）
 * ⚠️ @Mapper 注解的 componentModel 默认 "default" → 用 INSTANCE 静态字段，不进 Spring 容器
 *    （Converter 无状态，没必要注册成 Bean）
 */
@Mapper
public interface TenantConverter extends BaseConverter<TenantCreateDTO, Tenant> {

    /** 静态单例 — 所有调用走 TenantConverter.INSTANCE.xxx() */
    TenantConverter INSTANCE = Mappers.getMapper(TenantConverter.class);

    /**
     * Entity → VO（查询输出，单体）— Tenant 特有
     * 字段完全同名 → 无需 @Mapping
     */
    TenantVO toVO(Tenant tenant);

    /**
     * Entity 集合 → VO 集合（列表查询输出）— Tenant 特有
     * 省去 stream().map(toVO).toList()
     */
    List<TenantVO> toVO(List<Tenant> tenantList);

    /**
     * 更新 DTO → 已有 Entity（非空字段覆盖）— Tenant 特有（TenantUpdateDTO 是第二种 DTO）
     * @BeanMapping(IGNORE) → DTO 为 null 的字段不覆盖 Entity（保留原值）
     * @MappingTarget → 在已有 Entity 上修改，不 new 新对象
     *
     * ⚠️ 用于 updateTenant：先 getById 拿到原 Entity → toUpdateEntity 把 DTO 非空字段覆盖上去
     */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void toUpdateEntity(TenantUpdateDTO dto, @MappingTarget Tenant tenant);
}
```

### 4.3 TenantServiceImpl 改造

```java
// 原来（listTenants 里 stream 映射）：
List<TenantVO> voList = result.getRecords().stream()
        .map(this::toTenantVO)
        .toList();

// 改成（用 toVO 集合版，省 stream）：
List<TenantVO> voList = TenantConverter.INSTANCE.toVO(result.getRecords());

// 原来（getTenantDetail 里）：
return toTenantVO(tenant);

// 改成：
return TenantConverter.INSTANCE.toVO(tenant);

// 原来（createTenant 里手写 new Tenant() + 一堆 setter）：
Tenant tenant = new Tenant();
tenant.setTenantName(dto.getTenantName());
tenant.setTenantCode(dto.getTenantCode());
tenant.setContactName(dto.getContactName());
// ... 8 行
tenant.setLicenseType(ObjectUtil.isNull(dto.getLicenseType()) ? LicenseType.TRIAL.getValue() : dto.getLicenseType());
tenant.setStatus(TenantStatus.NORMAL.getValue());
tenant.setMaxUsers(ObjectUtil.isNull(dto.getMaxUsers()) ? BaseConstant.DEFAULT_MAX_USERS : dto.getMaxUsers());
// ...

// 改成：
Tenant tenant = TenantConverter.INSTANCE.toEntity(dto);
// Converter 只做同名字段拷贝 → 业务默认值仍由 Service 补（规则7：业务逻辑留 Service）
tenant.setLicenseType(ObjectUtil.isNull(dto.getLicenseType()) ? LicenseType.TRIAL.getValue() : dto.getLicenseType());
tenant.setStatus(TenantStatus.NORMAL.getValue());
tenant.setMaxUsers(ObjectUtil.isNull(dto.getMaxUsers()) ? BaseConstant.DEFAULT_MAX_USERS : dto.getMaxUsers());
tenant.setMaxOrgDepth(ObjectUtil.isNull(dto.getMaxOrgDepth()) ? BaseConstant.DEFAULT_MAX_ORG_DEPTH : dto.getMaxOrgDepth());
// 试用版过期时间计算
if (ObjectUtil.equal(tenant.getLicenseType(), LicenseType.TRIAL.getValue())) {
    tenant.setExpireTime(LocalDateTime.now().plusDays(BaseConstant.TRIAL_DAYS));
}
```

### 4.4 TenantServiceImpl.updateTenant 改造（用 toUpdateEntity）

```java
// 原来（一堆 if (isNotEmpty) 逐字段判断覆盖）：
Tenant tenant = getById(dto.getId());
BizAssert.notNull(tenant, SaasErrorCode.TENANT_NOT_FOUND);
if (ObjectUtil.isNotEmpty(dto.getTenantName())) { tenant.setTenantName(dto.getTenantName()); }
if (ObjectUtil.isNotEmpty(dto.getContactName())) { tenant.setContactName(dto.getContactName()); }
// ... 9 个 if 判断

// 改成（toUpdateEntity 一行覆盖所有非空字段）：
Tenant tenant = getById(dto.getId());
BizAssert.notNull(tenant, SaasErrorCode.TENANT_NOT_FOUND);
TenantConverter.INSTANCE.toUpdateEntity(dto, tenant);   // DTO 非空字段覆盖到 tenant
// expireTime 需要特殊处理（DTO 用 @JsonFormat 反序列化，无需 parse）
// toUpdateEntity 已覆盖非空字段，无需手写 if 判断
```

> ⚠️ `updateTenant` 原来的 9 个 `if (isNotEmpty)` 判断全部被 `toUpdateEntity` 一行取代 —— 这正是基类 `partialUpdate` / 子类 `toUpdateEntity` 的价值：非空覆盖逻辑由 MapStruct 生成，不用手写。注意 `@BeanMapping(IGNORE)` 对 null 和空串的处理：null 跳过，空串("")仍会覆盖，若要空串也跳过需 `StrUtil` 层面处理（当前业务空串覆盖可接受）。

### 4.5 删掉 toTenantVO 私有方法

`TenantServiceImpl` 里的 `private TenantVO toTenantVO(Tenant tenant)` 方法**整段删除**，逻辑已由 Converter 接管。

### 4.6 代码逐段解释

- `extends BaseConverter<TenantCreateDTO, Tenant>` → 一行继承 7 个通用方法，无需重复声明
- `@Mapper` → 告诉 MapStruct 这是映射器接口，编译期生成 `TenantConverterImpl`（含继承来的方法）
- `Mappers.getMapper(TenantConverter.class)` → MapStruct 工厂方法，拿到生成的实现类实例，赋给 `INSTANCE`
- `@BeanMapping(IGNORE)` + `@MappingTarget` → 部分更新标准写法，非空字段覆盖、null 跳过
- **为什么不注册成 Spring Bean**：Converter 无状态、无依赖，用静态 `INSTANCE` 调用更简单直接，省去注入；若以后某个 Converter 需要注入其他 Bean（如 `PasswordEncoder`），再改成 `componentModel = "spring"` + `@Autowired`

---

## 五、MenuConverter（@AfterMapping 初始化 children）

### 5.1 难点：MenuTreeVO 多 children 字段

`MenuTreeVO` 比 `Menu` 多一个 `children` 字段（树形结构）。`Menu` 实体没有 children。如果直接映射，`children` 会是 null，后续 `buildTree` 里 `child.setChildren(...)` 虽然能赋值，但分组逻辑依赖每个 VO 初始有空 list。

看现有 `toMenuTreeVO`：
```java
MenuTreeVO vo = new MenuTreeVO();
vo.setId(menu.getId());
// ... 11 行
vo.setChildren(new ArrayList<>());   // ← 初始化空 list
return vo;
```

→ 用 `@AfterMapping` 在映射完成后补 children 初始化。

### 5.2 MenuConverter 接口

`kunlun-auth/src/main/java/com/kunlun/auth/converter/MenuConverter.java`：

```java
package com.kunlun.auth.converter;

import com.kunlun.auth.model.dto.MenuCreateDTO;
import com.kunlun.auth.model.entity.Menu;
import com.kunlun.auth.model.vo.MenuTreeVO;
import com.kunlun.common.mybatis.converter.BaseConverter;
import org.mapstruct.AfterMapping;
import org.mapstruct.Mapper;
import org.mapstruct.MappingTarget;
import org.mapstruct.factory.Mappers;

import java.util.ArrayList;

/**
 * 菜单对象映射
 *
 * ⚠️ extends BaseConverter<MenuCreateDTO, Menu>
 *    → toEntity/toDto/集合/partialUpdate/clone 已继承
 *    → 本接口只写 Menu 特有的：toTreeVO + @AfterMapping 初始化 children
 *
 * ⚠️ MenuTreeVO 多 children 字段（Menu 没有）→ @AfterMapping 初始化空 list
 */
@Mapper
public interface MenuConverter extends BaseConverter<MenuCreateDTO, Menu> {

    MenuConverter INSTANCE = Mappers.getMapper(MenuConverter.class);

    /**
     * Entity → 树形 VO — Menu 特有
     * 字段同名直接拷贝，children 由 @AfterMapping 补
     */
    MenuTreeVO toTreeVO(Menu menu);

    /**
     * 映射完成后初始化 children 为空 list
     * @AfterMapping 标注的方法会在 toTreeVO 生成代码的最后被调用
     *
     * ⚠️ 注意参数类型是 MenuTreeVO（与 toTreeVO 的返回类型一致）
     *    → @AfterMapping 钩在 toTreeVO 上，不影响 toEntity/toDto
     */
    @AfterMapping
    default void initChildren(@MappingTarget MenuTreeVO vo) {
        vo.setChildren(new ArrayList<>());
    }
}
```

### 5.3 MenuServiceImpl 改造

```java
// 原来（getMenuTree 里）：
List<MenuTreeVO> voList = allMenus.stream()
        .map(this::toMenuTreeVO)
        .toList();

// 改成（toTreeVO 子类自声明，@AfterMapping 自动初始化 children）：
List<MenuTreeVO> voList = allMenus.stream()
        .map(MenuConverter.INSTANCE::toTreeVO)
        .toList();

// 原来（createMenu 里手写 new Menu() + setter）：
Menu menu = new Menu();
menu.setParentId(dto.getParentId());
menu.setAncestors(ancestors);   // ← Service 算的
menu.setMenuName(dto.getMenuName());
menu.setMenuCode(dto.getMenuCode());
menu.setMenuType(dto.getMenuType());
menu.setPath(dto.getPath());
menu.setComponent(dto.getComponent());
menu.setIcon(dto.getIcon());
menu.setVisible(dto.getVisible());
menu.setStatus(0);               // ← 默认值
menu.setPermission(dto.getPermission());

// 改成：
Menu menu = MenuConverter.INSTANCE.toEntity(dto);
menu.setAncestors(ancestors);   // 计算字段 → Service 补
menu.setStatus(0);               // 默认值 → Service 补
```

### 5.4 删掉 toMenuTreeVO 私有方法

`MenuServiceImpl` 的 `private MenuTreeVO toMenuTreeVO(Menu menu)` 整段删除。

### 5.5 MenuController.updateMenu 改造

```java
// 原来：
Menu menu = new Menu();
menu.setId(id);
menu.setParentId(dto.getParentId());
// ... 9 行 setter
menuService.updateById(menu);

// 改成：
Menu menu = MenuConverter.INSTANCE.toEntity(dto);
menu.setId(id);   // 路径参数 id，DTO 里没有 → Service 补
menuService.updateById(menu);
```

---

## 六、RoleConverter（纯继承，最简单）

### 6.1 RoleConverter 接口

`kunlun-auth/src/main/java/com/kunlun/auth/converter/RoleConverter.java`：

```java
package com.kunlun.auth.converter;

import com.kunlun.auth.model.dto.RoleCreateDTO;
import com.kunlun.auth.model.entity.Role;
import com.kunlun.common.mybatis.converter.BaseConverter;
import org.mapstruct.Mapper;
import org.mapstruct.factory.Mappers;

/**
 * 角色对象映射 — 纯继承基类，无特有逻辑
 *
 * ⚠️ extends BaseConverter<RoleCreateDTO, Role>
 *    → toEntity/toDto/集合/partialUpdate/clone 全部继承
 *
 * ⚠️ Role 暂无独立 VO（接口直接返回 Entity），所以没有 toVO 方法
 *    → 以后若有 RoleVO，子类加 toVO(Role) 方法即可
 */
@Mapper
public interface RoleConverter extends BaseConverter<RoleCreateDTO, Role> {

    RoleConverter INSTANCE = Mappers.getMapper(RoleConverter.class);
}
```

### 6.2 RoleServiceImpl.createRole 改造

```java
// 原来：
Role role = new Role();
role.setRoleName(dto.getRoleName());
role.setRoleCode(dto.getRoleCode());
role.setRemark(dto.getRemark());
role.setStatus(0);

// 改成：
Role role = RoleConverter.INSTANCE.toEntity(dto);
role.setStatus(0);   // 默认值 → Service 补
```

### 6.3 RoleController.updateRole 改造

```java
// 原来：
Role role = new Role();
role.setId(id);
role.setRoleName(dto.getRoleName());
role.setRoleCode(dto.getRoleCode());
role.setRemark(dto.getRemark());

// 改成：
Role role = RoleConverter.INSTANCE.toEntity(dto);
role.setId(id);   // 路径参数 → Service 补
```

---

## 七、UserConverter（字段不同名 + 两种 VO）

### 7.1 难点：LoginVO / UserInfoVO 字段与 User 不同名

```
LoginVO.userId    ← User.id        （不同名）
LoginVO.userName  ← User.realName  （不同名）
LoginVO.tenantId  ← User.tenantId  （同名）
LoginVO.token     ← （非实体字段，来自 JWT，Service 补）

UserInfoVO.userId    ← User.id
UserInfoVO.userName  ← User.realName
UserInfoVO.loginName ← User.username  （不同名）
UserInfoVO.tenantId  ← User.tenantId
UserInfoVO.roles       ← （子查询，Service 补）
UserInfoVO.permissions ← （子查询，Service 补）
```

→ 用 `@Mapping(source = "...", target = "...")` 声明不同名映射；非实体字段不在 Converter 里处理，Service 调完 Converter 再 set。

⚠️ 两参数的好处：User 有两种 VO（LoginVO + UserInfoVO），都在子类自由声明 `toLoginVO` + `toUserInfoVO`，基类完全不管 VO —— 不用像三参数那样纠结 V 绑哪个。

### 7.2 UserConverter 接口

`kunlun-auth/src/main/java/com/kunlun/auth/converter/UserConverter.java`：

```java
package com.kunlun.auth.converter;

import com.kunlun.auth.model.dto.RegisterDTO;
import com.kunlun.auth.model.entity.User;
import com.kunlun.auth.model.vo.LoginVO;
import com.kunlun.auth.model.vo.UserInfoVO;
import com.kunlun.common.mybatis.converter.BaseConverter;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.factory.Mappers;

/**
 * 用户对象映射
 *
 * ⚠️ extends BaseConverter<RegisterDTO, User>
 *    → toEntity/toDto/集合/partialUpdate/clone 已继承
 *    → 本接口特有：toLoginVO + toUserInfoVO（User 有两种 VO，都子类自声明）
 *
 * ⚠️ 字段不同名用 @Mapping(source, target) 声明
 * ⚠️ 非实体字段（token / roles / permissions）不在 Converter 处理 → Service 补
 * ⚠️ 密码加密不在 Converter 处理 → Service 调完 Converter 再覆盖 password
 */
@Mapper
public interface UserConverter extends BaseConverter<RegisterDTO, User> {

    UserConverter INSTANCE = Mappers.getMapper(UserConverter.class);

    /**
     * 登录返回 VO — token 由 Service 补
     * @Mapping(source = "id", target = "userId")      → User.id → LoginVO.userId
     * @Mapping(source = "realName", target = "userName") → User.realName → LoginVO.userName
     * token 字段不映射（source 没有对应）→ 默认 null → Service set
     */
    @Mapping(source = "id", target = "userId")
    @Mapping(source = "realName", target = "userName")
    LoginVO toLoginVO(User user);

    /**
     * 用户信息 VO — roles/permissions 由 Service 补
     */
    @Mapping(source = "id", target = "userId")
    @Mapping(source = "realName", target = "userName")
    UserInfoVO toUserInfoVO(User user);
}
```

### 7.3 UserServiceImpl.login 改造

```java
// 原来：
LoginVO vo = new LoginVO();
vo.setToken(token);
vo.setUserId(user.getId());
vo.setUserName(user.getRealName());
vo.setTenantId(user.getTenantId());
return vo;

// 改成：
LoginVO vo = UserConverter.INSTANCE.toLoginVO(user);
vo.setToken(token);   // JWT 非实体字段 → Service 补
return vo;
```

### 7.4 UserServiceImpl.getUserInfo 改造

```java
// 原来：
UserInfoVO vo = new UserInfoVO();
vo.setUserId(user.getId());
vo.setUserName(user.getRealName());
vo.setTenantId(user.getTenantId());
vo.setLoginName(user.getUsername());
vo.setRoles(roles.stream().map(Role::getRoleCode).toList());
vo.setPermissions(permissions);
return vo;

// 改成：
UserInfoVO vo = UserConverter.INSTANCE.toUserInfoVO(user);
vo.setRoles(roles.stream().map(Role::getRoleCode).toList());   // 聚合字段 → Service 补
vo.setPermissions(permissions);                                 // 聚合字段 → Service 补
return vo;
```

### 7.5 UserServiceImpl.register 改造

```java
// 原来：
User user = new User();
user.setUsername(dto.getUsername());
user.setPassword(BCrypt.hashpw(dto.getPassword()));
user.setRealName(dto.getRealName());
user.setPhone(dto.getPhone());
user.setStatus(0);

// 改成：
User user = UserConverter.INSTANCE.toEntity(dto);
user.setPassword(BCrypt.hashpw(dto.getPassword()));   // 加密 → Service 补（覆盖 Converter 拷贝的明文）
user.setStatus(0);                                      // 默认值 → Service 补
```

### 7.6 代码逐段解释

- `@Mapping(source = "id", target = "userId")` → 告诉 MapStruct「从源对象的 `id` 字段取值，赋给目标对象的 `userId` 字段」
- Converter 只做**纯数据搬运**（同名直接拷、不同名按 `@Mapping` 搬），**不做任何业务判断**
- 业务字段（token、roles、permissions、加密密码、默认值、计算字段）由 Service 在 Converter 之后补充 → 职责清晰，Converter 可复用、可单测
- 两种 VO 各一个方法（`toLoginVO` / `toUserInfoVO`），各自带 `@Mapping` —— 这正是两参数设计的价值，VO 自由声明

---

## 八、CLAUDE.md 规则更新

### 8.1 新增规则7：对象映射必须用 MapStruct

在「代码规范」段，规则6 之后加：

```markdown
### 规则7：对象映射必须用 MapStruct，禁止手写逐字段 setter

```
禁止手写 vo.setXxx(e.getXxx()) 逐字段映射 → 用 MapStruct Converter 接口

禁止：
  ❌ TenantVO vo = new TenantVO();
     vo.setId(tenant.getId());
     vo.setTenantName(tenant.getTenantName());
     // ... 一堆 setter
  ❌ 更新场景一堆 if (isNotEmpty(dto.getXxx)) tenant.setXxx(...) → 用 toUpdateEntity 一行覆盖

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

### 8.2 model 包规范补充

「服务模块 model 包规范」段末尾补一句：

```markdown
⚠️ Converter 不属于 model 包：
  Converter 是服务层设施 → 放 com.kunlun.xxx.converter（与 controller/service/mapper 平级）
  基类 BaseConverter 在 kunlun-common-mybatis（和 BaseEntity/BaseCriteria 同模块）
  model 包仍是 4 个子包（entity/dto/criteria/vo），converter 不挤进来 → 「不该有第 5 种包」不变
```

### 8.3 各模块单一职责补充

「各模块单一职责」段的 kunlun-common-mybatis 描述补充：

```markdown
kunlun-common-mybatis → 只管 BaseEntity / BaseService / 租户拦截器 / 数据库常量 / 状态枚举 / BaseCriteria / QueryBuilder / BaseConverter
```

---

## 九、验证方式

### 9.1 编译

```bash
mvn clean compile
```

预期：
- 编译通过，无报错
- `target/classes` 下生成 `XxxConverterImpl.class`（MapStruct 生成的实现类）
  - `com/kunlun/common/mybatis/converter/` —— BaseConverter 是接口，不生成 Impl
  - `com/kunlun/base/converter/TenantConverterImpl.class`
  - `com/kunlun/auth/converter/MenuConverterImpl.class`
  - `com/kunlun/auth/converter/RoleConverterImpl.class`
  - `com/kunlun/auth/converter/UserConverterImpl.class`

### 9.2 验证映射正确性

启动 kunlun-auth，调接口确认返回的 VO 字段值正确：

- `POST /auth/register` → 注册成功（密码已加密）
- `POST /auth/login` → 返回 LoginVO，token/userId/userName/tenantId 都有值
- `GET /auth/user/info` → 返回 UserInfoVO，userId/userName/loginName/tenantId/roles/permissions 都有值
- `GET /menu/tree` → 返回菜单树，children 正确嵌套
- `PUT /tenant/{id}` → 更新租户，只覆盖传入字段（toUpdateEntity 非空覆盖）

### 9.3 常见编译错误排查

| 错误 | 原因 | 解决 |
|------|------|------|
| `XxxConverterImpl 未实现抽象方法` | MapStruct 没生成实现类 | 检查 annotationProcessorPaths 是否配在父 POM |
| `找不到 getter/setter` | Lombok 没在 MapStruct 前跑 | 检查 annotationProcessorPaths 顺序：lombok 在前 |
| `Unmapped target property: xxx` | 目标有字段但 source 没有 | 加 `@Mapping` 或确认字段是否该由 Service 补 |
| `lombok-mapstruct-binding 找不到` | 没加桥接依赖 | 父 POM annotationProcessorPaths 加 lombok-mapstruct-binding |
| `BaseConverter 无法 getMapper` | 在基类写了 INSTANCE | 删掉，INSTANCE 只放子 Converter |
| `toEntity/toDto 继承方法没生效` | 子接口没加 @Mapper 或泛型实参写错 | 确认 @Mapper + extends BaseConverter<具体D,具体E> |
| `partialUpdate 生成报错` | DeepClone/NullValuePropertyMappingStrategy 未导入 | 确认 import org.mapstruct.control.DeepClone 和 NullValuePropertyMappingStrategy |

---

## 十、下一步预告

- **步骤21**：组织架构（Org）模块 — 部门/班级树，复用 BaseEntity + @Query + BaseConverter 全套
- 或：平台支撑服务 kunlun-platform
- 或：API 网关 kunlun-gateway

---

## 附：文件清单

```
新增：
  kunlun-common/kunlun-common-mybatis/src/main/java/com/kunlun/common/mybatis/converter/BaseConverter.java
  kunlun-base/src/main/java/com/kunlun/base/converter/TenantConverter.java
  kunlun-auth/src/main/java/com/kunlun/auth/converter/MenuConverter.java
  kunlun-auth/src/main/java/com/kunlun/auth/converter/RoleConverter.java
  kunlun-auth/src/main/java/com/kunlun/auth/converter/UserConverter.java

修改：
  pom.xml                              ← 加 maven-compiler-plugin annotationProcessorPaths
  kunlun-auth/pom.xml                  ← 加 mapstruct 依赖
  kunlun-base/pom.xml                  ← 加 mapstruct 依赖
  kunlun-base/.../TenantServiceImpl.java ← 删 toTenantVO，createTenant/updateTenant 用 Converter
  kunlun-auth/.../MenuServiceImpl.java    ← 删 toMenuTreeVO，createMenu 用 Converter
  kunlun-auth/.../MenuController.java     ← updateMenu 用 Converter
  kunlun-auth/.../RoleServiceImpl.java   ← createRole 用 Converter
  kunlun-auth/.../RoleController.java    ← updateRole 用 Converter
  kunlun-auth/.../UserServiceImpl.java    ← register/login/getUserInfo 用 Converter
  CLAUDE.md                             ← 新增规则7 + model 包规范补充 + mybatis 职责补充
```
