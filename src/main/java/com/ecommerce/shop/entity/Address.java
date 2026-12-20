package com.ecommerce.shop.entity;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/** 用户收货地址（支持多地址，isDefault 标记默认地址） */
@Entity
@Table(name = "t_address")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Address implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** 收货人姓名 */
    @Column(length = 32)
    private String receiver;

    /** 手机号 */
    @Column(length = 20)
    private String phone;

    /** 省市区，如 广西壮族自治区 柳州市 城中区 */
    @Column(length = 128)
    private String region;

    /** 详细地址：街道、门牌号、小区等 */
    @Column(length = 255)
    private String detail;

    /** 是否默认地址 */
    @JsonProperty("isDefault")
    @Column(name = "is_default")
    private Boolean isDefault;
}
