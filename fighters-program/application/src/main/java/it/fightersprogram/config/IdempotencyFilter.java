package it.fightersprogram.config;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import it.fightersprogram.common.error.ApiError;
import it.fightersprogram.identity.CurrentUser;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import tools.jackson.databind.json.JsonMapper;

@Component
public class IdempotencyFilter extends OncePerRequestFilter {

    private static final String HEADER = "Idempotency-Key";
    private final JdbcTemplate jdbcTemplate;
    private final JsonMapper jsonMapper;

    public IdempotencyFilter(JdbcTemplate jdbcTemplate, JsonMapper jsonMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.jsonMapper = jsonMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !isProtectedEndpoint(request) || request.getHeader(HEADER) == null;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, jakarta.servlet.ServletException {
        String key = request.getHeader(HEADER);
        if (key.length() > 100) {
            writeError(response, 400, ApiError.of("BAD_REQUEST", "Idempotency-Key must be at most 100 characters"));
            return;
        }

        Object principal = SecurityContextHolder.getContext().getAuthentication() == null ? null
                : SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (!(principal instanceof Jwt jwt)) {
            chain.doFilter(request, response);
            return;
        }

        byte[] body = request.getInputStream().readAllBytes();
        String hash = requestHash(request, body);
        long userId = CurrentUser.id(jwt);
        int inserted = jdbcTemplate.update("INSERT INTO idempotency_record (user_id, idempotency_key, request_hash, status) VALUES (?, ?, ?, 'IN_PROGRESS') ON CONFLICT (user_id, idempotency_key) DO NOTHING",
                userId, key, hash);
        if (inserted == 0) {
            handleDuplicate(response, userId, key, hash);
            return;
        }

        BufferedRequest wrappedRequest = new BufferedRequest(request, body);
        CapturingResponse wrappedResponse = new CapturingResponse(response);
        try {
            chain.doFilter(wrappedRequest, wrappedResponse);
            wrappedResponse.flushBuffer();
            int status = wrappedResponse.getStatus();
            if (status >= 500) {
                jdbcTemplate.update("DELETE FROM idempotency_record WHERE user_id = ? AND idempotency_key = ?", userId, key);
            } else {
                jdbcTemplate.update("UPDATE idempotency_record SET status = 'DONE', response_status = ?, response_body = ? WHERE user_id = ? AND idempotency_key = ?",
                        status, wrappedResponse.body(), userId, key);
            }
            wrappedResponse.copyBodyToResponse();
        } catch (IOException | jakarta.servlet.ServletException | RuntimeException exception) {
            jdbcTemplate.update("DELETE FROM idempotency_record WHERE user_id = ? AND idempotency_key = ?", userId, key);
            throw exception;
        }
    }

    private void handleDuplicate(HttpServletResponse response, long userId, String key, String hash) throws IOException {
        Record record = jdbcTemplate.queryForObject(
                "SELECT request_hash, status, response_status, response_body FROM idempotency_record WHERE user_id = ? AND idempotency_key = ?",
                (rs, row) -> new Record(rs.getString(1), rs.getString(2), (Integer) rs.getObject(3), rs.getString(4)), userId, key);
        if (!record.requestHash().equals(hash)) {
            writeError(response, 422, ApiError.of("IDEMPOTENCY_KEY_REUSED", "Idempotency-Key was already used for a different request"));
        } else if ("IN_PROGRESS".equals(record.status())) {
            writeError(response, 409, ApiError.of("CONFLICT", "A request with this Idempotency-Key is already in progress"));
        } else {
            response.setStatus(record.responseStatus());
            response.setContentType("application/json");
            if (record.responseBody() != null) response.getWriter().write(record.responseBody());
        }
    }

    private void writeError(HttpServletResponse response, int status, ApiError error) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        jsonMapper.writeValue(response.getOutputStream(), error);
    }

    private static boolean isProtectedEndpoint(HttpServletRequest request) {
        if (!"POST".equalsIgnoreCase(request.getMethod())) return false;
        String path = request.getRequestURI();
        return path.matches("/api/trades/[^/]+/accept") || path.matches("/api/matches/[^/]+/accept")
                || path.matches("/api/skins/[^/]+/purchase") || path.matches("/api/packs/[^/]+/open")
                || path.equals("/api/me/credits/daily")
                || path.matches("/api/me/trophies/[^/]+/claim")
                || path.matches("/api/me/daily-challenges/[^/]+/claim")
                || path.matches("/api/me/battle-pass/levels/[^/]+/claim");
    }

    private static String requestHash(HttpServletRequest request, byte[] body) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(request.getMethod().toUpperCase().getBytes(StandardCharsets.UTF_8));
            digest.update((byte) '\n');
            digest.update(request.getRequestURI().getBytes(StandardCharsets.UTF_8));
            digest.update((byte) '\n');
            return HexFormat.of().formatHex(digest.digest(body));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private record Record(String requestHash, String status, Integer responseStatus, String responseBody) { }

    private static final class BufferedRequest extends HttpServletRequestWrapper {
        private final byte[] body;
        BufferedRequest(HttpServletRequest request, byte[] body) { super(request); this.body = body; }
        @Override public ServletInputStream getInputStream() {
            ByteArrayInputStream input = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override public int read() { return input.read(); }
                @Override public boolean isFinished() { return input.available() == 0; }
                @Override public boolean isReady() { return true; }
                @Override public void setReadListener(ReadListener listener) { }
            };
        }
        @Override public java.io.BufferedReader getReader() { return new java.io.BufferedReader(new java.io.InputStreamReader(getInputStream(), StandardCharsets.UTF_8)); }
    }

    private static final class CapturingResponse extends HttpServletResponseWrapper {
        private final ByteArrayOutputStream output = new ByteArrayOutputStream();
        private ServletOutputStream stream;
        private PrintWriter writer;
        CapturingResponse(HttpServletResponse response) { super(response); }
        @Override public ServletOutputStream getOutputStream() {
            if (stream == null) stream = new ServletOutputStream() {
                @Override public void write(int value) { output.write(value); }
                @Override public boolean isReady() { return true; }
                @Override public void setWriteListener(jakarta.servlet.WriteListener listener) { }
            };
            return stream;
        }
        @Override public PrintWriter getWriter() {
            if (writer == null) writer = new PrintWriter(new java.io.OutputStreamWriter(output, StandardCharsets.UTF_8));
            return writer;
        }
        @Override public void flushBuffer() throws IOException {
            if (writer != null) writer.flush();
            if (stream != null) stream.flush();
        }
        String body() { return output.toString(StandardCharsets.UTF_8); }
        void copyBodyToResponse() throws IOException { getResponse().getOutputStream().write(output.toByteArray()); }
    }
}
