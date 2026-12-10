package com.stockflow.user.dto;

import com.stockflow.user.domain.AppUser;
import com.stockflow.user.domain.Role;
import com.stockflow.user.domain.UserStatus;
import java.time.Instant;

/** Thông tin người dùng trả cho client; không bao giờ có mật khẩu (contracts/auth-api.md UserView). */
public record UserView(Long id, String email, String fullName, Role role, UserStatus status,
        boolean mustChangePassword, Instant createdAt) {

    public static UserView from(AppUser user) {
        return new UserView(user.getId(), user.getEmail(), user.getFullName(), user.getRole(), user.getStatus(),
                user.isMustChangePassword(), user.getCreatedAt());
    }
}
