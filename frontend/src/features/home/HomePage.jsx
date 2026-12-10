import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext.jsx';
import AppLayout from '../../shared/components/AppLayout.jsx';
import './HomePage.css';

// Trang chính sau đăng nhập. Mỗi vai trò thấy phần việc của mình;
// các màn hình duyệt và chứng từ đến ở những tính năng sau.
const ROLE_WORK = {
  ADMIN: 'Quản lý tài khoản, vai trò và xem nhật ký bảo mật.',
  MANAGER: 'Duyệt chứng từ và xem tồn kho các chi nhánh.',
  STAFF: 'Tạo và xác nhận chứng từ nhập, xuất, chuyển kho.',
};

export default function HomePage() {
  const { user } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();

  // Thông báo chỉ hiện một lần: giữ trong state của trang rồi xóa khỏi lịch sử để tải lại không hiện nữa.
  const [notice] = useState(location.state?.notice ?? '');
  useEffect(() => {
    if (location.state?.notice) navigate(location.pathname, { replace: true, state: null });
  }, [location, navigate]);

  return (
    <AppLayout>
      <h1 className="home__title">Xin chào, {user.fullName}</h1>
      <p className="home__work">{ROLE_WORK[user.role]}</p>

      {notice && (
        <p className="home__notice" role="status">
          {notice}
        </p>
      )}

      {user.role === 'ADMIN' && (
        <p className="home__next">
          <Link to="/admin/users">Quản lý tài khoản</Link>
        </p>
      )}
    </AppLayout>
  );
}
