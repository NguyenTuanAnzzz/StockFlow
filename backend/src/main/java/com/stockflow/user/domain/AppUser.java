package com.stockflow.user.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;

/** Bảng app_user (data-model.md). Email luôn ở dạng đã chuẩn hóa. */
@Entity
@Table(name = "app_user")
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 254)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserStatus status = UserStatus.ACTIVE;

    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword = true;

    @Column(name = "temp_password_expires_at")
    private Instant tempPasswordExpiresAt;

    @Column(name = "failed_login_count", nullable = false)
    private int failedLoginCount;

    @Column(name = "login_blocked_until")
    private Instant loginBlockedUntil;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AppUser() {
    }

    /**
     * Tạo người dùng mới ở trạng thái "phải đổi mật khẩu".
     *
     * @param normalizedEmail email đã qua EmailNormalizer
     * @param tempPasswordExpiresAt hạn mật khẩu tạm; null với Admin (FR-005a)
     */
    public static AppUser create(String normalizedEmail, String passwordHash, String fullName, Role role,
            Long createdBy, Instant tempPasswordExpiresAt) {
        AppUser user = new AppUser();
        user.email = normalizedEmail;
        user.passwordHash = passwordHash;
        user.fullName = fullName;
        user.role = role;
        user.createdBy = createdBy;
        user.mustChangePassword = true;
        user.tempPasswordExpiresAt = tempPasswordExpiresAt;
        return user;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    /** Đặt mật khẩu mới (đã băm). Không đổi cờ "phải đổi mật khẩu". */
    public void changePassword(String newPasswordHash) {
        this.passwordHash = newPasswordHash;
    }

    /** Bật "phải đổi mật khẩu", kèm hạn mật khẩu tạm (null nếu không hết hạn). Bỏ tạm chặn (FR-016). */
    public void requirePasswordChange(Instant tempPasswordExpiresAt) {
        this.mustChangePassword = true;
        this.tempPasswordExpiresAt = tempPasswordExpiresAt;
        this.failedLoginCount = 0;
        this.loginBlockedUntil = null;
    }

    /** Người dùng đã tự đổi mật khẩu: bỏ cờ và hạn mật khẩu tạm. */
    public void markPasswordChanged() {
        this.mustChangePassword = false;
        this.tempPasswordExpiresAt = null;
    }

    public void recordFailedLogin(int newCount, Instant blockedUntil) {
        this.failedLoginCount = newCount;
        this.loginBlockedUntil = blockedUntil;
    }

    public void resetFailedLogins() {
        this.failedLoginCount = 0;
        this.loginBlockedUntil = null;
    }

    public void changeRole(Role role) {
        this.role = role;
    }

    public void lock() {
        this.status = UserStatus.LOCKED;
    }

    public void unlock() {
        this.status = UserStatus.ACTIVE;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    public boolean isLocked() {
        return status == UserStatus.LOCKED;
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getFullName() {
        return fullName;
    }

    public Role getRole() {
        return role;
    }

    public UserStatus getStatus() {
        return status;
    }

    public boolean isMustChangePassword() {
        return mustChangePassword;
    }

    public Instant getTempPasswordExpiresAt() {
        return tempPasswordExpiresAt;
    }

    public int getFailedLoginCount() {
        return failedLoginCount;
    }

    public Instant getLoginBlockedUntil() {
        return loginBlockedUntil;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
