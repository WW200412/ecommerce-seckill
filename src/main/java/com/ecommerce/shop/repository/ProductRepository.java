package com.ecommerce.shop.repository;

import com.ecommerce.shop.entity.Product;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    /** 方法命名查询 */
    List<Product> findByCategoryOrderByIdAsc(String category);

    /** 分页 + 分类 + 关键字 + 价格区间组合查询（参数为空时自动忽略该条件） */
    @Query("select p from Product p "
            + "where (:category is null or p.category = :category) "
            + "and (:keyword is null or lower(p.name) like lower(concat('%', :keyword, '%')) "
            + "or lower(p.description) like lower(concat('%', :keyword, '%'))) "
            + "and (:minPrice is null or p.price >= :minPrice) "
            + "and (:maxPrice is null or p.price <= :maxPrice)")
    Page<Product> search(@Param("category") String category,
                         @Param("keyword") String keyword,
                         @Param("minPrice") BigDecimal minPrice,
                         @Param("maxPrice") BigDecimal maxPrice,
                         Pageable pageable);

    /** 全部在售分类（去重，按名称排序） */
    @Query("select distinct p.category from Product p where p.category is not null order by p.category")
    List<String> findAllCategories();

    /** JPQL + 悲观锁：下单/秒杀时锁定行，防止超卖 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id = :id")
    Optional<Product> findByIdForUpdate(@Param("id") Long id);

    /** 原生 SQL 示例：统计低库存商品 */
    @Query(value = "select count(*) from t_product where stock < :threshold", nativeQuery = true)
    long countLowStock(@Param("threshold") int threshold);

    /** 热卖推荐：有货且库存偏少的商品，按库存升序 */
    @Query("select p from Product p where p.stock > 0 order by p.stock asc, p.id asc")
    List<Product> findHot(Pageable pageable);
}
