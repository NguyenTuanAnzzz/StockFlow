import { api } from '../../shared/api/client.js';

/** POST /api/auth/login → TokenResponse. Ném ApiError khi thất bại. */
export function loginRequest(email, password) {
  return api('/api/auth/login', { method: 'POST', body: { email, password } });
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
