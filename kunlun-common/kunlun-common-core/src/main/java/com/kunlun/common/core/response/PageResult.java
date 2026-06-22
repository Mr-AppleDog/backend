package com.kunlun.common.core.response;

import lombok.Data;

import java.util.List;

@Data
public class PageResult<T> {

    /** 数据列表 */
    private List<T> list;

    /** 总条数 — 前端分页组件需要这个值计算总页数 */
    private long total;

    /** 当前页码 */
    private int page;

    /** 每页条数 */
    private int pageSize;

    /**
     * 构建分页结果
     *
     * @param list     当前页的数据列表
     * @param total    总条数
     * @param page     当前页码（从1开始）
     * @param pageSize 每页条数
     */
    public static <T> PageResult<T> of(List<T> list, long total, int page, int pageSize) {
        PageResult<T> result = new PageResult<>();
        result.setList(list);
        result.setTotal(total);
        result.setPage(page);
        result.setPageSize(pageSize);
        return result;
    }

    /**
     * 快捷方式 — 直接返回 Result<PageResult<T>>
     *
     * Controller 里最常用的写法：
     *   return PageResult.asResult(list, total, page, pageSize);
     */
    public static <T> Result<PageResult<T>> asResult(List<T> list, long total, int page, int pageSize) {
        return Result.success(PageResult.of(list, total, page, pageSize));
    }
}
