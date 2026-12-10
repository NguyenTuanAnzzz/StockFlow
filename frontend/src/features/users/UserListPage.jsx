import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import AppLayout from '../../shared/components/AppLayout.jsx';
import { ROLE_LABELS, STATUS_LABELS } from '../../shared/roles.js';
import { describeUserError, listUsers } from './usersApi.js';
import './Users.css';

// T050: danh sách tài khoản cho Admin. Bộ lọc nằm trên URL để tải lại hoặc quay lại vẫn giữ.
const PAGE_SIZE = 20;
const dateFormat = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium' });

export default function UserListPage() {
  const [params, setParams] = useSearchParams();
  const q = params.get('q') ?? '';
  const role = params.get('role') ?? '';
  const status = params.get('status') ?? '';
  const page = Math.max(Number.parseInt(params.get('page') ?? '0', 10) || 0, 0);

  const [search, setSearch] = useState(q);
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    setSearch(q);
  }, [q]);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError('');
    listUsers({ q, role, status, page, size: PAGE_SIZE }, controller.signal)
      .then((data) => setResult(data))
      .catch((err) => {
        if (err.name !== 'AbortError') setError(describeUserError(err).message);
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [q, role, status, page]);

  function updateParams(changes) {
    const next = new URLSearchParams(params);
    for (const [key, value] of Object.entries(changes)) {
      if (value === '' || value === null || value === 0) next.delete(key);
      else next.set(key, String(value));
    }
    setParams(next);
  }

  function handleSearch(event) {
    event.preventDefault();
    updateParams({ q: search.trim(), page: 0 });
  }

  const filtered = Boolean(q || role || status);
  const users = result?.content ?? [];

  return (
    <AppLayout>
      <div className="users__head">
        <div>
          <h1 className="users__title">Tài khoản</h1>
          <p className="users__lead">Tạo tài khoản cho Quản lý kho và Nhân viên kho, đổi vai trò, đặt lại mật khẩu.</p>
        </div>
        <Link className="btn btn--primary" to="/admin/users/new">
          Tạo tài khoản
        </Link>
      </div>

      <form className="users__filters" role="search" onSubmit={handleSearch}>
        <div className="field field--grow">
          <label htmlFor="user-search">Tìm theo tên hoặc email</label>
          <input
            id="user-search"
            type="search"
            value={search}
            onChange={(event) => setSearch(event.target.value)}
            placeholder="Nhập tên hoặc email"
          />
        </div>
        <div className="field">
          <label htmlFor="user-role">Vai trò</label>
          <select id="user-role" value={role} onChange={(event) => updateParams({ role: event.target.value, page: 0 })}>
            <option value="">Tất cả</option>
            {Object.entries(ROLE_LABELS).map(([value, label]) => (
              <option key={value} value={value}>
                {label}
              </option>
            ))}
          </select>
        </div>
        <div className="field">
          <label htmlFor="user-status">Trạng thái</label>
          <select
            id="user-status"
            value={status}
            onChange={(event) => updateParams({ status: event.target.value, page: 0 })}
          >
            <option value="">Tất cả</option>
            {Object.entries(STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>
                {label}
              </option>
            ))}
          </select>
        </div>
        <button type="submit" className="btn btn--secondary">
          Tìm
        </button>
      </form>

      {error && (
        <p className="users__alert" role="alert">
          {error}
        </p>
      )}

      {loading && !result && <p className="users__message">Đang tải danh sách tài khoản…</p>}

      {result && users.length === 0 && (
        <p className="users__message">
          {filtered
            ? 'Không có tài khoản nào khớp bộ lọc. Thử bỏ bớt điều kiện tìm.'
            : 'Chưa có tài khoản nào ngoài Admin. Bấm "Tạo tài khoản" để thêm người đầu tiên.'}
        </p>
      )}

      {users.length > 0 && (
        <>
          <div className="users__table-wrap" aria-busy={loading}>
            <table className="users__table">
              <caption className="sr-only">Danh sách tài khoản, mới tạo trước</caption>
              <thead>
                <tr>
                  <th scope="col">Người dùng</th>
                  <th scope="col">Vai trò</th>
                  <th scope="col">Trạng thái</th>
                  <th scope="col">Ngày tạo</th>
                </tr>
              </thead>
              <tbody>
                {users.map((u) => (
                  <tr key={u.id}>
                    <td>
                      <Link className="users__name" to={`/admin/users/${u.id}`}>
                        {u.fullName}
                      </Link>
                      <span className="users__email">{u.email}</span>
                    </td>
                    <td>{ROLE_LABELS[u.role] ?? u.role}</td>
                    <td>
                      <span className={`status${u.status === 'LOCKED' ? ' status--locked' : ''}`}>
                        {STATUS_LABELS[u.status] ?? u.status}
                      </span>
                      {u.mustChangePassword && <span className="users__note">Chưa đổi mật khẩu tạm</span>}
                    </td>
                    <td>{u.createdAt ? dateFormat.format(new Date(u.createdAt)) : ''}</td>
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
                Trang {result.page + 1} / {result.totalPages} · {result.totalElements} tài khoản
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
