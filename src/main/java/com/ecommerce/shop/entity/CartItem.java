package com.ecommerce.shop.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;

@Entity
@Table(name = "t_cart_item", uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "product_id", "spec_label"}))
@Data
@NoArgsConstructor
public class CartItem implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(nullable = false)
    private Integer quantity;

    /** 选中的规格标签（颜色/尺码/容量/重量/版本等） */
    @Column(length = 64)
    private String specLabel;

    /** 加入购物车时该规格的单价快照 */
    @Column(precision = 12, scale = 2)
    private BigDecimal priceSnapshot;

    public CartItem(Long id, Long userId, Long productId, Integer quantity) {
        this.id = id;
        this.userId = userId;
        this.productId = productId;
        this.quantity = quantity;
    }
}
