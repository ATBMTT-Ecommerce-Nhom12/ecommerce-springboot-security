package com.thietbi247.backend.config.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.dto.responsitory.ApiResponse;
import com.thietbi247.backend.security.SecurityAuditLogger;
import com.thietbi247.backend.security.SecurityAuditLogger.SecurityEventType;
import com.thietbi247.backend.security.SecurityAuditLogger.Severity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final SecurityAuditLogger securityAuditLogger;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public void commence(HttpServletRequest request,
                         HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        securityAuditLogger.logEvent(
                SecurityEventType.UNAUTHORIZED_ACCESS,
                Severity.MEDIUM,
                "anonymous",
                request,
                "Unauthenticated access blocked: " + authException.getMessage()
        );

        ErrorCode errorCode = ErrorCode.UNAUTHENTICATED;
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
