import { useCallback, useEffect, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import AppLayout from '../../shared/components/AppLayout.jsx';
import TextField from '../../shared/components/TextField.jsx';
import { useAuth } from '../auth/AuthContext.jsx';
import { CatalogStatus, validateProduct } from './ProductListPage.jsx';
import SkuPanel from './SkuPanel.jsx';
import {
  activateProduct,
  deactivateProduct,
  deleteProduct,
  describeCatalogError,
  getProduct,
  updateProduct,
} from './catalogApi.js';

// T045: chi tiết sản phẩm và SKU. Admin, Nhân viên kho chỉ xem; Quản lý kho có thêm các khối sửa (FR-022).
const dateTimeFormat = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium', timeStyle: 'short' });

export default function ProductDetailPage() {
  const { id } = useParams();
  const { user } = useAuth();
  const canEdit = user.role === 'MANAGER';
  const location = useLocation();
  const navigate = useNavigate();

  const [product, setProduct] = useState(null);
  const [loadError, setLoadError] = useState('');
  const [notice, setNotice] = useState(location.state?.notice ?? '');
  // Tăng lên để form sửa lấy lại giá trị và version mới nhất
  const [revision, setRevision] = useState(0);

  useEffect(() => {
    if (location.state?.notice) navigate(location.pathname, { replace: true, state: null });
  }, [location, navigate]);

  /** Trả sản phẩm mới nhất, hoặc null khi không tải được. */
  const load = useCallback(
    async (signal) => {
      try {
        const data = await getProduct(id, signal);
        setProduct(data);
        setLoadError('');
        return data;
      } catch (err) {
        if (err.name !== 'AbortError') setLoadError(describeCatalogError(err).message);
        return null;
      }
    },
    [id],
  );

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  async function handleSaved(message) {
    setNotice(message);
    await load();
  }

  // Đổi trạng thái làm version tăng, nên form sửa phải lấy lại version mới
  async function handleStatusChanged(message) {
    setNotice(message);
    await load();
    setRevision((r) => r + 1);
  }

  async function reload() {
    setNotice('');
    await load();
    setRevision((r) => r + 1);
  }

  return (
    <AppLayout>
      <Link className="back-link" to="/catalog/products">
        Quay lại danh mục sản phẩm
      </Link>

      {loadError && (
        <p className="alert" role="alert">
          {loadError}
        </p>
      )}
      {!product && !loadError && <p className="message">Đang tải sản phẩm…</p>}

      {product && (
        <>
          <div className="page-head">
            <div>
              <h1 className="page-head__title">{product.name}</h1>
              <p className="page-head__lead">
                <CatalogStatus status={product.status} />
                {product.status === 'INACTIVE' && ' · mọi SKU của sản phẩm không dùng được cho chứng từ mới'}
              </p>
            </div>
          </div>

          {notice && (
            <p className="success" role="status">
              {notice}
            </p>
          )}

          <SkuPanel product={product} canEdit={canEdit} onChanged={handleSaved} reload={load} />

          <div className="panel-grid">
            <section className="panel" aria-labelledby="facts-title">
              <h2 id="facts-title" className="panel__title">
                Thông tin
              </h2>
              <dl className="facts">
                <dt>Mô tả</dt>
                <dd className="pre-line">{product.description || <span className="muted">Chưa có mô tả</span>}</dd>
                <dt>Tạo</dt>
                <dd>
                  <Audit who={product.createdBy} at={product.createdAt} />
                </dd>
                <dt>Sửa gần nhất</dt>
                <dd>
                  <Audit who={product.updatedBy} at={product.updatedAt} />
                </dd>
              </dl>
            </section>

            {canEdit && (
              <>
                <EditForm key={revision} product={product} onSaved={handleSaved} onReload={reload} />
                <StatusPanel product={product} onChanged={handleStatusChanged} />
                <DeletePanel product={product} />
              </>
            )}
          </div>
        </>
      )}
    </AppLayout>
  );
}

function Audit({ who, at }) {
  const name = who?.fullName ?? (who?.id ? `Người dùng #${who.id}` : '');
  return [name, at ? dateTimeFormat.format(new Date(at)) : ''].filter(Boolean).join(', ');
}

function EditForm({ product, onSaved, onReload }) {
  // Bản mà người dùng đang sửa. Giữ version lúc mở form: trang có thể tải lại sau khi thêm SKU, và nếu gửi
  // version mới kèm chữ cũ thì sẽ ghi đè thay đổi của người khác mà không ai biết (FR-028).
  const [base, setBase] = useState(product);
  const [values, setValues] = useState({ name: product.name, description: product.description ?? '' });
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [stale, setStale] = useState(false);
  const [saving, setSaving] = useState(false);

  const unchanged = values.name.trim() === base.name && values.description.trim() === (base.description ?? '');

  function change(field, value) {
    setValues((prev) => ({ ...prev, [field]: value }));
    if (fieldErrors[field]) setFieldErrors((prev) => ({ ...prev, [field]: undefined }));
  }

  async function handleSubmit(event) {
    event.preventDefault();
    if (saving || unchanged) return;
    const errors = validateProduct(values);
    setFieldErrors(errors);
    if (Object.keys(errors).length) return;

    setSaving(true);
    setError('');
    setStale(false);
    try {
      const updated = await updateProduct(base.id, {
        name: values.name.trim(),
        description: values.description.trim() || null,
        version: base.version,
      });
      setBase(updated);
      setValues({ name: updated.name, description: updated.description ?? '' });
      await onSaved('Đã lưu thông tin sản phẩm.');
    } catch (err) {
      const described = describeCatalogError(err);
      setFieldErrors(described.fieldErrors);
      setError(described.message);
      setStale(described.stale);
    } finally {
      setSaving(false);
    }
  }

  return (
    <section className="panel" aria-labelledby="edit-title">
      <h2 id="edit-title" className="panel__title">
        Sửa thông tin
      </h2>
      {error && (
        <div className="alert alert--action" role="alert">
          <p>{error}</p>
          {stale && (
            <button type="button" className="btn btn--secondary" onClick={onReload}>
              Tải lại
            </button>
          )}
        </div>
      )}
      <form className="form" noValidate onSubmit={handleSubmit}>
        <TextField
          id="edit-name"
          label="Tên sản phẩm"
          value={values.name}
          onChange={(v) => change('name', v)}
          error={fieldErrors.name}
        />
        <TextField
          id="edit-description"
          label="Mô tả (không bắt buộc)"
          multiline
          rows={4}
          value={values.description}
          onChange={(v) => change('description', v)}
          error={fieldErrors.description}
        />
        <div className="form__actions">
          <button type="submit" className="btn btn--primary" disabled={saving || unchanged}>
            {saving ? 'Đang lưu…' : 'Lưu thay đổi'}
          </button>
        </div>
      </form>
    </section>
  );
}

// Ngừng sử dụng sản phẩm làm mọi SKU của nó không dùng được cho chứng từ mới (FR-021), nên có xác nhận.
function StatusPanel({ product, onChanged }) {
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  const active = product.status === 'ACTIVE';

  async function handleClick() {
    if (saving) return;
    const question = active
      ? `Ngừng sử dụng ${product.name}? Mọi SKU của sản phẩm sẽ không dùng được cho chứng từ mới. Dữ liệu cũ vẫn giữ nguyên.`
      : `Sử dụng lại ${product.name}? Các SKU đang sử dụng của sản phẩm dùng được cho chứng từ mới trở lại.`;
    if (!window.confirm(question)) return;

    setSaving(true);
    setError('');
    try {
      await (active ? deactivateProduct(product.id) : activateProduct(product.id));
      await onChanged(active ? 'Đã ngừng sử dụng sản phẩm.' : 'Sản phẩm đã được sử dụng lại.');
    } catch (err) {
      setError(describeCatalogError(err).message);
    } finally {
      setSaving(false);
    }
  }

  return (
    <section className="panel" aria-labelledby="status-title">
      <h2 id="status-title" className="panel__title">
        {active ? 'Ngừng sử dụng' : 'Sử dụng lại'}
      </h2>
      <p className="panel__text">
        {active
          ? 'Dùng khi không còn bán sản phẩm này. Sản phẩm và SKU vẫn xem được, và mở lại được bất cứ lúc nào.'
          : 'Sản phẩm đang ngừng sử dụng. Mở lại để các SKU dùng được cho chứng từ mới.'}
      </p>
      {error && (
        <p className="alert" role="alert">
          {error}
        </p>
      )}
      <button
        type="button"
        className={active ? 'btn btn--danger' : 'btn btn--secondary'}
        onClick={handleClick}
        disabled={saving}
      >
        {saving ? 'Đang lưu…' : active ? 'Ngừng sử dụng sản phẩm' : 'Sử dụng lại sản phẩm'}
      </button>
    </section>
  );
}

// Chỉ hiện khi sản phẩm chưa có SKU (FR-020); server vẫn kiểm lại.
function DeletePanel({ product }) {
  const navigate = useNavigate();
  const [error, setError] = useState('');
  const [deleting, setDeleting] = useState(false);
  if (product.skuCount > 0) return null;

  async function handleClick() {
    if (deleting) return;
    if (!window.confirm(`Xóa sản phẩm ${product.name}? Không khôi phục được.`)) return;
    setDeleting(true);
    setError('');
    try {
      await deleteProduct(product.id);
      navigate('/catalog/products', { state: { notice: `Đã xóa sản phẩm ${product.name}.` } });
    } catch (err) {
      setError(describeCatalogError(err).message);
      setDeleting(false);
    }
  }

  return (
    <section className="panel" aria-labelledby="delete-title">
      <h2 id="delete-title" className="panel__title">
        Xóa sản phẩm
      </h2>
      <p className="panel__text">Chỉ xóa được khi sản phẩm chưa có SKU, ví dụ khi tạo nhầm.</p>
      {error && (
        <p className="alert" role="alert">
          {error}
        </p>
      )}
      <button type="button" className="btn btn--danger" onClick={handleClick} disabled={deleting}>
        {deleting ? 'Đang xóa…' : 'Xóa sản phẩm'}
      </button>
    </section>
  );
}
