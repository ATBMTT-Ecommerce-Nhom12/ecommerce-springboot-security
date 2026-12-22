package com.thietbi247.backend.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Eagerly applies HTTP Security Headers before downstream filters/controllers commit the response.
 * Mitigates missing CSP/Referrer-Policy/Permissions-Policy (CWE-16/CWE-693) and
 * lazy header omission edge cases (CVE-2026-22732).
 */
@Component
public class SecurityHeadersFilter extends OncePerRequestFilter {

    public static final String CSP_POLICY =
            "default-src 'self'; "
                    + "script-src 'self'; "
                    + "style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; "
                    + "font-src 'self' https://fonts.gstatic.com; "
                    + "img-src 'self' data: https://res.cloudinary.com https:; "
                    + "connect-src 'self' http://localhost:8081 http://localhost:5173; "
                    + "frame-src https://www.google.com; "
                    + "frame-ancestors 'none'; "
                    + "object-src 'none'; "
                    + "base-uri 'self'; "
                    + "form-action 'self'";

    public static final String PERMISSIONS_POLICY =
            "geolocation=(), microphone=(), camera=(), payment=(), usb=()";

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        response.setHeader("Content-Security-Policy", CSP_POLICY);
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "DENY");
        response.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
        response.setHeader("Permissions-Policy", PERMISSIONS_POLICY);
        response.setHeader("X-XSS-Protection", "0");
        response.setHeader("Cross-Origin-Resource-Policy", "same-site");

        String uri = request.getRequestURI();
        if (uri != null && uri.contains("/api/")) {
            response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate, max-age=0");
            response.setHeader("Pragma", "no-cache");
        }

        filterChain.doFilter(request, response);
    }
}
