package com.thietbi247.backend.config.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.thietbi247.backend.constant.ErrorCode;

import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
@RequiredArgsConstructor


    private final SecurityAuditLogger securityAuditLogger;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException exception) throws IOException {
        writeError(response, ErrorCode.UNAUTHORIZED);
    }
>