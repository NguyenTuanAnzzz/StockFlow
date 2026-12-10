package com.stockflow.user.domain;

/** Không có trạng thái "đã xóa": tài khoản không dùng nữa thì khóa (FR-027). */
public enum UserStatus {
    ACTIVE,
    LOCKED
}
