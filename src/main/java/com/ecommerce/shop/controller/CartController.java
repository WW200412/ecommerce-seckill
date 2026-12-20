package com.ecommerce.shop.controller;

import com.ecommerce.shop.common.Result;
import com.ecommerce.shop.dto.CartAddRequest;
import com.ecommerce.shop.dto.CartVO;
import com.ecommerce.shop.security.CurrentUser;
import com.ecommerce.shop.service.CartService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/cart")
public class CartController {

    private final CartService cartService;
    private final CurrentUser currentUser;

    public CartController(CartService cartService, CurrentUser currentUser) {
        this.cartService = cartService;
        this.currentUser = currentUser;
    }

    @PostMapping("/items")
    public Result<Void> add(@AuthenticationPrincipal String username,
                            @Valid @RequestBody CartAddRequest request) {
        cartService.add(currentUser.id(username), request.getProductId(), request.getQuantity(), request.getSpecLabel());
        return Result.ok();
    }

    @GetMapping
    public Result<List<CartVO>> list(@AuthenticationPrincipal String username) {
        return Result.ok(cartService.list(currentUser.id(username)));
    }

    @PutMapping("/items/{productId}")
    public Result<Void> updateQuantity(@AuthenticationPrincipal String username,
                                       @PathVariable Long productId,
                                       @RequestParam(required = false) String specLabel,
                                       @RequestParam @Min(value = 1, message = "数量至少为 1") int quantity) {
        cartService.updateQuantity(currentUser.id(username), productId, specLabel, quantity);
        return Result.ok();
    }

    @DeleteMapping("/items/{productId}")
    public Result<Void> remove(@AuthenticationPrincipal String username,
                               @PathVariable Long productId,
                               @RequestParam(required = false) String specLabel) {
        cartService.remove(currentUser.id(username), productId, specLabel);
        return Result.ok();
    }
}
