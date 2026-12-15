package com.exchange.core.common.ratelimit;

import com.exchange.core.common.ratelimit.RateLimitService.Decision;
import com.exchange.core.identity.apikey.ApiKeyAuthenticationFilter;
import com.exchange.core.identity.apikey.ClientIp;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Binance-style request weight gate. Sets {@code X-MBX-USED-WEIGHT-1M}; 429 + {@code Retry-After} when exceeded.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class RateLimitFilter extends OncePerRequestFilter {

    public static final String HDR_USED_WEIGHT = "X-MBX-USED-WEIGHT-1M";

    private final RateLimitService rateLimitService;
    private final RateLimitProperties props;
    private final ObjectMapper objectMapper;

    public RateLimitFilter(RateLimitService rateLimitService, RateLimitProperties props, ObjectMapper objectMapper) {
        this.rateLimitService = rateLimitService;
        this.props = props;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!props.isEnabled()) {
            return true;
        }
        String path = request.getRequestURI();
        return path.startsWith("/actuator")
                || path.startsWith("/v3/api-docs")
                || path.startsWith("/swagger")
                || path.startsWith("/ws/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String apiKey = request.getHeader(ApiKeyAuthenticationFilter.HDR_API_KEY);
        String bucket = (apiKey != null && !apiKey.isBlank())
                ? "ak:" + apiKey.trim()
                : "ip:" + ClientIp.from(request);
        int weight = rateLimitService.weightFor(request.getMethod(), request.getRequestURI());
        Decision decision = rateLimitService.tryAcquire(bucket, weight);
        response.setHeader(HDR_USED_WEIGHT, String.valueOf(decision.usedWeight()));
        if (!decision.allowed()) {
            long retrySec = Math.max(1L, (decision.retryAfterMs() + 999) / 1000);
            response.setStatus(429);
            response.setHeader("Retry-After", String.valueOf(retrySec));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("code", "TOO_MANY_REQUESTS");
            body.put("message", "Request weight exceeded; retry after " + retrySec + "s");
            body.put("traceId", UUID.randomUUID().toString());
            body.put("data", Map.of("usedWeight", decision.usedWeight(), "limit", decision.limit()));
            response.getWriter().write(objectMapper.writeValueAsString(body));
            return;
        }
        filterChain.doFilter(request, response);
    }
}
