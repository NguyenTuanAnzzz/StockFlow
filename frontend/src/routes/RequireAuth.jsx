import { Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '../features/auth/AuthContext.jsx';
import './RequireAuth.css';

// Chặn trang cần đăng nhập. Đang khôi phục phiên thì chờ, chưa đăng nhập thì về /login.
// Đây chỉ là chặn ở giao diện; quyền thật luôn được server kiểm (FR-021).
export default function RequireAuth({ children }) {
  const { status } = useAuth();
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

  return children;
}
