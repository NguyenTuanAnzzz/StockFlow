import { useEffect, useState } from 'react';
import { REASON_LABELS } from '../../shared/api/documentsApi.js';
import { listActiveSuppliers } from '../../shared/api/lookupsApi.js';

// Phần riêng của phiếu nhập: loại nhập và nhà cung cấp (FR-014).
const REASONS = ['SUPPLIER', 'OPENING'];

export function validateReceipt(values) {
  return values.reason === 'SUPPLIER' && !values.supplierId ? { supplierId: 'Vui lòng chọn nhà cung cấp' } : {};
}

export default function ReceiptFields({ values, errors, onChange, currentSupplier, disabled }) {
  return (
    <>
      <div className="field">
        <label htmlFor="receipt-reason">Loại nhập</label>
        <select
          id="receipt-reason"
          value={values.reason}
          disabled={disabled}
          aria-invalid={errors.reason ? 'true' : undefined}
          aria-describedby={errors.reason ? 'receipt-reason-error' : 'receipt-reason-hint'}
          onChange={(event) => onChange({ reason: event.target.value, supplierId: '' })}
        >
          {REASONS.map((reason) => (
            <option key={reason} value={reason}>
              {REASON_LABELS[reason]}
            </option>
          ))}
        </select>
        <p id="receipt-reason-hint" className="field__hint">
          {values.reason === 'OPENING'
            ? 'Khai số hàng đang có khi bắt đầu dùng StockFlow. Chỉ dùng cho SKU chưa từng nhập, xuất ở kho này.'
            : 'Hàng mới mua về từ nhà cung cấp.'}
        </p>
        {errors.reason && (
          <p id="receipt-reason-error" className="field__error" role="alert">
            {errors.reason}
          </p>
        )}
      </div>
      {values.reason === 'SUPPLIER' && (
        <SupplierSelect
          value={values.supplierId}
          error={errors.supplierId}
          current={currentSupplier}
          disabled={disabled}
          onChange={(supplierId) => onChange({ supplierId })}
        />
      )}
    </>
  );
}

function SupplierSelect({ value, error, current, disabled, onChange }) {
  const [suppliers, setSuppliers] = useState(null);
  const [failed, setFailed] = useState(false);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setFailed(false);
    listActiveSuppliers(controller.signal)
      .then(setSuppliers)
      .catch((err) => {
        if (err.name !== 'AbortError') setFailed(true);
      });
    return () => controller.abort();
  }, [attempt]);

  // Nhà cung cấp trên phiếu có thể đã ngừng sử dụng: vẫn hiện để người dùng biết phiếu đang ghi ai
  const missingCurrent = suppliers && current && !suppliers.some((s) => s.id === current.id);
  const hint = suppliers?.length === 0 && 'Chưa có nhà cung cấp nào đang sử dụng. Quản lý kho thêm ở mục Nhà cung cấp.';

  return (
    <div className="field">
      <label htmlFor="receipt-supplier">Nhà cung cấp</label>
      <select
        id="receipt-supplier"
        value={value}
        disabled={disabled}
        aria-invalid={error ? 'true' : undefined}
        aria-describedby={error ? 'receipt-supplier-error' : undefined}
        onChange={(event) => onChange(event.target.value)}
      >
        <option value="">{suppliers || failed ? 'Chọn nhà cung cấp' : 'Đang tải nhà cung cấp…'}</option>
        {!suppliers && current && <option value={current.id}>{current.name}</option>}
        {missingCurrent && <option value={current.id}>{current.name} (ngừng sử dụng)</option>}
        {suppliers?.map((s) => (
          <option key={s.id} value={s.id}>
            {s.name}
          </option>
        ))}
      </select>
      {hint && <p className="field__hint">{hint}</p>}
      {failed && (
        <p className="field__error" role="alert">
          Chưa tải được danh sách nhà cung cấp.{' '}
          <button type="button" className="link-button" onClick={() => setAttempt((n) => n + 1)}>
            Tải lại
          </button>
        </p>
      )}
      {error && (
        <p id="receipt-supplier-error" className="field__error" role="alert">
          {error}
        </p>
      )}
    </div>
  );
}
