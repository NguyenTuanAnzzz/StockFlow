import { api } from '../../shared/api/client.js';

/** POST /api/auth/login → TokenResponse. Ném ApiError khi thất bại. */
export function loginRequest(email, password) {
  return api('/api/auth/login', { method: 'POST', body: { email, password } });
}

/** POST /api/me/password → TokenResponse mới (mustChangePassword=false). */
export function changePasswordRequest(currentPassword, newPassword) {
  return api('/api/me/password', { method: 'POST', body: { currentPassword, newPassword } });
}

/** Quy tắc FR-012, kiểm trước ở trình duyệt cho nhanh; server vẫn kiểm lại. */
export function meetsPasswordPolicy(password) {
  const length = [...password].length;
  return length >= 8 && length <= 64 && /\p{L}/u.test(password) && /\p{N}/u.test(password);
}

export const PASSWORD_RULE_TEXT = 'Từ 8 đến 64 ký tự, có cả chữ và số.';

/** Lỗi khi đổi mật khẩu: trả về { field, message } để hiển thị đúng chỗ. */
export function changePasswordError(error) {
  switch (error?.code) {
    case 'CURRENT_PASSWORD_WRONG':
      return { field: 'currentPassword', message: 'Mật khẩu hiện tại không đúng.' };
    case 'PASSWORD_POLICY':
      return { field: 'newPassword', message: `Mật khẩu mới chưa đạt yêu cầu. ${PASSWORD_RULE_TEXT}` };
    case 'PASSWORD_REUSED':
      return { field: 'newPassword', message: 'Mật khẩu mới phải khác mật khẩu hiện tại.' };
    case 'TEMP_PASSWORD_EXPIRED':
      return { field: null, message: 'Mật khẩu tạm đã quá 7 ngày. Hãy nhờ Admin đặt lại mật khẩu mới.' };
    case 'ACCOUNT_LOCKED':
      return { field: null, message: 'Tài khoản của bạn đã bị khóa. Hãy liên hệ Admin.' };
    default:
      return { field: null, message: 'Không đổi được mật khẩu. Vui lòng thử lại sau ít phút.' };
  }
}

/** Câu thông báo cho người dùng theo mã lỗi của server (contracts/auth-api.md). */
export function loginErrorMessage(error) {
  switch (error?.code) {
    case 'INVALID_CREDENTIALS':
      return 'Email hoặc mật khẩu không đúng.';
    case 'LOGIN_BLOCKED': {
      const minutes = Math.max(1, Math.ceil((error.retryAfterSeconds ?? 900) / 60));
      return `Bạn đã nhập sai quá nhiều lần. Vui lòng thử lại sau khoảng ${minutes} phút.`;
    }
    case 'ACCOUNT_LOCKED':
      return 'Tài khoản của bạn đã bị khóa. Hãy liên hệ Admin để được mở lại.';
    case 'TEMP_PASSWORD_EXPIRED':
      return 'Mật khẩu tạm đã quá 7 ngày. Hãy nhờ Admin đặt lại mật khẩu mới.';
    case 'VALIDATION_FAILED':
      return 'Vui lòng kiểm tra lại email và mật khẩu.';
    default:
      return 'Không kết nối được tới máy chủ. Vui lòng thử lại sau ít phút.';
  }
}
