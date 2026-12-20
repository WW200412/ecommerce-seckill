package com.ecommerce.shop.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;

/**
 * 秒杀消息队列用的 Redis Stream 拓扑定义。
 *
 * 用 Redis Stream + 消费者组替代 RabbitMQ：
 * - Stream key：seckill:order:stream
 * - 消费者组：seckill-group（组内 offset 记录“哪些消息已被投递、哪些还没 ACK”）
 * - 投递用 XADD，消费用 XREADGROUP，处理完 XACK
 *
 * 好处：不依赖外部 MQ，组件从 3 个（MySQL/Redis/RabbitMQ）降到 2 个，
 * 且 Redis 本身具备持久化（AOF/RDB），消息不会因进程重启丢失已消费标记。
 */
@Component
@EnableScheduling
public class SeckillStreamConfig {

    private static final Logger log = LoggerFactory.getLogger(SeckillStreamConfig.class);

    /** 秒杀下单消息流 */
    public static final String STREAM_KEY = "seckill:order:stream";
    /** 消费者组名 */
    public static final String GROUP = "seckill-group";
    /** 当前消费者名（单实例部署；多实例时可改为 hostname 或 UUID 实现竞争消费） */
    public static final String CONSUMER = "seckill-consumer-1";

    private final StringRedisTemplate stringRedisTemplate;

    public SeckillStreamConfig(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /** 启动时确保消费者组存在；已存在会抛 BUSYGROUP，属正常情况直接忽略 */
    @PostConstruct
    public void initGroup() {
        try {
            stringRedisTemplate.opsForStream().createGroup(STREAM_KEY, ReadOffset.from("0"), GROUP);
            log.info("已创建 Redis Stream 消费者组: {} / {}", STREAM_KEY, GROUP);
        } catch (Exception e) {
            log.info("Redis Stream 消费者组已存在或初始化跳过: {} / {} ({})", STREAM_KEY, GROUP, e.getMessage());
        }
    }
}
