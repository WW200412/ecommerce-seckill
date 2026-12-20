package com.ecommerce.shop.dto;

import com.ecommerce.shop.entity.AppUser;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserVO {

    private Long id;
    private String username;
    private String nickname;
    private String role;
    private String avatar;

    public static UserVO from(AppUser user) {
        return new UserVO(user.getId(), user.getUsername(), user.getNickname(), user.getRole(),
                user.getAvatar());
    }
}
