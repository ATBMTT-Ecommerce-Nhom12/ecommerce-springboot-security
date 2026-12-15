package com.thietbi247.backend.config.impl;

import com.thietbi247.backend.entity.User;
import com.thietbi247.backend.repository.InvalidatedTokenRepository;
import com.thietbi247.backend.repository.UserRepository;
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

    public CustomJwtDecoder(SecretKey key, UserRepository users, InvalidatedTokenRepository revoked) {
        this.decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS512).build();
        this.decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(ISSUER));
        this.users = users;
        this.revoked = revoked;
    }

    @Override
    public Jwt decode(String token) {
        if (!StringUtils.hasText(token)) {
            throw new BadJwtException("Missing token");
        }
        Jwt jwt = decoder.decode(token);
        String id = jwt.getClaimAsString("uid");
        if (!StringUtils.hasText(id) || !StringUtils.hasText(jwt.getSubject()) || !StringUtils.hasText(jwt.getId())
                || jwt.getExpiresAt() == null || !jwt.getExpiresAt().isAfter(Instant.now())
                || revoked.existsById(jwt.getId())) {
            throw new BadJwtException("Invalid token");
        }

        // An old token must not transfer to a re-created username or preserve revoked privileges.
        users.findByIdAndUserName(id, jwt.getSubject())
                .filter(user -> scope(user).equals(jwt.getClaimAsString("scope")))
                .orElseThrow(() -> new BadJwtException("Account or permissions changed"));
        return jwt;
    }

    public static String scope(User user) {
        var scopes = new TreeSet<String>();
        if (user.getRoles() != null) {
            for (var role : user.getRoles()) {
                if (!validName(role.getName())) {
                    continue;
                }
                scopes.add("ROLE_" + role.getName());
                if (role.getPermissions() != null) {
                    for (var permission : role.getPermissions()) {
                        String name = permission.getName();
                        if (validName(name) && !name.startsWith("ROLE_")) {
                            scopes.add(name);
                        }
                    }
                }
            }
        }
        return String.join(" ", scopes);
    }

    private static boolean validName(String name) {
        return StringUtils.hasText(name) && name.chars().noneMatch(Character::isWhitespace);
    }
}
