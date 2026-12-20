package com.ecommerce.shop.security;

import com.ecommerce.shop.common.BizException;
import com.ecommerce.shop.entity.AppUser;
import com.ecommerce.shop.repository.AppUserRepository;
import org.springframework.stereotype.Component;

/** 把 Token 中的用户名转换成数据库用户 id */
@Component
public class CurrentUser {

    private final AppUserRepository userRepository;

    public CurrentUser(AppUserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public Long id(String username) {
        AppUser user = userRepository.findByUsername(username)
                .orElseThrow(() -> BizException.notFound("用户不存在"));
        return user.getId();
    }
}
