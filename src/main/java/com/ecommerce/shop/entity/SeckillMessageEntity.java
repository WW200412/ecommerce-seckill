package com.ecommerce.shop.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/** 已消费消息记录，messageId 唯一，防止重复消费导致重复下单 */
@Entity
@Table(name = "t_seckill_message", uniqueConstraints =
        @UniqueConstraint(columnNames = "message_id"))
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SeckillMessageEntity implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "message_id", nullable = false, unique = true, length = 64)
    private String messageId;

    private Long userId;

    private Long productId;

    private LocalDateTime consumedAt;
}
