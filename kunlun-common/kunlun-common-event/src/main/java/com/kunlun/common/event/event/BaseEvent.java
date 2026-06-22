package com.kunlun.common.event.event;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 事件基类 — 所有业务事件继承它
 *
 * Spring 事件机制：发布者发布事件 → 监听者（@EventListener）响应
 * 事件本身是个数据载体（POJO），携带事件发生时的信息
 *
 * ⚠️ 为什么 implements Serializable？
 *   当前是进程内 Spring 事件，不强制序列化
 *   但将来要接 MQ 跨进程发事件 → 必须可序列化 → 提前 implements Serializable
 *   → 给将来 MQ 桥接铺路（声明不引入依赖，零成本）
 *
 * ⚠️ eventTime 在构造时自动赋值（LocalDateTime.now()）：
 *   事件发生时间，子类不用关心，自动记录
 *
 * ⚠️ 子类只管加业务字段：
 *   public class UserRegisteredEvent extends BaseEvent {
 *       private final Long userId;   ← 业务字段
 *   }
 */
public abstract class BaseEvent implements Serializable {

    /** 事件发生时间 */
    private final LocalDateTime eventTime;

    public BaseEvent() {
        this.eventTime = LocalDateTime.now();
    }

    public LocalDateTime getEventTime() {
        return eventTime;
    }
}
