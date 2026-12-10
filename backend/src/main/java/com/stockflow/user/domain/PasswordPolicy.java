package com.stockflow.user.domain;

import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import java.nio.charset.StandardCharsets;

/** Quy tắc mật khẩu FR-012: 8 đến 64 ký tự, có ít nhất một chữ cái và một chữ số; áp dụng cả mật khẩu tạm. */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_LENGTH = 64;

    /** BCrypt chỉ nhận tối đa 72 byte; chữ có dấu chiếm 2-3 byte nên 64 ký tự có thể vượt. */
    public static final int BCRYPT_MAX_BYTES = 72;

    private PasswordPolicy() {
    }

    public static boolean isValid(String password) {
        if (password == null || !fitsBcrypt(password)) {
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

    /** true nếu BCrypt băm được chuỗi này mà không ném lỗi. */
    public static boolean fitsBcrypt(String password) {
        return password != null && password.getBytes(StandardCharsets.UTF_8).length <= BCRYPT_MAX_BYTES;
    }

    public static void check(String password) {
        if (!isValid(password)) {
            throw new ApiException(ErrorCode.PASSWORD_POLICY);
        }
    }
}
