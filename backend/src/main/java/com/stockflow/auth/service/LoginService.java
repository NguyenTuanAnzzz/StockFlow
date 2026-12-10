package com.stockflow.auth.service;

import com.stockflow.audit.domain.SecurityEventType;
import com.stockflow.audit.service.SecurityEventService;
import com.stockflow.audit.service.SecurityEventService.Entry;
import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.security.AccessTokenService;
import com.stockflow.user.domain.AppUser;
import com.stockflow.user.domain.EmailNormalizer;
import com.stockflow.user.domain.PasswordPolicy;
import com.stockflow.user.repository.AppUserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Đăng nhập (US1, FR-008, FR-010, FR-005a). Thứ tự kiểm theo contract:
 * đang bị tạm chặn → sai mật khẩu → bị khóa → mật khẩu tạm hết hạn → thành công.
 *
 * <p>Mọi thay đổi (bộ đếm, tạm chặn, sự kiện, refresh token) được ghi trong một transaction và commit
 * <b>trước</b> khi ném lỗi, để lần sai vẫn được tính dù request trả 401/403.
 */
@Service
public class LoginService {

    public static final int MAX_FAILED_ATTEMPTS = 5;
    public static final Duration BLOCK_DURATION = Duration.ofMinutes(15);

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final SecurityEventService securityEvents;
    private final AccessTokenService accessTokens;
    private final RefreshTokenService refreshTokens;
    private final TransactionTemplate tx;
    private final Clock clock;

    /** Hash giả để so khi email không tồn tại, cho thời gian phản hồi như khi email có thật. */
    private final String dummyHash;

    public LoginService(AppUserRepository users, PasswordEncoder passwordEncoder,
            SecurityEventService securityEvents, AccessTokenService accessTokens,
            RefreshTokenService refreshTokens, PlatformTransactionManager transactionManager, Clock clock) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.securityEvents = securityEvents;
        this.accessTokens = accessTokens;
        this.refreshTokens = refreshTokens;
        this.tx = new TransactionTemplate(transactionManager);
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode("dummy-password-for-timing-1");
    }

    public record LoginResult(AppUser user, String accessToken, String refreshToken) {
    }

    /** Kết quả một lần thử: hoặc thành công, hoặc một lỗi để ném sau khi transaction đã commit. */
    private record Attempt(LoginResult result, ApiException error) {

        static Attempt ok(LoginResult result) {
            return new Attempt(result, null);
        }

        static Attempt fail(ApiException error) {
            return new Attempt(null, error);
        }
    }

    public LoginResult login(String rawEmail, String password, String ipAddress, String userAgent) {
        String email = EmailNormalizer.normalize(rawEmail);
        Attempt attempt = tx.execute(status -> attempt(email, password, ipAddress, userAgent));
        if (attempt.error() != null) {
            throw attempt.error();
        }
        return attempt.result();
    }

    private Attempt attempt(String email, String password, String ipAddress, String userAgent) {
        Optional<AppUser> found = users.findForUpdateByEmail(email);
        if (found.isEmpty()) {
            passwordMatches(password, dummyHash);
            securityEvents.record(Entry.of(SecurityEventType.LOGIN_FAILED).targetEmail(email).ip(ipAddress));
            return Attempt.fail(new ApiException(ErrorCode.INVALID_CREDENTIALS));
        }

        AppUser user = found.get();
        Instant now = clock.instant();
        Entry event = Entry.of(SecurityEventType.LOGIN_FAILED).target(user.getId()).targetEmail(email).ip(ipAddress);

        // 1. Đang bị tạm chặn: không so mật khẩu, không tăng bộ đếm.
        Instant blockedUntil = user.getLoginBlockedUntil();
        if (blockedUntil != null && blockedUntil.isAfter(now)) {
            securityEvents.record(eventOf(SecurityEventType.LOGIN_BLOCKED, event).detail("attempt while blocked"));
            return Attempt.fail(ApiException.loginBlocked(secondsBetween(now, blockedUntil)));
        }

        // 2. Sai mật khẩu.
        if (!passwordMatches(password, user.getPasswordHash())) {
            securityEvents.record(event);
            int failures = user.getFailedLoginCount() + 1;
            if (failures >= MAX_FAILED_ATTEMPTS) {
                user.recordFailedLogin(0, now.plus(BLOCK_DURATION));
                securityEvents.record(eventOf(SecurityEventType.LOGIN_BLOCKED, event)
                        .detail(MAX_FAILED_ATTEMPTS + " failed attempts"));
                return Attempt.fail(ApiException.loginBlocked(BLOCK_DURATION.toSeconds()));
            }
            user.recordFailedLogin(failures, null);
            return Attempt.fail(new ApiException(ErrorCode.INVALID_CREDENTIALS));
        }

        // Đúng mật khẩu: bộ đếm về 0 (FR-010), kể cả khi bước sau từ chối.
        user.resetFailedLogins();

        // 3. Bị khóa.
        if (user.isLocked()) {
            securityEvents.record(eventOf(SecurityEventType.LOGIN_REJECTED_LOCKED, event));
            return Attempt.fail(new ApiException(ErrorCode.ACCOUNT_LOCKED));
        }

        // 4. Mật khẩu tạm hết hạn (FR-005a).
        Instant tempExpiresAt = user.getTempPasswordExpiresAt();
        if (user.isMustChangePassword() && tempExpiresAt != null && !tempExpiresAt.isAfter(now)) {
            securityEvents.record(event.detail("temporary password expired"));
            return Attempt.fail(new ApiException(ErrorCode.TEMP_PASSWORD_EXPIRED));
        }

        // 5. Thành công.
        String accessToken = accessTokens.issue(user);
        String refreshToken = refreshTokens.create(user, userAgent);
        securityEvents.record(eventOf(SecurityEventType.LOGIN_SUCCESS, event));
        return Attempt.ok(new LoginResult(user, accessToken, refreshToken));
    }

    /** So mật khẩu; chuỗi quá 72 byte thì vẫn chạy BCrypt với hash giả rồi trả false (không ném lỗi). */
    private boolean passwordMatches(String password, String hash) {
        if (password == null || !PasswordPolicy.fitsBcrypt(password)) {
            passwordEncoder.matches("", dummyHash);
            return false;
        }
        return passwordEncoder.matches(password, hash);
    }

    private static Entry eventOf(SecurityEventType type, Entry base) {
        return new Entry(type, base.actorId(), base.targetUserId(), base.targetEmail(), base.ipAddress(), null);
    }

    private static long secondsBetween(Instant from, Instant to) {
        long millis = Duration.between(from, to).toMillis();
        return Math.max(1, (millis + 999) / 1000);
    }
}
