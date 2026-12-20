package com.ecommerce.shop.listener;

import com.ecommerce.shop.config.RabbitConfig;
import com.ecommerce.shop.dto.SeckillMessage;
import com.ecommerce.shop.entity.SeckillMessageEntity;
import com.ecommerce.shop.repository.SeckillMessageRepository;
import com.ecommerce.shop.service.OrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 订单消费者：按 messageId 幂等，重复消费不会重复下单。
 * 落库失败时回补 Redis 预库存，避免“库存已扣、订单没生成”的少卖问题。
 */
@Component
@ConditionalOnProperty(prefix = "app.seckill", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SeckillConsumer {

    private static final Logger log = LoggerFactory.getLogger(SeckillConsumer.class);

    private final OrderService orderService;
    private final SeckillMessageRepository messageRepository;
    private final StringRedisTemplate stringRedisTemplate;

    public SeckillConsumer(OrderService orderService, SeckillMessageRepository messageRepository,
                           StringRedisTemplate stringRedisTemplate) {
        this.orderService = orderService;
        this.messageRepository = messageRepository;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    @RabbitListener(queues = RabbitConfig.QUEUE)
    @Transactional
    public void handle(SeckillMessage message) {
        if (messageRepository.existsByMessageId(message.getMessageId())) {
            return;
        }
        try {
            messageRepository.save(new SeckillMessageEntity(null, message.getMessageId(),
                    message.getUserId(), message.getProductId(), LocalDateTime.now()));
        } catch (DuplicateKeyException e) {
            return;
        }

        try {
            orderService.createSeckillOrder(message.getUserId(), message.getProductId());
        } catch (Exception e) {
            // 数据库库存不足等异常：回补预库存，保证“扣减数 = 有效订单数”
            stringRedisTemplate.opsForValue().increment("seckill:stock:" + message.getProductId());
            log.error("秒杀订单落库失败，已回补预库存。messageId={}, productId={}, reason={}",
                    message.getMessageId(), message.getProductId(), e.getMessage());
        }
    }
}
