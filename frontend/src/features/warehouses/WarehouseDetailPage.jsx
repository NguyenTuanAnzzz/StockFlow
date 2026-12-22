import { useCallback, useEffect, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import AppLayout from '../../shared/components/AppLayout.jsx';
import TextField from '../../shared/components/TextField.jsx';
import { ROLE_LABELS, STATUS_LABELS } from '../../shared/roles.js';
import { WarehouseStatus } from './WarehouseListPage.jsx';
import {
  activateWarehouse,
  assignMember,
  deactivateWarehouse,
  describeWarehouseError,
  getWarehouse,
  listAssignableUsers,
  listMembers,
  unassignMember,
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

  // Phân hoặc gỡ người làm đổi số người được phân: tải lại kho để phần Thông tin khớp
  function handleMembersChanged(message) {
    setNotice(message);
    load();
  }

  async function reload() {
    setNotice('');
    await load();
    setRevision((r) => r + 1);
  }

  return (
    <AppLayout narrow>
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

          <MembersPanel warehouse={warehouse} onChanged={handleMembersChanged} />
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
  // Bản mà người dùng đang sửa. Trang có thể nạp bản mới khi phân người hoặc đổi trạng thái; nếu gửi version
  // mới kèm chữ cũ thì sẽ ghi đè thay đổi của người khác mà không ai biết (FR-028).
  const [base, setBase] = useState(warehouse);
  const [values, setValues] = useState({ name: warehouse.name, address: warehouse.address });
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [stale, setStale] = useState(false);
  const [saving, setSaving] = useState(false);

  const unchanged = values.name.trim() === base.name && values.address.trim() === base.address;
  // Tên và địa chỉ chưa ai đổi (chỉ đổi trạng thái) thì dùng version mới, khỏi báo xung đột sai.
  // Đã có người đổi thì gửi version cũ để server từ chối và form hiện nút "Tải lại".
  const version =
    warehouse.name === base.name && warehouse.address === base.address ? warehouse.version : base.version;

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
      const updated = await updateWarehouse(base.id, {
        name: values.name.trim(),
        address: values.address.trim(),
        version,
      });
      setBase(updated);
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

// T030: Admin phân Quản lý kho, Nhân viên kho vào kho và gỡ ra (FR-006 đến FR-008, FR-011).
function MembersPanel({ warehouse, onChanged }) {
  const [members, setMembers] = useState(null);
  const [candidates, setCandidates] = useState(null);
  const [loadError, setLoadError] = useState('');
  const [selected, setSelected] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [refresh, setRefresh] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setLoadError('');
    Promise.all([listMembers(warehouse.id, controller.signal), listAssignableUsers(controller.signal)])
      .then(([memberList, userList]) => {
        setMembers(memberList);
        setCandidates(userList);
      })
      .catch((err) => {
        if (err.name !== 'AbortError') setLoadError(describeWarehouseError(err).message);
      });
    return () => controller.abort();
  }, [warehouse.id, refresh]);

  const memberIds = new Set((members ?? []).map((m) => m.userId));
  const available = (candidates ?? []).filter((u) => !memberIds.has(u.id));

  async function handleAssign(event) {
    event.preventDefault();
    if (busy) return;
    if (!selected) {
      setError('Vui lòng chọn một tài khoản để phân vào kho.');
      return;
    }
    const user = available.find((u) => String(u.id) === selected);
    setBusy(true);
    setError('');
    try {
      await assignMember(warehouse.id, selected);
      setSelected('');
      setRefresh((r) => r + 1);
      onChanged(`Đã phân ${user?.fullName ?? 'tài khoản'} vào kho ${warehouse.code}.`);
    } catch (err) {
      setError(describeWarehouseError(err).message);
    } finally {
      setBusy(false);
    }
  }

  async function handleRemove(member) {
    if (busy) return;
    const question = `Gỡ ${member.fullName} khỏi kho ${warehouse.code}? Người này mất quyền xem kho ngay ở thao tác kế tiếp.`;
    if (!window.confirm(question)) return;
    setBusy(true);
    setError('');
    try {
      await unassignMember(warehouse.id, member.userId);
      setRefresh((r) => r + 1);
      onChanged(`Đã gỡ ${member.fullName} khỏi kho ${warehouse.code}.`);
    } catch (err) {
      setError(describeWarehouseError(err).message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="panel" aria-labelledby="members-title">
      <h2 id="members-title" className="panel__title">
        Người được phân
      </h2>
      <p className="panel__text">
        Quản lý kho và Nhân viên kho chỉ thấy và thao tác trên kho họ được phân. Gỡ ra thì mất quyền ngay, không cần
        chờ đăng nhập lại.
      </p>

      {loadError && (
        <p className="alert" role="alert">
          {loadError}
        </p>
      )}
      {!members && !loadError && <p className="message">Đang tải danh sách người được phân…</p>}

      {members && members.length === 0 && (
        <p className="message">Chưa có ai được phân vào kho này. Chọn tài khoản bên dưới để thêm.</p>
      )}

      {members && members.length > 0 && (
        <ul className="member-list" aria-label={`Người được phân vào kho ${warehouse.code}, sắp theo họ tên`}>
          {members.map((m) => (
            <li key={m.userId} className="member-list__item">
              <div className="member-list__info">
                <Link className="row-link" to={`/admin/users/${m.userId}`}>
                  {m.fullName}
                </Link>
                {m.email && <span className="cell-sub">{m.email}</span>}
                <span className="cell-sub">
                  {ROLE_LABELS[m.role] ?? m.role} ·{' '}
                  <span className={`status${m.status === 'LOCKED' ? ' status--locked' : ''}`}>
                    {STATUS_LABELS[m.status] ?? m.status}
                  </span>
                </span>
              </div>
              <button
                type="button"
                className="btn btn--secondary"
                onClick={() => handleRemove(m)}
                disabled={busy}
                aria-label={`Gỡ ${m.fullName} khỏi kho`}
              >
                Gỡ khỏi kho
              </button>
            </li>
          ))}
        </ul>
      )}

      {error && (
        <p className="alert" role="alert">
          {error}
        </p>
      )}

      {candidates && (
        <form className="form form--inline" noValidate onSubmit={handleAssign}>
          <div className="field field--grow">
            <label htmlFor="assign-user">Thêm người vào kho</label>
            <select
              id="assign-user"
              value={selected}
              onChange={(event) => {
                setSelected(event.target.value);
                setError('');
              }}
              disabled={available.length === 0}
            >
              <option value="">
                {available.length === 0 ? 'Mọi Quản lý kho, Nhân viên kho đã được phân' : 'Chọn tài khoản'}
              </option>
              {available.map((u) => (
                <option key={u.id} value={u.id}>
                  {u.fullName} · {ROLE_LABELS[u.role]} · {u.email}
                  {u.status === 'LOCKED' ? ' (đã khóa)' : ''}
                </option>
              ))}
            </select>
          </div>
          <div className="form__actions">
            <button type="submit" className="btn btn--primary" disabled={busy || available.length === 0}>
              {busy ? 'Đang lưu…' : 'Phân vào kho'}
            </button>
          </div>
        </form>
      )}
    </section>
  );
}
