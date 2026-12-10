package com.stockflow.user.dto;

import com.stockflow.user.domain.AssignableRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body của POST /api/admin/users. data-model.md: app_user.email varchar(254), app_user.full_name varchar(100)
 * NOT NULL, app_user.role chỉ MANAGER/STAFF khi Admin tạo. Mật khẩu tạm kiểm theo FR-012 ở service.
 */
public record CreateUserRequest(
        @NotBlank(message = "Vui lòng nhập email")
        @Email(message = "Email không hợp lệ")
        @Size(max = 254, message = "Email tối đa 254 ký tự")
        String email,

        @NotBlank(message = "Vui lòng nhập họ tên")
        @Size(max = 100, message = "Họ tên tối đa 100 ký tự")
        String fullName,

        @NotNull(message = "Vui lòng chọn vai trò")
        AssignableRole role,

        @NotBlank(message = "Vui lòng nhập mật khẩu tạm")
        @Size(max = 256, message = "Mật khẩu quá dài")
        String temporaryPassword) {

    public CreateUserRequest {
        email = email == null ? null : email.strip();
        fullName = fullName == null ? null : fullName.strip();
    }

    @Override
    public String toString() {
        return "CreateUserRequest[email=" + email + ", role=" + role + ", temporaryPassword=***]";
    }
}
