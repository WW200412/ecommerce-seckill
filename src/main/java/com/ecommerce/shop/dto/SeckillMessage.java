package com.ecommerce.shop.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/** 秒杀消息体： messageId 用于消费端幂等去重 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SeckillMessage implements Serializable {

    private String messageId;
    private Long userId;
    private Long productId;
    private long timestamp;
}
