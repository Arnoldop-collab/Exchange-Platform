package com.exchange.core.identity.apikey;

import com.exchange.core.identity.security.UserPrincipal;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Binance Spot–style HMAC auth via headers:
 * {@code X-MBX-APIKEY}, {@code X-MBX-TIMESTAMP}, {@code X-MBX-SIGNATURE}, optional {@code X-MBX-RECVWINDOW}.
 */
@Component
public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    public static final String HDR_API_KEY = "X-MBX-APIKEY";
    public static final String HDR_TIMESTAMP = "X-MBX-TIMESTAMP";
    public static final String HDR_SIGNATURE = "X-MBX-SIGNATURE";
    public static final String HDR_RECV_WINDOW = "X-MBX-RECVWINDOW";

    private static final long DEFAULT_RECV_WINDOW_MS = 5_000L;
    private static final long MAX_RECV_WINDOW_MS = 60_000L;

    private final ApiKeyService apiKeyService;
    private final ObjectMapper objectMapper;

    public ApiKeyAuthenticationFilter(ApiKeyService apiKeyService, ObjectMapper objectMapper) {
        this.apiKeyService = apiKeyService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String key = request.getHeader(HDR_API_KEY);
        return key == null || key.isBlank();
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        CachedBodyHttpServletRequest wrapped = new CachedBodyHttpServletRequest(request);
        try {
            authenticate(wrapped);
            filterChain.doFilter(wrapped, response);
        } catch (ApiKeyAuthException ex) {
            SecurityContextHolder.clearContext();
            writeError(response, ex.code, ex.getMessage(), ex.httpStatus);
        }
    }

    private void authenticate(CachedBodyHttpServletRequest request) {
        String apiKey = request.getHeader(HDR_API_KEY);
        String timestamp = request.getHeader(HDR_TIMESTAMP);
        String signature = request.getHeader(HDR_SIGNATURE);
        if (timestamp == null || signature == null) {
            throw new ApiKeyAuthException("APIKEY_SIGN_REQUIRED", "timestamp and signature headers required", 401);
        }

        long ts;
        try {
            ts = Long.parseLong(timestamp.trim());
        } catch (NumberFormatException e) {
            throw new ApiKeyAuthException("INVALID_TIMESTAMP", "timestamp must be epoch millis", 400);
        }

        long recvWindow = DEFAULT_RECV_WINDOW_MS;
        String recvHeader = request.getHeader(HDR_RECV_WINDOW);
        if (recvHeader != null && !recvHeader.isBlank()) {
            try {
                recvWindow = Long.parseLong(recvHeader.trim());
            } catch (NumberFormatException e) {
                throw new ApiKeyAuthException("INVALID_RECVWINDOW", "recvWindow must be a number", 400);
            }
        }
        if (recvWindow <= 0 || recvWindow > MAX_RECV_WINDOW_MS) {
            throw new ApiKeyAuthException("INVALID_RECVWINDOW", "recvWindow out of range", 400);
        }
        long now = System.currentTimeMillis();
        if (Math.abs(now - ts) > recvWindow) {
            throw new ApiKeyAuthException("TIMESTAMP_OUTSIDE_RECVWINDOW", "timestamp outside recvWindow", 401);
        }

        ApiKeyRecord record = apiKeyService.findActiveByApiKey(apiKey.trim());
        if (record == null) {
            throw new ApiKeyAuthException("INVALID_API_KEY", "API key invalid or revoked", 401);
        }

        String clientIp = ClientIp.from(request);
        if (!IpAllowlist.allows(record.ipAllowlist(), clientIp)) {
            throw new ApiKeyAuthException("IP_NOT_ALLOWED", "client IP not in API key allowlist", 403);
        }

        String body = request.bodyAsString();
        String pathAndQuery = request.getRequestURI();
        if (request.getQueryString() != null && !request.getQueryString().isBlank()) {
            pathAndQuery = pathAndQuery + "?" + request.getQueryString();
        }
        String payload = HmacSigner.payload(timestamp.trim(), request.getMethod(), pathAndQuery, body);
        String expected = HmacSigner.signHex(record.apiSecret(), payload);
        String provided = signature.trim();
        if (!HmacSigner.equalsConstantTime(expected, provided)
                && !HmacSigner.equalsConstantTime(expected, provided.toLowerCase())) {
            throw new ApiKeyAuthException("INVALID_SIGNATURE", "signature mismatch", 401);
        }

        String method = request.getMethod().toUpperCase();
        boolean mutating = !(method.equals("GET") || method.equals("HEAD") || method.equals("OPTIONS"));
        if (mutating && !record.canTrade()) {
            throw new ApiKeyAuthException("PERMISSION_DENIED", "API key lacks TRADE permission", 403);
        }
        if (!mutating && !record.canRead()) {
            throw new ApiKeyAuthException("PERMISSION_DENIED", "API key lacks READ permission", 403);
        }

        Map<String, Object> user = apiKeyService.loadUserEmailAndRoles(record.userId());
        @SuppressWarnings("unchecked")
        List<String> roles = (List<String>) user.get("roles");
        UserPrincipal principal =
                new UserPrincipal(record.userId(), (String) user.get("email"), roles == null ? List.of() : roles);
        var auth = new UsernamePasswordAuthenticationToken(principal, "API_KEY", principal.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(auth);
        apiKeyService.touchLastUsed(record.id());
    }

    private void writeError(HttpServletResponse response, String code, String message, int status) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("message", message);
        body.put("traceId", UUID.randomUUID().toString());
        body.put("data", null);
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }

    private static final class ApiKeyAuthException extends RuntimeException {
        private final String code;
        private final int httpStatus;

        private ApiKeyAuthException(String code, String message, int httpStatus) {
            super(message);
            this.code = code;
            this.httpStatus = httpStatus;
        }
    }
}
