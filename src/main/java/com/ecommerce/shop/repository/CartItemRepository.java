package com.ecommerce.shop.repository;

import com.ecommerce.shop.entity.CartItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {

    Optional<CartItem> findByUserIdAndProductIdAndSpecLabel(Long userId, Long productId, String specLabel);

    List<CartItem> findByUserId(Long userId);
}
