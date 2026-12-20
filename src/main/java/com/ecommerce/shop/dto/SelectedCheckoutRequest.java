package com.ecommerce.shop.dto;

import lombok.Data;

import java.util.List;

/** 购物车勾选结算 */
@Data
public class SelectedCheckoutRequest {

    private List<Long> itemIds;
}
