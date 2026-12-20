package com.ecommerce.shop.listener;

import com.ecommerce.shop.config.SeckillStreamConfig;
import com.ecommerce.shop.service.SeckillOrderProcessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * 秒杀订单消费者：从 Redis Stream 消费者组读取消息并异步落库。
 *
 * 可靠性设计：
 * 1. XREADGROUP 以消费者组身份读取，消息进入 Pending 列表，处理完才 XACK；
 * 2. 按 messageId 幂等，重复投递不会重复下单；
 * 3. 落库异常由 SeckillOrderProcessor 回补预库存并记日志，随后仍然 ACK，
 *    与原 RabbitMQ 版本“失败回补、不无限重试”的行为保持一致，避免消息堆积。
 */
@Component
@ConditionalOnProperty(prefix = "app.seckill", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SeckillConsumer {

    private static final Logger log = LoggerFactory.getLogger(SeckillConsumer.class);

    /** 单批拉取条数 */
    private static final int BATCH_SIZE = 32;

    private final SeckillOrderProcessor orderProcessor;
    private final StringRedisTemplate stringRedisTemplate;

    public SeckillConsumer(SeckillOrderProcessor orderProcessor, StringRedisTemplate stringRedisTemplate) {
        this.orderProcessor = orderProcessor;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /** 固定延迟轮询：上一轮处理完再等 100ms，避免空转占满 CPU */
    @Scheduled(fixedDelay = 100)
    public void poll() {
        List<MapRecord<String, Object, Object>> records;
        try {
            records = stringRedisTemplate.opsForStream().read(
                    Consumer.from(SeckillStreamConfig.GROUP, SeckillStreamConfig.CONSUMER),
                    StreamReadOptions.empty().count(BATCH_SIZE).block(Duration.ofMillis(800)),
                    StreamOffset.create(SeckillStreamConfig.STREAM_KEY, ReadOffset.lastConsumed()));
        } catch (Exception e) {
            // Redis 重启后消费者组会随数据丢失，必须自动重建，否则消费永久停摆。
            // Spring 会把 Redis 错误包装成 "Error in execution"，真正的 NOGROUP 在 cause 链里，
            // 因此用异常链匹配 + 组存在性检查双保险。
            if (groupMissing(e)) {
                rebuildGroup();
            } else {
                // Redis 短暂不可用时不抛出，下一轮自动重试
                log.warn("读取秒杀消息失败，稍后重试: {}", e.getMessage());
            }
            return;
        }
        if (records == null || records.isEmpty()) {
            return;
        }
        for (MapRecord<String, Object, Object> record : records) {
            handleOne(record);
        }
    }

    private void handleOne(MapRecord<String, Object, Object> record) {
        Map<Object, Object> value = record.getValue();
        String messageId = str(value.get("messageId"));
        Long userId = toLong(value.get("userId"));
        Long productId = toLong(value.get("productId"));

        if (messageId == null || userId == null || productId == null) {
            log.error("秒杀消息字段缺失，直接丢弃。recordId={}, value={}", record.getId(), value);
            acknowledge(record);
            return;
        }

        try {
            orderProcessor.process(messageId, userId, productId);
        } catch (Exception e) {
            log.error("秒杀消息处理异常。messageId={}, productId={}", messageId, productId, e);
        } finally {
            // 无论成功与否都 ACK：失败分支已回补库存，重复重试会造成库存虚增
            acknowledge(record);
        }
    }

    /** 判断是否属于「消费者组或 Stream 不存在」这类可自愈的错误 */
    private boolean groupMissing(Throwable e) {
        Throwable cur = e;
        while (cur != null) {
            String msg = cur.getMessage();
            if (msg != null && msg.contains("NOGROUP")) {
                return true;
            }
            cur = cur.getCause();
        }
        // 兜底：直接查组列表，为空或查询失败都视为需要重建
        try {
            return stringRedisTemplate.opsForStream().groups(SeckillStreamConfig.STREAM_KEY).size() == 0;
        } catch (Exception ex) {
            return true;
        }
    }

    /**
     * 重建消费者组。
     * 用 ReadOffset.from("0") 从 Stream 最早位置开始消费，保证重启期间积压的消息不被遗漏；
     * 重复投递由 messageId 幂等兜底，不会重复下单。
     * Stream 本身不存在时会抛异常，此时直接跳过，等下一次 XADD 建出 Stream 后再重建。
     */
    private void rebuildGroup() {
        try {
            stringRedisTemplate.opsForStream()
                    .createGroup(SeckillStreamConfig.STREAM_KEY, ReadOffset.from("0"), SeckillStreamConfig.GROUP);
            log.info("消费者组已重建: {}/{}", SeckillStreamConfig.STREAM_KEY, SeckillStreamConfig.GROUP);
        } catch (Exception ex) {
            log.warn("重建消费者组失败（Stream 可能尚未创建），稍后重试: {}", ex.getMessage());
        }
    }

    private void acknowledge(MapRecord<String, Object, Object> record) {
        try {
            stringRedisTemplate.opsForStream()
                    .acknowledge(SeckillStreamConfig.STREAM_KEY, SeckillStreamConfig.GROUP, record.getId());
        } catch (Exception e) {
            log.warn("ACK 秒杀消息失败 recordId={}: {}", record.getId(), e.getMessage());
        }
    }

    private String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private Long toLong(Object o) {
        if (o == null) {
            return null;
        }
        try {
            return Long.valueOf(String.valueOf(o).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
