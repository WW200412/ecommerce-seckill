package com.ecommerce.shop.controller;

import com.ecommerce.shop.common.Result;
import com.ecommerce.shop.dto.CartAddRequest;
import com.ecommerce.shop.dto.OrderVO;
import com.ecommerce.shop.dto.SelectedCheckoutRequest;
import com.ecommerce.shop.security.CurrentUser;
import com.ecommerce.shop.service.OrderService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;
    private final CurrentUser currentUser;

    public OrderController(OrderService orderService, CurrentUser currentUser) {
        this.orderService = orderService;
        this.currentUser = currentUser;
    }

    /** 购物车结算下单 */
    @PostMapping
    public ResponseEntity<Result<OrderVO>> checkout(@AuthenticationPrincipal String username) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Result.ok(orderService.checkout(currentUser.id(username))));
    }

    /** 仅结算勾选的购物车商品 */
    @PostMapping("/selected")
    public ResponseEntity<Result<OrderVO>> checkoutSelected(@AuthenticationPrincipal String username,
                                                            @org.springframework.web.bind.annotation.RequestBody SelectedCheckoutRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Result.ok(orderService.checkoutSelected(currentUser.id(username), request.getItemIds())));
    }

    /** 立即购买：单件直购，不连带购物车其他商品 */
    @PostMapping("/buy-now")
    public ResponseEntity<Result<OrderVO>> buyNow(@AuthenticationPrincipal String username,
                                                  @org.springframework.web.bind.annotation.RequestBody CartAddRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Result.ok(orderService.buyNow(currentUser.id(username), request.getProductId(),
                        request.getSpecLabel(), request.getQuantity())));
    }

    /** 我的订单 */
    @GetMapping
    public Result<List<OrderVO>> myOrders(@AuthenticationPrincipal String username) {
        return Result.ok(orderService.myOrders(currentUser.id(username)));
    }

    @GetMapping("/{orderNo}")
    public Result<OrderVO> get(@AuthenticationPrincipal String username, @PathVariable String orderNo) {
        return Result.ok(orderService.getByOrderNo(currentUser.id(username), orderNo));
    }

    /** 取消待发货订单（回补库存与缓存） */
    @PutMapping("/{orderNo}/cancel")
    public Result<OrderVO> cancel(@AuthenticationPrincipal String username, @PathVariable String orderNo) {
        return Result.ok(orderService.cancelOrder(currentUser.id(username), orderNo));
    }
}
