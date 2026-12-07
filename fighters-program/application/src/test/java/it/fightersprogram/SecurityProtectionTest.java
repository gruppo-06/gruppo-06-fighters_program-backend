package it.fightersprogram;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "ratelimit.enabled=false")
@AutoConfigureMockMvc
@Transactional
class SecurityProtectionTest {

    private static final String KEY_HEADER = "Idempotency-Key";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void clearRedisProtectionKeys() {
        clearRedisKeys("login-fail:*", "ratelimit:*");
    }

    @AfterEach
    void cleanRedisProtectionKeys() {
        clearRedisKeys("login-fail:*", "ratelimit:*");
    }

    @Test
    void concurrentRequestsWithTheSameKeyReportConflict() throws Exception {
        String token = TestUsers.registerAndLogin(mockMvc, "security_concurrent");
        long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM app_user WHERE nickname = ?", Long.class, "security_concurrent");
        long packId = jdbcTemplate.queryForObject(
                "SELECT id FROM pack WHERE name = 'Pacchetto Base'", Long.class);
        String key = "security-concurrent-key";
        String path = "/api/packs/" + packId + "/open";

        jdbcTemplate.update("""
                INSERT INTO idempotency_record (user_id, idempotency_key, request_hash, status)
                VALUES (?, ?, ?, 'IN_PROGRESS')
                """, userId, key, requestHash("POST", path, new byte[0]));

        for (int attempt = 0; attempt < 2; attempt++) {
            mockMvc.perform(post(path)
                            .header(HttpHeaders.AUTHORIZATION, token)
                            .header(KEY_HEADER, key))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code", is("CONFLICT")));
        }
    }

    private void clearRedisKeys(String... patterns) {
        for (String pattern : patterns) {
            Set<String> keys = redisTemplate.keys(pattern);
            if (keys != null && !keys.isEmpty()) {
                redisTemplate.delete(keys);
            }
        }
    }

    private static String requestHash(String method, String path, byte[] body) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(method.toUpperCase().getBytes(StandardCharsets.UTF_8));
            digest.update((byte) '\n');
            digest.update(path.getBytes(StandardCharsets.UTF_8));
            digest.update((byte) '\n');
            return HexFormat.of().formatHex(digest.digest(body));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
