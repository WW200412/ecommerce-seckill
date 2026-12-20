package com.ecommerce.shop.controller;

import com.ecommerce.shop.common.BizException;
import com.ecommerce.shop.common.Result;
import com.ecommerce.shop.dto.PageResponse;
import com.ecommerce.shop.entity.Product;
import com.ecommerce.shop.service.ProductService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

/** 商品 JSON 接口：RESTful 路由 + 参数校验 + 统一响应 */
@Validated
@RestController
@RequestMapping("/api/product")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    /** GET /api/product?page=0&size=10&category=服装&keyword=xxx&minPrice=10&maxPrice=100 */
    @GetMapping
    public Result<PageResponse<Product>> page(
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "页码不能为负数") int page,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "每页数量至少为 1")
            @Max(value = 100, message = "每页数量最多为 100") int size,
            @RequestParam(required = false) @Size(max = 32, message = "分类名称过长") String category,
            @RequestParam(required = false) @Size(max = 50, message = "关键字不能超过 50 个字符") String keyword,
            @RequestParam(required = false) @DecimalMin(value = "0", message = "最低价不能为负数") BigDecimal minPrice,
            @RequestParam(required = false) @DecimalMin(value = "0", message = "最高价不能为负数") BigDecimal maxPrice) {
        return Result.ok(productService.findProducts(page, size, category, keyword, minPrice, maxPrice));
    }

    /** 兼容旧前端：GET /api/product/list */
    @GetMapping("/list")
    public Result<PageResponse<Product>> list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size,
            @RequestParam(required = false) @Size(max = 32) String category,
            @RequestParam(required = false) @Size(max = 50) String keyword,
            @RequestParam(required = false) @DecimalMin("0") BigDecimal minPrice,
            @RequestParam(required = false) @DecimalMin("0") BigDecimal maxPrice) {
        return page(page, size, category, keyword, minPrice, maxPrice);
    }

    /** GET /api/product/categories 全部分类 */
    @GetMapping("/categories")
    public Result<List<String>> categories() {
        return Result.ok(productService.findAllCategories());
    }

    /** GET /api/product/hot?size=8 热卖推荐（库存偏少的有货商品） */
    @GetMapping("/hot")
    public Result<List<Product>> hot(@RequestParam(defaultValue = "8") @Min(1) @Max(20) int size) {
        return Result.ok(productService.findHotProducts(size));
    }

    /** GET /api/product/{id}/recommend?size=6 同类推荐 */
    @GetMapping("/{id}/recommend")
    public Result<List<Product>> recommend(@PathVariable Long id,
                                           @RequestParam(defaultValue = "6") @Min(1) @Max(20) int size) {
        return Result.ok(productService.findRecommendations(id, size));
    }

    /** GET /api/product/{id} */
    @GetMapping("/{id}")
    public Result<Product> getOne(@PathVariable Long id) {
        Product product = productService.findById(id);
        if (product == null) {
            throw BizException.notFound("商品不存在");
        }
        return Result.ok(product);
    }

    /** POST /api/product（ADMIN） */
    @PostMapping
    public ResponseEntity<Result<Product>> add(@Valid @RequestBody Product product) {
        productService.addProduct(product);
        return ResponseEntity.status(HttpStatus.CREATED).body(Result.ok(product));
    }

    /** PUT /api/product（ADMIN） */
    @PutMapping
    public Result<Product> update(@Valid @RequestBody Product product) {
        return Result.ok(productService.updateProduct(product));
    }

    /** DELETE /api/product/{id}（ADMIN） */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        productService.deleteProduct(id);
        return Result.ok();
    }
}
