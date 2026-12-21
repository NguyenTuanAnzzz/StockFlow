import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import AppLayout from '../../shared/components/AppLayout.jsx';
import {
  WAREHOUSE_STATUS_LABELS,
  createWarehouse,
  describeWarehouseError,
  listWarehouses,
} from './warehousesApi.js';

// T019: danh sách kho cho Admin. Bộ lọc nằm trên URL để tải lại hoặc quay lại vẫn giữ.
const PAGE_SIZE = 20;
const CODE_PATTERN = /^[A-Z0-9-]{2,20}$/;

export default function WarehouseListPage() {
  const [params, setParams] = useSearchParams();
  const q = params.get('q') ?? '';
  const status = params.get('status') ?? '';
  const page = Math.max(Number.parseInt(params.get('page') ?? '0', 10) || 0, 0);

  const [search, setSearch] = useState(q);
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [creating, setCreating] = useState(false);

  useEffect(() => {
    setSearch(q);
  }, [q]);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError('');
    listWarehouses({ q, status, page, size: PAGE_SIZE }, controller.signal)
      .then(setResult)
      .catch((err) => {
        if (err.name !== 'AbortError') setError(describeWarehouseError(err).message);
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [q, status, page]);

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

  const filtered = Boolean(q || status);
  const warehouses = result?.content ?? [];

  return (
    <AppLayout>
      <div className="page-head">
        <div>
          <h1 className="page-head__title">Kho</h1>
          <p className="page-head__lead">
            Tạo kho cho từng chi nhánh, sửa thông tin và cho kho ngừng hoạt động khi đóng cửa. Kho không bị xóa để lịch
            sử nhập xuất vẫn còn.
          </p>
        </div>
        {!creating && (
          <button type="button" className="btn btn--primary" onClick={() => setCreating(true)}>
            Thêm kho
          </button>
        )}
      </div>

      {creating && <CreateWarehouseForm onCancel={() => setCreating(false)} />}

      <form className="filters" role="search" onSubmit={handleSearch}>
        <div className="field field--grow">
          <label htmlFor="warehouse-search">Tìm theo mã hoặc tên kho</label>
          <input
            id="warehouse-search"
            type="search"
            value={search}
            onChange={(event) => setSearch(event.target.value)}
            placeholder="Ví dụ: HN01 hoặc Hà Nội"
          />
        </div>
        <div className="field">
          <label htmlFor="warehouse-status">Trạng thái</label>
          <select
            id="warehouse-status"
            value={status}
            onChange={(event) => updateParams({ status: event.target.value, page: 0 })}
          >
            <option value="">Tất cả</option>
            {Object.entries(WAREHOUSE_STATUS_LABELS).map(([value, label]) => (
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
        <p className="alert" role="alert">
          {error}
        </p>
      )}

      {loading && !result && <p className="message">Đang tải danh sách kho…</p>}

      {result && warehouses.length === 0 && (
        <p className="message">
          {filtered
            ? 'Không có kho nào khớp bộ lọc. Thử bỏ bớt điều kiện tìm.'
            : 'Chưa có kho nào. Bấm "Thêm kho" để tạo kho đầu tiên, sau đó phân người vào kho.'}
        </p>
      )}

      {warehouses.length > 0 && (
        <>
          <div className="table-wrap" aria-busy={loading}>
            <table className="data-table">
              <caption className="sr-only">Danh sách kho, sắp theo mã</caption>
              <thead>
                <tr>
                  <th scope="col">Kho</th>
                  <th scope="col">Địa chỉ</th>
                  <th scope="col">Người được phân</th>
                  <th scope="col">Trạng thái</th>
                </tr>
              </thead>
              <tbody>
                {warehouses.map((w) => (
                  <tr key={w.id}>
                    <td>
                      <Link className="row-link" to={`/admin/warehouses/${w.id}`}>
                        {w.name}
                      </Link>
                      <span className="cell-sub code">{w.code}</span>
                    </td>
                    <td>{w.address}</td>
                    <td>{w.memberCount}</td>
                    <td>
                      <WarehouseStatus status={w.status} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {result.totalPages > 1 && (
            <nav className="pager" aria-label="Phân trang">
              <button
                type="button"
                className="btn btn--secondary"
                disabled={page === 0 || loading}
                onClick={() => updateParams({ page: page - 1 })}
              >
                Trang trước
              </button>
              <p>
                Trang {result.page + 1} / {result.totalPages} · {result.totalElements} kho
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

export function WarehouseStatus({ status }) {
  return (
    <span className={`status${status === 'INACTIVE' ? ' status--inactive' : ''}`}>
      {WAREHOUSE_STATUS_LABELS[status] ?? status}
    </span>
  );
}

// Form tạo kho. Kiểm nhanh ở trình duyệt để báo lỗi ngay dưới ô (FR-029); server vẫn kiểm lại.
function CreateWarehouseForm({ onCancel }) {
  const navigate = useNavigate();
  const codeRef = useRef(null);
  const [values, setValues] = useState({ code: '', name: '', address: '' });
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    codeRef.current?.focus();
  }, []);

  function change(field, value) {
    setValues((prev) => ({ ...prev, [field]: value }));
    if (fieldErrors[field]) setFieldErrors((prev) => ({ ...prev, [field]: undefined }));
  }

  function validate() {
    const errors = {};
    const code = values.code.trim().toUpperCase();
    if (!code) errors.code = 'Vui lòng nhập mã kho.';
    else if (!CODE_PATTERN.test(code))
      errors.code = 'Mã kho gồm 2 đến 20 ký tự: chữ cái không dấu, chữ số hoặc dấu gạch ngang.';
    if (!values.name.trim()) errors.name = 'Vui lòng nhập tên kho.';
    else if (values.name.trim().length > 100) errors.name = 'Tên kho tối đa 100 ký tự.';
    if (!values.address.trim()) errors.address = 'Vui lòng nhập địa chỉ.';
    else if (values.address.trim().length > 255) errors.address = 'Địa chỉ tối đa 255 ký tự.';
    return errors;
  }

  async function handleSubmit(event) {
    event.preventDefault();
    if (saving) return;
    const errors = validate();
    setFieldErrors(errors);
    if (Object.keys(errors).length) return;

    setSaving(true);
    setError('');
    try {
      const created = await createWarehouse({
        code: values.code.trim().toUpperCase(),
        name: values.name.trim(),
        address: values.address.trim(),
      });
      navigate(`/admin/warehouses/${created.id}`, {
        state: { notice: `Đã tạo kho ${created.code}. Tiếp theo, phân Quản lý kho và Nhân viên kho vào kho này.` },
      });
    } catch (err) {
      const described = describeWarehouseError(err);
      setFieldErrors(described.fieldErrors);
      setError(described.message);
      setSaving(false);
    }
  }

  return (
    <section className="panel panel--spaced" aria-labelledby="create-warehouse-title">
      <h2 id="create-warehouse-title" className="panel__title">
        Thêm kho
      </h2>
      <p className="panel__text">Mã kho không đổi được sau khi tạo, hãy chọn mã ngắn và dễ nhận ra.</p>
      {error && (
        <p className="alert" role="alert">
          {error}
        </p>
      )}
      <form className="form" noValidate onSubmit={handleSubmit}>
        <TextField
          id="new-code"
          label="Mã kho"
          inputRef={codeRef}
          value={values.code}
          onChange={(v) => change('code', v.toUpperCase())}
          error={fieldErrors.code}
          hint="Ví dụ: HN01. Chữ thường được tự đổi thành chữ hoa."
          autoComplete="off"
          className="code"
        />
        <TextField
          id="new-name"
          label="Tên kho"
          value={values.name}
          onChange={(v) => change('name', v)}
          error={fieldErrors.name}
        />
        <TextField
          id="new-address"
          label="Địa chỉ"
          value={values.address}
          onChange={(v) => change('address', v)}
          error={fieldErrors.address}
        />
        <div className="form__actions">
          <button type="submit" className="btn btn--primary" disabled={saving}>
            {saving ? 'Đang tạo…' : 'Tạo kho'}
          </button>
          <button type="button" className="btn btn--secondary" onClick={onCancel} disabled={saving}>
            Hủy
          </button>
        </div>
      </form>
    </section>
  );
}

export function TextField({ id, label, value, onChange, error, hint, inputRef, className, ...rest }) {
  const describedBy = [hint ? `${id}-hint` : null, error ? `${id}-error` : null].filter(Boolean).join(' ');
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <input
        id={id}
        ref={inputRef}
        type="text"
        className={className}
        value={value}
        onChange={(event) => onChange(event.target.value)}
        aria-invalid={error ? 'true' : undefined}
        aria-describedby={describedBy || undefined}
        {...rest}
      />
      {hint && (
        <p id={`${id}-hint`} className="field__hint">
          {hint}
        </p>
      )}
      {error && (
        <p id={`${id}-error`} className="field__error" role="alert">
          {error}
        </p>
      )}
    </div>
  );
}
