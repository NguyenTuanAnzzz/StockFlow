package com.stockflow.auth.service;

import com.stockflow.auth.domain.RefreshToken;
import com.stockflow.auth.repository.RefreshTokenRepository;
import com.stockflow.security.RefreshTokenProperties;
import com.stockflow.user.domain.AppUser;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Refresh token là chuỗi ngẫu nhiên 256 bit (Base64URL); database chỉ giữ SHA-256 của nó (research R2).
 * Không xoay vòng token: một lần đăng nhập dùng một token tới khi hết 7 ngày hoặc bị thu hồi.
 */
@Service
public class RefreshTokenService {

    private static final int TOKEN_BYTES = 32;

    private final RefreshTokenRepository repository;
    private final RefreshTokenProperties properties;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public RefreshTokenService(RefreshTokenRepository repository, RefreshTokenProperties properties, Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    /** Tạo token mới cho người dùng; trả về chuỗi gốc để đặt vào cookie (không lưu ở đâu khác). */
    @Transactional
    public String create(AppUser user, String userAgent) {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = clock.instant();
        repository.save(new RefreshToken(user.getId(), hash(token), now, now.plus(properties.ttl()), userAgent));
        return token;
    }

    /** Token còn trong database và chưa hết hạn. */
    @Transactional(readOnly = true)
    public Optional<RefreshToken> findValid(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        return repository.findByTokenHash(hash(token)).filter(t -> !t.isExpired(now));
    }

    @Transactional
    public void revoke(String token) {
        if (token != null && !token.isBlank()) {
            repository.deleteByTokenHash(hash(token));
        }
    }

    @Transactional
    public void revokeAll(Long userId) {
        repository.deleteAllByUserId(userId);
    }

    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
