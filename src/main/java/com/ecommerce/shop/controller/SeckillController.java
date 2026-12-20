package com.ecommerce.shop.controller;

import com.ecommerce.shop.common.Result;
import com.ecommerce.shop.security.CurrentUser;
import com.ecommerce.shop.service.SeckillService;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** 秒杀接口：先返回"排队中"，真正下单由 Redis Stream 消费者异步完成 */
@Validated
@RestController
@RequestMapping("/api/seckill")
public class SeckillController {

    private final SeckillService seckillService;
    private final CurrentUser currentUser;

    public SeckillController(SeckillService seckillService, CurrentUser currentUser) {
        this.seckillService = seckillService;
        this.currentUser = currentUser;
    }

    /** 普通抢购：一人一单 */
    @PostMapping("/{productId}")
    public Result<String> seckill(@AuthenticationPrincipal String username, @PathVariable Long productId) {
        return seckillService.seckill(currentUser.id(username), productId);
    }

    /**
     * 压测入口（ADMIN）：每次请求携带唯一 nonce，绕过“一人一单”去重，
     * 让 10000 次请求都真正打到 Redis Lua 原子扣减，以验证库存一致性。
     */
    @PostMapping("/stress/{productId}")
    public Result<String> stress(@AuthenticationPrincipal String username,
                                 @PathVariable Long productId,
                                 @RequestParam @NotBlank(message = "流水号不能为空") String nonce) {
        return seckillService.stressSeckill(currentUser.id(username), productId, nonce);
    }

    /** 管理员初始化秒杀预库存 */
    @PostMapping("/init/{productId}")
    public Result<Void> initStock(@PathVariable Long productId,
                                  @RequestParam(defaultValue = "10") @Min(0) int stock) {
        seckillService.initStock(productId, stock);
        return Result.ok();
    }

    /** 管理员核验：预库存 / 数据库库存 / 订单数 / 消息数（对账用） */
    @GetMapping("/stats/{productId}")
    public Result<Map<String, Object>> stats(@PathVariable Long productId) {
        return Result.ok(seckillService.stats(productId));
    }
}
