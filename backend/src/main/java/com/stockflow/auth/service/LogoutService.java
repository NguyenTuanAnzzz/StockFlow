package com.stockflow.auth.service;

import com.stockflow.audit.domain.SecurityEventType;
import com.stockflow.audit.service.SecurityEventService;
import com.stockflow.audit.service.SecurityEventService.Entry;
import com.stockflow.user.repository.AppUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Đăng xuất (US4, FR-017). Thu hồi refresh token; access token còn sống tối đa 15 phút (research R3). */
@Service
public class LogoutService {

    private final RefreshTokenService refreshTokens;
    private final SecurityEventService securityEvents;
    private final AppUserRepository users;

    public LogoutService(RefreshTokenService refreshTokens, SecurityEventService securityEvents,
            AppUserRepository users) {
        this.refreshTokens = refreshTokens;
        this.securityEvents = securityEvents;
        this.users = users;
    }

    /** Đăng xuất thiết bị đang dùng: xóa đúng token của cookie. Không có hoặc không khớp token thì bỏ qua. */
    public void logout(String refreshToken) {
        refreshTokens.revoke(refreshToken);
    }

    /** Đăng xuất khỏi mọi thiết bị, kể cả thiết bị hiện tại, và ghi LOGOUT_ALL. */
    @Transactional
    public void logoutAll(Long userId, String ipAddress) {
        refreshTokens.revokeAll(userId);
        String email = users.findById(userId).map(u -> u.getEmail()).orElse(null);
        securityEvents.record(Entry.of(SecurityEventType.LOGOUT_ALL)
                .actor(userId).target(userId).targetEmail(email).ip(ipAddress));
    }
}
