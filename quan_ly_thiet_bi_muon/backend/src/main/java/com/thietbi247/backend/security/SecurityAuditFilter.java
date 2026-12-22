package com.thietbi247.backend.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.dto.responsitory.ApiResponse;
import com.thietbi247.backend.security.SecurityAuditLogger.SecurityEventType;
import com.thietbi247.backend.security.SecurityAuditLogger.Severity;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Inspects incoming HTTP requests for path traversal sequences and anomalous
 * injection payloads (SQLi/XSS), emitting structured security audit logs and
 * actively blocking path traversal requests.
 */
@Component
@RequiredArgsConstructor
public class SecurityAuditFilter extends OncePerRequestFilter {

    private static final Pattern SQLI_PATTERN = Pattern.compile(
            "(?i)(\\bunion\\b\\s+\\bselect\\b|\\bor\\b\\s+['\"]?\\d+['\"]?\\s*=\\s*['\"]?\\d+['\"]?|\\bdrop\\b\\s+\\btable\\b|;\\s*\\bdelete\\b\\s+\\bfrom\\b|--\\s*$)"
    );

    private static final Pattern XSS_PATTERN = Pattern.compile(
            "(?i)(<\\s*script\\b|</\\s*script\\s*>|javascript\\s*:|on(error|load|click|mouseover)\\s*=)"
    );

    private final SecurityAuditLogger securityAuditLogger;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String uri = request.getRequestURI();
        String queryString = request.getQueryString();

        if (containsTraversalSignal(uri) || containsTraversalSignal(queryString)) {
            securityAuditLogger.logEvent(
                    SecurityEventType.PATH_TRAVERSAL_ATTEMPT,
                    Severity.HIGH,
                    null,
                    request,
                    "Blocked HTTP request containing traversal pattern"
            );
            writeInvalidPathResponse(response);
            return;
        }

        inspectQueryParameters(request);
        filterChain.doFilter(request, response);
    }

    private boolean containsTraversalSignal(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        String lower = value.toLowerCase(Locale.ROOT);
        return lower.contains("..")
                || lower.contains("%2e%2e")
                || lower.contains("%252e")
                || lower.contains("%00")
                || lower.contains("\\")
                || lower.contains("%5c");
    }

    private void inspectQueryParameters(HttpServletRequest request) {
        Map<String, String[]> params = request.getParameterMap();
        if (params == null || params.isEmpty()) {
            return;
        }
        for (Map.Entry<String, String[]> entry : params.entrySet()) {
            String key = entry.getKey();
            String[] values = entry.getValue();
            if (values == null) {
                continue;
            }
            for (String value : values) {
                if (value == null || value.isBlank()) {
                    continue;
                }
                if (SQLI_PATTERN.matcher(value).find()) {
                    securityAuditLogger.logEvent(
                            SecurityEventType.SUSPICIOUS_INPUT,
                            Severity.HIGH,
                            null,
                            request,
                            "Potential SQL injection pattern detected in param=" + key
                    );
                }
                if (XSS_PATTERN.matcher(value).find()) {
                    securityAuditLogger.logEvent(
                            SecurityEventType.SUSPICIOUS_INPUT,
                            Severity.HIGH,
                            null,
                            request,
                            "Potential XSS payload detected in param=" + key
                    );
                }
            }
        }
    }

    private void writeInvalidPathResponse(HttpServletResponse response) throws IOException {
        ErrorCode errorCode = ErrorCode.INVALID_FILE_PATH;
        ApiResponse<?> apiResponse = ApiResponse.builder()
                .code(errorCode.getCode())
                .status(errorCode.getStatus())
                .message(errorCode.getMessage())
                .build();
        response.setStatus(errorCode.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), apiResponse);
    }
}
