package com.stockflow.security;

import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import org.springframework.security.oauth2.jwt.Jwt;

/** Lấy id người dùng từ claim sub của access token. */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static Long id(Jwt jwt) {
        try {
            return Long.valueOf(jwt.getSubject());
        } catch (NumberFormatException | NullPointerException e) {
            throw new ApiException(ErrorCode.UNAUTHENTICATED);
        }
    }
}
