package com.jxust.grade.security;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtUtilTest {

    private static final String SECRET = "unit-test-secret-key-0123456789-0123456789-0123456789";

    private final JwtUtil jwtUtil = new JwtUtil(SECRET, 24);

    @Test
    void generateThenParseRoundTrips() {
        LoginUser user = new LoginUser(42L, "T001", "TEACHER");
        String token = jwtUtil.generate(user);
        assertThat(token).isNotBlank();
        assertThat(jwtUtil.parse(token)).isEqualTo(user);
    }

    @Test
    void expiredTokenThrows() {
        JwtUtil expiredUtil = new JwtUtil(SECRET, -1);
        String token = expiredUtil.generate(new LoginUser(1L, "admin", "ADMIN"));
        assertThatThrownBy(() -> expiredUtil.parse(token))
                .isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void tamperedTokenThrows() {
        String token = jwtUtil.generate(new LoginUser(1L, "admin", "ADMIN"));
        // 篡改签名段中间的一个字符（保证落在有效签名位上）
        int i = token.length() - 10;
        char c = token.charAt(i);
        String tampered = token.substring(0, i) + (c == 'A' ? 'B' : 'A') + token.substring(i + 1);
        assertThatThrownBy(() -> jwtUtil.parse(tampered))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void tokenSignedWithOtherSecretThrows() {
        String token = new JwtUtil(SECRET + "-other", 24)
                .generate(new LoginUser(1L, "admin", "ADMIN"));
        assertThatThrownBy(() -> jwtUtil.parse(token))
                .isInstanceOf(JwtException.class);
    }
}