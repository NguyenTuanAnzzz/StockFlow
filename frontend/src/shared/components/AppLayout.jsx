import { useState } from 'react';
import { Link, NavLink } from 'react-router-dom';
import { useAuth } from '../../features/auth/AuthContext.jsx';
import { CHANGE_PASSWORD_PATH } from '../../routes/RequireAuth.jsx';
import { ROLE_LABELS } from '../roles.js';
import './AppLayout.css';

// Khung chung các trang sau đăng nhập. Menu chỉ hiện chức năng của vai trò hiện tại (FR-022);
// quyền thật vẫn do server kiểm (FR-021). Tính năng sau thêm mục cho Quản lý kho và Nhân viên kho.
// Từ 900px menu là sidebar dọc bên trái, hẹp hơn thì nằm trên đầu trang (AppLayout.css).
// narrow: cột nội dung hẹp cho trang chỉ có form và khối thông tin, không có bảng.
const NAV = [
  { to: '/', label: 'Trang chính', end: true, roles: ['ADMIN', 'MANAGER', 'STAFF'] },
  { to: '/admin/warehouses', label: 'Kho', roles: ['ADMIN'] },
  { to: '/my-warehouses', label: 'Kho của tôi', roles: ['MANAGER', 'STAFF'] },
  { to: '/receipts', label: 'Nhập kho', roles: ['ADMIN', 'MANAGER', 'STAFF'] },
  { to: '/issues', label: 'Xuất kho', roles: ['ADMIN', 'MANAGER', 'STAFF'] },
  { to: '/transfers', label: 'Chuyển kho', roles: ['ADMIN', 'MANAGER', 'STAFF'] },
  { to: '/stock',label: 'Tồn kho', roles: ['ADMIN', 'MANAGER', 'STAFF'] },
  { to: '/catalog/products', label: 'Sản phẩm', roles: ['ADMIN', 'MANAGER', 'STAFF'] },
  { to: '/catalog/suppliers', label: 'Nhà cung cấp', roles: ['ADMIN', 'MANAGER', 'STAFF'] },
  { to: '/admin/users', label: 'Tài khoản', roles: ['ADMIN'] },
  { to: '/admin/security-events', label: 'Nhật ký bảo mật', roles: ['ADMIN'] },
];

export default function AppLayout({ children, narrow = false }) {
  const { user, logout, logoutAll } = useAuth();
  const [pending, setPending] = useState(false);
  const [error, setError] = useState('');
  const items = NAV.filter((item) => item.roles.includes(user.role));

  // T061: đăng xuất thiết bị này. Xóa phiên xong, RequireAuth tự đưa về /login kèm thông báo.
  async function handleLogout() {
    if (pending) return;
    setPending(true);
    await logout();
  }

  // T061: đăng xuất mọi thiết bị, có xác nhận vì thao tác ảnh hưởng tới các máy khác (FR-017).
  async function handleLogoutAll() {
    if (pending) return;
    const confirmed = window.confirm(
      'Đăng xuất khỏi mọi thiết bị? Mọi nơi đang đăng nhập tài khoản này, kể cả máy này, sẽ phải đăng nhập lại.',
    );
    if (!confirmed) return;
    setPending(true);
    setError('');
    try {
      await logoutAll();
    } catch {
      setError('Chưa đăng xuất được khỏi mọi thiết bị. Kiểm tra kết nối rồi thử lại.');
      setPending(false);
    }
  }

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
            <span className="app__email">{user.email}</span>
            <span className="app__role">{ROLE_LABELS[user.role] ?? user.role}</span>
          </p>
          <Link className="app__account-link" to={CHANGE_PASSWORD_PATH}>
            Đổi mật khẩu
          </Link>
          <button type="button" className="app__account-link" onClick={handleLogoutAll} disabled={pending}>
            Đăng xuất mọi thiết bị
          </button>
          <button type="button" className="app__logout" onClick={handleLogout} disabled={pending}>
            Đăng xuất
          </button>
        </div>
      </header>

      <div className="app__content">
        {error && (
          <p className="app__error" role="alert">
            {error}
          </p>
        )}

        <main className={`app__main${narrow ? ' app__main--narrow' : ''}`}>{children}</main>
      </div>
    </div>
  );
}
