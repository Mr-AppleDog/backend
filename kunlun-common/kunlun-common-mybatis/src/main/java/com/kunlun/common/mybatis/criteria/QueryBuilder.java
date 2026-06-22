package com.kunlun.common.mybatis.criteria;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.kunlun.common.mybatis.annotation.Query;
import com.kunlun.common.mybatis.annotation.QueryOrder;
import com.kunlun.common.mybatis.annotation.QueryOrders;
import com.kunlun.common.mybatis.enums.QueryType;

import java.lang.reflect.Field;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 条件查询构建器 — 把 Criteria 对象自动转换为 QueryWrapper
 *
 * 核心用法：
 *   UserCriteria criteria = new UserCriteria();
 *   criteria.setStatus(0);
 *   criteria.setRealName("张");
 *   QueryWrapper<User> wrapper = QueryBuilder.build(criteria);
 *   // → 自动生成：WHERE status = 0 AND real_name LIKE '%张%' AND tenant_id = ?
 *
 * ⚠️ 自动跳过 null/blank：
 *   criteria.setRealName(null) → 不拼 LIKE → 其他条件正常
 *   criteria.setRealName("") → 不拼 LIKE → 不会变成 WHERE real_name LIKE '%%'
 *   → 由 @Query(ignoreNull=true, ignoreBlank=true) 控制
 *
 * ⚠️ BETWEEN 配对逻辑：
 *   同 column 的两个 @Query(type=BETWEEN) 字段自动配对
 *   → createTimeStart + createTimeEnd → BETWEEN create_time BETWEEN start AND end
 *   → start 或 end 为 null → 不拼 BETWEEN（跳过）
 *
 * ⚠️ IS_NULL / IS_NOT_NULL 特殊处理：
 *   字段值为 Boolean true 时才拼条件，false/null 时跳过
 *   → criteria.setHasEmail(true) → WHERE email IS NOT NULL
 *   → criteria.setHasEmail(false) → 不拼条件
 *
 * ⚠️ 使用 Hutool 判空（规则4）：
 *   ObjectUtil.isNull(value) → 不手写 value != null
 *   StrUtil.isBlank(strValue) → 不手写 str != null && str.trim().isEmpty()
 *   CollUtil.isNotEmpty(collection) → 不手写 collection != null && !collection.isEmpty()
 */
public class QueryBuilder {

