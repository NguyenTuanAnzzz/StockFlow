import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { createCompensation, describeDocumentError, documentPagePath } from '../../api/documentsApi.js';
import DocumentForm from './DocumentForm.jsx';
import { SkuCell } from './LineEditor.jsx';
import { formatNumber } from './format.js';
import { emptyValues, useDocumentForm } from './useDocumentForm.js';

/** Phiếu bù ngược chiều phiếu gốc (FR-025). */
const compensationNoun = (original) => (original.kind === 'RECEIPT' ? 'phiếu xuất' : 'phiếu nhập');

/**
 * Cuối trang của một phiếu đã xác nhận: nút lập phiếu bù, bấm thì mở form ngay tại chỗ để vẫn nhìn được phiếu gốc.
 */
export default function CompensationSection({ original }) {
  const [open, setOpen] = useState(false);
  const buttonRef = useRef(null);
  const wasOpen = useRef(false);

  // Đóng form thì nút vừa bấm biến mất, trả con trỏ về nút mở
  useEffect(() => {
    if (wasOpen.current && !open) buttonRef.current?.focus();
    wasOpen.current = open;
  }, [open]);

  const nothingLeft = original.lines.every((line) => line.compensatedQuantity >= line.quantity);

  if (open) return <CompensationForm original={original} onClose={() => setOpen(false)} />;
  return (
    <section className="section section--spaced" aria-labelledby="compensation-title">
      <h2 id="compensation-title" className="panel__title">
        Phiếu này ghi sai?
      </h2>
      {nothingLeft ? (
        <p className="panel__text">Mọi dòng hàng trên phiếu đã được bù hết, không còn gì để bù thêm.</p>
      ) : (
        <>
          <p className="panel__text">
            Phiếu đã xác nhận thì không sửa được. Lập {compensationNoun(original)} bù để trả lại phần ghi thừa.
          </p>
          <button ref={buttonRef} type="button" className="btn btn--secondary" onClick={() => setOpen(true)}>
            Tạo phiếu bù
          </button>
        </>
      )}
    </section>
  );
}

function CompensationForm({ original, onClose }) {
  const navigate = useNavigate();
  const form = useDocumentForm(emptyValues('COMPENSATION'), [], undefined, original.lines);
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  // Khóa ngay trong lúc xử lý cú bấm; state chỉ khóa được nút sau lần vẽ kế tiếp
  const locked = useRef(false);
  const titleRef = useRef(null);

  useEffect(() => {
    titleRef.current?.focus();
  }, []);

  async function save() {
    if (locked.current) return;
    setError('');
    if (!form.validate()) {
      setError('Phiếu có chỗ chưa hợp lệ. Xem lỗi ở từng ô rồi lưu lại.');
      return;
    }
    if (form.content.lines.length === 0) {
      setError('Nhập số lượng cho ít nhất một mặt hàng cần bù.');
      return;
    }
    locked.current = true;
    setSaving(true);
    try {
      const created = await createCompensation(original.id, form.content);
      navigate(documentPagePath(created), {
        state: { notice: `Đã lưu phiếu bù ${created.code} ở dạng nháp. Tồn kho chỉ đổi khi bạn xác nhận phiếu này.` },
      });
    } catch (err) {
      const described = describeDocumentError(err);
      form.showErrors(described);
      setError(described.message);
      setSaving(false);
      locked.current = false;
    }
  }

  function close() {
    if (form.dirty && !window.confirm('Bỏ những gì vừa nhập cho phiếu bù này?')) return;
    onClose();
  }

  return (
    <section className="section section--spaced" aria-labelledby="compensation-title">
      <h2 id="compensation-title" ref={titleRef} tabIndex={-1} className="panel__title">
        Lập phiếu bù cho {original.code}
      </h2>
      <p className="panel__text">
        Phiếu bù là {compensationNoun(original)} ở cùng kho. Chỉ nhập số lượng ở những dòng ghi thừa.
      </p>
      <DocumentForm
        form={form}
        infoTitle="Thông tin phiếu bù"
        linesTitle="Hàng cần bù"
        lineEditor={
          <CompensationLines form={form} issuing={original.kind === 'RECEIPT'} disabled={saving} />
        }
        busy={saving}
        onSubmit={save}
        feedback={
          error && (
            <p className="alert" role="alert">
              {error}
            </p>
          )
        }
        actions={
          <>
            <button type="submit" className="btn btn--primary" disabled={saving}>
              {saving ? 'Đang lưu…' : 'Lưu phiếu bù nháp'}
            </button>
            <button type="button" className="btn btn--secondary" disabled={saving} onClick={close}>
              Không bù nữa
            </button>
          </>
        }
      />
    </section>
  );
}

