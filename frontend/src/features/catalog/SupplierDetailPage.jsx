import { useCallback, useEffect, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import AppLayout from '../../shared/components/AppLayout.jsx';
import { useAuth } from '../auth/AuthContext.jsx';
import { CatalogStatus } from './ProductListPage.jsx';
import SupplierFields, { toSupplierBody, validateSupplier } from './SupplierForm.jsx';
import {
  activateSupplier,
  deactivateSupplier,
  describeCatalogError,
  getSupplier,
  updateSupplier,
} from './catalogApi.js';

// T052: chi tiết nhà cung cấp. Admin, Nhân viên kho chỉ xem; Quản lý kho sửa và đổi trạng thái (FR-026).
// Không có nút xóa vì nhà cung cấp chỉ ngừng sử dụng được (FR-025).
const dateTimeFormat = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium', timeStyle: 'short' });

export default function SupplierDetailPage() {
  const { id } = useParams();
  const { user } = useAuth();
  const canEdit = user.role === 'MANAGER';
  const location = useLocation();
  const navigate = useNavigate();

  const [supplier, setSupplier] = useState(null);
  const [loadError, setLoadError] = useState('');
  const [notice, setNotice] = useState(location.state?.notice ?? '');
  // Tăng lên để form sửa nạp lại giá trị từ bản mới nhất (sau khi tải lại vì STALE_DATA)
  const [revision, setRevision] = useState(0);

  useEffect(() => {
    if (location.state?.notice) navigate(location.pathname, { replace: true, state: null });
  }, [location, navigate]);

  const load = useCallback(
    (signal) =>
      getSupplier(id, signal)
        .then((data) => {
          setSupplier(data);
          setLoadError('');
        })
        .catch((err) => {
          if (err.name !== 'AbortError') setLoadError(describeCatalogError(err).message);
        }),
    [id],
  );

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  function handleUpdated(updated, message) {
    setSupplier(updated);
    setNotice(message);
  }

  async function reload() {
    setNotice('');
    await load();
    setRevision((r) => r + 1);
  }

  return (
    <AppLayout narrow>
      <Link className="back-link" to="/catalog/suppliers">
        Quay lại danh sách nhà cung cấp
      </Link>

      {loadError && (
        <p className="alert" role="alert">
          {loadError}
        </p>
      )}
      {!supplier && !loadError && <p className="message">Đang tải nhà cung cấp…</p>}

      {supplier && (
        <>
          <div className="page-head">
            <div>
              <h1 className="page-head__title">{supplier.name}</h1>
              <p className="page-head__lead">
                <CatalogStatus status={supplier.status} />
                {supplier.status === 'INACTIVE' && ' · không chọn được cho chứng từ và đơn mua hàng mới'}
              </p>
            </div>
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
              <dt>Số điện thoại</dt>
              <dd>{supplier.phone}</dd>
              <dt>Địa chỉ</dt>
              <dd>{supplier.address || <span className="muted">Chưa có địa chỉ</span>}</dd>
              <dt>Tạo</dt>
              <dd>
                <Audit who={supplier.createdBy} at={supplier.createdAt} />
              </dd>
              <dt>Sửa gần nhất</dt>
              <dd>
                <Audit who={supplier.updatedBy} at={supplier.updatedAt} />
              </dd>
            </dl>
          </section>

          {canEdit && (
            <>
              <EditForm key={revision} supplier={supplier} onUpdated={handleUpdated} onReload={reload} />
              <StatusPanel supplier={supplier} onUpdated={handleUpdated} />
            </>
          )}
        </>
      )}
    </AppLayout>
  );
}

function Audit({ who, at }) {
  const name = who?.fullName ?? (who?.id ? `Người dùng #${who.id}` : '');
  return [name, at ? dateTimeFormat.format(new Date(at)) : ''].filter(Boolean).join(', ');
}

function toValues(supplier) {
  return { name: supplier.name, phone: supplier.phone, address: supplier.address ?? '' };
}

function sameContent(a, b) {
  return a.name === b.name && a.phone === b.phone && (a.address ?? null) === (b.address ?? null);
}

function EditForm({ supplier, onUpdated, onReload }) {
  // Bản mà người dùng đang sửa. Trang nạp bản mới khi đổi trạng thái; nếu gửi version mới kèm chữ cũ thì sẽ
  // ghi đè thay đổi của người khác mà không ai biết (FR-028).
  const [base, setBase] = useState(supplier);
  const [values, setValues] = useState(() => toValues(supplier));
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [stale, setStale] = useState(false);
  const [saving, setSaving] = useState(false);

  const body = toSupplierBody(values);
  const unchanged = sameContent(body, base);
  // Nội dung chưa ai đổi (chỉ đổi trạng thái) thì dùng version mới, khỏi báo xung đột sai.
  // Đã có người đổi thì gửi version cũ để server từ chối và form hiện nút "Tải lại".
  const version = sameContent(supplier, base) ? supplier.version : base.version;

  function change(field, value) {
    setValues((prev) => ({ ...prev, [field]: value }));
    if (fieldErrors[field]) setFieldErrors((prev) => ({ ...prev, [field]: undefined }));
  }

  async function handleSubmit(event) {
    event.preventDefault();
    if (saving || unchanged) return;
    const errors = validateSupplier(values);
    setFieldErrors(errors);
    if (Object.keys(errors).length) return;

    setSaving(true);
    setError('');
    setStale(false);
    try {
      const updated = await updateSupplier(base.id, { ...body, version });
      setBase(updated);
      setValues(toValues(updated));
      onUpdated(updated, 'Đã lưu thông tin nhà cung cấp.');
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
        <SupplierFields idPrefix="edit" values={values} errors={fieldErrors} onChange={change} />
        <div className="form__actions">
          <button type="submit" className="btn btn--primary" disabled={saving || unchanged}>
            {saving ? 'Đang lưu…' : 'Lưu thay đổi'}
          </button>
        </div>
      </form>
    </section>
  );
}

function StatusPanel({ supplier, onUpdated }) {
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  const active = supplier.status === 'ACTIVE';

  async function handleClick() {
    if (saving) return;
    const question = active
      ? `Ngừng sử dụng ${supplier.name}? Nhà cung cấp này sẽ không chọn được cho chứng từ và đơn mua hàng mới. Dữ liệu cũ vẫn giữ nguyên.`
      : `Sử dụng lại ${supplier.name}? Nhà cung cấp này chọn được cho chứng từ và đơn mua hàng mới trở lại.`;
    if (!window.confirm(question)) return;

    setSaving(true);
    setError('');
    try {
      const updated = await (active ? deactivateSupplier(supplier.id) : activateSupplier(supplier.id));
      onUpdated(updated, active ? 'Đã ngừng sử dụng nhà cung cấp.' : 'Nhà cung cấp đã được sử dụng lại.');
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
          ? 'Dùng khi không còn hợp tác. Nhà cung cấp vẫn xem được, và mở lại được bất cứ lúc nào.'
          : 'Nhà cung cấp đang ngừng sử dụng. Mở lại khi hợp tác trở lại.'}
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
        {saving ? 'Đang lưu…' : active ? 'Ngừng sử dụng nhà cung cấp' : 'Sử dụng lại nhà cung cấp'}
      </button>
    </section>
  );
}
