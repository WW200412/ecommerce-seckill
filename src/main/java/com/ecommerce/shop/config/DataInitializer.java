package com.ecommerce.shop.config;

import com.ecommerce.shop.entity.AppUser;
import com.ecommerce.shop.entity.Product;
import com.ecommerce.shop.repository.AppUserRepository;
import com.ecommerce.shop.repository.ProductRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.util.List;

/** 初始化演示数据：3 个用户（含管理员）、1000 个真实感商品（来自 data/products.json） */
@Component
public class DataInitializer implements ApplicationRunner {

    private final AppUserRepository userRepository;
    private final ProductRepository productRepository;
    private final PasswordEncoder passwordEncoder;
    private final StringRedisTemplate stringRedisTemplate;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    public DataInitializer(AppUserRepository userRepository, ProductRepository productRepository,
                           PasswordEncoder passwordEncoder, StringRedisTemplate stringRedisTemplate,
                           JdbcTemplate jdbcTemplate) {
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.passwordEncoder = passwordEncoder;
        this.stringRedisTemplate = stringRedisTemplate;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        fixCartIndexes();
        if (userRepository.count() == 0) {
            userRepository.saveAll(List.of(
                    new AppUser(null, "admin", passwordEncoder.encode("admin123"), "管理员", "ADMIN", null, null),
                    new AppUser(null, "userA", passwordEncoder.encode("123456"), "小明", "USER", null, null),
                    new AppUser(null, "userB", passwordEncoder.encode("123456"), "小红", "USER", null, null)));
        }

        boolean legacy = productRepository.findAll().stream()
                .anyMatch(p -> (p.getName() != null && p.getName().startsWith("商品-"))
                        || p.getSpecOptions() == null || p.getSpecOptions().isBlank());
        if (productRepository.count() == 0 || legacy) {
            productRepository.deleteAll();
            // 重置自增计数器，保证重建后商品编号从 1 开始、与数据文件编号一致（1~1000）
            jdbcTemplate.execute("ALTER TABLE t_product AUTO_INCREMENT = 1");
            List<Product> products = loadProducts();
            productRepository.saveAll(products);
            clearProductCache();
        }
    }

    /**
     * 早期版本 t_cart_item 的唯一键只有 (user_id, product_id)，导致同一商品不同规格无法共存。
     * 这里自动删除旧的二列唯一键，保留实体的 (user_id, product_id, spec_label) 三列唯一键。
     */
    private void fixCartIndexes() {
        try {
            List<String> oldIndexes = jdbcTemplate.queryForList(
                    "select index_name from information_schema.statistics "
                            + "where table_schema = database() and table_name = 't_cart_item' "
                            + "and non_unique = 0 group by index_name having count(*) = 2",
                    String.class);
            for (String index : oldIndexes) {
                jdbcTemplate.execute("alter table t_cart_item drop index `" + index + "`");
                log.info("已删除购物车旧唯一索引：{}", index);
            }
        } catch (Exception e) {
            log.warn("购物车索引检查跳过：{}", e.getMessage());
        }
    }

    private List<Product> loadProducts() {
        try (InputStream in = new ClassPathResource("data/products.json").getInputStream()) {
            List<Product> products = objectMapper.readValue(in, new TypeReference<List<Product>>() {});
            // 主键由数据库自增生成，避免 JSON 自带 id 被当作已存在实体执行更新
            products.forEach(p -> p.setId(null));
            return products;
        } catch (Exception e) {
            throw new IllegalStateException("商品数据文件加载失败：" + e.getMessage(), e);
        }
    }

    private void clearProductCache() {
        try {
            List<String> keys = List.copyOf(stringRedisTemplate.keys("shop:*"));
            if (!keys.isEmpty()) {
                stringRedisTemplate.delete(keys);
            }
        } catch (Exception ignored) {
            // 缓存清理失败不阻断启动
        }
    }
}
