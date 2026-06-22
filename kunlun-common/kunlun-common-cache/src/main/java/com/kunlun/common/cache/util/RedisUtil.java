package com.kunlun.common.cache.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import com.kunlun.common.cache.constant.CacheConstant;
import com.kunlun.common.security.context.SecurityContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Redis 工具类 — 封装 RedisTemplate 常用操作 + 租户隔离 key
 *
 * 为什么要有 RedisUtil？
 *   1. 简化调用 → redisTemplate.opsForValue().set(...) 太长 → 封装成 set(...)
 *   2. 统一租户隔离 → 业务代码调用 setWithTenant(key, value) → 自动拼租户前缀
 *      业务代码不用关心"当前是哪个租户"、"前缀怎么拼"
 *   3. 统一时间单位 → 所有 expire 都用秒，调用方传错单位的风险消除
 *
 * ⚠️ 方法分三类：
 *   1. 通用 key 操作 → expire / hasKey / delete（不区分租户）
 *   2. String 操作  → set / get / increment（key 调用方完全自定义）
 *   3. 租户版操作   → setWithTenant / getWithTenant（自动拼租户前缀）
 *   4. Hash/Set 操作 → hSet/hGet / sAdd/sMembers
 *
 * ⚠️ 租户版 key 的拼接规则（核心，见 buildTenantKey）：
 *   有租户上下文 → kunlun:tenant:{tenantId}:{业务key}
 *   无租户上下文 → kunlun:global:{业务key}
 *
 * @Component → Spring 管理 → 调用方用 @Autowired / 构造器注入 RedisUtil
 * @RequiredArgsConstructor → Lombok 生成构造器 → 自动注入 redisTemplate
 */
@Component
@RequiredArgsConstructor
public class RedisUtil {

    private final RedisTemplate<String, Object> redisTemplate;

    // ============================================================
    // 一、租户隔离 key 拼接（核心）
    // ============================================================

    /**
     * 构建租户隔离 key — 所有 WithTenant 方法的内部入口
     *
     * 拼接规则：
     *   SecurityContext 有 tenantId → kunlun:tenant:{tenantId}:{key}
     *   SecurityContext 无 tenantId → kunlun:global:{key}
     *
     * ⚠️ 无租户上下文走 global 段（不报错）：
     *   系统初始化、定时任务、无登录接口 → SecurityContext.getTenantId() == null
     *   → 这些场景的缓存不属于任何租户 → 放 global 段
     *   → 而不是硬拼 tenant:null → key 变得难看且无法区分租户
     *
     * @param key 业务 key 段（如 "user:1"），不带全局/租户前缀
     * @return 完整的、带租户隔离的 Redis key
     */
    public String buildTenantKey(String key) {
        Long tenantId = SecurityContext.getTenantId();

        // 无租户上下文 → 全局 key
        if (ObjectUtil.isNull(tenantId)) {
            return CacheConstant.GLOBAL_KEY_PREFIX + key;
        }

        // 有租户上下文 → 租户 key（含超级租户0，平台管理员也是独立租户段）
        return CacheConstant.TENANT_KEY_PREFIX + tenantId + CacheConstant.KEY_SEPARATOR + key;
    }

    // ============================================================
    // 二、通用 key 操作
    // ============================================================

    /**
     * 设置过期时间
     *
     * @param key     Redis key
     * @param seconds 过期秒数
     * @return true=设置成功
     */
    public boolean expire(String key, long seconds) {
        Boolean result = redisTemplate.expire(key, seconds, TimeUnit.SECONDS);
        return Boolean.TRUE.equals(result);
    }

    /**
     * 判断 key 是否存在
     */
    public boolean hasKey(String key) {
        Boolean result = redisTemplate.hasKey(key);
        return Boolean.TRUE.equals(result);
    }

    /**
     * 删除单个 key
     */
    public boolean delete(String key) {
        Boolean result = redisTemplate.delete(key);
        return Boolean.TRUE.equals(result);
    }

