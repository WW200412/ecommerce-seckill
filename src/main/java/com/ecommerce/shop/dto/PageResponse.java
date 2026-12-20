package com.ecommerce.shop.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/** 分页响应，实现 Serializable 以便写入 Redis 缓存 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageResponse<T> implements Serializable {

    private List<T> content;
    private long total;
    private int page;
    private int size;
    private int totalPages;
}
