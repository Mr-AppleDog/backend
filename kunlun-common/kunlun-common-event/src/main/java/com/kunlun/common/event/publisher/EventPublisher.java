package com.kunlun.common.event.publisher;

import com.kunlun.common.event.event.BaseEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * 事件发布器 — 封装 Spring 的 ApplicationEventPublisher
 *
 * 为什么封装一层？
 *   1. 统一入口 → 业务代码注入 EventPublisher 调 publish()，不直接依赖 Spring API
 *   2. 将来扩展 → 这里可以加"异步发布""MQ 发送"等，业务代码不用改
 *
 * ⚠️ 当前是同步发布：
 *   publisher.publishEvent(event) 默认同步 → 在当前线程执行监听者
 *   → 监听者异常会中断发布者 → 简单但要注意
 *   → 将来需要异步 → 监听者加 @Async 或这里换线程池
 *
 * ⚠️ 为什么 @Component 就能拿到 ApplicationEventPublisher？
 *   ApplicationEventPublisher 是 Spring 容器自动提供的 Bean（只要有 ApplicationContext）
 *   → 构造器注入（@RequiredArgsConstructor）自动拿
 *   → 服务模块启动后，EventPublisher 自动可用
 */
@Component
@RequiredArgsConstructor
public class EventPublisher {

    private final ApplicationEventPublisher publisher;

    /**
     * 发布事件 — 所有监听该事件类型的 @EventListener 会被 Spring 调用
     *
     * @param event 事件对象（BaseEvent 子类实例）
     */
    public void publish(BaseEvent event) {
        publisher.publishEvent(event);
    }
}
