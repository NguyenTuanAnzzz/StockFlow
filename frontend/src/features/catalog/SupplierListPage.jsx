import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import AppLayout from '../../shared/components/AppLayout.jsx';
import { withChanges } from '../../shared/listParams.js';
import { useAuth } from '../auth/AuthContext.jsx';
import { CatalogStatus } from './ProductListPage.jsx';
import SupplierFields, { toSupplierBody, validateSupplier } from './SupplierForm.jsx';
import { CATALOG_STATUS_LABELS, createSupplier, describeCatalogError, listSuppliers } from './catalogApi.js';

// T052: danh sách nhà cung cấp, mọi vai trò xem được; chỉ Quản lý kho thêm (FR-026). Bộ lọc nằm trên URL.
const PAGE_SIZE = 20;
const SEARCH_DELAY_MS = 300;

export default function SupplierListPage() {
  const { user } = useAuth();
  const canEdit = user.role === 'MANAGER';
  const [params, setParams] = useSearchParams();
  const q = params.get('q') ?? '';
  const status = params.get('status') ?? '';
  const page = Math.max(Number.parseInt(params.get('page') ?? '0', 10) || 0, 0);

  const [search, setSearch] = useState(q);
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [creating, setCreating] = useState(false);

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
    listSuppliers({ q, status, page, size: PAGE_SIZE }, controller.signal)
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

  const suppliers = result?.content ?? [];

  return (
    <AppLayout>
      <div className="page-head">
        <div>
          <h1 className="page-head__title">Nhà cung cấp</h1>
          <p className="page-head__lead">Nơi các kho nhập hàng. Danh sách này dùng chung cho mọi kho.</p>
        </div>
        {canEdit && !creating && (
          <button type="button" className="btn btn--primary" onClick={() => setCreating(true)}>
            Thêm nhà cung cấp
          </button>
        )}
      </div>

      {creating && <CreateSupplierForm onCancel={() => setCreating(false)} />}

      <form className="filters" role="search" onSubmit={handleSubmit}>
        <div className="field field--grow">
          <label htmlFor="supplier-search">Tìm theo tên hoặc số điện thoại</label>
          <input
            id="supplier-search"
            type="search"
            value={search}
            onChange={(event) => setSearch(event.target.value)}
            placeholder="Ví dụ: giay viet, hoặc 0912345"
          />
        </div>
        <div className="field">
          <label htmlFor="supplier-status">Trạng thái</label>
          <select
            id="supplier-status"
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

      {loading && !result && <p className="message">Đang tải danh sách nhà cung cấp…</p>}

      {result && !error && suppliers.length === 0 && (
        <p className="message" role="status">
          {emptyMessage(Boolean(q || status), canEdit)}
        </p>
      )}

      {suppliers.length > 0 && (
        <>
          <div className="table-wrap" aria-busy={loading}>
            <table className="data-table">
              <caption className="sr-only">Danh sách nhà cung cấp, sắp theo tên</caption>
              <thead>
                <tr>
                  <th scope="col">Nhà cung cấp</th>
                  <th scope="col">Số điện thoại</th>
                  <th scope="col">Địa chỉ</th>
                  <th scope="col">Trạng thái</th>
                </tr>
              </thead>
              <tbody>
                {suppliers.map((s) => (
                  <tr key={s.id}>
                    <td>
                      <Link className="row-link" to={`/catalog/suppliers/${s.id}`}>
                        {s.name}
                      </Link>
                    </td>
                    <td className="nowrap">{s.phone}</td>
                    <td>{s.address || <span className="muted">Chưa có</span>}</td>
                    <td>
                      <CatalogStatus status={s.status} />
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
                Trang {result.page + 1} / {result.totalPages} · {result.totalElements} nhà cung cấp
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

function emptyMessage(filtered, canEdit) {
  if (filtered) return 'Không có nhà cung cấp nào khớp. Thử bỏ bớt từ khóa hoặc đổi trạng thái.';
  return canEdit
    ? 'Chưa có nhà cung cấp nào. Bấm "Thêm nhà cung cấp" để lưu nơi nhập hàng đầu tiên.'
    : 'Chưa có nhà cung cấp nào. Quản lý kho sẽ thêm vào danh sách này.';
}

function CreateSupplierForm({ onCancel }) {
  const navigate = useNavigate();
  const nameRef = useRef(null);
  const [values, setValues] = useState({ name: '', phone: '', address: '' });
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
    const errors = validateSupplier(values);
    setFieldErrors(errors);
    if (Object.keys(errors).length) return;

    setSaving(true);
    setError('');
    try {
      const created = await createSupplier(toSupplierBody(values));
      navigate(`/catalog/suppliers/${created.id}`, { state: { notice: `Đã thêm nhà cung cấp ${created.name}.` } });
    } catch (err) {
      const described = describeCatalogError(err);
      setFieldErrors(described.fieldErrors);
      setError(described.message);
      setSaving(false);
    }
  }

  return (
    <section className="panel panel--spaced" aria-labelledby="create-supplier-title">
      <h2 id="create-supplier-title" className="panel__title">
        Thêm nhà cung cấp
      </h2>
      {error && (
        <p className="alert" role="alert">
          {error}
        </p>
      )}
      <form className="form" noValidate onSubmit={handleSubmit}>
        <SupplierFields idPrefix="new-supplier" values={values} errors={fieldErrors} onChange={change} nameRef={nameRef} />
        <div className="form__actions">
          <button type="submit" className="btn btn--primary" disabled={saving}>
            {saving ? 'Đang thêm…' : 'Lưu nhà cung cấp'}
          </button>
          <button type="button" className="btn btn--secondary" onClick={onCancel} disabled={saving}>
            Hủy
          </button>
        </div>
      </form>
    </section>
  );
}
