package com.kunlun.common.swagger.constant;

/**
 * API 文档常量 — Knife4j/OpenAPI 的文档元信息
 *
 * 常量跟着职责走（规则5）：
 *   这个类只放"API 文档相关"的常量（标题/描述/版本）
 *   授权 Header 名 → 复用 SecurityConstant.HEADER_AUTHORIZATION（不在这里重复定义）
 *
 * ⚠️ 为什么标题/版本要抽成常量？
 *   OpenAPI Bean 里要用 → 业务里可能也要展示版本号 → 抽常量统一管理
 *   → 改文档标题只改一处，不散落在代码里
 */
public final class SwaggerConstant {

    /** 文档标题 */
    public static final String DOC_TITLE = "昆仑 SaaS 平台 API";

    /** 文档描述 */
    public static final String DOC_DESCRIPTION = "昆仑校园 SaaS 平台后端接口文档";

    /** 文档版本 */
    public static final String DOC_VERSION = "1.0.0";

    /** 授权方案名 — Knife4j 全局授权的标识（SecurityScheme 的 key，和 Header 名一致） */
    public static final String SECURITY_SCHEME = "Authorization";

    // ===== 禁止实例化 =====

    private SwaggerConstant() {
    }
}
