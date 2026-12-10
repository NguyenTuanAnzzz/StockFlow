import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import AppLayout from '../../shared/components/AppLayout.jsx';
import { EVENT_LABELS, ROLE_LABELS } from '../../shared/roles.js';
import { describeUserError, listSecurityEvents, listUsers } from './usersApi.js';
import './Users.css';

// T058: nhật ký bảo mật cho Admin (FR-029). Chỉ đọc. Bộ lọc nằm trên URL để giữ khi tải lại hoặc mở từ trang
// chi tiết người dùng (?userId=).
const PAGE_SIZE = 50;
const timeFormat = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'short', timeStyle: 'medium' });

/** "2026-12-10" theo giờ máy → Date lúc 00:00; dayOffset=1 cho mốc cuối (lấy hết ngày đó). */
function localDay(value, dayOffset = 0) {
  if (!value) return null;
  const [y, m, d] = value.split('-').map(Number);
  return new Date(y, m - 1, d + dayOffset);
}

function UserCell({ user, fallbackEmail }) {
  if (!user) return fallbackEmail ? <span>{fallbackEmail}</span> : <span className="users__muted">Không có</span>;
  return (
    <Link className="users__name" to={`/admin/users/${user.id}`}>
      {user.email ?? `#${user.id}`}
    </Link>
  );
}

export default function SecurityLogPage() {
  const [params, setParams] = useSearchParams();
  const userId = params.get('userId') ?? '';
  const type = params.get('type') ?? '';
  const fromDay = params.get('from') ?? '';
  const toDay = params.get('to') ?? '';
  const page = Math.max(Number.parseInt(params.get('page') ?? '0', 10) || 0, 0);

  const [users, setUsers] = useState([]);
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);

  const rangeInvalid = Boolean(fromDay && toDay && toDay < fromDay);

  // Danh sách người dùng cho ô lọc (tính năng 1 ít người dùng; tối đa 100 người mới nhất).
  useEffect(() => {
    const controller = new AbortController();
    listUsers({ size: 100 }, controller.signal)
      .then((data) => setUsers(data.content))
      .catch(() => {});
    return () => controller.abort();
  }, []);

  useEffect(() => {
    if (rangeInvalid) {
      setLoading(false);
      return undefined;
    }
    const controller = new AbortController();
    setLoading(true);
    setError('');
    listSecurityEvents(
      { userId, type, from: localDay(fromDay), to: localDay(toDay, 1), page, size: PAGE_SIZE },
      controller.signal,
    )
      .then(setResult)
      .catch((err) => {
        if (err.name !== 'AbortError') setError(describeUserError(err).message);
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [userId, type, fromDay, toDay, page, rangeInvalid]);

  function updateParams(changes) {
    const next = new URLSearchParams(params);
    for (const [key, value] of Object.entries(changes)) {
      if (value === '' || value === null || value === 0) next.delete(key);
      else next.set(key, String(value));
    }
    setParams(next);
  }

  const filtered = Boolean(userId || type || fromDay || toDay);
  const events = result?.content ?? [];

  return (
    <AppLayout>
      <div className="users__head">
        <div>
          <h1 className="users__title">Nhật ký bảo mật</h1>
          <p className="users__lead">
            Mọi lần đăng nhập, đổi mật khẩu và thao tác quản trị, mới nhất ở trên. Nhật ký không sửa hay xóa được.
          </p>
        </div>
      </div>

      <div className="users__filters">
        <div className="field field--grow">
          <label htmlFor="log-user">Người dùng</label>
          <select id="log-user" value={userId} onChange={(e) => updateParams({ userId: e.target.value, page: 0 })}>
            <option value="">Tất cả</option>
            {users.map((u) => (
              <option key={u.id} value={u.id}>
                {u.email} ({ROLE_LABELS[u.role] ?? u.role})
              </option>
            ))}
          </select>
        </div>
        <div className="field">
          <label htmlFor="log-type">Loại sự kiện</label>
          <select id="log-type" value={type} onChange={(e) => updateParams({ type: e.target.value, page: 0 })}>
            <option value="">Tất cả</option>
            {Object.entries(EVENT_LABELS).map(([value, label]) => (
              <option key={value} value={value}>
                {label}
              </option>
            ))}
          </select>
        </div>
        <div className="field">
          <label htmlFor="log-from">Từ ngày</label>
          <input
            id="log-from"
            type="date"
            value={fromDay}
            onChange={(e) => updateParams({ from: e.target.value, page: 0 })}
          />
        </div>
        <div className="field">
          <label htmlFor="log-to">Đến hết ngày</label>
          <input
            id="log-to"
            type="date"
            value={toDay}
            min={fromDay || undefined}
            onChange={(e) => updateParams({ to: e.target.value, page: 0 })}
            aria-invalid={rangeInvalid ? 'true' : undefined}
            aria-describedby={rangeInvalid ? 'log-to-error' : undefined}
          />
          {rangeInvalid && (
            <p id="log-to-error" className="field__error">
              Ngày kết thúc phải từ ngày bắt đầu trở đi.
            </p>
          )}
        </div>
        {filtered && (
          <button type="button" className="btn btn--secondary" onClick={() => setParams(new URLSearchParams())}>
            Bỏ lọc
          </button>
        )}
      </div>

      {error && (
        <p className="users__alert" role="alert">
          {error}
        </p>
      )}

      {loading && !result && <p className="users__message">Đang tải nhật ký…</p>}

      {result && !rangeInvalid && events.length === 0 && (
        <p className="users__message">
          {filtered
            ? 'Không có sự kiện nào khớp bộ lọc. Thử mở rộng khoảng ngày hoặc bỏ bớt điều kiện.'
            : 'Chưa có sự kiện nào được ghi.'}
        </p>
      )}

      {events.length > 0 && !rangeInvalid && (
        <>
          <div className="users__table-wrap" aria-busy={loading}>
            <table className="users__table users__table--log">
              <caption className="sr-only">Nhật ký bảo mật, mới nhất trước</caption>
              <thead>
                <tr>
                  <th scope="col">Thời điểm</th>
                  <th scope="col">Sự kiện</th>
                  <th scope="col">Người thực hiện</th>
                  <th scope="col">Tài khoản liên quan</th>
                  <th scope="col">Địa chỉ IP</th>
                </tr>
              </thead>
              <tbody>
                {events.map((e) => (
                  <tr key={e.id}>
                    <td className="users__nowrap">{timeFormat.format(new Date(e.occurredAt))}</td>
                    <td>
                      {EVENT_LABELS[e.type] ?? e.type}
                      {e.detail && <span className="users__note">{e.detail}</span>}
                    </td>
                    <td>
                      <UserCell user={e.actor} />
                    </td>
                    <td>
                      <UserCell user={e.targetUser} fallbackEmail={e.targetEmail} />
                    </td>
                    <td className="users__nowrap">{e.ipAddress ?? ''}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {result.totalPages > 1 && (
            <nav className="users__pager" aria-label="Phân trang">
              <button
                type="button"
                className="btn btn--secondary"
                disabled={page === 0 || loading}
                onClick={() => updateParams({ page: page - 1 })}
              >
                Trang trước
              </button>
              <p>
                Trang {result.page + 1} / {result.totalPages} · {result.totalElements} sự kiện
              </p>
              <button
                type="button"
                className="btn btn--secondary"
                disabled={page + 1 >= result.totalPages || loading}
                onClick={() => updateParams({ page: page + 1 })}
              >
                Trang sau
              </button>
            </nav>
          )}
        </>
      )}
    </AppLayout>
  );
}
