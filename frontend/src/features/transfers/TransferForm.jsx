import DocumentForm from '../../shared/components/documents/DocumentForm.jsx';

/**
 * Form của một phiếu chuyển, dùng cho cả lập và sửa nháp.
 * sourceField: ô kho đi, chọn được khi lập và chỉ đọc khi sửa. sourceId: kho đi đang chọn, để hiện tồn (FR-016).
 * form, busy, onSubmit, feedback, actions: như DocumentForm.
 */
export default function TransferForm({
  form,
  sourceField,
  sourceId,
  destinations,
  destinationPlaceholder,
  toId,
  onToChange,
  busy,
  ...rest
}) {
  return (
    <DocumentForm
      form={form}
      linesTitle="Hàng chuyển"
      stockWarehouseId={sourceId}
      busy={busy}
      extraFields={
        <>
          {sourceField}
          <WarehouseSelect
            id="transfer-to"
            label="Kho đến"
            hint="Nhân viên ở kho này sẽ xác nhận nhận hàng."
            placeholder={destinationPlaceholder}
            warehouses={destinations.filter((w) => String(w.id) !== sourceId)}
            value={toId}
            onChange={(id) => {
              onToChange(id);
              form.clearError('toWarehouseId');
            }}
            error={form.errors.toWarehouseId}
            disabled={busy}
          />
        </>
      }
      {...rest}
    />
  );
}

/** Kho có closed là kho đã ngừng nhưng đang ghi trên phiếu: vẫn hiện để người dùng biết mà đổi. */
export function WarehouseSelect({ id, label, hint, placeholder, warehouses, value, onChange, error, disabled }) {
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
            {w.closed ? ' (đã ngừng hoạt động)' : ''}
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
