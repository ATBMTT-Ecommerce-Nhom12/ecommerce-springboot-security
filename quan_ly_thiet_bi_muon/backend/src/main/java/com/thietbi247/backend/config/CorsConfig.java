package com.thietbi247.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.Arrays;

/**
 * Aligned strict MVC CORS policy (no wildcard headers/methods) matching SecurityConfig.
 */
@Configuration
public class CorsConfig {

    @Value("${app.cors.allowed-origins:http://localhost:5173}")
    private String allowedOrigins;

    @Bean
    public WebMvcConfigurer corsConfigurer() {
        return new WebMvcConfigurer() {
            @Override
            public void addCorsMappings(CorsRegistry registry) {
                String[] origins = Arrays.stream(allowedOrigins.split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .toArray(String[]::new);
                /* [BEFORE - CODE CŨ]: Cho phép wildcard (*) mọi header & method -> chấp nhận cả X-Custom-Attacker-Header
                registry.addMapping("/**")
                        .allowedOrigins("http://localhost:5173") // URL frontend (vite)
                        .allowedMethods("*")
                        .allowedHeaders("*")
                        .allowCredentials(true);
                */
                // [AFTER - ĐÃ FIX]: Siết chặt CORS allowlist đúng nguồn và danh sách header/method hợp lệ
                registry.addMapping("/**")
                        .allowedOrigins(origins)
                        .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                        .allowedHeaders("Authorization", "Content-Type", "Accept", "X-Requested-With")
                        .exposedHeaders("Authorization")
                        .allowCredentials(true)
                        .maxAge(3600);
            }
        };
    }
}
