package com.stockflow.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body của POST /api/admin/users/{id}/reset-password. Quy tắc FR-012 kiểm ở service (PASSWORD_POLICY). */
public record ResetPasswordRequest(
        @NotBlank(message = "Vui lòng nhập mật khẩu tạm")
        @Size(max = 256, message = "Mật khẩu quá dài")
        String temporaryPassword) {

    @Override
    public String toString() {
        return "ResetPasswordRequest[***]";
    }
}
