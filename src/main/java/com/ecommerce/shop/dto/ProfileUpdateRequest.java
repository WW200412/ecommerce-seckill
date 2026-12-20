package com.ecommerce.shop.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/** 个人中心资料修改 */
@Data
public class ProfileUpdateRequest {

    @Size(max = 32, message = "昵称不能超过 32 个字符")
    private String nickname;
}
