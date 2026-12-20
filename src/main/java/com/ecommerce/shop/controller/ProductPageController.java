package com.ecommerce.shop.controller;

import com.ecommerce.shop.dto.PageResponse;
import com.ecommerce.shop.entity.Product;
import com.ecommerce.shop.service.ProductService;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.Min;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;

/** Thymeleaf 页面控制器：与 JSON 接口分开，专门返回页面 */
@Controller
public class ProductPageController {

    @Resource
    private ProductService productService;

    /** 商品列表页 GET /products ，支持分类、分页、关键字检索与价格区间筛选 */
    @GetMapping("/products")
    public String list(@RequestParam(required = false) String category,
                       @RequestParam(required = false) String keyword,
                       @RequestParam(required = false) BigDecimal minPrice,
                       @RequestParam(required = false) BigDecimal maxPrice,
                       @RequestParam(defaultValue = "0") @Min(0) int page,
                       @RequestParam(defaultValue = "15") @Min(1) int size,
                       Model model) {
        PageResponse<Product> pageData = productService.findProducts(page, size, category, keyword, minPrice, maxPrice);
        model.addAttribute("page", pageData);
        model.addAttribute("category", category);
        model.addAttribute("keyword", keyword);
        model.addAttribute("minPrice", minPrice);
        model.addAttribute("maxPrice", maxPrice);
        model.addAttribute("categories", productService.findAllCategories());
        return "product/list";
    }

    /** 商品详情页 GET /products/{id} */
    @GetMapping("/products/{id}")
    public String detail(@PathVariable Long id, Model model) {
        Product product = productService.findById(id);
        if (product == null) {
            return "redirect:/products";
        }
        model.addAttribute("product", product);
        return "product/detail";
    }
}
