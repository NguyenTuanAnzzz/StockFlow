import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import AppLayout from '../AppLayout.jsx';
import { createDocument, describeDocumentError } from '../../api/documentsApi.js';
import { listMyActiveWarehouses } from '../../api/lookupsApi.js';
import DocumentForm from './DocumentForm.jsx';
import { emptyValues, useDocumentForm } from './useDocumentForm.js';

/**
 * Trang lập phiếu, dùng cho phiếu nhập và phiếu xuất. Lưu thành phiếu nháp rồi xác nhận ở trang chi tiết.
 * showStock: hiện tồn hiện tại của từng SKU ở kho đang chọn (FR-019).
 * text: câu chữ riêng, gồm backLabel, title, lead, warehouseLabel, linesTitle, saved(document).
 */
export default function DocumentCreate(props) {
  const { basePath, text } = props;
  const [warehouses, setWarehouses] = useState(null);
  const [loadError, setLoadError] = useState('');
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setLoadError('');
    listMyActiveWarehouses(controller.signal)
      .then(setWarehouses)
      .catch((err) => {
        if (err.name !== 'AbortError') setLoadError(describeDocumentError(err).message);
      });
    return () => controller.abort();
  }, [attempt]);

  return (
    <AppLayout>
      <Link className="back-link" to={basePath}>
        {text.backLabel}
      </Link>
      <div className="page-head">
        <div>
          <h1 className="page-head__title">{text.title}</h1>
          <p className="page-head__lead">{text.lead}</p>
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
      {!warehouses && !loadError && <p className="message">Đang tải các kho của bạn…</p>}
      {warehouses?.length === 0 && (
        <p className="message" role="status">
          Bạn chưa được phân vào kho nào đang hoạt động nên chưa lập phiếu được. Hãy liên hệ Admin để được phân kho.
        </p>
      )}
      {warehouses?.length > 0 && <CreateForm {...props} warehouses={warehouses} />}
    </AppLayout>
  );
}

function CreateForm({ kind, basePath, initialReason, Fields, validateFields, showStock = false, text, warehouses }) {
  const navigate = useNavigate();
  const [warehouseId, setWarehouseId] = useState(warehouses.length === 1 ? String(warehouses[0].id) : '');
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  const form = useDocumentForm(emptyValues(initialReason), [], (values) => ({
    ...validateFields?.(values),
    ...(warehouseId ? {} : { warehouseId: 'Vui lòng chọn kho' }),
  }));

  async function save() {
    setError('');
    if (!form.validate()) {
      setError('Phiếu có chỗ chưa hợp lệ. Xem lỗi ở từng ô rồi lưu lại.');
      return;
    }
    setSaving(true);
    try {
      const created = await createDocument({ kind, warehouseId: Number(warehouseId), ...form.content });
      navigate(`${basePath}/${created.id}`, { replace: true, state: { notice: text.saved(created) } });
    } catch (err) {
      const described = describeDocumentError(err);
      form.showErrors(described);
      setError(described.message);
      setSaving(false);
    }
  }

  return (
    <DocumentForm
      form={form}
      Fields={Fields}
      linesTitle={text.linesTitle}
      stockWarehouseId={showStock ? warehouseId : undefined}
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
        <div className="field document-fields__full">
          <label htmlFor="document-warehouse">{text.warehouseLabel}</label>
          <select
            id="document-warehouse"
            value={warehouseId}
            disabled={saving}
            aria-invalid={form.errors.warehouseId ? 'true' : undefined}
            aria-describedby={form.errors.warehouseId ? 'document-warehouse-error' : 'document-warehouse-hint'}
            onChange={(event) => {
              setWarehouseId(event.target.value);
              form.clearError('warehouseId');
            }}
          >
            {warehouses.length > 1 && <option value="">Chọn kho</option>}
            {warehouses.map((w) => (
              <option key={w.id} value={w.id}>
                {w.code}, {w.name}
              </option>
            ))}
          </select>
          <p id="document-warehouse-hint" className="field__hint">
            Không đổi được kho sau khi lưu.
          </p>
          {form.errors.warehouseId && (
            <p id="document-warehouse-error" className="field__error" role="alert">
              {form.errors.warehouseId}
            </p>
          )}
        </div>
      }
      actions={
        <button type="submit" className="btn btn--primary" disabled={saving}>
          {saving ? 'Đang lưu…' : 'Lưu phiếu nháp'}
        </button>
      }
    />
  );
}
