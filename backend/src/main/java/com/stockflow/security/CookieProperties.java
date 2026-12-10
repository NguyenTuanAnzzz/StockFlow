package com.stockflow.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Secure và SameSite của cookie lấy từ biến môi trường (constitution V). */
@ConfigurationProperties("stockflow.cookie")
public record CookieProperties(boolean secure, String sameSite) {

    public CookieProperties {
        if (sameSite == null || sameSite.isBlank()) {
            sameSite = "Lax";
        }
        if ("None".equalsIgnoreCase(sameSite) && !secure) {
            throw new IllegalStateException("COOKIE_SAME_SITE=None bắt buộc COOKIE_SECURE=true");
        }
    }
}
