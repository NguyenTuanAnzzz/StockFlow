import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext.jsx';
import { CHANGE_PASSWORD_PATH } from '../../routes/RequireAuth.jsx';
import './HomePage.css';

// Trang chính sau đăng nhập. Mỗi vai trò thấy phần việc của mình;
// các màn hình thật (quản trị, duyệt, chứng từ) đến ở những phase sau.
const ROLE_INFO = {
  ADMIN: {
    label: 'Admin',
    work: 'Quản lý tài khoản, vai trò và xem nhật ký bảo mật.',
  },
  MANAGER: {
    label: 'Quản lý kho',
    work: 'Duyệt chứng từ và xem tồn kho các chi nhánh.',
  },
  STAFF: {
    label: 'Nhân viên kho',
    work: 'Tạo và xác nhận chứng từ nhập, xuất, chuyển kho.',
  },
};

export default function HomePage() {
  const { user } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();
  const role = ROLE_INFO[user.role] ?? { label: user.role, work: '' };

  // Thông báo chỉ hiện một lần: giữ trong state của trang rồi xóa khỏi lịch sử để tải lại không hiện nữa.
  const [notice] = useState(location.state?.notice ?? '');
  useEffect(() => {
    if (location.state?.notice) navigate(location.pathname, { replace: true, state: null });
  }, [location, navigate]);

  return (
    <main className="home">
      <header className="home__header">
        <p className="home__brand">StockFlow</p>
        <div className="home__account">
          <p className="home__who">
            {user.email} · {role.label}
          </p>
          <Link className="home__link" to={CHANGE_PASSWORD_PATH}>
            Đổi mật khẩu
          </Link>
        </div>
      </header>

      <section className="home__body">
        <h1 className="home__title">Xin chào, {user.fullName}</h1>
        <p className="home__work">{role.work}</p>

        {notice && (
          <p className="home__notice" role="status">
            {notice}
          </p>
        )}
      </section>
    </main>
  );
}
