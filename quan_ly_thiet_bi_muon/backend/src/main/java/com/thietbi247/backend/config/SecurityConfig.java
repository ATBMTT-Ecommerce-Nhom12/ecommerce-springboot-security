package com.thietbi247.backend.config;

import com.thietbi247.backend.config.impl.CustomJwtDecoder;
import com.thietbi247.backend.config.impl.JwtAuthenticationEntryPoint;
import com.thietbi247.backend.security.SecurityAccessDeniedHandler;
import com.thietbi247.backend.security.SecurityAuditFilter;
import jakarta.servlet.DispatcherType;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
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

import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true)
public class SecurityConfig {

    private final CustomJwtDecoder customJwtDecoder;
    private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    private final SecurityAccessDeniedHandler securityAccessDeniedHandler;
    private final SecurityAuditFilter securityAuditFilter;

    public SecurityConfig(@Lazy CustomJwtDecoder customJwtDecoder,
                          JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint,
                          SecurityAccessDeniedHandler securityAccessDeniedHandler,
                          SecurityAuditFilter securityAuditFilter) {
        this.customJwtDecoder = customJwtDecoder;
        this.jwtAuthenticationEntryPoint = jwtAuthenticationEntryPoint;
        this.securityAccessDeniedHandler = securityAccessDeniedHandler;
        this.securityAuditFilter = securityAuditFilter;
    }

    /* [BEFORE - CODE CŨ (commit d5f4886)]:
     * Lỗi phân quyền nghiêm trọng: mở permitAll() cho cả endpoint ghi của quản trị,
     * khiến khách chưa đăng nhập vẫn gọi POST /api/admin/category trả HTTP 201 tạo danh mục mới.
     *
     * private final String[] POST_PUBLIC_ENDPOINTS = {
     *         "/api/admin/category",
     *         "/api/admin/device",
     *         "/api/admin/employee",
     *         "/api/auth/token",
     *         "/api/auth/introspect",
     *         "/api/auth/logout",
     *         "/api/chat_AI"
     * };
     */
    // [AFTER - ĐÃ FIX (Issue #5)]: Gỡ bỏ /api/admin/category, /device, /employee khỏi danh sách công khai
    private static final String[] POST_PUBLIC_ENDPOINTS = {
            "/api/auth/token",
            "/api/auth/introspect",
            "/api/auth/logout",
            "/api/chat_AI"
    };

