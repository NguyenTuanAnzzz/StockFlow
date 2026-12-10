package com.stockflow.security;

import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * Tạo và xóa cookie refresh_token, csrf_token: HttpOnly, chỉ gửi tới /api/auth,
 * Secure và SameSite theo cấu hình (research R3, R15).
 */
@Component
public class CookieFactory {

    public static final String REFRESH_COOKIE = "refresh_token";
    public static final String CSRF_COOKIE = "csrf_token";
    public static final String AUTH_PATH = "/api/auth";

    private final CookieProperties cookieProperties;
    private final RefreshTokenProperties refreshTokenProperties;

    public CookieFactory(CookieProperties cookieProperties, RefreshTokenProperties refreshTokenProperties) {
        this.cookieProperties = cookieProperties;
        this.refreshTokenProperties = refreshTokenProperties;
    }

    public void setRefreshToken(HttpServletResponse response, String token) {
        add(response, build(REFRESH_COOKIE, token, refreshTokenProperties.ttl()));
    }

    public void clearRefreshToken(HttpServletResponse response) {
        add(response, build(REFRESH_COOKIE, "", Duration.ZERO));
    }

    public void setCsrfToken(HttpServletResponse response, String token) {
        add(response, build(CSRF_COOKIE, token, refreshTokenProperties.ttl()));
    }

    private ResponseCookie build(String name, String value, Duration maxAge) {
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(cookieProperties.secure())
                .sameSite(cookieProperties.sameSite())
                .path(AUTH_PATH)
                .maxAge(maxAge)
                .build();
    }

    private static void add(HttpServletResponse response, ResponseCookie cookie) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
