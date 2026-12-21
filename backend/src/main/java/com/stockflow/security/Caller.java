package com.stockflow.security;

import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.user.domain.Role;
import org.springframework.security.oauth2.jwt.Jwt;

/** Người gọi request: id và vai trò lấy từ access token (claim sub, role). */
public record Caller(Long id, Role role) {

    public static Caller from(Jwt jwt) {
        Long id = CurrentUser.id(jwt);
        try {
            return new Caller(id, Role.valueOf(jwt.getClaimAsString(AccessTokenService.CLAIM_ROLE)));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new ApiException(ErrorCode.UNAUTHENTICATED);
        }
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
