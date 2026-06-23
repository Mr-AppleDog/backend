package com.kunlun.auth.converter;

import com.kunlun.auth.model.dto.MenuCreateDTO;
import com.kunlun.auth.model.entity.Menu;
import com.kunlun.auth.model.vo.MenuTreeVO;
import com.kunlun.common.mybatis.converter.BaseConverter;
import org.mapstruct.AfterMapping;
import org.mapstruct.Mapper;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;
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
 *
 * ⚠️ unmapped 策略在 @Mapper 注解上声明（-A 选项会被 javac 丢弃，注解属性可靠生效）
 */
@Mapper(unmappedTargetPolicy = ReportingPolicy.IGNORE, unmappedSourcePolicy = ReportingPolicy.IGNORE)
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
