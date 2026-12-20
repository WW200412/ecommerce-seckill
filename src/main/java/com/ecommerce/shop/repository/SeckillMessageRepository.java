package com.ecommerce.shop.repository;

import com.ecommerce.shop.entity.SeckillMessageEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SeckillMessageRepository extends JpaRepository<SeckillMessageEntity, Long> {

    boolean existsByMessageId(String messageId);

    /** 某商品已落库的秒杀消息数（幂等去重后的有效条数） */
    long countByProductId(Long productId);
}
