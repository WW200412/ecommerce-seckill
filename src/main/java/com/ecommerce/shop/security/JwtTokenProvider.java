package com.ecommerce.shop.security;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/** 轻量 JWT（HMAC-SHA256）签发与校验，不依赖额外第三方库 */
@Component
public class JwtTokenProvider {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final long EXPIRES_IN_SECONDS = 7200;

    private final String secret;

    public JwtTokenProvider(@Value("${app.security.secret}") String secret) {
        this.secret = secret;
    }

    public String createToken(String username, String role) {
        String header = encode(Map.of("alg", "HS256", "typ", "JWT"));
        long seconds = System.currentTimeMillis() / 1000;
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("username", username);
        payload.put("role", role);
        payload.put("iat", seconds);
        payload.put("exp", seconds + EXPIRES_IN_SECONDS);
        String body = encode(payload);
        String input = header + "." + body;
        return input + "." + sign(input);
    }

    public boolean validate(String token) {
        if (token == null || token.isBlank()) {
            return false;
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            return false;
        }
        String expected = sign(parts[0] + "." + parts[1]);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                parts[2].getBytes(StandardCharsets.UTF_8))) {
            return false;
        }
        Object exp = payload(token).get("exp");
        return exp instanceof Number number && number.longValue() > System.currentTimeMillis() / 1000;
    }

    public String getUsername(String token) {
        return String.valueOf(payload(token).get("username"));
    }

    public String getRole(String token) {
        return String.valueOf(payload(token).get("role"));
    }

    public long getExpiresInSeconds() {
        return EXPIRES_IN_SECONDS;
    }

    private Map<String, Object> payload(String token) {
        try {
            String[] parts = token.split("\\.");
            byte[] bytes = Base64.getUrlDecoder().decode(parts[1]);
            return MAPPER.readValue(bytes, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception e) {
            return Map.of();
        }
    }

    private String encode(Object value) {
        try {
            return Base64.getUrlEncoder().withoutPadding().encodeToString(MAPPER.writeValueAsBytes(value));
        } catch (JacksonException e) {
            throw new IllegalStateException("生成 Token 失败", e);
        }
    }

    private String sign(String input) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("签名失败", e);
        }
    }
}
