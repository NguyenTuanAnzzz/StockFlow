import { Navigate, Route, Routes } from 'react-router-dom';
import ChangePasswordPage from '../features/auth/ChangePasswordPage.jsx';
import LoginPage from '../features/auth/LoginPage.jsx';
import HomePage from '../features/home/HomePage.jsx';
import RequireAuth, { CHANGE_PASSWORD_PATH } from './RequireAuth.jsx';

// T036, T043: chưa đăng nhập → /login; phải đổi mật khẩu → /change-password; còn lại vào trang chính.
export default function AppRoutes() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route
        path={CHANGE_PASSWORD_PATH}
        element={
          <RequireAuth>
            <ChangePasswordPage />
          </RequireAuth>
        }
      />
      <Route
        path="/"
        element={
          <RequireAuth>
            <HomePage />
          </RequireAuth>
        }
      />
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
