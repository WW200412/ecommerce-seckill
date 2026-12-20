package com.ecommerce.shop.service;

import com.ecommerce.shop.common.BizException;
import com.ecommerce.shop.dto.OrderVO;
import com.ecommerce.shop.entity.Address;
import com.ecommerce.shop.entity.CartItem;
import com.ecommerce.shop.entity.OrderEntity;
import com.ecommerce.shop.entity.OrderItem;
import com.ecommerce.shop.entity.Product;
import com.ecommerce.shop.repository.AddressRepository;
import com.ecommerce.shop.repository.CartItemRepository;
import com.ecommerce.shop.repository.OrderRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class OrderService {

    private final CartItemRepository cartRepository;
    private final OrderRepository orderRepository;
    private final ProductService productService;
    private final AddressRepository addressRepository;
    private final StringRedisTemplate stringRedisTemplate;

    public OrderService(CartItemRepository cartRepository, OrderRepository orderRepository,
                        ProductService productService, AddressRepository addressRepository,
                        StringRedisTemplate stringRedisTemplate) {
        this.cartRepository = cartRepository;
        this.orderRepository = orderRepository;
        this.productService = productService;
        this.addressRepository = addressRepository;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /** 购物车下单：事务内逐项加锁扣库存，全部成功才生成订单 */
    @Transactional
    public OrderVO checkout(Long userId) {
        List<CartItem> cartItems = cartRepository.findByUserId(userId);
        if (cartItems.isEmpty()) {
            throw BizException.badRequest("购物车为空，无法下单");
        }
        return createOrderFromCart(userId, cartItems);
    }

    /** 仅结算勾选的购物车项，其余商品保留在购物车 */
    @Transactional
    public OrderVO checkoutSelected(Long userId, List<Long> cartItemIds) {
        if (cartItemIds == null || cartItemIds.isEmpty()) {
            throw BizException.badRequest("请先选择要结算的商品");
        }
        List<CartItem> selected = cartRepository.findByUserId(userId).stream()
                .filter(item -> cartItemIds.contains(item.getId())).toList();
        if (selected.isEmpty()) {
            throw BizException.badRequest("所选商品已不在购物车");
        }
        return createOrderFromCart(userId, selected);
    }

    private OrderVO createOrderFromCart(Long userId, List<CartItem> cartItems) {
        BigDecimal total = BigDecimal.ZERO;
        List<OrderItem> orderItems = new ArrayList<>();
        for (CartItem cartItem : cartItems) {
            Product product = productService.reduceSpecStockWithLock(
                    cartItem.getProductId(), cartItem.getSpecLabel(), cartItem.getQuantity());
            BigDecimal price = cartItem.getPriceSnapshot() == null
                    ? (product.getPrice() == null ? BigDecimal.ZERO : product.getPrice())
                    : cartItem.getPriceSnapshot();
            String spec = cartItem.getSpecLabel() == null ? product.getSpec() : cartItem.getSpecLabel();
            total = total.add(price.multiply(BigDecimal.valueOf(cartItem.getQuantity())));
            orderItems.add(new OrderItem(null, product.getId(), product.getName(), price,
                    cartItem.getQuantity(), product.getImgUrl(), spec));
        }
        OrderEntity order = buildOrder(newOrderNo("N"), userId, total, orderItems);
        applyAddressSnapshot(order, userId);
        orderRepository.save(order);
        cartRepository.deleteAll(cartItems);
        return toVO(order);
    }

    /** 立即购买：单件商品直购，只扣当前商品库存并生成订单，不读取、不清空购物车 */
    @Transactional
    public OrderVO buyNow(Long userId, Long productId, String specLabel, int quantity) {
        Product product = productService.reduceSpecStockWithLock(productId, specLabel, quantity);
        BigDecimal price = com.ecommerce.shop.util.SpecOptions.priceOf(product, specLabel);
        String spec = com.ecommerce.shop.util.SpecOptions.normalizeLabel(product, specLabel);
        BigDecimal total = price.multiply(BigDecimal.valueOf(quantity));
        OrderItem item = new OrderItem(null, product.getId(), product.getName(), price,
                quantity, product.getImgUrl(), spec);
        OrderEntity order = buildOrder(newOrderNo("N"), userId, total, List.of(item));
        applyAddressSnapshot(order, userId);
        orderRepository.save(order);
        return toVO(order);
    }

    /** 秒杀消费者落库：只扣 1 件库存并生成一笔订单 */
    @Transactional
    public OrderVO createSeckillOrder(Long userId, Long productId) {
        Product product = productService.reduceStockWithLock(productId, 1);
        BigDecimal price = product.getPrice() == null ? BigDecimal.ZERO : product.getPrice();
        OrderEntity order = buildOrder(newOrderNo("S"), userId, price,
                List.of(new OrderItem(null, product.getId(), product.getName(), price,
                        1, product.getImgUrl(), product.getSpec())));
        applyAddressSnapshot(order, userId);
        orderRepository.save(order);
        return toVO(order);
    }

    private OrderEntity buildOrder(String no, Long userId, BigDecimal total, List<OrderItem> items) {
        OrderEntity order = new OrderEntity();
        order.setOrderNo(no);
        order.setUserId(userId);
        order.setTotalAmount(total);
        order.setStatus("CREATED");
        order.setCreatedAt(LocalDateTime.now());
        order.setItems(items);
        return order;
    }

    /** 下单时把用户默认地址快照写入订单，后续修改地址不影响历史订单 */
    private void applyAddressSnapshot(OrderEntity order, Long userId) {
        Address addr = addressRepository.findByUserIdAndIsDefaultTrue(userId).orElse(null);
        if (addr != null) {
            order.setReceiver(addr.getReceiver());
            order.setPhone(addr.getPhone());
            order.setRegion(addr.getRegion());
            order.setDetail(addr.getDetail());
        }
    }

    @Transactional(readOnly = true)
    public List<OrderVO> myOrders(Long userId) {
        return orderRepository.findByUserIdOrderByCreatedAtDesc(userId).stream().map(this::toVO).toList();
    }

    @Transactional(readOnly = true)
    public OrderVO getByOrderNo(Long userId, String orderNo) {
        OrderEntity order = orderRepository.findByOrderNo(orderNo)
                .orElseThrow(() -> BizException.notFound("订单不存在"));
        if (!order.getUserId().equals(userId)) {
            throw new BizException(403, "不能查看他人的订单");
        }
        return toVO(order);
    }

    /** 取消待发货订单：回补数据库库存与秒杀预库存，刷新商品缓存，订单置为已取消 */
    @Transactional
    public OrderVO cancelOrder(Long userId, String orderNo) {
        OrderEntity order = orderRepository.findByOrderNo(orderNo)
                .orElseThrow(() -> BizException.notFound("订单不存在"));
        if (!order.getUserId().equals(userId)) {
            throw new BizException(403, "不能操作他人的订单");
        }
        if (!"CREATED".equals(order.getStatus())) {
            throw BizException.conflict("当前订单状态不可取消");
        }
        List<OrderItem> items = order.getItems() == null ? List.of() : order.getItems();
        for (OrderItem item : items) {
            int qty = item.getQuantity() == null ? 0 : item.getQuantity();
            if (qty <= 0) {
                continue;
            }
            // 回补数据库库存（悲观锁 + 刷新商品缓存）
            productService.restoreStock(item.getProductId(), qty);
            // 若该商品参与过秒杀活动，同步回补 Redis 预库存，避免取消后预库存永久减少
            String stockKey = "seckill:stock:" + item.getProductId();
            if (Boolean.TRUE.equals(stringRedisTemplate.hasKey(stockKey))) {
                stringRedisTemplate.opsForValue().increment(stockKey, qty);
            }
        }
        order.setStatus("CANCELLED");
        orderRepository.save(order);
        return toVO(order);
    }

    private String newOrderNo(String prefix) {
        return prefix + System.currentTimeMillis()
                + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private OrderVO toVO(OrderEntity order) {
        // 事务内显式初始化懒加载集合并拷贝为普通 ArrayList，避免 session 关闭后序列化触发懒加载
        List<OrderItem> items = order.getItems() == null
                ? List.of() : new ArrayList<>(order.getItems());
        return new OrderVO(order.getOrderNo(), order.getUserId(), order.getTotalAmount(),
                order.getStatus(), order.getCreatedAt(),
                order.getReceiver(), order.getPhone(), order.getRegion(), order.getDetail(), items);
    }
}
