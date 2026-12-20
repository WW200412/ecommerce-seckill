package com.ecommerce.shop.service;

import com.ecommerce.shop.common.BizException;
import com.ecommerce.shop.dto.CartVO;
import com.ecommerce.shop.entity.CartItem;
import com.ecommerce.shop.entity.Product;
import com.ecommerce.shop.repository.CartItemRepository;
import com.ecommerce.shop.util.SpecOptions;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Service
public class CartService {

    private final CartItemRepository cartRepository;
    private final ProductService productService;

    public CartService(CartItemRepository cartRepository, ProductService productService) {
        this.cartRepository = cartRepository;
        this.productService = productService;
    }

    @Transactional
    public void add(Long userId, Long productId, int quantity, String specLabel) {
        Product product = productService.findById(productId);
        if (product == null) {
            throw BizException.notFound("商品不存在");
        }
        String label = SpecOptions.normalizeLabel(product, specLabel);
        BigDecimal unitPrice = SpecOptions.priceOf(product, label);

        CartItem item = cartRepository.findByUserIdAndProductIdAndSpecLabel(userId, productId, label).orElse(null);
        int existing = item == null ? 0 : item.getQuantity();
        if (product.getStock() == null || existing + quantity > product.getStock()) {
            throw BizException.conflict("库存不足");
        }
        if (item == null) {
            item = new CartItem(null, userId, productId, quantity);
            item.setSpecLabel(label);
            item.setPriceSnapshot(unitPrice);
        } else {
            item.setQuantity(existing + quantity);
            item.setPriceSnapshot(unitPrice);
        }
        cartRepository.save(item);
    }

    @Transactional(readOnly = true)
    public List<CartVO> list(Long userId) {
        List<CartVO> result = new ArrayList<>();
        for (CartItem item : cartRepository.findByUserId(userId)) {
            Product product = productService.findById(item.getProductId());
            if (product == null) {
                continue;
            }
            BigDecimal price = item.getPriceSnapshot() == null
                    ? (product.getPrice() == null ? BigDecimal.ZERO : product.getPrice())
                    : item.getPriceSnapshot();
            String spec = item.getSpecLabel() == null ? product.getSpec() : item.getSpecLabel();
            result.add(new CartVO(item.getId(), product.getId(), product.getName(), product.getImgUrl(), spec,
                    price, item.getQuantity(),
                    price.multiply(BigDecimal.valueOf(item.getQuantity())), product.getStock()));
        }
        return result;
    }

    @Transactional
    public void updateQuantity(Long userId, Long productId, String specLabel, int quantity) {
        CartItem item = locate(userId, productId, specLabel);
        if (quantity <= 0) {
            cartRepository.delete(item);
            return;
        }
        Product product = productService.findById(productId);
        if (product == null || product.getStock() == null || product.getStock() < quantity) {
            throw BizException.conflict("库存不足");
        }
        item.setQuantity(quantity);
        cartRepository.save(item);
    }

    @Transactional
    public void remove(Long userId, Long productId, String specLabel) {
        cartRepository.delete(locate(userId, productId, specLabel));
    }

    private CartItem locate(Long userId, Long productId, String specLabel) {
        Product product = productService.findById(productId);
        String label = product == null ? specLabel : SpecOptions.normalizeLabel(product, specLabel);
        return cartRepository.findByUserIdAndProductIdAndSpecLabel(userId, productId, label)
                .orElseThrow(() -> BizException.notFound("购物车项不存在"));
    }
}
