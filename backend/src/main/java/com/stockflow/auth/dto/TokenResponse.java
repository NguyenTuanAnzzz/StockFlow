package com.stockflow.auth.dto;

import com.stockflow.user.dto.UserView;

/** contracts/auth-api.md TokenResponse. Refresh token không nằm ở đây mà trong cookie httpOnly. */
public record TokenResponse(String accessToken, long expiresIn, UserView user) {

    /** Spring in giá trị trả về ở log DEBUG; không để lọt access token (FR-033). */
    @Override
    public String toString() {
        return "TokenResponse[accessToken=***, expiresIn=" + expiresIn + ", user=" + user + "]";
    }
}
