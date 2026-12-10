import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import LoginLayout from './LoginLayout.jsx';
import { useAuth } from './AuthContext.jsx';
import {
  changePasswordError,
  changePasswordRequest,
  meetsPasswordPolicy,
  PASSWORD_RULE_TEXT,
} from './authApi.js';
import './AuthForm.css';

// T042: đổi mật khẩu. Bắt buộc ở lần đăng nhập đầu (mật khẩu tạm), và ai cũng tự vào đổi được.
const FIELDS = [
  { name: 'currentPassword', label: 'Mật khẩu hiện tại', autoComplete: 'current-password' },
  { name: 'newPassword', label: 'Mật khẩu mới', autoComplete: 'new-password', hint: PASSWORD_RULE_TEXT },
  { name: 'confirmPassword', label: 'Nhập lại mật khẩu mới', autoComplete: 'new-password' },
];

const EMPTY = { currentPassword: '', newPassword: '', confirmPassword: '' };

export default function ChangePasswordPage() {
  const { user, updateSession } = useAuth();
  const navigate = useNavigate();

  const [values, setValues] = useState(EMPTY);
  const [fieldErrors, setFieldErrors] = useState({});
  const [formError, setFormError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const forced = user.mustChangePassword;

  function validate() {
    const errors = {};
    if (!values.currentPassword) errors.currentPassword = 'Vui lòng nhập mật khẩu hiện tại.';
    if (!values.newPassword) errors.newPassword = 'Vui lòng nhập mật khẩu mới.';
    else if (!meetsPasswordPolicy(values.newPassword)) {
      errors.newPassword = `Mật khẩu mới chưa đạt yêu cầu. ${PASSWORD_RULE_TEXT}`;
    } else if (values.newPassword === values.currentPassword) {
      errors.newPassword = 'Mật khẩu mới phải khác mật khẩu hiện tại.';
    }
    if (values.confirmPassword !== values.newPassword) {
      errors.confirmPassword = 'Mật khẩu nhập lại không khớp.';
    }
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
      const tokenResponse = await changePasswordRequest(values.currentPassword, values.newPassword);
      updateSession(tokenResponse);
      navigate('/', { replace: true, state: { notice: 'Đã đổi mật khẩu. Các thiết bị khác đã bị đăng xuất.' } });
    } catch (error) {
      const { field, message } = changePasswordError(error);
      if (field) setFieldErrors({ [field]: message });
      else setFormError(message);
      setValues(EMPTY);
      setSubmitting(false);
    }
  }

  return (
    <LoginLayout>
      <h1 className="auth-form__title">Đổi mật khẩu</h1>
      <p className="auth-form__intro">
        {forced
          ? 'Bạn đang dùng mật khẩu tạm. Hãy đặt mật khẩu của riêng bạn để tiếp tục.'
          : 'Sau khi đổi, các thiết bị khác đang đăng nhập tài khoản này sẽ bị đăng xuất.'}
      </p>

      <form className="auth-form" onSubmit={handleSubmit} noValidate>
        {formError && (
          <div className="auth-form__alert" role="alert">
            {formError}
          </div>
        )}

        {FIELDS.map(({ name, label, autoComplete, hint }) => {
          const id = `change-${name}`;
          const describedBy = [hint && `${id}-hint`, fieldErrors[name] && `${id}-error`].filter(Boolean).join(' ');
          return (
            <div className="auth-form__field" key={name}>
              <label htmlFor={id}>{label}</label>
              <input
                id={id}
                type="password"
                name={name}
                autoComplete={autoComplete}
                value={values[name]}
                onChange={(e) => setValues((v) => ({ ...v, [name]: e.target.value }))}
                aria-invalid={Boolean(fieldErrors[name])}
                aria-describedby={describedBy || undefined}
                disabled={submitting}
              />
              {hint && (
                <p id={`${id}-hint`} className="auth-form__hint">
                  {hint}
                </p>
              )}
              {fieldErrors[name] && (
                <p id={`${id}-error`} className="auth-form__field-error">
                  {fieldErrors[name]}
                </p>
              )}
            </div>
          );
        })}

        <button type="submit" className="auth-form__submit" disabled={submitting}>
          {submitting ? 'Đang lưu…' : 'Đổi mật khẩu'}
        </button>
      </form>

      {!forced && (
        <p className="auth-form__help">
          <Link to="/">Quay lại trang chính</Link>
        </p>
      )}
    </LoginLayout>
  );
}
