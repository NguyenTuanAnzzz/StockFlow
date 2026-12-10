package com.stockflow.user.domain;

import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;

/** Quy tắc mật khẩu FR-012: 8 đến 64 ký tự, có ít nhất một chữ cái và một chữ số; áp dụng cả mật khẩu tạm. */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_LENGTH = 64;

    private PasswordPolicy() {
    }

    public static boolean isValid(String password) {
        if (password == null) {
            return false;
        }
        int length = password.codePointCount(0, password.length());
        if (length < MIN_LENGTH || length > MAX_LENGTH) {
            return false;
        }
        boolean hasLetter = password.codePoints().anyMatch(Character::isLetter);
        boolean hasDigit = password.codePoints().anyMatch(Character::isDigit);
        return hasLetter && hasDigit;
    }

    public static void check(String password) {
        if (!isValid(password)) {
            throw new ApiException(ErrorCode.PASSWORD_POLICY);
        }
    }
}
