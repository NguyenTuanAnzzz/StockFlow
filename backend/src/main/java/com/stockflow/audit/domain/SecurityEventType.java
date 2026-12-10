package com.stockflow.audit.domain;

/** Loại sự kiện bảo mật (data-model.md security_event.type, FR-024). */
public enum SecurityEventType {
    LOGIN_SUCCESS,
    LOGIN_FAILED,
    LOGIN_BLOCKED,
    LOGIN_REJECTED_LOCKED,
    PASSWORD_CHANGED,
    PASSWORD_RESET,
    USER_CREATED,
    ROLE_CHANGED,
    USER_LOCKED,
    USER_UNLOCKED,
    LOGOUT_ALL
}
