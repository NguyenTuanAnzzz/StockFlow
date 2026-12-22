import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import AppLayout from '../../shared/components/AppLayout.jsx';
import { ASSIGNABLE_ROLES, ROLE_LABELS, STATUS_LABELS } from '../../shared/roles.js';
import { meetsPasswordPolicy, PASSWORD_RULE_TEXT } from '../auth/authApi.js';
import {
  changeRole,
  describeUserError,
  getUser,
  getUserWarehouses,
  lockUser,
  resetPassword,
  unlockUser,
} from './usersApi.js';

// T052: xem một tài khoản, đổi vai trò, đặt lại mật khẩu tạm. Tài khoản Admin không có thao tác nào (FR-020).
const dateTimeFormat = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium', timeStyle: 'short' });

export default function UserDetailPage() {
  const { id } = useParams();
  const location = useLocation();
  const navigate = useNavigate();

  const [user, setUser] = useState(null);
  const [loadError, setLoadError] = useState('');
  const [notice, setNotice] = useState(location.state?.notice ?? '');

  useEffect(() => {
    if (location.state?.notice) navigate(location.pathname, { replace: true, state: null });
  }, [location, navigate]);

  useEffect(() => {
    const controller = new AbortController();
    setLoadError('');
    getUser(id, controller.signal)
      .then(setUser)
      .catch((err) => {
        if (err.name !== 'AbortError') setLoadError(describeUserError(err).message);
      });
    return () => controller.abort();
  }, [id]);

  function handleUpdated(updated, message) {
    setUser(updated);
    setNotice(message);
  }

  return (
    <AppLayout narrow>
      <Link className="back-link" to="/admin/users">
        Quay lại danh sách
      </Link>

      {loadError && (
        <p className="alert" role="alert">
          {loadError}
        </p>
      )}
      {!user && !loadError && <p className="message">Đang tải thông tin tài khoản…</p>}

      {user && (
        <>
          <div className="page-head">
            <div>
              <h1 className="page-head__title">{user.fullName}</h1>
              <p className="page-head__lead">{user.email}</p>
            </div>
            <Link className="btn btn--secondary" to={`/admin/security-events?userId=${user.id}`}>
              Xem nhật ký bảo mật
            </Link>
          </div>

          {notice && (
            <p className="success" role="status">
              {notice}
            </p>
          )}

          <section className="panel" aria-labelledby="facts-title">
            <h2 id="facts-title" className="panel__title">
              Thông tin
            </h2>
            <dl className="facts">
              <dt>Vai trò</dt>
              <dd>{ROLE_LABELS[user.role] ?? user.role}</dd>
              <dt>Trạng thái</dt>
              <dd>
                <span className={`status${user.status === 'LOCKED' ? ' status--locked' : ''}`}>
                  {STATUS_LABELS[user.status] ?? user.status}
                </span>
              </dd>
              <dt>Mật khẩu</dt>
              <dd>{user.mustChangePassword ? 'Đang dùng mật khẩu tạm, chưa đổi' : 'Người dùng đã tự đặt'}</dd>
              <dt>Ngày tạo</dt>
              <dd>{user.createdAt ? dateTimeFormat.format(new Date(user.createdAt)) : ''}</dd>
            </dl>
          </section>

          {user.role === 'ADMIN' ? (
            <section className="panel">
              <p className="panel__text panel__text--flush">
                Đây là tài khoản Admin duy nhất của hệ thống. Không thể đổi vai trò, khóa hay đặt lại mật khẩu qua giao
                diện.
              </p>
            </section>
          ) : (
            <>
              <WarehousesPanel userId={user.id} />
              <RoleForm user={user} onUpdated={handleUpdated} />
              <ResetPasswordForm user={user} onUpdated={handleUpdated} />
              <LockPanel user={user} onUpdated={handleUpdated} />
            </>
          )}
        </>
      )}
    </AppLayout>
  );
}

