package com.thietbi247.backend.service;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.thietbi247.backend.config.impl.CustomJwtDecoder;
import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.dto.request.AuthenticationRequest;
import com.thietbi247.backend.dto.request.IntrospectRequest;
import com.thietbi247.backend.dto.request.LogoutRequest;
import com.thietbi247.backend.dto.responsitory.AuthenticationResponse;
import com.thietbi247.backend.dto.responsitory.IntrospectResponse;
import com.thietbi247.backend.entity.InvalidatedToken;
import com.thietbi247.backend.entity.User;
import com.thietbi247.backend.exception.AppException;
import com.thietbi247.backend.repository.InvalidatedTokenRepository;
import com.thietbi247.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthenticationService {
    private final PasswordEncoder passwordEncoder;
    private final UserRepository repository;
    private final InvalidatedTokenRepository invalidatedTokenRepository;
    private final SecretKey signingKey;
    private final JwtDecoder decoder;

    public IntrospectResponse introspect(IntrospectRequest request) {
        try {
            decoder.decode(request.getToken());
            return IntrospectResponse.builder().valid(true).build();
        } catch (JwtException e) {
            return IntrospectResponse.builder().valid(false).build();
        }
    }

    @Transactional(readOnly = true)
    public AuthenticationResponse authenticate(AuthenticationRequest request) {
        if (!StringUtils.hasText(request.getUsername()) || request.getPassword() == null) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }
        var user = repository.findByUserName(request.getUsername())
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHENTICATED));
        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }
        return AuthenticationResponse.builder()
                .isAuthenticated(true)
                .token(generateToken(user))
                .build();
    }

    private String generateToken(User user) {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(user.getUserName())
                .issuer(CustomJwtDecoder.ISSUER)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plus(1, ChronoUnit.DAYS)))
                .jwtID(UUID.randomUUID().toString())
                .claim("uid", user.getId())
                .claim("scope", CustomJwtDecoder.scope(user))
                .build();

        try {
            var token = new SignedJWT(new JWSHeader(JWSAlgorithm.HS512), claims);
            token.sign(new MACSigner(signingKey));
            return token.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException("Cannot create token", e);
        }
    }

    public void logout(LogoutRequest request) {
        try {
            var jwt = decoder.decode(request.getToken());
            invalidatedTokenRepository.save(InvalidatedToken.builder()
                    .id(jwt.getId())
                    .expiryTime(Date.from(jwt.getExpiresAt()))
                    .build());
        } catch (JwtException e) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }
    }
}