/**
 * Các dòng của phiếu gốc kèm ô số lượng bù. Không có ô tìm SKU, vì phiếu bù chỉ chứa hàng có trên phiếu gốc (FR-026).
 * issuing: phiếu bù là phiếu xuất, nên số bù còn bị giới hạn bởi tồn hiện tại.
 * Số quá lớn chỉ được nhắc chứ không chặn: phiếu nháp lưu được, server kiểm lại lúc xác nhận.
 */
export function CompensationLines({ form, issuing, disabled }) {
  const bodyRef = useRef(null);

  function changeQuantity(skuId, quantity) {
    form.setLines((prev) => prev.map((line) => (line.skuId === skuId ? { ...line, quantity, error: '' } : line)));
  }

  /** Enter xuống ô kế tiếp, để nhập liền tay mà không lưu nhầm khi chưa xong. */
  function focusNext(event) {
    if (event.key !== 'Enter') return;
    event.preventDefault();
    const inputs = [...bodyRef.current.querySelectorAll('input')];
    inputs[inputs.indexOf(event.currentTarget) + 1]?.focus();
  }

  function warningFor(line, remaining) {
    if (line.error) return '';
    if (Number(line.quantity) > remaining) return 'Lớn hơn số còn bù được, chỉ lưu nháp được.';
    if (issuing && Number(line.quantity) > line.stockQuantity) return 'Lớn hơn tồn hiện tại, chỉ lưu nháp được.';
    return '';
  }

  return (
    <div className="table-wrap">
      <table className="data-table line-table">
        <caption className="sr-only">Số lượng cần bù của từng mặt hàng trên phiếu gốc</caption>
        <thead>
          <tr>
            <th scope="col">Hàng</th>
            <th scope="col" className="cell-number">
              Còn bù được
            </th>
            <th scope="col">Số lượng bù</th>
          </tr>
        </thead>
        <tbody ref={bodyRef}>
          {form.lines.map((line) => {
            const remaining = Math.max(line.originalQuantity - line.compensatedQuantity, 0);
            const warning = warningFor(line, remaining);
            const messageId = `line-${line.skuId}-message`;
            // Phiếu nháp cũ có thể còn số lượng ở dòng đã bù hết, khi đó vẫn cần ô nhập để xóa đi
            const nothingLeft = remaining === 0 && line.quantity === '';
            return (
              <tr key={line.skuId}>
                <td>
                  <SkuCell line={line} />
                  <span className="cell-note">
                    Phiếu gốc {formatNumber(line.originalQuantity)}, đã bù {formatNumber(line.compensatedQuantity)}
                    {issuing && `, tồn hiện tại ${formatNumber(line.stockQuantity)}`}
                  </span>
                  {line.error && (
                    <p id={messageId} className="field__error line-error">
                      {line.error}
                    </p>
                  )}
                  {warning && (
                    <p id={messageId} className="line-warning">
                      {warning}
                    </p>
                  )}
                </td>
                <td className="cell-number">
                  <strong>{formatNumber(remaining)}</strong> {line.unit}
                </td>
                <td>
                  {nothingLeft ? (
                    <span className="muted">Đã bù hết</span>
                  ) : (
                    <div className="field line-quantity">
                      <input
                        type="text"
                        inputMode="numeric"
                        autoComplete="off"
                        maxLength={9}
                        value={line.quantity}
                        disabled={disabled}
                        aria-label={`Số lượng bù ${line.skuCode}, đơn vị ${line.unit}`}
                        aria-invalid={line.error ? 'true' : undefined}
                        aria-describedby={line.error || warning ? messageId : undefined}
                        onChange={(event) => changeQuantity(line.skuId, event.target.value)}
                        onKeyDown={focusNext}
                      />
                      <span>{line.unit}</span>
                    </div>
                  )}
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}
