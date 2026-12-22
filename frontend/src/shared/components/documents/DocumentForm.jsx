import { useEffect, useRef } from 'react';
import TextField from '../TextField.jsx';
import { MAX_NOTE, reasonNeedsNote } from '../../api/documentsApi.js';
import LineEditor from './LineEditor.jsx';
import { todayInVietnam } from './format.js';
import './documents.css';

function noteHint(reason) {
  if (reason === 'COMPENSATION') return `Bắt buộc. Ghi phiếu gốc sai ở đâu, tối đa ${MAX_NOTE} ký tự.`;
  if (reasonNeedsNote(reason)) return `Bắt buộc với "Lý do khác", tối đa ${MAX_NOTE} ký tự.`;
  return `Không bắt buộc, tối đa ${MAX_NOTE} ký tự.`;
}

/**
 * Form của một phiếu, dùng cho cả tạo và sửa.
 * Fields: phần riêng của phiếu nhập hoặc phiếu xuất, phiếu bù không có. extraFields: ô chỉ có khi tạo (chọn kho).
 * lineEditor: bảng dòng hàng thay cho bảng chọn SKU tự do, dùng cho phiếu bù. actions: các nút cuối form.
 * feedback: lỗi hoặc kết quả, đặt sát các nút vì phiếu dài thì đầu trang đã trôi khỏi màn hình.
 * stockWarehouseId: có thì hiện tồn hiện tại ở kho đó; chuỗi rỗng là chưa chọn kho; bỏ trống là không hiện.
 */
export default function DocumentForm({
  form,
  Fields,
  supplier,
  extraFields,
  infoTitle = 'Thông tin phiếu',
  linesTitle,
  lineEditor,
  stockWarehouseId,
  busy,
  onSubmit,
  feedback,
  actions,
}) {
  const formRef = useRef(null);

  // Ô đang khóa không nhận con trỏ được, nên chờ gửi xong
  useEffect(() => {
    if (form.errorRound > 0 && !busy) formRef.current?.querySelector('[aria-invalid="true"]')?.focus();
  }, [form.errorRound, busy]);

  function handleSubmit(event) {
    event.preventDefault();
    if (!busy) onSubmit();
  }

  return (
    <form ref={formRef} noValidate onSubmit={handleSubmit}>
      <section className="panel panel--wide" aria-labelledby="document-info-title">
        <h2 id="document-info-title" className="panel__title">
          {infoTitle}
        </h2>
        <div className="document-fields">
          {extraFields}
          {Fields && (
            <Fields
              values={form.values}
              errors={form.errors}
              onChange={form.change}
              currentSupplier={supplier}
              disabled={busy}
            />
          )}
          <TextField
            id="document-date"
            label="Ngày trên phiếu"
            type="date"
            max={todayInVietnam()}
            value={form.values.documentDate}
            onChange={(documentDate) => form.change({ documentDate })}
            error={form.errors.documentDate}
            disabled={busy}
          />
          <div className="document-fields__full">
            <TextField
              id="document-note"
              label="Ghi chú"
              hint={noteHint(form.values.reason)}
              multiline
              rows={2}
              value={form.values.note}
              onChange={(note) => form.change({ note })}
              error={form.errors.note}
              disabled={busy}
            />
          </div>
        </div>
      </section>

      <section className="panel panel--wide" aria-labelledby="document-lines-title">
        <h2 id="document-lines-title" className="panel__title">
          {linesTitle}
        </h2>
        {lineEditor ?? (
          <LineEditor
            lines={form.lines}
            setLines={form.setLines}
            disabled={busy}
            stockWarehouseId={stockWarehouseId}
            stockRefreshKey={form.errorRound}
          />
        )}
        {form.errors.lines && (
          <p className="field__error" role="alert">
            {form.errors.lines}
          </p>
        )}
      </section>

      {feedback && <div className="document-feedback">{feedback}</div>}
      <div className="form__actions document-actions">{actions}</div>
    </form>
  );
}
