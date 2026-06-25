package com.kunlun.auth.service.impl;

import com.kunlun.auth.api.dto.TenantInitDTO;
import com.kunlun.auth.converter.TenantUserConverter;
import com.kunlun.auth.mapper.MenuMapper;
import com.kunlun.auth.model.dto.AssignMenuDTO;
import com.kunlun.auth.model.entity.Menu;
import com.kunlun.auth.model.entity.TenantRole;
import com.kunlun.auth.model.entity.TenantUser;
import com.kunlun.auth.service.TenantRoleService;
import com.kunlun.auth.service.TenantInitService;
import com.kunlun.auth.service.TenantUserService;
import com.kunlun.common.mybatis.constant.MybatisConstant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 初始化租户管理员 — 开通流程的 auth 侧
 *
 * ⚠️ 被 Feign 调用（base 侧），无登录上下文：
 *   - user/role/menu 的 tenantId 显式 set（不依赖 SecurityUtils）
 *   - AutoFillMetaObjectHandler 用 strictInsertFill（只在 null 时填）→ 显式 set 的值不被覆盖
 *   - TenantLineHandlerImpl 见 tenantId==null → ignoreTable 放行 → 拦截器不注入 tenant_id → 实体自身字段生效
 *
 * ⚠️ @Transactional → 建 user/role/菜单/分配 多表操作需事务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TenantInitServiceImpl implements TenantInitService {

    private final TenantUserService tenantUserService;
    private final TenantRoleService tenantRoleService;
    private final MenuMapper menuMapper;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long initTenant(TenantInitDTO dto) {
        Long tenantId = dto.getTenantId();

        // ① 建管理员用户（显式 setTenantId；密码 Service 加密覆盖 Converter 拷贝的明文，规则7）
        TenantUser user = TenantUserConverter.INSTANCE.toEntity(dto);
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setStatus(0);
        user.setTenantId(tenantId);
        tenantUserService.save(user);

        // ② 建默认 ADMIN 角色（显式 setTenantId）
        TenantRole role = new TenantRole();
        role.setRoleName("管理员");
        role.setRoleCode("ADMIN");
        role.setStatus(0);
        role.setTenantId(tenantId);
        tenantRoleService.save(role);

        // ③ 复制平台菜单模板到租户（保持树结构，重设 parentId/ancestors/tenantId）
        List<Long> newMenuIds = copyTemplateMenus(tenantId);

        // ④ 管理员角色分配全部新菜单（AssignMenuDTO 只 menuIds，roleId 路径传 → assignMenus(roleId, dto)）
        AssignMenuDTO assignMenu = new AssignMenuDTO();
        assignMenu.setMenuIds(newMenuIds);
        tenantRoleService.assignMenus(role.getId(), assignMenu);

        // ⑤ 用户分配管理员角色
        tenantRoleService.assignRoleToUser(user.getId(), role.getId());

        log.info("租户管理员初始化完成 tenantId={}, userId={}", tenantId, user.getId());
        return user.getId();
    }

    /**
     * 复制平台菜单模板（tenant_id=0）到新租户
     * 维护 旧id→新id 映射，重设 parentId/ancestors/tenantId
     *
     * ⚠️ 模板按 parent_id, sort 排序 → 父先于子处理 → idMap 必有父的新 id
     * ⚠️ ancestors：根节点 = "0"；子节点 = 父的ancestors + "," + 父的新id
     *
     * ⚠️ 用局部 Map 维护映射（不挂实例字段）— 本类是 Spring 单例，实例字段会被并发注册请求互相污染；
     *    局部 Map 仅本次调用有效，无并发问题（文档 3.24 注：与实例字段写法效果等价，本实现取无状态版本）
     */
    private List<Long> copyTemplateMenus(Long tenantId) {
        List<Menu> templates = menuMapper.selectTemplateMenus();
        List<Long> newMenuIds = new ArrayList<>();
        Map<Long, Long> idMap = new HashMap<>();            // 旧id → 新id
        Map<Long, String> ancestorsMap = new HashMap<>();  // 旧id → 复制后的 ancestors（供子节点查父）

        for (Menu t : templates) {
            Menu copy = new Menu();
            copy.setMenuName(t.getMenuName());
            copy.setMenuCode(t.getMenuCode());
            copy.setMenuType(t.getMenuType());
            copy.setPath(t.getPath());
            copy.setComponent(t.getComponent());
            copy.setIcon(t.getIcon());
            copy.setVisible(t.getVisible());
            copy.setStatus(t.getStatus());
            copy.setPermission(t.getPermission());
            copy.setSort(t.getSort());
            copy.setTenantId(tenantId);            // 显式 set，AutoFill 不覆盖

            // 重设树形关系
            Long oldParentId = t.getParentId();
            if (oldParentId == null || MybatisConstant.ROOT_PARENT_ID.equals(oldParentId)) {
                // 根节点
                copy.setParentId(MybatisConstant.ROOT_PARENT_ID);
                copy.setAncestors(MybatisConstant.ROOT_ANCESTORS);
            } else {
                Long newParentId = idMap.get(oldParentId);
                copy.setParentId(newParentId);
                // ancestors = 父的ancestors + "," + 父的新id（父已处理 → 排序保证）
                String parentAncestors = ancestorsMap.get(oldParentId);
                copy.setAncestors(parentAncestors + "," + newParentId);
            }

            menuMapper.insert(copy);

            idMap.put(t.getId(), copy.getId());
            ancestorsMap.put(t.getId(), copy.getAncestors());   // 供子节点查父 ancestors
            newMenuIds.add(copy.getId());
        }
        return newMenuIds;
    }
}
