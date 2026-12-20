package com.ecommerce.shop.util;

import com.ecommerce.shop.entity.Product;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 商品规格选项解析：specOptions 为 JSON 文本
 * [{"label":"标准版","price":99.00,"stock":20}, ...]。
 * 未配置规格时回退为单规格（label=商品默认规格，price=商品最低价，stock=商品总库存）。
 */
public final class SpecOptions {

    public record Spec(String label, BigDecimal price, Integer stock) {}

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private SpecOptions() {}

    public static List<Spec> parse(Product product) {
        List<Spec> specs = new ArrayList<>();
        int fallbackStock = product.getStock() == null ? 0 : product.getStock();
        String json = product.getSpecOptions();
        if (json != null && !json.isBlank()) {
            try {
                List<com.fasterxml.jackson.databind.JsonNode> nodes =
                        MAPPER.readValue(json, MAPPER.getTypeFactory().constructCollectionType(List.class, com.fasterxml.jackson.databind.JsonNode.class));
                for (com.fasterxml.jackson.databind.JsonNode node : nodes) {
                    String label = node.path("label").asText(null);
                    BigDecimal price = node.has("price") && !node.get("price").isNull()
                            ? new BigDecimal(node.get("price").asText())
                            : product.getPrice();
                    Integer stock = node.has("stock") && !node.get("stock").isNull()
                            ? node.get("stock").asInt() : fallbackStock;
                    if (label != null && !label.isBlank()) {
                        specs.add(new Spec(label.trim(), price, stock));
                    }
                }
            } catch (Exception ignored) {
                // 解析失败时回退到单规格
            }
        }
        if (specs.isEmpty()) {
            String label = product.getSpec() == null ? "默认" : product.getSpec();
            BigDecimal price = product.getPrice() == null ? BigDecimal.ZERO : product.getPrice();
            specs.add(new Spec(label, price, fallbackStock));
        }
        return specs;
    }

    /** 按规格标签取单价；标签为空或匹配不到时返回最低价（第一个规格价）。 */
    public static BigDecimal priceOf(Product product, String label) {
        List<Spec> specs = parse(product);
        if (label != null && !label.isBlank()) {
            for (Spec spec : specs) {
                if (spec.label().equals(label.trim())) {
                    return spec.price();
                }
            }
        }
        return specs.get(0).price();
    }

    /** 按规格标签取库存；标签为空或匹配不到时返回首档库存。 */
    public static int stockOf(Product product, String label) {
        List<Spec> specs = parse(product);
        if (label != null && !label.isBlank()) {
            for (Spec spec : specs) {
                if (spec.label().equals(label.trim())) {
                    return spec.stock() == null ? 0 : spec.stock();
                }
            }
        }
        return specs.get(0).stock() == null ? 0 : specs.get(0).stock();
    }

    /** 规格标签规范化：为空时返回默认规格标签。 */
    public static String normalizeLabel(Product product, String label) {
        if (label != null && !label.isBlank()) {
            return label.trim();
        }
        return parse(product).get(0).label();
    }
}
