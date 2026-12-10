package com.stockflow.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Thời gian sống của refresh token, mặc định 7 ngày (FR-009). */
@ConfigurationProperties("stockflow.refresh-token")
public record RefreshTokenProperties(Duration ttl) {

    public RefreshTokenProperties {
        if (ttl == null) {
            ttl = Duration.ofDays(7);
        }
    }
}
