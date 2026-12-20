package com.ecommerce.shop.dto;

import com.ecommerce.shop.entity.OrderItem;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderVO {

    private String orderNo;
    private Long userId;
    private BigDecimal totalAmount;
    private String status;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt;
    private String receiver;
    private String phone;
    private String region;
    private String detail;
    private List<OrderItem> items;
}
