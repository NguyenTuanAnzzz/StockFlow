import { Fragment, useRef, useState } from 'react';
import { SkuCell } from '../../shared/components/documents/LineEditor.jsx';
import { formatNumber } from '../../shared/components/documents/format.js';
import LossFields from './LossFields.jsx';
import StepFailure from './StepFailure.jsx';
import { describeTransferError, receiveTransfer } from './transfersApi.js';

const LINES_INVALID = 'Có dòng chưa hợp lệ. Xem lỗi ở từng dòng rồi xác nhận lại.';

const emptyDraft = (line) => ({ quantity: String(line.quantity), reason: '', note: '' });

/** Số thực nhận đã gõ, hoặc null nếu không phải số nguyên từ 0 đến số đã chuyển (FR-017). */
function readQuantity(draft, line) {
  const text = draft.quantity.trim();
  return /^\d+$/.test(text) && Number(text) <= line.quantity ? Number(text) : null;
}

/** { field, message } của ô sai đầu tiên trên dòng, hoặc null. */
function checkLine(draft, line) {
  const quantity = readQuantity(draft, line);
  if (quantity === null) {
    return { field: 'quantity', message: `Số thực nhận là số nguyên từ 0 đến ${formatNumber(line.quantity)}` };
  }
  if (quantity === line.quantity) return null;
  if (!draft.reason) return { field: 'reason', message: 'Chọn lý do nhận thiếu' };
  if (draft.reason === 'OTHER' && !draft.note.trim()) {
    return { field: 'note', message: 'Lý do khác phải kèm ghi chú' };
  }
  return null;
}

/** Dòng nhận đủ không gửi lý do và ghi chú, kể cả khi người dùng đã chọn trước lúc sửa lại số (FR-018). */
function toRequestLine(draft, line) {
  const receivedQuantity = readQuantity(draft, line);
  const body = { skuId: line.skuId, receivedQuantity };
  return receivedQuantity === line.quantity
    ? body
    : { ...body, lossReason: draft.reason, lossNote: draft.note.trim() || null };
}

function confirmQuestion(transfer, sent) {
  const arriving = sent.filter((line) => line.receivedQuantity > 0).length;
  const losses = transfer.lines.map((line, index) => line.quantity - sent[index].receivedQuantity).filter(Boolean);
  const lossTotal = losses.reduce((sum, loss) => sum + loss, 0);
  return [
    `Xác nhận đã nhận hàng của phiếu ${transfer.code}?`,
    arriving > 0
      ? `Tồn ở ${transfer.toWarehouse.name} sẽ tăng theo ${arriving} dòng hàng.`
      : `Không nhận được hàng nào, nên tồn ở ${transfer.toWarehouse.name} không đổi.`,
    ...(lossTotal > 0 ? [`Hao hụt tổng cộng ${formatNumber(lossTotal)}, ở ${losses.length} dòng hàng.`] : []),
    'Không hoàn tác được: mỗi phiếu chỉ nhận một lần.',
  ].join('\n');
}

/**
 * T034, T037: bảng hàng của phiếu đang chuyển, người của kho đến đếm rồi xác nhận ngay trên bảng. Số thực nhận điền sẵn
 * bằng số đã chuyển, nên nhận đủ thì chỉ cần bấm nút; dòng nhận thiếu mở thêm ô lý do và ghi chú.
 */
