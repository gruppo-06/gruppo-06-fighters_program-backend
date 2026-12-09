package it.fightersprogram.identity;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Locale;

import it.fightersprogram.common.error.UnauthorizedException;
import it.fightersprogram.identity.domain.AppUser;
import it.fightersprogram.identity.domain.UserRepository;
import it.fightersprogram.identity.security.TokenIssuer;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LoginService {

    private static final String INVALID_CREDENTIALS = "Invalid email or password";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenIssuer tokenIssuer;
    private final StringRedisTemplate redisTemplate;

    @Value("${identity.lockout.max-attempts:5}")
    private int maxAttempts;

    @Value("${identity.lockout.duration:15m}")
    private Duration lockoutDuration;

    public TokenResponse login(LoginRequest request) {
        String redisKey = failureKey(request.email());
        Long currentFailures = readFailureCount(redisKey);
        if (currentFailures != null && currentFailures >= maxAttempts) {
            incrementFailureCount(redisKey);
            throw new UnauthorizedException(INVALID_CREDENTIALS);
        }

        AppUser user = userRepository.findByEmail(request.email())
                .filter(candidate -> passwordEncoder.matches(request.password(), candidate.getPasswordHash()))
                .orElse(null);
        if (user == null) {
            incrementFailureCount(redisKey);
            throw new UnauthorizedException(INVALID_CREDENTIALS);
        }

        redisTemplate.delete(redisKey);
        return tokenIssuer.issueFor(user);
    }

    private String failureKey(String email) {
        return "login-fail:" + email.toLowerCase(Locale.ROOT);
    }

    private Long readFailureCount(String key) {
        String count = redisTemplate.opsForValue().get(key);
        return count == null ? null : Long.valueOf(count);
    }

    private void incrementFailureCount(String key) {
        Long failures = redisTemplate.opsForValue().increment(key);
        if (failures != null && failures == 1L) {
            redisTemplate.expire(key, lockoutDuration);
        }
    }
}
