package it.fightersprogram;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = { "ratelimit.enabled=true", "ratelimit.auth-per-minute=10" })
@AutoConfigureMockMvc
@Transactional
class RateLimitApiTest {

    private static final String EMAIL = "rate_limit@example.com";
    private static final String PASSWORD = "correct-horse-1";
    private static final String IP_KEY_PATTERN = "ratelimit:ip:127.0.0.1:*";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @BeforeEach
    void registerUserAndResetIpCounter() throws Exception {
        TestUsers.registerAndLogin(mockMvc, "rate_limit");
        waitUntilTheNextMinuteIfNeeded();
        clearIpCounters();
    }

    @AfterEach
    void clearIpCounter() {
        clearIpCounters();
    }

    @Test
    void eleventhLoginIsRateLimitedAndLoginWorksAfterWindowExpiry() throws Exception {
        for (int attempt = 0; attempt < 10; attempt++) {
            login().andExpect(status().isOk());
        }

        MvcResult limited = login()
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code", is("TOO_MANY_REQUESTS")))
                .andExpect(header().exists("Retry-After"))
                .andReturn();
        int retryAfter = Integer.parseInt(limited.getResponse().getHeader("Retry-After"));
        assertTrue(retryAfter > 0 && retryAfter <= 60);

        String key = redisTemplate.keys(IP_KEY_PATTERN).stream().findFirst().orElseThrow();
        redisTemplate.expire(key, Duration.ofMillis(1));
        Thread.sleep(100);

        login().andExpect(status().isOk());
    }

    private org.springframework.test.web.servlet.ResultActions login() throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(EMAIL, PASSWORD)));
    }

    private void clearIpCounters() {
        Set<String> keys = redisTemplate.keys(IP_KEY_PATTERN);
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
    }

    private static void waitUntilTheNextMinuteIfNeeded() throws InterruptedException {
        long millisUntilBoundary = 60_000 - System.currentTimeMillis() % 60_000;
        if (millisUntilBoundary < 15_000) {
            Thread.sleep(millisUntilBoundary + 100);
        }
    }
}
