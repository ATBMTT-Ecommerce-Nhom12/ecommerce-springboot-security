package com.thietbi247.backend.security;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Structured security audit logger dedicated to recording unauthorized access,
 * authentication failures, path traversal attempts, and suspicious input.
 * Sanitizes all values to prevent CRLF / Log Injection (CWE-117).
 */
@Component
public class SecurityAuditLogger {

    public static final String LOGGER_NAME = "SECURITY_AUDIT";
    private static final Logger AUDIT_LOG = LoggerFactory.getLogger(LOGGER_NAME);
    private static final int MAX_FIELD_LENGTH = 200;

    public enum SecurityEventType {
        AUTH_LOGIN_SUCCESS,
        AUTH_LOGIN_FAILURE,
        AUTH_INVALID_TOKEN,
        UNAUTHORIZED_ACCESS,
        ACCESS_DENIED,
        PATH_TRAVERSAL_ATTEMPT,
        MALICIOUS_FILE_UPLOAD,
        SUSPICIOUS_INPUT,
        VALIDATION_FAILURE
    }

    public enum Severity {
        LOW,
        MEDIUM,
        HIGH
    }

    public void logEvent(SecurityEventType eventType,
                         Severity severity,
                         String actorOverride,
                         HttpServletRequest request,
                         String detail) {
        String actor = sanitize(actorOverride != null && !actorOverride.isBlank()
                ? actorOverride
                : resolveCurrentActor());
        String ip = sanitize(extractClientIp(request));
        String method = sanitize(request != null ? request.getMethod() : "INTERNAL");
        String path = sanitize(request != null ? request.getRequestURI() : "N/A");
        String safeDetail = sanitize(detail);

        if (severity == Severity.LOW) {
            AUDIT_LOG.info("[SECURITY_EVENT] type={} severity={} actor={} ip={} method={} path={} detail={}",
                    eventType, severity, actor, ip, method, path, safeDetail);
        } else {
            AUDIT_LOG.warn("[SECURITY_EVENT] type={} severity={} actor={} ip={} method={} path={} detail={}",
                    eventType, severity, actor, ip, method, path, safeDetail);
        }
    }

    public void logCurrentRequest(SecurityEventType eventType, Severity severity, String detail) {
        logCurrentRequest(eventType, severity, null, detail);
    }

    public void logCurrentRequest(SecurityEventType eventType, Severity severity, String actorOverride, String detail) {
        HttpServletRequest request = null;
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            request = attrs.getRequest();
        }
        logEvent(eventType, severity, actorOverride, request, detail);
    }

    public static String sanitize(String raw) {
        if (raw == null || raw.isBlank()) {
            return "-";
        }
        StringBuilder sb = new StringBuilder(Math.min(raw.length(), MAX_FIELD_LENGTH));
        for (int i = 0; i < raw.length() && sb.length() < MAX_FIELD_LENGTH; i++) {
            char c = raw.charAt(i);
            if (c == '\r' || c == '\n' || c == '\t') {
                sb.append(' ');
            } else if (c >= 0x20 && c != 0x7F) {
                sb.append(c);
            }
        }
        String result = sb.toString().trim();
        return result.isEmpty() ? "-" : result;
    }

    private String resolveCurrentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName())) {
            return "anonymous";
        }
        return auth.getName();
    }

    private String extractClientIp(HttpServletRequest request) {
        if (request == null) {
            return "local";
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int commaIndex = forwarded.indexOf(',');
            return commaIndex > 0 ? forwarded.substring(0, commaIndex).trim() : forwarded.trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
    }
}
