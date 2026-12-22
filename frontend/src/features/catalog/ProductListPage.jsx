import { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import AppLayout from '../../shared/components/AppLayout.jsx';
import TextField from '../../shared/components/TextField.jsx';
import { useAuth } from '../auth/AuthContext.jsx';
import { CATALOG_STATUS_LABELS, createProduct, describeCatalogError, listProducts } from './catalogApi.js';

// T044: danh mục sản phẩm, mọi vai trò xem được; chỉ Quản lý kho thêm (FR-022). Bộ lọc nằm trên URL.
const PAGE_SIZE = 20;
const SEARCH_DELAY_MS = 300;
const dateFormat = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium' });

export default function ProductListPage() {
  const { user } = useAuth();
  const canEdit = user.role === 'MANAGER';
  const location = useLocation();
  const navigate = useNavigate();
  const [params, setParams] = useSearchParams();
  const q = params.get('q') ?? '';
  const status = params.get('status') ?? '';
  const page = Math.max(Number.parseInt(params.get('page') ?? '0', 10) || 0, 0);

  const [search, setSearch] = useState(q);
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [creating, setCreating] = useState(false);
  const [notice] = useState(location.state?.notice ?? '');

  useEffect(() => {
    if (location.state?.notice) navigate(location.pathname + location.search, { replace: true, state: null });
  }, [location, navigate]);

  // Bấm Quay lại đổi q trên URL: ô tìm theo kịp. Giữ dấu cách cuối mà người dùng đang gõ dở.
  useEffect(() => {
    setSearch((prev) => (prev.trim() === q ? prev : q));
  }, [q]);

  // Chờ 300 ms sau lần gõ cuối mới tìm (research R11). replace để mỗi lần gõ không thành một mục lịch sử.
  useEffect(() => {
    const next = search.trim();
    if (next === q) return undefined;
    const timer = setTimeout(() => setParams(withChanges(params, { q: next, page: 0 }), { replace: true }), SEARCH_DELAY_MS);
    return () => clearTimeout(timer);
  }, [search, q, params, setParams]);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError('');
    listProducts({ q, status, page, size: PAGE_SIZE }, controller.signal)
      .then(setResult)
      .catch((err) => {
        if (err.name !== 'AbortError') setError(describeCatalogError(err).message);
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [q, status, page]);

  // Enter tìm ngay, không chờ
  function handleSubmit(event) {
    event.preventDefault();
    if (search.trim() !== q) setParams(withChanges(params, { q: search.trim(), page: 0 }), { replace: true });
  }

  const products = result?.content ?? [];

  return (
    <AppLayout>
      <div className="page-head">
        <div>
          <h1 className="page-head__title">Sản phẩm</h1>
          <p className="page-head__lead">
            Danh mục dùng chung cho mọi kho. Mỗi sản phẩm có các SKU theo màu, cỡ hoặc quy cách; tồn kho tính theo SKU.
          </p>
        </div>
        {canEdit && !creating && (
          <button type="button" className="btn btn--primary" onClick={() => setCreating(true)}>
            Thêm sản phẩm
          </button>
        )}
      </div>

      {notice && (
        <p className="success" role="status">
          {notice}
        </p>
      )}

      {creating && <CreateProductForm onCancel={() => setCreating(false)} />}

      <form className="filters" role="search" onSubmit={handleSubmit}>
        <div className="field field--grow">
          <label htmlFor="product-search">Tìm theo tên sản phẩm hoặc mã SKU</label>
          <input
            id="product-search"
            type="search"
            value={search}
            onChange={(event) => setSearch(event.target.value)}
            placeholder="Ví dụ: giay 42, gõ không dấu cũng được"
          />
        </div>
        <div className="field">
          <label htmlFor="product-status">Trạng thái</label>
          <select
            id="product-status"
            value={status}
            onChange={(event) => setParams(withChanges(params, { status: event.target.value, page: 0 }))}
          >
            <option value="">Tất cả</option>
            {Object.entries(CATALOG_STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>
                {label}
              </option>
            ))}
          </select>
        </div>
      </form>

      {error && (
        <p className="alert" role="alert">
          {error}
        </p>
      )}

      {loading && !result && <p className="message">Đang tải danh mục sản phẩm…</p>}

      {result && !error && products.length === 0 && (
        <p className="message" role="status">
          {emptyMessage(Boolean(q || status), canEdit)}
        </p>
      )}

      {products.length > 0 && (
        <>
          <div className="table-wrap" aria-busy={loading}>
            <table className="data-table">
              <caption className="sr-only">Danh mục sản phẩm, sắp theo tên</caption>
              <thead>
                <tr>
                  <th scope="col">Sản phẩm</th>
                  <th scope="col">Số SKU</th>
                  <th scope="col">Trạng thái</th>
                  <th scope="col">Sửa gần nhất</th>
                </tr>
              </thead>
              <tbody>
                {products.map((p) => (
                  <tr key={p.id}>
                    <td>
                      <Link className="row-link" to={`/catalog/products/${p.id}`}>
                        {p.name}
                      </Link>
                    </td>
                    <td>{p.skuCount}</td>
                    <td>
                      <CatalogStatus status={p.status} />
                    </td>
                    <td>
                      {dateFormat.format(new Date(p.updatedAt))}
                      {p.updatedBy?.fullName && <span className="cell-sub">{p.updatedBy.fullName}</span>}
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
                onClick={() => setParams(withChanges(params, { page: page - 1 }))}
              >
                Trang trước
              </button>
              <p>
                Trang {result.page + 1} / {result.totalPages} · {result.totalElements} sản phẩm
              </p>
              <button
                type="button"
                className="btn btn--secondary"
                disabled={page + 1 >= result.totalPages || loading}
                onClick={() => setParams(withChanges(params, { page: page + 1 }))}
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

export function withChanges(params, changes) {
  const next = new URLSearchParams(params);
  for (const [key, value] of Object.entries(changes)) {
    if (value === '' || value === 0) next.delete(key);
    else next.set(key, String(value));
  }
  return next;
}

function emptyMessage(filtered, canEdit) {
  if (filtered) return 'Không có sản phẩm nào khớp. Thử bỏ bớt từ khóa hoặc đổi trạng thái.';
  return canEdit
    ? 'Chưa có sản phẩm nào. Bấm "Thêm sản phẩm" để tạo sản phẩm đầu tiên, sau đó thêm SKU cho nó.'
    : 'Chưa có sản phẩm nào. Quản lý kho sẽ thêm sản phẩm vào danh mục.';
}

export function CatalogStatus({ status }) {
  return (
    <span className={`status${status === 'INACTIVE' ? ' status--inactive' : ''}`}>
      {CATALOG_STATUS_LABELS[status] ?? status}
    </span>
  );
}

/** Kiểm nhanh ở trình duyệt để báo lỗi ngay dưới ô (FR-015, FR-029); server vẫn kiểm lại. */
export function validateProduct({ name, description }) {
  const errors = {};
  if (!name.trim()) errors.name = 'Vui lòng nhập tên sản phẩm.';
  else if (name.trim().length > 150) errors.name = 'Tên sản phẩm tối đa 150 ký tự.';
  if (description.trim().length > 1000) errors.description = 'Mô tả tối đa 1000 ký tự.';
  return errors;
}

function CreateProductForm({ onCancel }) {
  const navigate = useNavigate();
  const nameRef = useRef(null);
  const [values, setValues] = useState({ name: '', description: '' });
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    nameRef.current?.focus();
  }, []);

  function change(field, value) {
    setValues((prev) => ({ ...prev, [field]: value }));
    if (fieldErrors[field]) setFieldErrors((prev) => ({ ...prev, [field]: undefined }));
  }

  async function handleSubmit(event) {
    event.preventDefault();
    if (saving) return;
    const errors = validateProduct(values);
    setFieldErrors(errors);
    if (Object.keys(errors).length) return;

    setSaving(true);
    setError('');
    try {
      const created = await createProduct({
        name: values.name.trim(),
        description: values.description.trim() || null,
      });
      navigate(`/catalog/products/${created.id}`, {
        state: { notice: `Đã tạo sản phẩm ${created.name}. Tiếp theo, thêm SKU cho sản phẩm này.` },
      });
    } catch (err) {
      const described = describeCatalogError(err);
      setFieldErrors(described.fieldErrors);
      setError(described.message);
      setSaving(false);
    }
  }

  return (
    <section className="panel panel--spaced" aria-labelledby="create-product-title">
      <h2 id="create-product-title" className="panel__title">
        Thêm sản phẩm
      </h2>
      <p className="panel__text">Đặt tên chung cho sản phẩm. Màu, cỡ và quy cách nhập ở từng SKU.</p>
      {error && (
        <p className="alert" role="alert">
          {error}
        </p>
      )}
      <form className="form" noValidate onSubmit={handleSubmit}>
        <TextField
          id="new-product-name"
          label="Tên sản phẩm"
          inputRef={nameRef}
          value={values.name}
          onChange={(v) => change('name', v)}
          error={fieldErrors.name}
          autoComplete="off"
        />
        <TextField
          id="new-product-description"
          label="Mô tả (không bắt buộc)"
          multiline
          rows={3}
          value={values.description}
          onChange={(v) => change('description', v)}
          error={fieldErrors.description}
        />
        <div className="form__actions">
          <button type="submit" className="btn btn--primary" disabled={saving}>
            {saving ? 'Đang tạo…' : 'Tạo sản phẩm'}
          </button>
          <button type="button" className="btn btn--secondary" onClick={onCancel} disabled={saving}>
            Hủy
          </button>
        </div>
      </form>
    </section>
  );
}
