package com.ecommerce.shop.repository;

import com.ecommerce.shop.entity.OrderEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<OrderEntity, Long> {

    Optional<OrderEntity> findByOrderNo(String orderNo);

    List<OrderEntity> findByUserIdOrderByCreatedAtDesc(Long userId);

    /** 统计某商品出现在多少笔订单中（用于秒杀结果核验） */
    @Query("select count(o) from OrderEntity o join o.items i where i.productId = :productId")
    long countByProductId(@Param("productId") Long productId);

    /** 统计某商品的秒杀订单数（订单号以 S 开头） */
    @Query("select count(o) from OrderEntity o join o.items i where i.productId = :productId and o.orderNo like 'S%'")
    long countSeckillByProductId(@Param("productId") Long productId);
}
