package com.ecommerce.shop.config;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Configuration;

/** 开启 Spring Cache，缓存类型为 application.yml 中配置的 Redis */
@Configuration
@EnableCaching
public class CacheConfig {
}
