package com.thietbi247.backend.config.impl;

import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.dto.request.IntrospectRequest;
import com.thietbi247.backend.security.SecurityAuditLogger;
import com.thietbi247.backend.security.SecurityAuditLogger.SecurityEventType;
import com.thietbi247.backend.security.SecurityAuditLogger.Severity;
import com.thietbi247.backend.service.AuthenticationService;
import com.nimbusds.jose.JOSEException;
import lombok.RequiredArgsConstructor;
import lombok.experimental.NonFinal;
import lombok.extern.log4j.Log4j2;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

import javax.crypto.spec.SecretKeySpec;
import java.text.ParseException;
import java.util.Objects;

@Log4j2
@Component
@RequiredArgsConstructor
public class CustomJwtDecoder implements JwtDecoder {

    private final AuthenticationService authenticationService;
    private final SecurityAuditLogger securityAuditLogger;

    @NonFinal
    @Value("${jwt.signer_key}")
    protected String SIGNER_KEY;

    private NimbusJwtDecoder nimbusJwtDecoder = null;

    @Override
    public Jwt decode(String token) {
        try {
            var response = authenticationService.introspect(
                    IntrospectRequest.builder().token(token).build()
            );

            if (!response.isValid()) {
                securityAuditLogger.logCurrentRequest(
                        SecurityEventType.AUTH_INVALID_TOKEN,
                        Severity.HIGH,
                        "anonymous",
                        "Rejected invalid, expired, or revoked JWT bearer token"
                );
                throw new BadJwtException("Token invalid");
            }
        } catch (JwtException e) {
            throw e; // giữ nguyên nếu đã là JwtException
        } catch (Exception e) {
            securityAuditLogger.logCurrentRequest(
                    SecurityEventType.AUTH_INVALID_TOKEN,
                    Severity.HIGH,
                    "anonymous",
                    "Rejected malformed or unverifiable JWT bearer token"
            );
            throw new BadJwtException("Unauthenticated", e);
        }


        if (Objects.isNull(nimbusJwtDecoder)) {
            SecretKeySpec secretKeySpec = new SecretKeySpec(SIGNER_KEY.getBytes(), "HS512");
            nimbusJwtDecoder = NimbusJwtDecoder.withSecretKey(secretKeySpec)
                    .macAlgorithm(MacAlgorithm.HS512)
                    .build();
        }

        return nimbusJwtDecoder.decode(token);
    }
}
