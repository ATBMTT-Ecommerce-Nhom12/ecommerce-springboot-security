package com.thietbi247.backend.config;


import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.HeaderWriterFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;


import java.util.List;

import static org.springframework.http.HttpMethod.*;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {


        http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .exceptionHandling(ex -> ex.authenticationEntryPoint(errors).accessDeniedHandler(errors))
                .authorizeHttpRequests(requests -> requests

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
        List<String> origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        /* [BEFORE - CODE CŨ]: CORS SecurityConfig cũ mở allowedMethods("*") và allowedHeaders("*")
        config.setAllowedOrigins(List.of("http://localhost:5173"));


        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
