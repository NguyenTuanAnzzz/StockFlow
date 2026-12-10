import { useAuth } from '../auth/AuthContext.jsx';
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
  const role = ROLE_INFO[user.role] ?? { label: user.role, work: '' };

  return (
    <main className="home">
      <header className="home__header">
        <p className="home__brand">StockFlow</p>
        <p className="home__who">
          {user.email} · {role.label}
        </p>
      </header>

      <section className="home__body">
        <h1 className="home__title">Xin chào, {user.fullName}</h1>
        <p className="home__work">{role.work}</p>

        {user.mustChangePassword && (
          <p className="home__notice" role="status">
            Bạn đang dùng mật khẩu tạm. Màn hình đổi mật khẩu sẽ có ở bước tiếp theo.
          </p>
        )}
      </section>
    </main>
  );
}
