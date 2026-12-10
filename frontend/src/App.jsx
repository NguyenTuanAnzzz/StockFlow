import LoginLayout from './features/auth/LoginLayout.jsx';

// Khung tạm. Định tuyến thật làm ở T036 (FE/routes/AppRoutes.jsx).
export default function App() {
  return (
    <LoginLayout>
      <h1 className="placeholder-title">Đăng nhập</h1>
      <p className="placeholder-note">[Form đăng nhập: bạn viết ở T035]</p>
    </LoginLayout>
  );
}