function RoleForm({ user, onUpdated }) {
  const [role, setRole] = useState(user.role);
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    setRole(user.role);
  }, [user.role]);

  async function handleSubmit(event) {
    event.preventDefault();
    if (saving || role === user.role) return;
    setSaving(true);
    setError('');
    try {
      const updated = await changeRole(user.id, role);
      onUpdated(
        updated,
        `Đã đổi vai trò thành ${ROLE_LABELS[updated.role]}. Quyền mới có hiệu lực trong tối đa 15 phút.`,
      );
    } catch (err) {
      const { fieldErrors, message } = describeUserError(err);
      setError(fieldErrors.role ?? message);
    } finally {
      setSaving(false);
    }
  }

  return (
    <section className="panel" aria-labelledby="role-title">
      <h2 id="role-title" className="panel__title">
        Đổi vai trò
      </h2>
      <p className="panel__text">Người dùng nhận quyền mới ở lần làm mới phiên kế tiếp, tối đa 15 phút.</p>
      <form className="form" onSubmit={handleSubmit}>
        <div className="field">
          <label htmlFor="detail-role">Vai trò</label>
          <select
            id="detail-role"
            value={role}
            onChange={(event) => setRole(event.target.value)}
            aria-invalid={error ? 'true' : undefined}
            aria-describedby={error ? 'detail-role-error' : undefined}
          >
            {ASSIGNABLE_ROLES.map((r) => (
              <option key={r} value={r}>
                {ROLE_LABELS[r]}
              </option>
            ))}
          </select>
          {error && (
            <p id="detail-role-error" className="field__error" role="alert">
              {error}
            </p>
          )}
        </div>
        <div className="form__actions">
          <button type="submit" className="btn btn--primary" disabled={saving || role === user.role}>
            {saving ? 'Đang lưu…' : 'Lưu vai trò'}
          </button>
        </div>
      </form>
    </section>
  );
}

function ResetPasswordForm({ user, onUpdated }) {
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  async function handleSubmit(event) {
    event.preventDefault();
    if (saving) return;
    if (!password) {
      setError('Vui lòng nhập mật khẩu tạm mới.');
      return;
    }
    if (!meetsPasswordPolicy(password)) {
      setError(`Mật khẩu tạm chưa đạt yêu cầu. ${PASSWORD_RULE_TEXT}`);
      return;
    }
    const confirmed = window.confirm(
      `Đặt lại mật khẩu cho ${user.email}? Người này sẽ bị đăng xuất khỏi mọi thiết bị.`,
    );
    if (!confirmed) return;

    const value = password;
    setPassword(''); // FR-034: không giữ mật khẩu tạm sau khi gửi
    setSaving(true);
    setError('');
    try {
      const updated = await resetPassword(user.id, value);
      onUpdated(
        updated,
        'Đã đặt lại mật khẩu tạm. Mọi phiên của người dùng đã bị đăng xuất; mật khẩu tạm hết hạn sau 7 ngày.',
      );
    } catch (err) {
      const { fieldErrors, message } = describeUserError(err);
      setError(fieldErrors.temporaryPassword ?? message);
    } finally {
      setSaving(false);
    }
  }

  return (
    <section className="panel" aria-labelledby="reset-title">
      <h2 id="reset-title" className="panel__title">
        Đặt lại mật khẩu
      </h2>
      <p className="panel__text">
        Dùng khi người dùng quên mật khẩu. Họ bị đăng xuất khỏi mọi thiết bị và phải đổi mật khẩu ở lần đăng nhập kế
        tiếp.
      </p>
      <form className="form" noValidate onSubmit={handleSubmit}>
        <div className="field">
          <label htmlFor="detail-temp">Mật khẩu tạm mới</label>
          <input
            id="detail-temp"
            type="password"
            autoComplete="new-password"
            value={password}
            onChange={(event) => setPassword(event.target.value)}
            aria-invalid={error ? 'true' : undefined}
            aria-describedby={error ? 'detail-temp-hint detail-temp-error' : 'detail-temp-hint'}
          />
          <p id="detail-temp-hint" className="field__hint">
            {PASSWORD_RULE_TEXT}
          </p>
          {error && (
            <p id="detail-temp-error" className="field__error" role="alert">
              {error}
            </p>
          )}
        </div>
        <div className="form__actions">
          <button type="submit" className="btn btn--secondary" disabled={saving}>
            {saving ? 'Đang đặt lại…' : 'Đặt lại mật khẩu'}
          </button>
        </div>
      </form>
    </section>
  );
}

