import { Navigate } from 'react-router-dom';
import { useAuth } from '../features/auth/AuthContext.jsx';

// Chặn route theo vai trò ở giao diện (FR-022). Đặt bên trong RequireAuth.
// Server vẫn tự kiểm quyền ở mọi API (FR-021); đây chỉ để không hiện trang người dùng không dùng được.
export default function RequireRole({ roles, children }) {
  const { user } = useAuth();
  if (!roles.includes(user.role)) {
    return <Navigate to="/" replace />;
  }
  return children;
}
