import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { listMyActiveWarehouses } from '../../shared/api/lookupsApi.js';
import AppLayout from '../../shared/components/AppLayout.jsx';
import DocumentForm from '../../shared/components/documents/DocumentForm.jsx';
import { emptyValues, useDocumentForm } from '../../shared/components/documents/useDocumentForm.js';
import { createTransfer, describeTransferError, listDestinations } from './transfersApi.js';

// T028: Nhân viên kho đi lập phiếu chuyển nháp (US1). Tồn ở kho đi chỉ để tham khảo, server kiểm lại lúc xuất (FR-016).
export default function TransferCreatePage() {
  const [warehouses, setWarehouses] = useState(null);
  const [loadError, setLoadError] = useState('');
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setLoadError('');
    Promise.all([listMyActiveWarehouses(controller.signal), listDestinations(controller.signal)])
      .then(([sources, destinations]) => setWarehouses({ sources, destinations }))
      .catch((err) => {
        if (err.name !== 'AbortError') setLoadError(describeTransferError(err).message);
      });
    return () => controller.abort();
  }, [attempt]);

  const noSource = warehouses?.sources.length === 0;
  const noDestination = warehouses && !noSource && warehouses.destinations.length < 2;

  return (
    <AppLayout>
      <Link className="back-link" to="/transfers">
        Quay lại danh sách phiếu chuyển
      </Link>
      <div className="page-head">
        <div>
          <h1 className="page-head__title">Lập phiếu chuyển</h1>
          <p className="page-head__lead">
            Phiếu được lưu thành bản nháp, chưa trừ tồn kho và không giữ chỗ hàng. Kho đi bị trừ khi bạn xác nhận xuất.
          </p>
        </div>
      </div>

      {loadError && (
        <div className="alert alert--action" role="alert">
          <p>{loadError}</p>
          <button type="button" className="btn btn--secondary" onClick={() => setAttempt((n) => n + 1)}>
            Tải lại
          </button>
        </div>
      )}
      {!warehouses && !loadError && <p className="message">Đang tải danh sách kho…</p>}
      {noSource && (
        <p className="message" role="status">
          Bạn chưa được phân vào kho nào đang hoạt động nên chưa lập phiếu được. Hãy liên hệ Admin để được phân kho.
        </p>
      )}
      {noDestination && (
        <p className="message" role="status">
          Công ty chưa có kho nào khác đang hoạt động để chuyển hàng tới.
        </p>
      )}
      {warehouses && !noSource && !noDestination && <CreateForm {...warehouses} />}
    </AppLayout>
  );
}

function CreateForm({ sources, destinations }) {
  const navigate = useNavigate();
  const [fromId, setFromId] = useState(sources.length === 1 ? String(sources[0].id) : '');
  const [toId, setToId] = useState('');
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  const form = useDocumentForm(emptyValues(null), [], () => ({
    ...(fromId ? {} : { fromWarehouseId: 'Vui lòng chọn kho đi' }),
    ...(toId ? {} : { toWarehouseId: 'Vui lòng chọn kho đến' }),
  }));

  function changeSource(id) {
    setFromId(id);
    form.clearError('fromWarehouseId');
    // Kho đến không được trùng kho đi (FR-001)
    if (id === toId) setToId('');
  }

  async function save() {
    setError('');
    if (!form.validate()) {
      setError('Phiếu có chỗ chưa hợp lệ. Xem lỗi ở từng ô rồi lưu lại.');
      return;
    }
    setSaving(true);
    const { documentDate, note, lines } = form.content;
    try {
      const created = await createTransfer({
        fromWarehouseId: Number(fromId),
        toWarehouseId: Number(toId),
        documentDate,
        note,
        lines,
      });
      navigate(`/transfers/${created.id}`, {
        replace: true,
        state: { notice: `Đã lưu phiếu nháp ${created.code}. Kiểm lại số lượng rồi xác nhận xuất để hàng rời kho.` },
      });
    } catch (err) {
      const described = describeTransferError(err);
      form.showErrors(described);
      setError(described.message);
      setSaving(false);
    }
  }

  return (
    <DocumentForm
      form={form}
      linesTitle="Hàng chuyển"
      stockWarehouseId={fromId}
      busy={saving}
      onSubmit={save}
      feedback={
        error && (
          <p className="alert" role="alert">
            {error}
          </p>
        )
      }
      extraFields={
        <>
          <WarehouseSelect
            id="transfer-from"
            label="Kho đi"
            hint="Hàng được lấy từ kho này. Chỉ gồm các kho bạn được phân."
            placeholder={sources.length > 1 ? 'Chọn kho đi' : ''}
            warehouses={sources}
            value={fromId}
            onChange={changeSource}
            error={form.errors.fromWarehouseId}
            disabled={saving}
          />
          <WarehouseSelect
            id="transfer-to"
            label="Kho đến"
            hint="Nhân viên ở kho này sẽ xác nhận nhận hàng."
            placeholder="Chọn kho đến"
            warehouses={destinations.filter((w) => String(w.id) !== fromId)}
            value={toId}
            onChange={(id) => {
              setToId(id);
              form.clearError('toWarehouseId');
            }}
            error={form.errors.toWarehouseId}
            disabled={saving}
          />
        </>
      }
      actions={
        <button type="submit" className="btn btn--primary" disabled={saving}>
          {saving ? 'Đang lưu…' : 'Lưu phiếu nháp'}
        </button>
      }
    />
  );
}

function WarehouseSelect({ id, label, hint, placeholder, warehouses, value, onChange, error, disabled }) {
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <select
        id={id}
        value={value}
        disabled={disabled}
        aria-invalid={error ? 'true' : undefined}
        aria-describedby={error ? `${id}-error` : `${id}-hint`}
        onChange={(event) => onChange(event.target.value)}
      >
        {placeholder && <option value="">{placeholder}</option>}
        {warehouses.map((w) => (
          <option key={w.id} value={w.id}>
            {w.code}, {w.name}
          </option>
        ))}
      </select>
      <p id={`${id}-hint`} className="field__hint">
        {hint}
      </p>
      {error && (
        <p id={`${id}-error`} className="field__error" role="alert">
          {error}
        </p>
      )}
    </div>
  );
}
