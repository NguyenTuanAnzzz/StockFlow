package com.stockflow.user.domain;

import java.util.Locale;

/** Chuẩn hóa email trước khi lưu hoặc tìm: bỏ khoảng trắng hai đầu, chữ thường (FR-004, research R7). */
public final class EmailNormalizer {

    private EmailNormalizer() {
    }

    public static String normalize(String email) {
        return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }
}
