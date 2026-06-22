package com.kunlun.common.log.enums;

/**
 * 操作类型枚举 — @AuditLog 的 type 属性用它
 *
 * ⚠️ 这个枚举不实现 IErrorCode！
 *   IErrorCode 是"错误码接口"（getCode/getMsg），操作类型不是错误码
 *   OperationType 是"操作分类"（getDesc）→ 语义完全不同 → 普通枚举即可
 *   枚举跟着职责走（规则5）：操作类型归 log 模块
 *
 * desc 字段：操作的中文名，写进日志让人能看懂（如 INSERT → "新增"）
 */
public enum OperationType {

    /** 其他 */
    OTHER("其他"),
    /** 查询 */
    QUERY("查询"),
    /** 新增 */
    INSERT("新增"),
    /** 修改 */
    UPDATE("修改"),
    /** 删除 */
    DELETE("删除"),
    /** 导出 */
    EXPORT("导出"),
    /** 导入 */
    IMPORT("导入"),
    /** 登录 */
    LOGIN("登录"),
    /** 登出 */
    LOGOUT("登出"),
    /** 授权（分配角色/权限） */
    GRANT("授权");

    private final String desc;

    OperationType(String desc) {
        this.desc = desc;
    }

    public String getDesc() {
        return desc;
    }
}
