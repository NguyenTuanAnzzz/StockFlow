import { Navigate, Route, Routes } from 'react-router-dom';
import LoginPage from '../features/auth/LoginPage.jsx';
import HomePage from '../features/home/HomePage.jsx';
import RequireAuth from './RequireAuth.jsx';

// T036: chưa đăng nhập → /login; đăng nhập xong vào trang chính theo vai trò.
export default function AppRoutes() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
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
