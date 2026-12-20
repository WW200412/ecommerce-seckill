package com.ecommerce.shop.service;

import com.ecommerce.shop.entity.SeckillMessageEntity;
import com.ecommerce.shop.repository.SeckillMessageRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 秒杀订单落库处理器（独立 Bean，保证 @Transactional 代理生效）。
 *
 * 事务语义：消息去重记录与订单写入在同一事务内，任一失败整体回滚，
 * 不会出现“消息记录留下了、订单没生成、重试又被幂等判重跳过”的问题。
 * 落库失败时回补 Redis 预库存，保证“扣减数 = 有效订单数”。
 */
@Service
public class SeckillOrderProcessor {

    private static final Logger log = LoggerFactory.getLogger(SeckillOrderProcessor.class);

    private final OrderService orderService;
    private final SeckillMessageRepository messageRepository;
    private final StringRedisTemplate stringRedisTemplate;

    public SeckillOrderProcessor(OrderService orderService, SeckillMessageRepository messageRepository,
                                 StringRedisTemplate stringRedisTemplate) {
        this.orderService = orderService;
        this.messageRepository = messageRepository;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    @Transactional
    public void process(String messageId, Long userId, Long productId) {
        if (messageRepository.existsByMessageId(messageId)) {
            return;
        }
        try {
            messageRepository.save(new SeckillMessageEntity(null, messageId, userId, productId, LocalDateTime.now()));
        } catch (DuplicateKeyException e) {
            return;
        }

        try {
            orderService.createSeckillOrder(userId, productId);
        } catch (Exception e) {
            // 数据库库存不足等异常：回补预库存，保证“扣减数 = 有效订单数”
            stringRedisTemplate.opsForValue().increment("seckill:stock:" + productId);
            log.error("秒杀订单落库失败，已回补预库存。messageId={}, productId={}, reason={}",
                    messageId, productId, e.getMessage());
        }
    }
}
