import WarehouseScene from '../../shared/components/WarehouseScene.jsx';
import './LoginLayout.css';

// Khung giao diện trang đăng nhập: chỉ phần nhìn.
// Form đăng nhập và mọi xử lý (T035) bạn tự viết rồi truyền vào qua children.
export default function LoginLayout({ children }) {
  return (
    <div className="login-layout">
      <aside className="login-layout__visual">
        <p className="login-layout__brand">StockFlow</p>
        <div className="login-layout__scene">
          <WarehouseScene />
        </div>
        <p className="login-layout__caption">Quản lý tồn kho cho nhiều chi nhánh</p>
        <p className="login-layout__hint" aria-hidden="true">
          Kéo để xoay kho
        </p>
      </aside>

      <main className="login-layout__panel">
        <div className="login-layout__card">{children}</div>
      </main>
    </div>
  );
}
