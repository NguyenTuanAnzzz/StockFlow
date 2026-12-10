package com.stockflow.user.service;

import com.stockflow.audit.domain.SecurityEventType;
import com.stockflow.audit.service.SecurityEventService;
import com.stockflow.auth.repository.RefreshTokenRepository;
import com.stockflow.user.domain.AppUser;
import com.stockflow.user.domain.EmailNormalizer;
import com.stockflow.user.domain.PasswordPolicy;
import com.stockflow.user.domain.Role;
import com.stockflow.user.repository.AppUserRepository;
import java.util.Optional;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin đầu tiên (FR-002) và đặt lại mật khẩu Admin khi khởi động (FR-031), theo research R10.
 * Cấu hình sai thì ném IllegalStateException để ứng dụng dừng khởi động.
 */
@Service
public class BootstrapAdminService {

    static final String ADMIN_FULL_NAME = "Quản trị viên";
    private static final Pattern SIMPLE_EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Logger log = LoggerFactory.getLogger(BootstrapAdminService.class);

    private final AppUserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final SecurityEventService securityEvents;
    private final BootstrapAdminProperties properties;

    public BootstrapAdminService(AppUserRepository users, RefreshTokenRepository refreshTokens,
            PasswordEncoder passwordEncoder, SecurityEventService securityEvents,
            BootstrapAdminProperties properties) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.securityEvents = securityEvents;
        this.properties = properties;
    }

    @Transactional
    public void run() {
        Optional<AppUser> existing = users.findFirstByRole(Role.ADMIN);
        if (existing.isEmpty()) {
            createFirstAdmin();
        } else if (properties.reset()) {
            resetAdminPassword(existing.get());
        }
    }

    /** Chưa có Admin thì cấu hình phải đủ và mật khẩu phải đạt FR-012. */
    public void validateConfigForFirstAdmin() {
        String email = EmailNormalizer.normalize(properties.email());
        if (email == null || email.isEmpty() || email.length() > 254 || !SIMPLE_EMAIL.matcher(email).matches()) {
            throw new IllegalStateException(
                    "Chưa có Admin: cần đặt BOOTSTRAP_ADMIN_EMAIL là một email hợp lệ để tạo Admin đầu tiên");
        }
        if (!PasswordPolicy.isValid(properties.password())) {
            throw new IllegalStateException(
                    "Chưa có Admin: BOOTSTRAP_ADMIN_PASSWORD phải dài 8 đến 64 ký tự, có cả chữ và số");
        }
    }

    private void createFirstAdmin() {
        validateConfigForFirstAdmin();
        AppUser admin = AppUser.create(EmailNormalizer.normalize(properties.email()),
                passwordEncoder.encode(properties.password()), ADMIN_FULL_NAME, Role.ADMIN, null, null);
        users.save(admin);
        log.info("Đã tạo Admin đầu tiên từ cấu hình BOOTSTRAP_ADMIN_EMAIL");
    }

    private void resetAdminPassword(AppUser admin) {
        if (!PasswordPolicy.isValid(properties.password())) {
            throw new IllegalStateException(
                    "BOOTSTRAP_ADMIN_RESET=true: BOOTSTRAP_ADMIN_PASSWORD phải dài 8 đến 64 ký tự, có cả chữ và số");
        }
        admin.changePassword(passwordEncoder.encode(properties.password()));
        admin.requirePasswordChange(null);
        users.save(admin);
        refreshTokens.deleteAllByUserId(admin.getId());
        securityEvents.record(SecurityEventService.Entry.of(SecurityEventType.PASSWORD_RESET)
                .target(admin.getId())
                .detail("bootstrap"));
        log.warn("Đã đặt lại mật khẩu Admin theo BOOTSTRAP_ADMIN_RESET; hãy đặt lại biến này thành false");
    }
}
