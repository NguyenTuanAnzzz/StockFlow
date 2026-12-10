package com.stockflow.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.stockflow.audit.domain.SecurityEventType;
import com.stockflow.audit.service.SecurityEventService;
import com.stockflow.auth.service.LoginService;
import com.stockflow.auth.service.RefreshTokenService;
import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.security.AccessTokenService;
import com.stockflow.user.domain.AppUser;
import com.stockflow.user.domain.Role;
import com.stockflow.user.repository.AppUserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;

/** T028: logic đăng nhập, không cần database (FR-008, FR-010, contracts thứ tự kiểm tra). */
class LoginServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T08:00:00Z");
    private static final String EMAIL = "an@kho.vn";
    private static final String HASH = "$2a$10$realhash";

    private AppUserRepository users;
    private PasswordEncoder encoder;
    private SecurityEventService events;
    private AccessTokenService accessTokens;
    private RefreshTokenService refreshTokens;
    private LoginService service;

    @BeforeEach
    void setUp() {
        users = mock(AppUserRepository.class);
        encoder = mock(PasswordEncoder.class);
        events = mock(SecurityEventService.class);
        accessTokens = mock(AccessTokenService.class);
        refreshTokens = mock(RefreshTokenService.class);
        when(encoder.encode(anyString())).thenReturn("$2a$10$dummyhash");
        when(accessTokens.issue(any())).thenReturn("access");
        when(refreshTokens.create(any(), any())).thenReturn("refresh");

        service = new LoginService(users, encoder, events, accessTokens, refreshTokens,
                mock(PlatformTransactionManager.class), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private AppUser user() {
        AppUser user = AppUser.create(EMAIL, HASH, "An", Role.STAFF, 1L, null);
        user.markPasswordChanged();
        return user;
    }

    private ErrorCode codeOf(Runnable call) {
        try {
            call.run();
        } catch (ApiException e) {
            return e.getCode();
        }
        throw new AssertionError("expected ApiException");
    }

    private SecurityEventType lastEventType() {
        ArgumentCaptor<SecurityEventService.Entry> captor = ArgumentCaptor.forClass(SecurityEventService.Entry.class);
        verify(events, org.mockito.Mockito.atLeastOnce()).record(captor.capture());
        return captor.getValue().type();
    }

    @Test
    void unknownEmailStillComparesAgainstDummyHash() {
        when(users.findForUpdateByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThat(codeOf(() -> service.login(" AN@kho.vn ", "Sai123456", "1.2.3.4", "ua")))
                .isEqualTo(ErrorCode.INVALID_CREDENTIALS);

        verify(encoder).matches(eq("Sai123456"), eq("$2a$10$dummyhash"));
        assertThat(lastEventType()).isEqualTo(SecurityEventType.LOGIN_FAILED);
    }

    @Test
    void blockedIsCheckedBeforePassword() {
        AppUser user = user();
        user.recordFailedLogin(0, NOW.plus(Duration.ofMinutes(5)));
        when(users.findForUpdateByEmail(EMAIL)).thenReturn(Optional.of(user));

        ApiException ex = (ApiException) org.assertj.core.api.Assertions.catchThrowable(
                () -> service.login(EMAIL, "Matkhau123", null, null));

        assertThat(ex.getCode()).isEqualTo(ErrorCode.LOGIN_BLOCKED);
        assertThat(ex.getRetryAfterSeconds()).isEqualTo(300);
        verify(encoder, never()).matches(anyString(), eq(HASH));
        assertThat(lastEventType()).isEqualTo(SecurityEventType.LOGIN_BLOCKED);
    }

    @Test
    void wrongPasswordIsCheckedBeforeLockedAndExpired() {
        AppUser user = user();
        user.lock();
        user.requirePasswordChange(NOW.minus(Duration.ofDays(1)));
        when(users.findForUpdateByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(encoder.matches("Sai123456", HASH)).thenReturn(false);

        assertThat(codeOf(() -> service.login(EMAIL, "Sai123456", null, null)))
                .isEqualTo(ErrorCode.INVALID_CREDENTIALS);
        assertThat(user.getFailedLoginCount()).isEqualTo(1);
    }

    @Test
    void lockedIsCheckedBeforeExpired() {
        AppUser user = user();
        user.lock();
        user.requirePasswordChange(NOW.minus(Duration.ofDays(1)));
        when(users.findForUpdateByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(encoder.matches("Matkhau123", HASH)).thenReturn(true);

        assertThat(codeOf(() -> service.login(EMAIL, "Matkhau123", null, null)))
                .isEqualTo(ErrorCode.ACCOUNT_LOCKED);
        assertThat(lastEventType()).isEqualTo(SecurityEventType.LOGIN_REJECTED_LOCKED);
    }

    @Test
    void expiredTemporaryPasswordIsRejected() {
        AppUser user = user();
        user.requirePasswordChange(NOW.minus(Duration.ofSeconds(1)));
        when(users.findForUpdateByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(encoder.matches("Matkhau123", HASH)).thenReturn(true);

        assertThat(codeOf(() -> service.login(EMAIL, "Matkhau123", null, null)))
                .isEqualTo(ErrorCode.TEMP_PASSWORD_EXPIRED);
        verify(refreshTokens, never()).create(any(), any());
    }

    @Test
    void fifthFailureBlocksForFifteenMinutesAndResetsCounter() {
        AppUser user = user();
        user.recordFailedLogin(4, null);
        when(users.findForUpdateByEmail(EMAIL)).thenReturn(Optional.of(user));

        ApiException ex = (ApiException) org.assertj.core.api.Assertions.catchThrowable(
                () -> service.login(EMAIL, "Sai123456", null, null));

        assertThat(ex.getCode()).isEqualTo(ErrorCode.LOGIN_BLOCKED);
        assertThat(ex.getRetryAfterSeconds()).isEqualTo(900);
        assertThat(user.getFailedLoginCount()).isZero();
        assertThat(user.getLoginBlockedUntil()).isEqualTo(NOW.plus(Duration.ofMinutes(15)));

        ArgumentCaptor<SecurityEventService.Entry> captor = ArgumentCaptor.forClass(SecurityEventService.Entry.class);
        verify(events, org.mockito.Mockito.times(2)).record(captor.capture());
        assertThat(captor.getAllValues()).extracting(SecurityEventService.Entry::type)
                .containsExactly(SecurityEventType.LOGIN_FAILED, SecurityEventType.LOGIN_BLOCKED);
    }

    @Test
    void successResetsCounterIssuesTokensAndLogsSuccess() {
        AppUser user = user();
        user.recordFailedLogin(3, NOW.minus(Duration.ofMinutes(1)));
        when(users.findForUpdateByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(encoder.matches("Matkhau123", HASH)).thenReturn(true);

        LoginService.LoginResult result = service.login(EMAIL, "Matkhau123", "1.2.3.4", "ua");

        assertThat(result.accessToken()).isEqualTo("access");
        assertThat(result.refreshToken()).isEqualTo("refresh");
        assertThat(user.getFailedLoginCount()).isZero();
        assertThat(user.getLoginBlockedUntil()).isNull();
        InOrder order = inOrder(accessTokens, refreshTokens);
        order.verify(accessTokens).issue(user);
        order.verify(refreshTokens).create(user, "ua");
        assertThat(lastEventType()).isEqualTo(SecurityEventType.LOGIN_SUCCESS);
    }

    @Test
    void passwordLongerThanBcryptLimitIsWrongPasswordWithoutException() {
        when(users.findForUpdateByEmail(EMAIL)).thenReturn(Optional.of(user()));

        assertThatThrownBy(() -> service.login(EMAIL, "Ư".repeat(60) + "1", null, null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.INVALID_CREDENTIALS);
    }
}
