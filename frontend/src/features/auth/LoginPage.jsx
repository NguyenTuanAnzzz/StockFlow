import { useState } from 'react';
import { Navigate, useLocation, useNavigate } from 'react-router-dom';
import LoginLayout from './LoginLayout.jsx';
import { useAuth } from './AuthContext.jsx';
import { loginErrorMessage } from './authApi.js';
import './AuthForm.css';

// T035: trang đăng nhập. Lỗi hiển thị bằng chữ, không chỉ bằng màu.
export default function LoginPage() {
  const { status, login, signOutNotice } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [formError, setFormError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  // Đã đăng nhập (ví dụ mở lại trình duyệt, phiên được khôi phục) thì không ở lại trang này.
  if (status === 'authenticated') {
    return <Navigate to={location.state?.from ?? '/'} replace />;
  }

  function validate() {
    const errors = {};
    if (!email.trim()) errors.email = 'Vui lòng nhập email.';
    if (!password) errors.password = 'Vui lòng nhập mật khẩu.';
    return errors;
  }

  async function handleSubmit(event) {
    event.preventDefault();
    if (submitting) return;

    const errors = validate();
    setFieldErrors(errors);
    setFormError('');
    if (Object.keys(errors).length > 0) return;

    setSubmitting(true);
    try {
      await login(email.trim(), password);
      navigate(location.state?.from ?? '/', { replace: true });
    } catch (error) {
      const serverFieldErrors = Object.fromEntries(
        (error.fieldErrors ?? []).map((f) => [f.field, f.message]),
      );
      setFieldErrors(serverFieldErrors);
      setFormError(loginErrorMessage(error));
      // Không giữ mật khẩu sai trong ô sau khi thất bại.
      setPassword('');
      setSubmitting(false);
    }
  }

  return (
    <LoginLayout>
      <h1 className="auth-form__title">Đăng nhập</h1>
      <p className="auth-form__intro">Dùng tài khoản Admin cấp cho bạn.</p>

      {signOutNotice && (
        <p className="auth-form__notice" role="status">
          {signOutNotice}
        </p>
      )}

      <form className="auth-form" onSubmit={handleSubmit} noValidate>
        {formError && (
          <div className="auth-form__alert" role="alert">
            {formError}
          </div>
        )}

        <div className="auth-form__field">
          <label htmlFor="login-email">Email</label>
          <input
            id="login-email"
            type="email"
            name="email"
            autoComplete="username"
            inputMode="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            aria-invalid={Boolean(fieldErrors.email)}
            aria-describedby={fieldErrors.email ? 'login-email-error' : undefined}
            disabled={submitting}
          />
          {fieldErrors.email && (
            <p id="login-email-error" className="auth-form__field-error">
              {fieldErrors.email}
            </p>
          )}
        </div>

        <div className="auth-form__field">
          <label htmlFor="login-password">Mật khẩu</label>
          <input
            id="login-password"
            type="password"
            name="password"
            autoComplete="current-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            aria-invalid={Boolean(fieldErrors.password)}
            aria-describedby={fieldErrors.password ? 'login-password-error' : undefined}
            disabled={submitting}
          />
          {fieldErrors.password && (
            <p id="login-password-error" className="auth-form__field-error">
              {fieldErrors.password}
            </p>
          )}
        </div>

        <button type="submit" className="auth-form__submit" disabled={submitting}>
          {submitting ? 'Đang đăng nhập…' : 'Đăng nhập'}
        </button>
      </form>

      <p className="auth-form__help">Quên mật khẩu? Hãy liên hệ Admin để được đặt lại.</p>
    </LoginLayout>
  );
}
