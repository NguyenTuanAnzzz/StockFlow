package com.stockflow.auth.dto;

import com.stockflow.user.dto.UserView;

/** contracts/auth-api.md TokenResponse. Refresh token không nằm ở đây mà trong cookie httpOnly. */
public record TokenResponse(String accessToken, long expiresIn, UserView user) {
}
