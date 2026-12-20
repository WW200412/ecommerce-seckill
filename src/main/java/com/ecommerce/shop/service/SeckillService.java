package com.ecommerce.shop.service;

import com.ecommerce.shop.common.BizException;
import com.ecommerce.shop.common.Result;
import com.ecommerce.shop.config.SeckillStreamConfig;
import com.ecommerce.shop.dto.SeckillMessage;
import com.ecommerce.shop.entity.Product;
import com.ecommerce.shop.repository.AppUserRepository;
import com.ecommerce.shop.repository.OrderRepository;
import com.ecommerce.shop.repository.ProductRepository;
import com.ecommerce.shop.repository.SeckillMessageRepository;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 秒杀：Redis Lua 原子扣减预库存 -> Redis Stream 异步下单 -> 消费者幂等落库。
 *
 * 两种入口：
 * 1. seckill()      普通抢购，按“用户 + 商品”去重（一人一单）
 * 2. stressSeckill() 压测入口，按每次请求唯一 nonce 去重，用于验证 10000 并发下
 *                    库存强一致与“恰好 10 单”，绕过一人一单是压测工具的刻意设计
 */
@Service
public class SeckillService {

    private static final DefaultRedisScript<Long> DECR_SCRIPT;

    static {
        DECR_SCRIPT = new DefaultRedisScript<>();
        DECR_SCRIPT.setScriptText(
                "local stock = tonumber(redis.call('get', KEYS[1]) or '0') "
                        + "if stock <= 0 then return -1 end "
                        + "redis.call('decr', KEYS[1]) "
                        + "return stock - 1");
        DECR_SCRIPT.setResultType(Long.class);
    }

    private static final Duration LOCK_TTL = Duration.ofMinutes(10);

    private final StringRedisTemplate stringRedisTemplate;
    private final AppUserRepository userRepository;
    private final ProductRepository productRepository;
    private final ProductService productService;
    private final OrderRepository orderRepository;
    private final SeckillMessageRepository messageRepository;

    public SeckillService(StringRedisTemplate stringRedisTemplate,
                          AppUserRepository userRepository, ProductRepository productRepository,
                          ProductService productService, OrderRepository orderRepository,
                          SeckillMessageRepository messageRepository) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.productService = productService;
        this.orderRepository = orderRepository;
        this.messageRepository = messageRepository;
    }

    /** 普通抢购：一人一单 */
    public Result<String> seckill(Long userId, Long productId) {
        return doSeckill("seckill:lock:" + productId + ":" + userId, userId, productId);
    }

    /**
     * 压测抢购：用调用方传入的唯一流水号去重，每个请求互不干扰。
     * 这样 10000 次请求都会真正打到 Lua 原子扣减，由预库存严格控制成功数量。
     */
    public Result<String> stressSeckill(Long userId, Long productId, String nonce) {
        if (nonce == null || nonce.isBlank()) {
            return Result.fail(400, "缺少压测流水号 nonce");
        }
        return doSeckill("seckill:stress:" + productId + ":" + nonce, userId, productId);
    }

    private Result<String> doSeckill(String lockKey, Long userId, Long productId) {
        Boolean acquired = stringRedisTemplate.opsForValue().setIfAbsent(lockKey, "1", LOCK_TTL);
        if (!Boolean.TRUE.equals(acquired)) {
            return Result.fail(409, "请勿重复提交秒杀请求");
        }
        if (!userRepository.existsById(userId) || !productRepository.existsById(productId)) {
            stringRedisTemplate.delete(lockKey);
            return Result.fail(404, "用户或商品不存在");
        }

        String stockKey = "seckill:stock:" + productId;
        if (Boolean.FALSE.equals(stringRedisTemplate.hasKey(stockKey))) {
            Product product = productRepository.findById(productId).orElse(null);
            if (product == null || product.getStock() == null || product.getStock() <= 0) {
                stringRedisTemplate.delete(lockKey);
                return Result.fail(409, "已售罄");
            }
            stringRedisTemplate.opsForValue().setIfAbsent(stockKey, String.valueOf(product.getStock()));
        }

        Long remaining = stringRedisTemplate.execute(DECR_SCRIPT, List.of(stockKey));
        if (remaining == null || remaining < 0) {
            stringRedisTemplate.delete(lockKey);
            return Result.fail(409, "已售罄");
        }

        SeckillMessage message = new SeckillMessage(
                UUID.randomUUID().toString().replace("-", ""),
                userId, productId, System.currentTimeMillis());
        try {
            // XADD：写入 Redis Stream，由消费者组异步消费（等价于 RabbitMQ 的持久化投递）
            Map<String, String> body = new LinkedHashMap<>();
            body.put("messageId", message.getMessageId());
            body.put("userId", String.valueOf(message.getUserId()));
            body.put("productId", String.valueOf(message.getProductId()));
            body.put("timestamp", String.valueOf(message.getTimestamp()));
            stringRedisTemplate.opsForStream().add(
                    StreamRecords.newRecord().in(SeckillStreamConfig.STREAM_KEY).ofMap(body));
        } catch (Exception e) {
            // 投递失败必须回补预库存，否则会出现“少卖”
            stringRedisTemplate.opsForValue().increment(stockKey);
            stringRedisTemplate.delete(lockKey);
            return Result.fail(503, "消息服务暂未启动，本次秒杀未生效");
        }
        return Result.ok("排队中，请求已提交");
    }

    /**
     * 管理员初始化/重置秒杀预库存：
     * 同时确保数据库库存充足（活动备货），并清理上一轮的去重锁，避免历史测试数据影响新一轮。
     */
    @Transactional
    public void initStock(Long productId, int stock) {
        if (stock < 0) {
            throw BizException.badRequest("库存不能为负数");
        }
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> BizException.notFound("商品不存在"));
        // 活动商品的可售库存直接设为活动库存（例如 10），保证压测结束后数据库库存准确归零；
        // 同时通过 @CachePut/@CacheEvict 刷新详情与列表缓存，避免前端读到旧数据。
        if (product.getStock() == null || product.getStock() != stock) {
            product.setStock(stock);
            productService.updateProduct(product);
        }
        stringRedisTemplate.opsForValue().set("seckill:stock:" + productId, String.valueOf(stock));

        clearKeys("seckill:lock:" + productId + ":*");
        clearKeys("seckill:stress:" + productId + ":*");
    }

    private void clearKeys(String pattern) {
        Set<String> keys = stringRedisTemplate.keys(pattern);
        if (keys != null && !keys.isEmpty()) {
            stringRedisTemplate.delete(keys);
        }
    }

    /** 秒杀对账数据：预库存、数据库库存、订单数、消息数，用于验证没有超卖/少卖 */
    public Map<String, Object> stats(Long productId) {
        Product product = productRepository.findById(productId).orElse(null);
        String preStock = stringRedisTemplate.opsForValue().get("seckill:stock:" + productId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("productId", productId);
        data.put("productName", product == null ? "商品不存在" : product.getName());
        data.put("dbStock", product == null ? null : product.getStock());
        data.put("redisPreStock", preStock == null ? 0 : Long.parseLong(preStock));
        data.put("orderCount", orderRepository.countByProductId(productId));
        data.put("seckillOrderCount", orderRepository.countSeckillByProductId(productId));
        data.put("mqMessageCount", messageRepository.countByProductId(productId));
        return data;
    }
}
