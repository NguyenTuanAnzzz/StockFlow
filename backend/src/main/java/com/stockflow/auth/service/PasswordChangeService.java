package com.stockflow.auth.service;

import com.stockflow.audit.domain.SecurityEventType;
import com.stockflow.audit.service.SecurityEventService;
import com.stockflow.audit.service.SecurityEventService.Entry;
import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.security.AccessTokenService;
import com.stockflow.user.domain.AppUser;
import com.stockflow.user.domain.PasswordPolicy;
import com.stockflow.user.repository.AppUserRepository;
import java.time.Clock;
import java.time.Instant;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Người dùng tự đổi mật khẩu (US3, FR-013, FR-014). Thứ tự kiểm:
 * tài khoản bị khóa → mật khẩu hiện tại → mật khẩu tạm hết hạn → quy tắc mật khẩu → khác mật khẩu cũ.
 * Thành công: bỏ cờ "phải đổi", xóa mọi phiên cũ, cấp phiên mới cho thiết bị đang dùng.
 */
@Service
public class PasswordChangeService {

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokens;
    private final AccessTokenService accessTokens;
    private final SecurityEventService securityEvents;
    private final Clock clock;

    public PasswordChangeService(AppUserRepository users, PasswordEncoder passwordEncoder,
            RefreshTokenService refreshTokens, AccessTokenService accessTokens, SecurityEventService securityEvents,
            Clock clock) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokens = refreshTokens;
        this.accessTokens = accessTokens;
        this.securityEvents = securityEvents;
        this.clock = clock;
    }

    public record ChangeResult(AppUser user, String accessToken, String refreshToken) {
    }

    @Transactional
    public ChangeResult change(Long userId, String currentPassword, String newPassword, String ipAddress,
            String userAgent) {
        AppUser user = users.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHENTICATED));

        if (user.isLocked()) {
            throw new ApiException(ErrorCode.ACCOUNT_LOCKED);
        }
        if (!matches(currentPassword, user.getPasswordHash())) {
            throw new ApiException(ErrorCode.CURRENT_PASSWORD_WRONG);
        }
        Instant tempExpiresAt = user.getTempPasswordExpiresAt();
        if (user.isMustChangePassword() && tempExpiresAt != null && !tempExpiresAt.isAfter(clock.instant())) {
            throw new ApiException(ErrorCode.TEMP_PASSWORD_EXPIRED);
        }
        PasswordPolicy.check(newPassword);
        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new ApiException(ErrorCode.PASSWORD_REUSED);
        }

        user.changePassword(passwordEncoder.encode(newPassword));
        user.markPasswordChanged();
        users.save(user);

        refreshTokens.revokeAll(user.getId());
        String refreshToken = refreshTokens.create(user, userAgent);
        String accessToken = accessTokens.issue(user);

        securityEvents.record(Entry.of(SecurityEventType.PASSWORD_CHANGED)
                .actor(user.getId())
                .target(user.getId())
                .targetEmail(user.getEmail())
                .ip(ipAddress));
        return new ChangeResult(user, accessToken, refreshToken);
    }

    private boolean matches(String raw, String hash) {
        return PasswordPolicy.fitsBcrypt(raw) && passwordEncoder.matches(raw, hash);
    }
}
