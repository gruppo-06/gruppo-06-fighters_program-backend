package it.fightersprogram.config;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import it.fightersprogram.common.error.ApiError;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger LOGGER = LoggerFactory.getLogger(RateLimitFilter.class);
    private static final Duration WINDOW_TTL = Duration.ofSeconds(60);
    private static final String AUTH_LOGIN_PATH = "/api/auth/login";
    private static final String AUTH_REGISTER_PATH = "/api/auth/register";

    private final StringRedisTemplate redisTemplate;
    private final JsonMapper jsonMapper;
    private final boolean enabled;
    private final long generalLimit;
    private final long authLimit;

    public RateLimitFilter(StringRedisTemplate redisTemplate, JsonMapper jsonMapper,
            @Value("${ratelimit.enabled:true}") boolean enabled,
            @Value("${ratelimit.general-per-minute:120}") long generalLimit,
            @Value("${ratelimit.auth-per-minute:10}") long authLimit) {
        this.redisTemplate = redisTemplate;
        this.jsonMapper = jsonMapper;
        this.enabled = enabled;
        this.generalLimit = generalLimit;
        this.authLimit = authLimit;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !enabled || !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        String identity = currentUserId();
        String identityType = identity == null ? "ip" : "user";
        String identityValue = identity == null ? request.getRemoteAddr() : identity;
        long minuteWindow = System.currentTimeMillis() / 60_000L;
        String key = "ratelimit:" + identityType + ":" + identityValue + ":" + minuteWindow;
        long limit = isAuthPath(path) ? authLimit : generalLimit;

        Long count;
        try {
            count = redisTemplate.opsForValue().increment(key);
            if (count != null && count == 1L) {
                redisTemplate.expire(key, WINDOW_TTL);
            }
        } catch (DataAccessException exception) {
            LOGGER.warn("Redis unavailable; allowing request without rate limiting", exception);
            deleteKeyAfterRedisFailure(key);
            chain.doFilter(request, response);
            return;
        }

        if (count != null && count > limit) {
            Long ttl;
            try {
                ttl = redisTemplate.getExpire(key, TimeUnit.SECONDS);
            } catch (DataAccessException exception) {
                LOGGER.warn("Redis unavailable while reading rate limit TTL; allowing request", exception);
                chain.doFilter(request, response);
                return;
            }
            writeRateLimitError(response, ttl == null || ttl < 1 ? 1 : ttl);
            return;
        }

        chain.doFilter(request, response);
    }

    private static boolean isAuthPath(String path) {
        return AUTH_LOGIN_PATH.equals(path) || AUTH_REGISTER_PATH.equals(path);
    }

    private static String currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof Jwt jwt) {
            return jwt.getSubject();
        }
        return null;
    }

    private void writeRateLimitError(HttpServletResponse response, long retryAfterSeconds) throws IOException {
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setHeader("Retry-After", Long.toString(retryAfterSeconds));
        jsonMapper.writeValue(response.getOutputStream(), ApiError.of("TOO_MANY_REQUESTS", "Too many requests"));
    }

    private void deleteKeyAfterRedisFailure(String key) {
        try {
            redisTemplate.delete(key);
        } catch (DataAccessException cleanupFailure) {
            LOGGER.debug("Could not clean up rate limit key after Redis failure", cleanupFailure);
        }
    }
}