    /**
     * 批量删除 key
     *
     * @return 实际删除的数量
     */
    public long delete(Collection<String> keys) {
        // 空集合直接返回0（Hutool 判空，不抛异常）
        if (CollUtil.isEmpty(keys)) {
            return 0L;
        }
        Long count = redisTemplate.delete(keys);
        return ObjectUtil.isNotNull(count) ? count : 0L;
    }

    // ============================================================
    // 三、String 操作（key 完全自定义，不拼租户前缀）
    // ============================================================

    /**
     * 写入缓存（永不过期） — key 由调用方完全自定义
     */
    public void set(String key, Object value) {
        redisTemplate.opsForValue().set(key, value);
    }

    /**
     * 写入缓存 + 过期时间（秒）
     */
    public void set(String key, Object value, long seconds) {
        redisTemplate.opsForValue().set(key, value, seconds, TimeUnit.SECONDS);
    }

    /**
     * 读取缓存
     *
     * @return 缓存值；key 不存在返回 null
     */
    public Object get(String key) {
        return redisTemplate.opsForValue().get(key);
    }

    /**
     * 自增（计数器场景：如限流、点赞数）
     *
     * @param delta 增量（可为负数实现自减）
     * @return 自增后的值
     */
    public long increment(String key, long delta) {
        Long result = redisTemplate.opsForValue().increment(key, delta);
        return ObjectUtil.isNotNull(result) ? result : 0L;
    }

    // ============================================================
    // 四、租户版 String 操作（自动拼租户前缀 — 推荐使用）
    // ============================================================

    /**
     * 写入缓存（租户隔离，永不过期）
     *
     * 调用方只传业务 key（如 "user:1"） → 自动拼成 kunlun:tenant:100:user:1
     */
    public void setWithTenant(String key, Object value) {
        redisTemplate.opsForValue().set(buildTenantKey(key), value);
    }

    /**
     * 写入缓存（租户隔离 + 过期）
     */
    public void setWithTenant(String key, Object value, long seconds) {
        redisTemplate.opsForValue().set(buildTenantKey(key), value, seconds, TimeUnit.SECONDS);
    }

    /**
     * 读取缓存（租户隔离） — 自动拼当前租户的 key
     */
    public Object getWithTenant(String key) {
        return redisTemplate.opsForValue().get(buildTenantKey(key));
    }

    /**
     * 删除缓存（租户隔离）
     */
    public boolean deleteWithTenant(String key) {
        return delete(buildTenantKey(key));
    }

    // ============================================================
    // 五、Hash 操作（一个 key 下存多个字段）
    // ============================================================

    /**
     * 写入 Hash 字段 — hSet(key, hashKey, value)
     * 场景：一个对象存多个字段，如 hSet("user:1", "name", "张三")
     */
    public void hSet(String key, String hashKey, Object value) {
        redisTemplate.opsForHash().put(key, hashKey, value);
    }

    /**
     * 读取 Hash 字段 — hGet(key, hashKey)
     */
    public Object hGet(String key, String hashKey) {
        return redisTemplate.opsForHash().get(key, hashKey);
    }

    /**
     * 读取整个 Hash — hGetAll(key)
     *
     * @return 字段 map；key 不存在返回空 map
     */
    public Map<Object, Object> hGetAll(String key) {
        return redisTemplate.opsForHash().entries(key);
    }

    /**
     * 删除 Hash 字段 — hDel(key, hashKey1, hashKey2, ...)
     *
     * @return 实际删除的字段数
     */
    public long hDel(String key, String... hashKeys) {
        return redisTemplate.opsForHash().delete(key, (Object[]) hashKeys);
    }

    // ============================================================
    // 六、Set 操作（去重集合）
    // ============================================================

    /**
     * 向 Set 添加元素 — sAdd(key, values)
     * 场景：标签、去重集合，如 sAdd("user:1:roles", "admin", "editor")
     */
    public long sAdd(String key, Object... values) {
        Long result = redisTemplate.opsForSet().add(key, values);
        return ObjectUtil.isNotNull(result) ? result : 0L;
    }

    /**
     * 读取 Set 所有元素 — sMembers(key)
     */
    public Set<Object> sMembers(String key) {
        return redisTemplate.opsForSet().members(key);
    }
}