export default function ReceiveForm({ transfer, onStart, onReceived, onReload }) {
  const { lines } = transfer;
  const [drafts, setDrafts] = useState(() => lines.map(emptyDraft));
  // Vị trí dòng → { field, message }; lỗi từ server không có field
  const [lineErrors, setLineErrors] = useState({});
  const [failure, setFailure] = useState(null);
  const [busy, setBusy] = useState(false);
  // Khóa ngay trong lúc xử lý cú bấm; state chỉ khóa được nút sau lần vẽ kế tiếp
  const locked = useRef(false);
  // `${vị trí dòng}.${field}` → ô nhập, để đưa con trỏ tới ô sai đầu tiên
  const inputs = useRef({});

  const inputRef = (index, field) => (node) => {
    inputs.current[`${index}.${field}`] = node;
  };

  function change(index, changes) {
    setDrafts((prev) => prev.map((draft, i) => (i === index ? { ...draft, ...changes } : draft)));
    setLineErrors((prev) => ({ ...prev, [index]: undefined }));
  }

  async function submit(event) {
    event.preventDefault();
    if (locked.current) return;
    onStart();
    setFailure(null);

    const errors = {};
    lines.forEach((line, index) => {
      const error = checkLine(drafts[index], line);
      if (error) errors[index] = error;
    });
    setLineErrors(errors);
    const firstError = Object.keys(errors)[0];
    if (firstError !== undefined) {
      setFailure({ message: LINES_INVALID });
      inputs.current[`${firstError}.${errors[firstError].field}`]?.focus();
      return;
    }

    const sent = lines.map((line, index) => toRequestLine(drafts[index], line));
    if (!window.confirm(confirmQuestion(transfer, sent))) return;

    locked.current = true;
    setBusy(true);
    try {
      onReceived(await receiveTransfer(transfer.id, sent));
    } catch (err) {
      const described = describeTransferError(err);
      setLineErrors(
        Object.fromEntries(Object.entries(described.lineErrors).map(([index, message]) => [index, { message }])),
      );
      setFailure(err.code === 'VALIDATION_FAILED' ? { ...described, message: LINES_INVALID } : described);
      setBusy(false);
    } finally {
      locked.current = false;
    }
  }

  return (
    <form className="section section--spaced" aria-labelledby="receive-title" noValidate onSubmit={submit}>
      <div className="section__head">
        <div>
          <h2 id="receive-title" className="panel__title">
            Nhận hàng vào {transfer.toWarehouse.name}
          </h2>
          <p className="field__hint">
            Đếm hàng rồi đối chiếu từng dòng. Dòng nào thiếu thì sửa số thực nhận và chọn lý do.
          </p>
        </div>
      </div>
      <div className="table-wrap">
        <table className="data-table line-table">
          <caption className="sr-only">Số thực nhận từng dòng hàng của phiếu {transfer.code}</caption>
          <thead>
            <tr>
              <th scope="col">Hàng</th>
              <th scope="col" className="cell-number">
                Đã chuyển
              </th>
              <th scope="col">Thực nhận</th>
            </tr>
          </thead>
          <tbody>
            {lines.map((line, index) => {
              const draft = drafts[index];
              const received = readQuantity(draft, line);
              const isShort = received !== null && received < line.quantity;
              const error = lineErrors[index];
              // Lỗi của ô lý do và ghi chú hiện ngay dưới ô đó, các lỗi khác hiện dưới tên hàng
              const rowError = error && error.field !== 'reason' && error.field !== 'note' ? error.message : '';
              const errorId = `receive-${line.skuId}-error`;
              return (
                <Fragment key={line.skuId}>
                  <tr className={isShort ? 'line-row--short' : undefined}>
                    <td>
                      <SkuCell line={line} />
                      {rowError && (
                        <p id={errorId} className="field__error line-error">
                          {rowError}
                        </p>
                      )}
                    </td>
                    <td className="cell-number">
                      {formatNumber(line.quantity)} {line.unit}
                    </td>
                    <td>
                      <div className="field line-quantity">
                        <input
                          ref={inputRef(index, 'quantity')}
                          type="text"
                          inputMode="numeric"
                          autoComplete="off"
                          maxLength={9}
                          value={draft.quantity}
                          disabled={busy}
                          aria-label={`Số thực nhận ${line.skuCode}, đơn vị ${line.unit}`}
                          aria-invalid={rowError ? 'true' : undefined}
                          aria-describedby={rowError ? errorId : undefined}
                          onChange={(event) => change(index, { quantity: event.target.value })}
                        />
                        <span>{line.unit}</span>
                      </div>
                    </td>
                  </tr>
                  {isShort && (
                    <tr>
                      <td colSpan={3}>
                        <LossFields
                          line={line}
                          missing={line.quantity - received}
                          reason={draft.reason}
                          note={draft.note}
                          error={error}
                          disabled={busy}
                          onChange={(changes) => change(index, changes)}
                          reasonRef={inputRef(index, 'reason')}
                          noteRef={inputRef(index, 'note')}
                        />
                      </td>
                    </tr>
                  )}
                </Fragment>
              );
            })}
          </tbody>
        </table>
      </div>
      <StepFailure failure={failure} onReload={onReload} />
      <div className="form__actions document-actions">
        <button type="submit" className="btn btn--primary" disabled={busy}>
          {busy ? 'Đang xác nhận…' : 'Xác nhận nhận hàng'}
        </button>
      </div>
    </form>
  );
}