    /**
     * 构建 QueryWrapper — 从 Criteria 的 @Query 注解自动生成条件
     *
     * @param criteria 查询条件对象（extends BaseCriteria<T>）
     * @return QueryWrapper<T> — 可直接用于 MyBatis-Plus 查询
     */
    public static <T> QueryWrapper<T> build(BaseCriteria<T> criteria) {
        Class<T> entityClass = criteria.getEntityClass();
        QueryWrapper<T> wrapper = new QueryWrapper<>();

        // 1. 先扫描所有 @Query 字段，按类型分组
        Map<String, List<FieldValue>> betweenGroups = new LinkedHashMap<>();
        List<FieldValue> normalFields = new ArrayList<>();

        for (Field field : criteria.getClass().getDeclaredFields()) {
            Query query = field.getAnnotation(Query.class);
            if (query == null) continue;   // 没有 @Query 注解 → 跳过

            field.setAccessible(true);
            Object value;
            try {
                value = field.get(criteria);
            } catch (IllegalAccessException e) {
                continue;   // 反射失败 → 跳过（不应该发生）
            }

            // 列名映射：不写 column → 自动驼峰转下划线
            String column = StrUtil.isNotBlank(query.column())
                    ? query.column()
                    : StrUtil.toUnderlineCase(field.getName());

            // 空值跳过检查
            if (query.ignoreNull() && ObjectUtil.isNull(value)) continue;
            if (query.ignoreBlank() && value instanceof String
                    && StrUtil.isBlank((String) value)) continue;

            FieldValue fv = new FieldValue(field, query, column, value);

            // BETWEEN 需配对 → 先收集，后面统一处理
            if (query.type() == QueryType.BETWEEN) {
                betweenGroups.computeIfAbsent(column, k -> new ArrayList<>()).add(fv);
            } else {
                normalFields.add(fv);
            }
        }

        // 2. 拼普通条件
        for (FieldValue fv : normalFields) {
            applyCondition(wrapper, fv);
        }

        // 3. 拼 BETWEEN 条件（配对处理）
        for (Map.Entry<String, List<FieldValue>> entry : betweenGroups.entrySet()) {
            String column = entry.getKey();
            List<FieldValue> pairs = entry.getValue();
            if (pairs.size() == 2) {
                // 有 start + end → BETWEEN
                Object start = pairs.get(0).value;
                Object end = pairs.get(1).value;
                if (ObjectUtil.isNotNull(start) && ObjectUtil.isNotNull(end)) {
                    wrapper.between(column, start, end);
                } else if (ObjectUtil.isNotNull(start)) {
                    // 只有 start → GE（>= start）
                    wrapper.ge(column, start);
                } else if (ObjectUtil.isNotNull(end)) {
                    // 只有 end → LE（<= end）
                    wrapper.le(column, end);
                }
            } else if (pairs.size() == 1) {
                // 只有一个 → GE 或 LE（看字段名包含 start 还是 end）
                Object val = pairs.get(0).value;
                if (ObjectUtil.isNotNull(val)) {
                    String fieldName = pairs.get(0).field.getName();
                    if (StrUtil.containsIgnoreCase(fieldName, "start")
                            || StrUtil.containsIgnoreCase(fieldName, "begin")
                            || StrUtil.containsIgnoreCase(fieldName, "from")) {
                        wrapper.ge(column, val);
                    } else {
                        wrapper.le(column, val);
                    }
                }
            }
        }

        // 4. 拼 ORDER BY — 从 @QueryOrder 类注解读取排序规则
        QueryOrder[] orders = criteria.getClass().getAnnotationsByType(QueryOrder.class);
        for (QueryOrder order : orders) {
            if (order.desc()) {
                wrapper.orderByDesc(order.column());
            } else {
                wrapper.orderByAsc(order.column());
            }
        }

        return wrapper;
    }

    /**
     * 拼单个条件到 QueryWrapper
     */
    private static <T> void applyCondition(QueryWrapper<T> wrapper, FieldValue fv) {
        switch (fv.query.type()) {
            case EQ:
                wrapper.eq(fv.column, fv.value);
                break;
            case NE:
                wrapper.ne(fv.column, fv.value);
                break;
            case LIKE:
                wrapper.like(fv.column, fv.value);
                break;
            case LIKE_LEFT:
                wrapper.likeLeft(fv.column, fv.value);
                break;
            case LIKE_RIGHT:
                wrapper.likeRight(fv.column, fv.value);
                break;
            case IN:
                if (fv.value instanceof Collection && CollUtil.isNotEmpty((Collection) fv.value)) {
                    wrapper.in(fv.column, (Collection) fv.value);
                }
                break;
            case GE:
                wrapper.ge(fv.column, fv.value);
                break;
            case LE:
                wrapper.le(fv.column, fv.value);
                break;
            case GT:
                wrapper.gt(fv.column, fv.value);
                break;
            case LT:
                wrapper.lt(fv.column, fv.value);
                break;
            case IS_NULL:
                if (Boolean.TRUE.equals(fv.value)) {
                    wrapper.isNull(fv.column);
                }
                break;
            case IS_NOT_NULL:
                if (Boolean.TRUE.equals(fv.value)) {
                    wrapper.isNotNull(fv.column);
                }
                break;
            default:
                break;
        }
    }

    /**
     * 内部数据结构 — 存储字段 + 注解 + 列名 + 值
     */
    private static class FieldValue {
        final Field field;
        final Query query;
        final String column;
        final Object value;

        FieldValue(Field field, Query query, String column, Object value) {
            this.field = field;
            this.query = query;
            this.column = column;
            this.value = value;
        }
    }
}
