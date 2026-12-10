import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import AppLayout from '../../shared/components/AppLayout.jsx';
import { ASSIGNABLE_ROLES, ROLE_LABELS } from '../../shared/roles.js';
import { meetsPasswordPolicy, PASSWORD_RULE_TEXT } from '../auth/authApi.js';
import { createUser, describeUserError } from './usersApi.js';
import './Users.css';

// T051: Admin tạo Quản lý kho / Nhân viên kho. Mật khẩu tạm bị xóa khỏi state ngay khi gửi (FR-034).
const EMPTY = { email: '', fullName: '', role: '', temporaryPassword: '' };
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export default function CreateUserPage() {
  const navigate = useNavigate();
  const [values, setValues] = useState(EMPTY);
  const [fieldErrors, setFieldErrors] = useState({});
  const [formError, setFormError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  function change(name) {
    return (event) => setValues((prev) => ({ ...prev, [name]: event.target.value }));
  }

  function validate() {
    const errors = {};
    if (!values.email.trim()) errors.email = 'Vui lòng nhập email.';
    else if (!EMAIL_PATTERN.test(values.email.trim())) errors.email = 'Email không hợp lệ.';
    if (!values.fullName.trim()) errors.fullName = 'Vui lòng nhập họ tên.';
    else if (values.fullName.trim().length > 100) errors.fullName = 'Họ tên tối đa 100 ký tự.';
    if (!values.role) errors.role = 'Vui lòng chọn vai trò.';
    if (!values.temporaryPassword) errors.temporaryPassword = 'Vui lòng nhập mật khẩu tạm.';
    else if (!meetsPasswordPolicy(values.temporaryPassword)) {
      errors.temporaryPassword = `Mật khẩu tạm chưa đạt yêu cầu. ${PASSWORD_RULE_TEXT}`;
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

    const payload = { ...values, email: values.email.trim(), fullName: values.fullName.trim() };
    // Không giữ mật khẩu tạm trong state sau khi gửi, kể cả khi lỗi: Admin nhập lại nếu cần.
    setValues((prev) => ({ ...prev, temporaryPassword: '' }));
    setSubmitting(true);
    try {
      const user = await createUser(payload);
      navigate(`/admin/users/${user.id}`, {
        state: { notice: `Đã tạo tài khoản ${user.email}. Hãy đưa mật khẩu tạm cho người dùng; mật khẩu hết hạn sau 7 ngày.` },
      });
    } catch (err) {
      const { fieldErrors: serverErrors, message } = describeUserError(err);
      setFieldErrors(serverErrors);
      setFormError(message);
      setSubmitting(false);
    }
  }

  function fieldProps(name) {
    return {
      id: `create-${name}`,
      name,
      value: values[name],
      onChange: change(name),
      'aria-invalid': fieldErrors[name] ? 'true' : undefined,
      'aria-describedby': fieldErrors[name] ? `create-${name}-error` : undefined,
    };
  }

  function errorText(name) {
    return (
      fieldErrors[name] && (
        <p id={`create-${name}-error`} className="field__error">
          {fieldErrors[name]}
        </p>
      )
    );
  }

  return (
    <AppLayout>
      <Link className="users__back" to="/admin/users">
        Quay lại danh sách
      </Link>
      <div className="users__head">
        <div>
          <h1 className="users__title">Tạo tài khoản</h1>
          <p className="users__lead">
            Người dùng sẽ phải đổi mật khẩu tạm ở lần đăng nhập đầu. Mật khẩu tạm không hiện lại sau khi tạo.
          </p>
        </div>
      </div>

      <section className="panel">
        {formError && (
          <p className="users__alert" role="alert">
            {formError}
          </p>
        )}
        <form className="form" noValidate onSubmit={handleSubmit}>
          <div className="field">
            <label htmlFor="create-email">Email</label>
            <input {...fieldProps('email')} type="email" autoComplete="off" placeholder="email@example.com" />
            {errorText('email')}
          </div>
          <div className="field">
            <label htmlFor="create-fullName">Họ tên</label>
            <input {...fieldProps('fullName')} type="text" autoComplete="off" maxLength={100} />
            {errorText('fullName')}
          </div>
          <div className="field">
            <label htmlFor="create-role">Vai trò</label>
            <select {...fieldProps('role')}>
              <option value="">Chọn vai trò</option>
              {ASSIGNABLE_ROLES.map((r) => (
                <option key={r} value={r}>
                  {ROLE_LABELS[r]}
                </option>
              ))}
            </select>
            {errorText('role')}
          </div>
          <div className="field">
            <label htmlFor="create-temporaryPassword">Mật khẩu tạm</label>
            <input {...fieldProps('temporaryPassword')} type="password" autoComplete="new-password" />
            <p className="field__hint">{PASSWORD_RULE_TEXT}</p>
            {errorText('temporaryPassword')}
          </div>
          <div className="form__actions">
            <button type="submit" className="btn btn--primary" disabled={submitting}>
              {submitting ? 'Đang tạo…' : 'Tạo tài khoản'}
            </button>
            <Link className="btn btn--secondary" to="/admin/users">
              Hủy
            </Link>
          </div>
        </form>
      </section>
    </AppLayout>
  );
}