    private static final String[] GET_PUBLIC_ENDPOINTS = {
            "/api/admin/category",
            "/api/admin/device",
            "/api/admin/device/{name}"
    };

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        /* [BEFORE - CODE CŨ (commit d5f4886)]:
         * Không khóa /actuator/** và /api/images/upload cho ROLE_ADMIN (chỉ .anyRequest().authenticated()
         * nên nhân viên EMPLOYEE đọc được /actuator/env, /actuator/beans và upload được tệp lên Cloudinary).
         * Chưa gắn SecurityAccessDeniedHandler (403) và SecurityAuditFilter (ghi log bảo mật).
         *
         * http.csrf(AbstractHttpConfigurer::disable)
         *         .cors(cors -> cors.configurationSource(corsConfigurationSource()))
         *         .authorizeHttpRequests(requests -> requests
         *                 .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
         *                 .requestMatchers(HttpMethod.POST, POST_PUBLIC_ENDPOINTS).permitAll()
         *                 .requestMatchers(HttpMethod.GET, GET_PUBLIC_ENDPOINTS).permitAll()
         *                 .anyRequest().authenticated())
         *         .oauth2ResourceServer(oauth2 -> oauth2
         *                 .authenticationEntryPoint(jwtAuthenticationEntryPoint)
         *                 .jwt(jwt -> jwt.decoder(customJwtDecoder).jwtAuthenticationConverter(converter())));
         */
        // [AFTER - ĐÃ FIX (Issue #5)]: Khóa /actuator/**, /api/admin/**, /api/images/upload cho ROLE_ADMIN
        // và gắn JwtAuthenticationEntryPoint (401), SecurityAccessDeniedHandler (403), SecurityAuditFilter.
        http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(jwtAuthenticationEntryPoint)
                        .accessDeniedHandler(securityAccessDeniedHandler))
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.POST, POST_PUBLIC_ENDPOINTS).permitAll()
                        .requestMatchers(HttpMethod.GET, GET_PUBLIC_ENDPOINTS).permitAll()
                        // Actuator hardening: minimal health probe only; all other actuator endpoints require ADMIN
                        .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                        .requestMatchers("/actuator/**").hasRole("ADMIN")
                        // Controlled file download requires authentication
                        .requestMatchers(HttpMethod.GET, "/api/files/**")
                                .hasAnyRole("ADMIN", "EMPLOYEE", "TECHNICIAN")
                        // Self-service employee & technician routes under legacy /api/admin prefix
                        .requestMatchers(HttpMethod.GET, "/api/admin/employee/myinfo")
                                .hasAnyRole("ADMIN", "EMPLOYEE", "TECHNICIAN")
                        .requestMatchers(HttpMethod.GET, "/api/admin/category/{id}")
                                .hasAnyRole("ADMIN", "EMPLOYEE")
                        .requestMatchers(HttpMethod.GET,
                                "/api/admin/history/myInfo",
                                "/api/admin/history/my-request-borrow",
                                "/api/admin/history/my-return-device",
                                "/api/admin/history/my-error-report",
                                "/api/admin/notification/myinfo",
                                "/api/admin/notification/unread-count",
                                "/api/admin/request_borrow/myInfo",
                                "/api/admin/request_borrow/not-returned",
                                "/api/admin/return_device/myInfo",
                                "/api/admin/error_report/myInfo")
                                .hasAnyRole("EMPLOYEE", "ADMIN")
                        .requestMatchers(HttpMethod.POST,
                                "/api/admin/request_borrow",
                                "/api/admin/return_device",
                                "/api/admin/error_report")
                                .hasAnyRole("EMPLOYEE", "ADMIN")
                        .requestMatchers(HttpMethod.DELETE,
                                "/api/admin/notification/{id}",
                                "/api/admin/request_borrow/{id}")
                                .hasAnyRole("EMPLOYEE", "ADMIN")
                        .requestMatchers(HttpMethod.GET,
                                "/api/admin/task/my_task",
                                "/api/admin/task/my_task_history",
                                "/api/admin/task/my_task_progress")
                                .hasAnyRole("TECHNICIAN", "ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/admin/task")
                                .hasAnyRole("TECHNICIAN", "ADMIN")
                        // All remaining admin & upload endpoints locked strictly to ADMIN
                        .requestMatchers("/api/admin/**", "/api/images/upload").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .authenticationEntryPoint(jwtAuthenticationEntryPoint)
                        .accessDeniedHandler(securityAccessDeniedHandler)
                        .jwt(jwt -> jwt
                                .decoder(customJwtDecoder)
                                .jwtAuthenticationConverter(converter())))
                .addFilterAfter(securityAuditFilter, BearerTokenAuthenticationFilter.class);

        return http.build();
    }

    /**
     * Prevent Spring Boot from auto-registering SecurityAuditFilter outside
     * the SecurityFilterChain so that it executes only after JWT authentication.
     */
    @Bean
    public FilterRegistrationBean<SecurityAuditFilter> securityAuditFilterRegistration(SecurityAuditFilter filter) {
        FilterRegistrationBean<SecurityAuditFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(10);
    }

    @Bean
    JwtAuthenticationConverter converter() {
        JwtGrantedAuthoritiesConverter authoritiesConverter = new JwtGrantedAuthoritiesConverter();
        authoritiesConverter.setAuthorityPrefix("");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authoritiesConverter);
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
