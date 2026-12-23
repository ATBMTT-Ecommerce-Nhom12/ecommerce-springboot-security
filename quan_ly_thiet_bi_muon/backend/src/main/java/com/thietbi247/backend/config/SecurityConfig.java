package com.thietbi247.backend.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.thietbi247.backend.config.impl.CustomJwtDecoder;
import com.thietbi247.backend.config.impl.JwtAuthenticationEntryPoint;
import com.thietbi247.backend.config.impl.RateLimitFilter;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.NoSuchAlgorithmException;
import java.util.List;

import static org.springframework.http.HttpMethod.*;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    // [BEFORE - Đã thay thế]:
    // public SecurityFilterChain filterChain(HttpSecurity http, CustomJwtDecoder decoder,
    //                                       JwtAuthenticationEntryPoint errors) throws Exception { ... }
    // [AFTER - Task DoS] Bổ sung RateLimitFilter vào chuỗi lọc Spring Security (sau CORS, trước BearerTokenAuthenticationFilter)
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, CustomJwtDecoder decoder,
                                          JwtAuthenticationEntryPoint errors,
                                          RateLimitFilter rateLimitFilter) throws Exception {
        // Only bearer tokens in Authorization headers are accepted. No session authentication.
        http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .exceptionHandling(ex -> ex.authenticationEntryPoint(errors).accessDeniedHandler(errors))
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(POST, "/api/auth/token", "/api/auth/introspect",
                                "/api/auth/logout", "/api/chat_AI").permitAll()
                        .requestMatchers(GET, "/api/admin/category", "/api/admin/device",
                                "/api/admin/device/{name}").permitAll()

                        // These self-service routes share the legacy /admin prefix.
                        .requestMatchers(GET, "/api/admin/employee/myinfo")
                                .hasAnyRole("ADMIN", "EMPLOYEE", "TECHNICIAN")
                        .requestMatchers(GET, "/api/admin/category/{id}").hasAnyRole("ADMIN", "EMPLOYEE")
                        .requestMatchers(GET, "/api/admin/history/myInfo", "/api/admin/history/my-request-borrow",
                                "/api/admin/history/my-return-device", "/api/admin/history/my-error-report",
                                "/api/admin/notification/myinfo", "/api/admin/notification/unread-count",
                                "/api/admin/request_borrow/myInfo", "/api/admin/request_borrow/not-returned",
                                "/api/admin/return_device/myInfo", "/api/admin/error_report/myInfo")
                                .hasRole("EMPLOYEE")
                        .requestMatchers(POST, "/api/admin/request_borrow", "/api/admin/return_device",
                                "/api/admin/error_report").hasRole("EMPLOYEE")
                        .requestMatchers(DELETE, "/api/admin/notification/{id}", "/api/admin/request_borrow/{id}")
                                .hasRole("EMPLOYEE")
                        .requestMatchers(GET, "/api/admin/task/my_task", "/api/admin/task/my_task_history",
                                "/api/admin/task/my_task_progress").hasRole("TECHNICIAN")
                        .requestMatchers(PUT, "/api/admin/task").hasRole("TECHNICIAN")
                        .requestMatchers("/api/admin/**", "/api/images/upload").hasRole("ADMIN")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .authenticationEntryPoint(errors)
                        .accessDeniedHandler(errors)
                        .jwt(jwt -> jwt.decoder(decoder).jwtAuthenticationConverter(converter())))
                // Đặt bộ lọc giới hạn tần suất trước bước xác thực Bearer token để chặn sớm flood request
                .addFilterBefore(rateLimitFilter, BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    /**
     * [AFTER - Task DoS] Khởi tạo bean RateLimitFilter đọc ngưỡng từ cấu hình (có giá trị mặc định an toàn).
     */
    @Bean
    public RateLimitFilter rateLimitFilter(
            ObjectMapper objectMapper,
            @Value("${app.rate-limit.auth-token-capacity:10}") int authTokenCapacity,
            @Value("${app.rate-limit.chat-ai-capacity:10}") int chatAiCapacity,
            @Value("${app.rate-limit.device-get-capacity:60}") int deviceGetCapacity,
            @Value("${app.rate-limit.refill-period-seconds:60}") long refillPeriodSeconds,
            @Value("${app.rate-limit.bucket-ttl-millis:600000}") long bucketTtlMillis) {
        return new RateLimitFilter(
                objectMapper,
                authTokenCapacity,
                chatAiCapacity,
                deviceGetCapacity,
                refillPeriodSeconds,
                bucketTtlMillis
        );
    }

    /**
     * Tắt tự động đăng ký RateLimitFilter ở mức Servlet Filter toàn cục để tránh filter chạy 2 lần
     * (chỉ chạy đúng 1 lần trong SecurityFilterChain).
     */
    @Bean
    public FilterRegistrationBean<RateLimitFilter> rateLimitFilterRegistration(RateLimitFilter rateLimitFilter) {
        FilterRegistrationBean<RateLimitFilter> registration = new FilterRegistrationBean<>(rateLimitFilter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    SecretKey jwtSigningKey(@Value("${jwt.signer_key:}") String key) throws NoSuchAlgorithmException {
        if (key.isBlank()) {
            // Single-instance local development only. A restart invalidates all previous tokens.
            return KeyGenerator.getInstance("HmacSHA512").generateKey();
        }
        byte[] bytes = key.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 64) {
            throw new IllegalArgumentException("JWT_SIGNER_KEY must contain at least 64 bytes for HS512");
        }
        return new SecretKeySpec(bytes, "HmacSHA512");
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(10);
    }

    @Bean
    JwtAuthenticationConverter converter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthorityPrefix("");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowCredentials(true);
        config.setAllowedOrigins(List.of("http://localhost:5173"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.addAllowedHeader("*");
        config.addExposedHeader("Authorization");

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
