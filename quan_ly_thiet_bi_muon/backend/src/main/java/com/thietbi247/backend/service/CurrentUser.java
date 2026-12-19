package com.thietbi247.backend.service;

import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.entity.User;
import com.thietbi247.backend.exception.AppException;
import com.thietbi247.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class CurrentUser {
    private final UserRepository users;

    User require() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }
        if (auth instanceof JwtAuthenticationToken jwt) {
            String id = jwt.getToken().getClaimAsString("uid");
            if (id == null) {
                throw new AppException(ErrorCode.UNAUTHENTICATED);
            }
            return users.findById(id)
                    .filter(user -> user.getUserName().equals(jwt.getName()))
                    .orElseThrow(() -> new AppException(ErrorCode.UNAUTHENTICATED));
        }
        return users.findByUserName(auth.getName())
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHENTICATED));
    }
}
