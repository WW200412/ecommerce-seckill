package com.ecommerce.shop.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;

@Entity
@Table(name = "t_product")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Product implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "商品名称不能为空")
    @Column(nullable = false)
    private String name;

    @DecimalMin(value = "0.01", message = "价格必须大于 0")
    private BigDecimal price;

    @Min(value = 0, message = "库存不能为负数")
    private Integer stock;

    /** 累计已售件数（用于“已售 N+”展示，下单/秒杀累加） */
    @Min(value = 0, message = "销量不能为负数")
    private Integer soldCount;

    private String imgUrl;

    @Column(length = 1000)
    private String description;

    /** 默认规格 / 款式 / 颜色尺码（展示用） */
    @Column(length = 64)
    private String spec;

    /** 规格选项 JSON：[{"label":"标准版","price":99.00}, ...]；price 取其中最低价 */
    @Column(length = 2000)
    private String specOptions;

    /** 日用品 / 服装 / 电子产品 / 鞋包 / 水果 / 食品 / 美妆护肤 / 家居家纺 */
    @Column(length = 32)
    private String category;
}
