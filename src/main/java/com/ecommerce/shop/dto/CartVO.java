package com.ecommerce.shop.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CartVO {

    /** 购物车项 id，用于勾选部分商品结算 */
    private Long id;
    private Long productId;
    private String productName;
    private String imgUrl;
    private String spec;
    private BigDecimal price;
    private Integer quantity;
    private BigDecimal subtotal;
    private Integer stock;
}
