package com.stockflow.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body của POST /api/auth/login. Không áp quy tắc mật khẩu ở đây: mật khẩu sai định dạng chỉ là sai mật khẩu.
 * toString không in mật khẩu (FR-033).
 */
public record LoginRequest(
        @NotBlank(message = "Vui lòng nhập email")
        @Email(message = "Email không hợp lệ")
        @Size(max = 254, message = "Email quá dài")
        String email,

        @NotBlank(message = "Vui lòng nhập mật khẩu")
        @Size(max = 256, message = "Mật khẩu quá dài")
        String password) {

    /** Bỏ khoảng trắng hai đầu email trước khi validate (người dùng hay dán thừa dấu cách, FR-004). */
    public LoginRequest {
        email = email == null ? null : email.strip();
    }

    @Override
    public String toString() {
        return "LoginRequest[email=" + email + ", password=***]";
    }
}