// T064: khóa khi nhân viên nghỉ việc, mở khóa khi quay lại (FR-018). Có xác nhận vì khóa cắt mọi phiên đang mở.
function LockPanel({ user, onUpdated }) {
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  const locked = user.status === 'LOCKED';

  async function handleClick() {
    if (saving) return;
    const question = locked
      ? `Mở khóa ${user.email}? Người này đăng nhập lại được bằng mật khẩu hiện có.`
      : `Khóa ${user.email}? Người này không đăng nhập được nữa và bị đưa ra khỏi mọi thiết bị trong tối đa 15 phút.`;
    if (!window.confirm(question)) return;

    setSaving(true);
    setError('');
    try {
      const updated = locked ? await unlockUser(user.id) : await lockUser(user.id);
      onUpdated(
        updated,
        locked
          ? 'Đã mở khóa tài khoản. Người dùng cần đăng nhập lại.'
          : 'Đã khóa tài khoản. Mọi phiên của người dùng sẽ hết hiệu lực trong tối đa 15 phút.',
      );
    } catch (err) {
      setError(describeUserError(err).message);
    } finally {
      setSaving(false);
    }
  }

  return (
    <section className="panel" aria-labelledby="lock-title">
      <h2 id="lock-title" className="panel__title">
        {locked ? 'Mở khóa tài khoản' : 'Khóa tài khoản'}
      </h2>
      <p className="panel__text">
        {locked
          ? 'Tài khoản đang bị khóa và không đăng nhập được. Lịch sử thao tác của người này vẫn được giữ nguyên.'
          : 'Dùng khi nhân viên nghỉ việc. Tài khoản không bị xóa để lịch sử vẫn hiện đúng người thực hiện.'}
      </p>
      {error && (
        <p className="alert" role="alert">
          {error}
        </p>
      )}
      <button
        type="button"
        className={locked ? 'btn btn--secondary' : 'btn btn--danger'}
        onClick={handleClick}
        disabled={saving}
      >
        {saving ? 'Đang lưu…' : locked ? 'Mở khóa tài khoản' : 'Khóa tài khoản'}
      </button>
    </section>
  );
}

// Tên trạng thái kho, giữ ở đây vì feature users không import từ feature warehouses (constitution)
const WAREHOUSE_STATUS = { ACTIVE: 'Đang hoạt động', INACTIVE: 'Ngừng hoạt động' };

// T031: người này được phân vào những kho nào (FR-012). Phân, gỡ làm ở trang chi tiết kho.
function WarehousesPanel({ userId }) {
  const [warehouses, setWarehouses] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    const controller = new AbortController();
    setError('');
    getUserWarehouses(userId, controller.signal)
      .then(setWarehouses)
      .catch((err) => {
        if (err.name !== 'AbortError') setError(describeUserError(err).message);
      });
    return () => controller.abort();
  }, [userId]);

  return (
    <section className="panel" aria-labelledby="warehouses-title">
      <h2 id="warehouses-title" className="panel__title">
        Kho được phân
      </h2>
      {error && (
        <p className="alert" role="alert">
          {error}
        </p>
      )}
      {!warehouses && !error && <p className="message">Đang tải các kho được phân…</p>}
      {warehouses && warehouses.length === 0 && (
        <p className="panel__text panel__text--flush">
          Chưa được phân vào kho nào, nên người này chưa thấy kho nào. Mở <Link to="/admin/warehouses">trang Kho</Link>{' '}
          và chọn kho để phân.
        </p>
      )}
      {warehouses && warehouses.length > 0 && (
        <ul className="link-list">
          {warehouses.map((w) => (
            <li key={w.id}>
              <Link className="row-link" to={`/admin/warehouses/${w.id}`}>
                {w.name}
              </Link>{' '}
              <span className="cell-sub code">{w.code}</span>
              {w.status === 'INACTIVE' && (
                <span className="status status--inactive">{WAREHOUSE_STATUS[w.status]}</span>
              )}
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
