import { Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '../features/auth/AuthContext.jsx';
import './RequireAuth.css';

export const CHANGE_PASSWORD_PATH = '/change-password';

// Chặn trang cần đăng nhập. Đang khôi phục phiên thì chờ, chưa đăng nhập thì về /login.
// T043: tài khoản "phải đổi mật khẩu" chỉ được ở trang đổi mật khẩu (FR-011).
// Đây chỉ là chặn ở giao diện; quyền thật luôn được server kiểm (FR-021).
export default function RequireAuth({ children }) {
  const { status, user } = useAuth();
  const location = useLocation();

  if (status === 'loading') {
    return (
      <p className="session-check" role="status">
        Đang kiểm tra phiên đăng nhập…
      </p>
    );
  }

  if (status !== 'authenticated') {
    return <Navigate to="/login" replace state={{ from: location.pathname }} />;
  }

  if (user.mustChangePassword && location.pathname !== CHANGE_PASSWORD_PATH) {
    return <Navigate to={CHANGE_PASSWORD_PATH} replace />;
  }

  return children;
}
