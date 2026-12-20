package com.ecommerce.shop.service;

import com.ecommerce.shop.dto.PageResponse;
import com.ecommerce.shop.entity.Product;

import java.math.BigDecimal;
import java.util.List;

public interface ProductService {

    /** 全部商品（缓存） */
    List<Product> findAllProduct();

    /** 热卖推荐：库存偏少的有货商品 */
    List<Product> findHotProducts(int limit);

    /** 同类推荐：同分类排除自身，不足时补足 */
    List<Product> findRecommendations(Long id, int limit);

    /** 单个商品（缓存） */
    Product findById(Long id);

    /** 分页 + 分类 + 关键字 + 价格区间查询（缓存） */
    PageResponse<Product> findProducts(int page, int size, String category, String keyword,
                                       BigDecimal minPrice, BigDecimal maxPrice);

    /** 全部在售分类 */
    List<String> findAllCategories();

    void addProduct(Product product);

    Product updateProduct(Product product);

    void deleteProduct(Long id);

    /** 悲观锁扣减库存，返回扣减后的商品 */
    Product reduceStockWithLock(Long id, int quantity);

    /** 按规格悲观锁扣减库存，并累加销量，返回扣减后的商品 */
    Product reduceSpecStockWithLock(Long id, String specLabel, int quantity);

    /** 取消订单回补库存，返回回补后的商品 */
    Product restoreStock(Long id, int quantity);
}
