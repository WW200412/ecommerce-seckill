package com.ecommerce.shop.service.impl;

import com.ecommerce.shop.common.BizException;
import com.ecommerce.shop.dto.PageResponse;
import com.ecommerce.shop.entity.Product;
import com.ecommerce.shop.repository.ProductRepository;
import com.ecommerce.shop.service.ProductService;
import com.ecommerce.shop.util.SpecOptions;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 使用 Spring Cache 注解 + Redis 管理商品缓存 */
@Service
public class ProductServiceImpl implements ProductService {

    private final ProductRepository productRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ProductServiceImpl(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    @Override
    @Cacheable(cacheNames = "product:all")
    public java.util.List<Product> findAllProduct() {
        return productRepository.findAll();
    }

    @Override
    @Cacheable(cacheNames = "product:hot", key = "#limit")
    public List<Product> findHotProducts(int limit) {
        Pageable pageable = PageRequest.of(0, Math.min(Math.max(limit, 1), 20));
        return productRepository.findHot(pageable);
    }

    @Override
    public List<Product> findRecommendations(Long id, int limit) {
        Product current = productRepository.findById(id).orElse(null);
        String category = current == null ? null : current.getCategory();
        List<Product> all = findAllProduct();
        List<Product> same = new ArrayList<>();
        List<Product> other = new ArrayList<>();
        for (Product p : all) {
            if (p.getId().equals(id)) continue;
            if (category != null && category.equals(p.getCategory())) {
                same.add(p);
            } else {
                other.add(p);
            }
        }
        List<Product> result = new ArrayList<>(same);
        if (result.size() < limit) {
            result.addAll(other);
        }
        return result.stream().limit(Math.min(Math.max(limit, 1), 20)).toList();
    }

    @Override
    @Cacheable(cacheNames = "product:id", key = "#id", unless = "#result == null")
    public Product findById(Long id) {
        return productRepository.findById(id).orElse(null);
    }

    @Override
    @Cacheable(cacheNames = "product:list",
            key = "#page + '-' + #size + '-' + (#category == null ? '' : #category) "
                    + "+ '-' + (#keyword == null ? '' : #keyword) "
                    + "+ '-' + (#minPrice == null ? '' : #minPrice) "
                    + "+ '-' + (#maxPrice == null ? '' : #maxPrice)")
    public PageResponse<Product> findProducts(int page, int size, String category, String keyword,
                                              BigDecimal minPrice, BigDecimal maxPrice) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by("id"));
        String kw = (keyword == null || keyword.isBlank()) ? null : keyword;
        String cat = (category == null || category.isBlank()) ? null : category;
        Page<Product> result = productRepository.search(cat, kw, minPrice, maxPrice, pageable);
        return new PageResponse<>(result.getContent(), result.getTotalElements(),
                pageable.getPageNumber(), pageable.getPageSize(), result.getTotalPages());
    }

    @Override
    @Cacheable(cacheNames = "product:categories")
    public List<String> findAllCategories() {
        return productRepository.findAllCategories();
    }

    @Override
    @CacheEvict(cacheNames = {"product:all", "product:list", "product:hot"}, allEntries = true)
    public void addProduct(Product product) {
        product.setId(null);
        productRepository.save(product);
    }

    @Override
    @Caching(evict = {@CacheEvict(cacheNames = {"product:all", "product:list", "product:hot"}, allEntries = true)},
            put = {@CachePut(cacheNames = "product:id", key = "#result.id")})
    public Product updateProduct(Product product) {
        if (product.getId() == null) {
            throw BizException.badRequest("修改商品必须提供 id");
        }
        if (!productRepository.existsById(product.getId())) {
            throw BizException.notFound("商品不存在");
        }
        return productRepository.save(product);
    }

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = {"product:all", "product:list", "product:hot"}, allEntries = true),
            @CacheEvict(cacheNames = "product:id", key = "#id")})
    public void deleteProduct(Long id) {
        productRepository.deleteById(id);
    }

    @Override
    @Caching(evict = {@CacheEvict(cacheNames = {"product:all", "product:list", "product:hot"}, allEntries = true)},
            put = {@CachePut(cacheNames = "product:id", key = "#result.id")})
    public Product reduceStockWithLock(Long id, int quantity) {
        Product product = productRepository.findByIdForUpdate(id)
                .orElseThrow(() -> BizException.notFound("商品不存在"));
        if (product.getStock() == null || product.getStock() < quantity) {
            throw BizException.conflict("库存不足");
        }
        product.setStock(product.getStock() - quantity);
        product.setSoldCount((product.getSoldCount() == null ? 0 : product.getSoldCount()) + quantity);
        return productRepository.save(product);
    }

    @Override
    @Caching(evict = {@CacheEvict(cacheNames = {"product:all", "product:list", "product:hot"}, allEntries = true)},
            put = {@CachePut(cacheNames = "product:id", key = "#result.id")})
    public Product reduceSpecStockWithLock(Long id, String specLabel, int quantity) {
        Product product = productRepository.findByIdForUpdate(id)
                .orElseThrow(() -> BizException.notFound("商品不存在"));
        List<SpecOptions.Spec> specs = SpecOptions.parse(product);
        String label = SpecOptions.normalizeLabel(product, specLabel);
        SpecOptions.Spec target = specs.stream()
                .filter(s -> s.label().equals(label)).findFirst()
                .orElse(specs.get(0));
        int specStock = target.stock() == null ? 0 : target.stock();
        int total = product.getStock() == null ? 0 : product.getStock();
        if (specStock < quantity || total < quantity) {
            throw BizException.conflict("库存不足");
        }

        List<Map<String, Object>> arr = new ArrayList<>();
        for (SpecOptions.Spec s : specs) {
            int st = s.stock() == null ? 0 : s.stock();
            if (s.label().equals(target.label())) {
                st -= quantity;
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("label", s.label());
            m.put("price", s.price());
            m.put("stock", st);
            arr.add(m);
        }
        try {
            product.setSpecOptions(objectMapper.writeValueAsString(arr));
        } catch (Exception e) {
            throw BizException.badRequest("规格库存写入失败");
        }
        product.setStock(total - quantity);
        product.setSoldCount((product.getSoldCount() == null ? 0 : product.getSoldCount()) + quantity);
        return productRepository.save(product);
    }

    @Override
    @Caching(evict = {@CacheEvict(cacheNames = {"product:all", "product:list", "product:hot"}, allEntries = true)},
            put = {@CachePut(cacheNames = "product:id", key = "#result.id")})
    public Product restoreStock(Long id, int quantity) {
        if (quantity <= 0) {
            throw BizException.badRequest("回补数量必须大于 0");
        }
        Product product = productRepository.findByIdForUpdate(id)
                .orElseThrow(() -> BizException.notFound("商品不存在"));
        int current = product.getStock() == null ? 0 : product.getStock();
        product.setStock(current + quantity);
        return productRepository.save(product);
    }
}
