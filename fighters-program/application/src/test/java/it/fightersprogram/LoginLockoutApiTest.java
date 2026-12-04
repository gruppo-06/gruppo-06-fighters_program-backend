package it.fightersprogram;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = {
        "identity.lockout.max-attempts=5",
        "identity.lockout.duration=2s",
        "ratelimit.enabled=false"
})
@AutoConfigureMockMvc
@Transactional
class LoginLockoutApiTest {

    private static final String PASSWORD = "correct-horse-1";
    private static final String LOCKOUT_EMAIL = "lockout@example.com";
    private static final String RESET_EMAIL = "counter-reset@example.com";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @BeforeEach
    void clearLoginFailureCounters() {
        deleteLoginFailureCounters();
    }

    @AfterEach
    void cleanUpLoginFailureCounters() {
        deleteLoginFailureCounters();
    }

    @Test
    void fiveFailuresLockOutCorrectCredentialsUntilTheCounterExpires() throws Exception {
        register("lockout_user", LOCKOUT_EMAIL);

        String failedResponse = null;
        for (int attempt = 0; attempt < 5; attempt++) {
            var result = login(LOCKOUT_EMAIL, "wrong-password").andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message", is("Invalid email or password")))
                    .andReturn().getResponse().getContentAsString();
            if (failedResponse == null) {
                failedResponse = result;
            }
        }

        String blockedResponse = login(LOCKOUT_EMAIL, PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", is("Invalid email or password")))
                .andReturn().getResponse().getContentAsString();
        assertEquals(failedResponse, blockedResponse);

        Thread.sleep(2_200);
        login(LOCKOUT_EMAIL, PASSWORD).andExpect(status().isOk());
    }

    @Test
    void successfulLoginClearsFailuresBeforeTheLockoutThreshold() throws Exception {
        register("reset_user", RESET_EMAIL);

        for (int attempt = 0; attempt < 4; attempt++) {
            login(RESET_EMAIL, "wrong-password").andExpect(status().isUnauthorized());
        }
        login(RESET_EMAIL, PASSWORD).andExpect(status().isOk());
        assertNull(redisTemplate.opsForValue().get("login-fail:" + RESET_EMAIL));

        for (int attempt = 0; attempt < 4; attempt++) {
            login(RESET_EMAIL, "wrong-password").andExpect(status().isUnauthorized());
        }
        login(RESET_EMAIL, PASSWORD).andExpect(status().isOk());
    }

    @Test
    void failureCounterUsesLowercaseEmail() throws Exception {
        login("UNKNOWN@EXAMPLE.COM", "wrong-password")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", is("Invalid email or password")));

        assertEquals("1", redisTemplate.opsForValue().get("login-fail:unknown@example.com"));
        assertNull(redisTemplate.opsForValue().get("login-fail:UNKNOWN@EXAMPLE.COM"));
    }

    private void register(String nickname, String email) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"nickname":"%s","email":"%s","password":"%s"}
                        """.formatted(nickname, email, PASSWORD)))
                .andExpect(status().isCreated());
    }

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s","password":"%s"}
                        """.formatted(email, password)));
    }

    private void deleteLoginFailureCounters() {
        Set<String> keys = redisTemplate.keys("login-fail:*");
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
    }
}
