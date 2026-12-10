package com.stockflow.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.stockflow.support.IntegrationTestBase;
import com.stockflow.user.domain.AppUser;
import com.stockflow.user.domain.Role;
import com.stockflow.user.repository.AppUserRepository;
import com.stockflow.user.service.BootstrapAdminProperties;
import com.stockflow.user.service.BootstrapAdminService;
import com.stockflow.audit.service.SecurityEventService;
import com.stockflow.auth.repository.RefreshTokenRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

/** T009: Admin đầu tiên và đặt lại mật khẩu Admin khi khởi động (FR-002, FR-031, research R10). */
class BootstrapAdminTest extends IntegrationTestBase {

    @Autowired
    AppUserRepository users;

    @Autowired
    RefreshTokenRepository refreshTokens;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    SecurityEventService securityEvents;

    @Autowired
    TransactionTemplate tx;

    private BootstrapAdminService serviceWith(String email, String password, boolean reset) {
        return new BootstrapAdminService(users, refreshTokens, passwordEncoder, securityEvents,
                new BootstrapAdminProperties(email, password, reset));
    }

    private AppUser admin() {
        return users.findFirstByRole(Role.ADMIN).orElseThrow();
    }

    @Test
    void startupCreatesAdminFromConfigWithNormalizedEmailAndMustChangePassword() {
        AppUser admin = admin();

        assertThat(admin.getEmail()).isEqualTo(BOOTSTRAP_ADMIN_EMAIL);
        assertThat(admin.isMustChangePassword()).isTrue();
        assertThat(admin.getTempPasswordExpiresAt()).isNull();
        assertThat(admin.getCreatedBy()).isNull();
        assertThat(passwordEncoder.matches(BOOTSTRAP_ADMIN_PASSWORD, admin.getPasswordHash())).isTrue();
    }

    @Test
    void runningAgainWithoutResetChangesNothing() {
        String hashBefore = admin().getPasswordHash();

        serviceWith("other@test.local", "Other12345", false).run();

        assertThat(users.countByRole(Role.ADMIN)).isEqualTo(1);
        assertThat(admin().getPasswordHash()).isEqualTo(hashBefore);
        assertThat(admin().getEmail()).isEqualTo(BOOTSTRAP_ADMIN_EMAIL);
    }

    @Test
    void resetSetsPasswordRevokesSessionsAndLogsEvent() {
        long adminId = admin().getId();
        jdbc.update("""
                insert into refresh_token (user_id, token_hash, created_at, expires_at)
                values (?, ?, now(), now() + interval '7 days')
                """, adminId, "a".repeat(64));

        try {
            // service tạo bằng new nên không có proxy @Transactional; tự mở transaction như lúc khởi động
            tx.executeWithoutResult(s -> serviceWith(BOOTSTRAP_ADMIN_EMAIL, "Reset12345", true).run());

            AppUser admin = admin();
            assertThat(passwordEncoder.matches("Reset12345", admin.getPasswordHash())).isTrue();
            assertThat(admin.isMustChangePassword()).isTrue();
            assertThat(jdbc.queryForObject("select count(*) from refresh_token where user_id = ?",
                    Integer.class, adminId)).isZero();
            assertThat(jdbc.queryForObject("""
                    select count(*) from security_event
                    where type = 'PASSWORD_RESET' and target_user_id = ? and detail = 'bootstrap'
                    """, Integer.class, adminId)).isEqualTo(1);
        } finally {
            // trả lại mật khẩu ban đầu cho các test khác
            tx.executeWithoutResult(s -> {
                AppUser a = admin();
                a.changePassword(passwordEncoder.encode(BOOTSTRAP_ADMIN_PASSWORD));
                a.requirePasswordChange(null);
                users.save(a);
            });
        }
    }

    @Test
    void missingConfigWhenNoAdminStopsStartup() {
        BootstrapAdminService service = serviceWith("", "", false);

        assertThatThrownBy(service::validateConfigForFirstAdmin)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BOOTSTRAP_ADMIN_EMAIL");
    }

    @Test
    void weakPasswordWhenNoAdminStopsStartup() {
        BootstrapAdminService service = serviceWith("first@test.local", "abc", false);

        assertThatThrownBy(service::validateConfigForFirstAdmin)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BOOTSTRAP_ADMIN_PASSWORD");
    }

    @Test
    void resetWithWeakPasswordStopsStartup() {
        assertThatThrownBy(() -> serviceWith(BOOTSTRAP_ADMIN_EMAIL, "12345678", true).run())
                .isInstanceOf(IllegalStateException.class);
    }
}
