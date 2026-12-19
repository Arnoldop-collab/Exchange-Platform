package com.exchange.core.common.config;

import com.exchange.core.common.ratelimit.RateLimitProperties;
import com.exchange.core.identity.apikey.ApiKeyAuthenticationFilter;
import com.exchange.core.identity.security.JwtAuthenticationFilter;
import com.exchange.core.identity.security.JwtProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableMethodSecurity
@EnableConfigurationProperties({JwtProperties.class, RateLimitProperties.class})
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            ApiKeyAuthenticationFilter apiKeyAuthenticationFilter,
            JwtAuthenticationFilter jwtAuthenticationFilter)
            throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/actuator/health",
                                "/actuator/info",
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/api/v1/meta/**")
                        .permitAll()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/auth/register",
                                "/api/v1/auth/login",
                                "/api/v1/auth/refresh",
                                "/api/v1/auth/logout")
                        .permitAll()
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/ping",
                                "/api/v1/time",
                                "/api/v1/markets",
                                "/api/v1/exchangeInfo",
                                "/api/v1/convert/exchangeInfo",
                                "/api/v1/sapi/convert/exchangeInfo",
                                "/api/v1/system/status",
                                "/api/v1/sapi/system/status",
                                "/api/v1/spot/delist-schedule",
                                "/api/v1/sapi/spot/delist-schedule",
                                "/api/v1/spot/open-symbol-list",
                                "/api/v1/sapi/spot/open-symbol-list",
                                "/api/v1/spot/asset/tags",
                                "/api/v1/sapi/spot/asset/tags",
                                "/api/v1/meta/**")
                        .permitAll()
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/ticker",
                                "/api/v1/ticker/**",
                                "/api/v1/ticker/24hr",
                                "/api/v1/avgPrice",
                                "/api/v1/depth",
                                "/api/v1/klines",
                                "/api/v1/klines/**",
                                "/api/v1/uiKlines",
                                "/api/v1/trades/public",
                                "/api/v1/historicalTrades",
                                "/api/v1/aggTrades")
                        .permitAll()
                        .requestMatchers("/ws/**")
                        .permitAll()
                        .requestMatchers("/api/v1/admin/**")
                        .hasAnyRole("ADMIN", "RISK")
                        .anyRequest()
                        .authenticated())
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                // JWT first; API-key HMAC overrides when X-MBX-APIKEY is present.
                // RateLimitFilter is a servlet @Component (runs once outside this chain).
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(apiKeyAuthenticationFilter, JwtAuthenticationFilter.class);
        return http.build();
    }
}
