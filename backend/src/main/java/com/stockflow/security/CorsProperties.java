package com.stockflow.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** CORS chỉ cho phép domain của frontend (constitution V). */
@ConfigurationProperties("stockflow.cors")
public record CorsProperties(String allowedOrigin) {

    public CorsProperties {
        if (allowedOrigin == null || allowedOrigin.isBlank()) {
            throw new IllegalStateException("CORS_ALLOWED_ORIGIN không được để trống");
        }
    }
}
