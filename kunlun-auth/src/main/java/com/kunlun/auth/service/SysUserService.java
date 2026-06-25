package com.kunlun.auth.service;

import com.kunlun.auth.model.criteria.SysUserCriteria;
import com.kunlun.auth.model.dto.RegisterDTO;
import com.kunlun.auth.model.dto.UserUpdateDTO;
import com.kunlun.auth.model.entity.SysUser;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.mybatis.service.BaseService;

import java.util.List;

/**
 * 平台用户服务 — 操作 sys_user / sys_user_role 平台表
 *
 * ⚠️ 同构 TenantUserService 的「用户管理」部分（list/create/update/assignRoles/resetPassword/getRoleIds）；
 *   不含 login/register（认证留 TenantUserService，平台登录走 UserDetailsServiceImpl.loadPlatform）。
 *   get(id)/delete(id) 用 BaseService 继承的 getById/removeById，Controller 直接调。
 *
 * ⚠️ 设计文档 §2.4：先复制两套，跑通后抽 AbstractRbacService（本 hotfix 不抽，同构复制）
 */
public interface SysUserService extends BaseService<SysUser> {

    /** 平台用户列表查询 — Criteria + 分页 */
    PageResult<SysUser> listUsers(SysUserCriteria criteria, int pageNum, int pageSize);

    /** 创建平台用户 — 返回新用户ID（username 全局唯一） */
    Long createUser(RegisterDTO dto);

    /** 更新平台用户（不含密码） */
    void updateUser(Long id, UserUpdateDTO dto);

    /** 获取平台用户已分配的角色ID列表（查 sys_user_role → sys_role.id） */
    List<Long> getRoleIds(Long userId);

    /** 给平台用户分配角色（全量覆盖，操作 sys_user_role） */
    void assignRoles(Long userId, List<Long> roleIds);

    /** 重置平台用户密码 */
    void resetPassword(Long userId, String newPassword);
}
