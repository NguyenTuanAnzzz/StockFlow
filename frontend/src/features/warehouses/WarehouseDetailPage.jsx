import { useCallback, useEffect, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import AppLayout from '../../shared/components/AppLayout.jsx';
import { TextField, WarehouseStatus } from './WarehouseListPage.jsx';
import {
  activateWarehouse,
  deactivateWarehouse,
  describeWarehouseError,
  getWarehouse,
  updateWarehouse,
} from './warehousesApi.js';

// T020: Admin xem một kho, sửa tên và địa chỉ, cho ngừng hoặc mở lại hoạt động. Mã kho chỉ đọc (FR-002).
const dateTimeFormat = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium', timeStyle: 'short' });

export default function WarehouseDetailPage() {
  const { id } = useParams();
  const location = useLocation();
  const navigate = useNavigate();

  const [warehouse, setWarehouse] = useState(null);
  const [loadError, setLoadError] = useState('');
  const [notice, setNotice] = useState(location.state?.notice ?? '');
  // Tăng lên để form sửa nạp lại giá trị từ bản mới nhất (sau khi tải lại vì STALE_DATA)
  const [revision, setRevision] = useState(0);

  useEffect(() => {
    if (location.state?.notice) navigate(location.pathname, { replace: true, state: null });
  }, [location, navigate]);

  const load = useCallback(
    (signal) =>
      getWarehouse(id, signal)
        .then((data) => {
          setWarehouse(data);
          setLoadError('');
        })
        .catch((err) => {
          if (err.name !== 'AbortError') setLoadError(describeWarehouseError(err).message);
        }),
    [id],
  );

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  function handleUpdated(updated, message) {
    setWarehouse(updated);
    setNotice(message);
  }

  async function reload() {
    setNotice('');
    await load();
    setRevision((r) => r + 1);
  }

  return (
    <AppLayout>
      <Link className="back-link" to="/admin/warehouses">
        Quay lại danh sách kho
      </Link>

      {loadError && (
        <p className="alert" role="alert">
          {loadError}
        </p>
      )}
      {!warehouse && !loadError && <p className="message">Đang tải thông tin kho…</p>}

      {warehouse && (
        <>
          <div className="page-head">
            <div>
              <h1 className="page-head__title">{warehouse.name}</h1>
              <p className="page-head__lead">
                <span className="code">{warehouse.code}</span> · <WarehouseStatus status={warehouse.status} />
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
              <dt>Mã kho</dt>
              <dd className="code">{warehouse.code}</dd>
              <dt>Địa chỉ</dt>
              <dd>{warehouse.address}</dd>
              <dt>Người được phân</dt>
              <dd>{warehouse.memberCount}</dd>
              <dt>Tạo</dt>
              <dd>
                <Audit who={warehouse.createdBy} at={warehouse.createdAt} />
              </dd>
              <dt>Sửa gần nhất</dt>
              <dd>
                <Audit who={warehouse.updatedBy} at={warehouse.updatedAt} />
              </dd>
            </dl>
          </section>

          <EditForm key={revision} warehouse={warehouse} onUpdated={handleUpdated} onReload={reload} />
          <StatusPanel warehouse={warehouse} onUpdated={handleUpdated} />
        </>
      )}
    </AppLayout>
  );
}

function Audit({ who, at }) {
  const name = who?.fullName ?? (who?.id ? `Người dùng #${who.id}` : '');
  const time = at ? dateTimeFormat.format(new Date(at)) : '';
  return (
    <>
      {name}
      {name && time ? ', ' : ''}
      {time}
    </>
  );
}

function EditForm({ warehouse, onUpdated, onReload }) {
  const [values, setValues] = useState({ name: warehouse.name, address: warehouse.address });
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [stale, setStale] = useState(false);
  const [saving, setSaving] = useState(false);

  const unchanged = values.name.trim() === warehouse.name && values.address.trim() === warehouse.address;

  function change(field, value) {
    setValues((prev) => ({ ...prev, [field]: value }));
    if (fieldErrors[field]) setFieldErrors((prev) => ({ ...prev, [field]: undefined }));
  }

  function validate() {
    const errors = {};
    if (!values.name.trim()) errors.name = 'Vui lòng nhập tên kho.';
    else if (values.name.trim().length > 100) errors.name = 'Tên kho tối đa 100 ký tự.';
    if (!values.address.trim()) errors.address = 'Vui lòng nhập địa chỉ.';
    else if (values.address.trim().length > 255) errors.address = 'Địa chỉ tối đa 255 ký tự.';
    return errors;
  }

  async function handleSubmit(event) {
    event.preventDefault();
    if (saving || unchanged) return;
    const errors = validate();
    setFieldErrors(errors);
    if (Object.keys(errors).length) return;

    setSaving(true);
    setError('');
    setStale(false);
    try {
      const updated = await updateWarehouse(warehouse.id, {
        name: values.name.trim(),
        address: values.address.trim(),
        version: warehouse.version,
      });
      setValues({ name: updated.name, address: updated.address });
      onUpdated(updated, 'Đã lưu thông tin kho.');
    } catch (err) {
      const described = describeWarehouseError(err);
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
      <p className="panel__text">Mã kho không đổi được, vì phiếu nhập xuất và báo cáo dùng mã này để nhận ra kho.</p>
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
          label="Tên kho"
          value={values.name}
          onChange={(v) => change('name', v)}
          error={fieldErrors.name}
        />
        <TextField
          id="edit-address"
          label="Địa chỉ"
          value={values.address}
          onChange={(v) => change('address', v)}
          error={fieldErrors.address}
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

// Ngừng hoạt động khi chi nhánh đóng cửa (FR-003). Có xác nhận vì kho ngừng thì không nhận phiếu mới (FR-004).
function StatusPanel({ warehouse, onUpdated }) {
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  const active = warehouse.status === 'ACTIVE';

  async function handleClick() {
    if (saving) return;
    const question = active
      ? `Cho kho ${warehouse.code} ngừng hoạt động? Kho sẽ không nhận phiếu nhập, xuất mới. Dữ liệu cũ và người được phân vẫn giữ nguyên.`
      : `Mở lại hoạt động cho kho ${warehouse.code}? Kho nhận phiếu mới trở lại.`;
    if (!window.confirm(question)) return;

    setSaving(true);
    setError('');
    try {
      const updated = active ? await deactivateWarehouse(warehouse.id) : await activateWarehouse(warehouse.id);
      onUpdated(updated, active ? 'Kho đã ngừng hoạt động.' : 'Kho đã hoạt động trở lại.');
    } catch (err) {
      setError(describeWarehouseError(err).message);
    } finally {
      setSaving(false);
    }
  }

  return (
    <section className="panel" aria-labelledby="status-title">
      <h2 id="status-title" className="panel__title">
        {active ? 'Ngừng hoạt động' : 'Mở lại hoạt động'}
      </h2>
      <p className="panel__text">
        {active
          ? 'Dùng khi chi nhánh đóng cửa. Chỉ ngừng được khi kho đã hết hàng, không còn phiếu nháp và không còn hàng đang chuyển tới.'
          : 'Kho đang ngừng hoạt động: vẫn xem được lịch sử, nhưng không nhận phiếu mới.'}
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
        {saving ? 'Đang lưu…' : active ? 'Cho kho ngừng hoạt động' : 'Mở lại hoạt động'}
      </button>
    </section>
  );
}
