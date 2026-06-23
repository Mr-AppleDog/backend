package com.kunlun.base.service;

import com.kunlun.base.model.criteria.TenantCriteria;
import com.kunlun.base.model.dto.TenantCreateDTO;
import com.kunlun.base.model.dto.TenantRegisterDTO;
import com.kunlun.base.model.dto.TenantUpdateDTO;
import com.kunlun.base.model.entity.Tenant;
import com.kunlun.base.model.vo.TenantVO;
import com.kunlun.common.core.response.PageResult;
import com.kunlun.common.mybatis.service.BaseService;

/**
 * 租户服务接口
 */
public interface TenantService extends BaseService<Tenant> {

    /** 创建租户 → 返回新租户ID */
    Long createTenant(TenantCreateDTO dto);

    /**
     * 租户自助注册（公开流程）— 建租户(无套餐) + Feign 调 auth 初始化管理员(手机号即账号)
     * @return 新租户ID
     */
    Long registerTenant(TenantRegisterDTO dto);

    /** 更新租户信息 */
    void updateTenant(TenantUpdateDTO dto);

    /** 暂停租户 → 禁止该租户所有用户访问 */
    void suspendTenant(Long tenantId);

    /** 恢复租户 → 从暂停恢复为正常 */
    void resumeTenant(Long tenantId);

    /** 分页查询租户列表（平台管理员用） */
    PageResult<TenantVO> listTenants(TenantCriteria criteria, int pageNum, int pageSize);

    /** 查询租户详情 */
    TenantVO getTenantDetail(Long id);
}
