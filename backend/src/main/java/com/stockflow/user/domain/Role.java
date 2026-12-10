package com.stockflow.user.domain;

/** Mỗi người dùng có đúng một vai trò (FR-025); vai trò không kế thừa nhau (FR-026). */
public enum Role {
    ADMIN,
    MANAGER,
    STAFF
}
