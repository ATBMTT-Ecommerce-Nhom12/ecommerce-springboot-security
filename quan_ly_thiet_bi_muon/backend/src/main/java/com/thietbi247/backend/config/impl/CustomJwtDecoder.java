package com.thietbi247.backend.config.impl;


import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.TreeSet;

@Component
public class CustomJwtDecoder implements JwtDecoder {
    public static final String ISSUER = "https://thietbi247.com";
    private final NimbusJwtDecoder decoder;
    private final UserRepository users;
    private final InvalidatedTokenRepository revoked;

