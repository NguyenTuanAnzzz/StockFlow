import { Link, NavLink } from 'react-router-dom';
import { useAuth } from '../../features/auth/AuthContext.jsx';
import { CHANGE_PASSWORD_PATH } from '../../routes/RequireAuth.jsx';
import { ROLE_LABELS } from '../roles.js';
import './AppLayout.css';

// Khung chung các trang sau đăng nhập. Menu chỉ hiện chức năng của vai trò hiện tại (FR-022);
// quyền thật vẫn do server kiểm (FR-021). Tính năng sau thêm mục cho Quản lý kho và Nhân viên kho.
const NAV = [
  { to: '/', label: 'Trang chính', end: true, roles: ['ADMIN', 'MANAGER', 'STAFF'] },
  { to: '/admin/users', label: 'Tài khoản', roles: ['ADMIN'] },
  { to: '/admin/security-events', label: 'Nhật ký bảo mật', roles: ['ADMIN'] },
];

export default function AppLayout({ children }) {
  const { user } = useAuth();
  const items = NAV.filter((item) => item.roles.includes(user.role));

  return (
    <div className="app">
      <header className="app__header">
        <Link to="/" className="app__brand">
          StockFlow
        </Link>

        <nav className="app__nav" aria-label="Chức năng">
          {items.map((item) => (
            <NavLink key={item.to} to={item.to} end={item.end} className="app__nav-link">
              {item.label}
            </NavLink>
          ))}
        </nav>

        <div className="app__account">
          <p className="app__who">
            {user.email} · {ROLE_LABELS[user.role] ?? user.role}
          </p>
          <Link className="app__account-link" to={CHANGE_PASSWORD_PATH}>
            Đổi mật khẩu
          </Link>
        </div>
      </header>

      <main className="app__main">{children}</main>
    </div>
  );
}
