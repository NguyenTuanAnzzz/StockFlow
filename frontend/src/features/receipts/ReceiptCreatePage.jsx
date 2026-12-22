import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { createDocument, describeDocumentError } from '../../shared/api/documentsApi.js';
import { listMyActiveWarehouses } from '../../shared/api/lookupsApi.js';
import AppLayout from '../../shared/components/AppLayout.jsx';
import DocumentForm from '../../shared/components/documents/DocumentForm.jsx';
import { emptyValues, useDocumentForm } from '../../shared/components/documents/useDocumentForm.js';
import ReceiptFields, { validateReceipt } from './ReceiptFields.jsx';

// T029: Nhân viên kho lập phiếu nhập. Lưu thành phiếu nháp rồi xác nhận ở trang chi tiết (US1).
export default function ReceiptCreatePage() {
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
      <Link className="back-link" to="/receipts">
        Quay lại danh sách phiếu nhập
      </Link>
      <div className="page-head">
        <div>
          <h1 className="page-head__title">Lập phiếu nhập</h1>
          <p className="page-head__lead">
            Phiếu được lưu thành bản nháp, chưa làm tăng tồn kho. Bạn hoặc đồng nghiệp cùng kho kiểm lại rồi xác nhận.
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
      {!warehouses && !loadError && <p className="message">Đang tải các kho của bạn…</p>}
      {warehouses?.length === 0 && (
        <p className="message" role="status">
          Bạn chưa được phân vào kho nào đang hoạt động nên chưa lập phiếu được. Hãy liên hệ Admin để được phân kho.
        </p>
      )}
      {warehouses?.length > 0 && <CreateForm warehouses={warehouses} />}
    </AppLayout>
  );
}

function CreateForm({ warehouses }) {
  const navigate = useNavigate();
  const [warehouseId, setWarehouseId] = useState(warehouses.length === 1 ? String(warehouses[0].id) : '');
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  const form = useDocumentForm(emptyValues('SUPPLIER'), [], (values) => ({
    ...validateReceipt(values),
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
      const created = await createDocument({ kind: 'RECEIPT', warehouseId: Number(warehouseId), ...form.content });
      navigate(`/receipts/${created.id}`, {
        replace: true,
        state: { notice: `Đã lưu phiếu nháp ${created.code}. Kiểm lại số lượng rồi xác nhận để tăng tồn kho.` },
      });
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
      Fields={ReceiptFields}
      linesTitle="Hàng nhập"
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
          <label htmlFor="receipt-warehouse">Nhập vào kho</label>
          <select
            id="receipt-warehouse"
            value={warehouseId}
            disabled={saving}
            aria-invalid={form.errors.warehouseId ? 'true' : undefined}
            aria-describedby={form.errors.warehouseId ? 'receipt-warehouse-error' : 'receipt-warehouse-hint'}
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
          <p id="receipt-warehouse-hint" className="field__hint">
            Không đổi được kho sau khi lưu.
          </p>
          {form.errors.warehouseId && (
            <p id="receipt-warehouse-error" className="field__error" role="alert">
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
