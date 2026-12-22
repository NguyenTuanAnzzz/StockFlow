import { useRef, useState } from 'react';
import { SkuCell } from '../../shared/components/documents/LineEditor.jsx';
import { formatNumber } from '../../shared/components/documents/format.js';
import StepFailure from './StepFailure.jsx';
import { describeTransferError, receiveTransfer } from './transfersApi.js';

/** Câu lỗi của một dòng, rỗng nếu hợp lệ (FR-017). */
function checkQuantity(text, line) {
  const value = text.trim();
  if (!/^\d+$/.test(value) || Number(value) > line.quantity) {
    return `Số thực nhận là số nguyên từ 0 đến ${formatNumber(line.quantity)}`;
  }
  if (Number(value) < line.quantity) {
    // TODO T037: thay bằng ô lý do và ghi chú hao hụt
    return `Hiện chỉ xác nhận được khi nhận đủ ${formatNumber(line.quantity)} ${line.unit}`;
  }
  return '';
}

/**
 * T034: bảng hàng của phiếu đang chuyển, người của kho đến đếm rồi xác nhận ngay trên bảng. Số thực nhận điền sẵn bằng số
 * đã chuyển, nên nhận đủ thì chỉ cần bấm nút.
 */
export default function ReceiveForm({ transfer, onStart, onReceived, onReload }) {
  const { lines } = transfer;
  const [quantities, setQuantities] = useState(() => lines.map((line) => String(line.quantity)));
  const [lineErrors, setLineErrors] = useState({});
  const [failure, setFailure] = useState(null);
  const [busy, setBusy] = useState(false);
  // Khóa ngay trong lúc xử lý cú bấm; state chỉ khóa được nút sau lần vẽ kế tiếp
  const locked = useRef(false);
  const inputs = useRef([]);

  function change(index, value) {
    setQuantities((prev) => prev.map((old, i) => (i === index ? value : old)));
    setLineErrors((prev) => ({ ...prev, [index]: undefined }));
  }

  async function submit(event) {
    event.preventDefault();
    if (locked.current) return;
    onStart();
    setFailure(null);

    const errors = {};
    lines.forEach((line, index) => {
      const error = checkQuantity(quantities[index], line);
      if (error) errors[index] = error;
    });
    setLineErrors(errors);
    const firstError = Object.keys(errors)[0];
    if (firstError !== undefined) {
      setFailure({ message: 'Số thực nhận có chỗ chưa hợp lệ. Xem lỗi ở từng dòng.' });
      inputs.current[firstError]?.focus();
      return;
    }

    const question = [
      `Xác nhận đã nhận hàng của phiếu ${transfer.code}?`,
      `Tồn ở ${transfer.toWarehouse.name} sẽ tăng theo ${lines.length} dòng hàng.`,
      'Không hoàn tác được: mỗi phiếu chỉ nhận một lần.',
    ];
    if (!window.confirm(question.join('\n'))) return;

    locked.current = true;
    setBusy(true);
    try {
      onReceived(
        await receiveTransfer(
          transfer.id,
          lines.map((line, index) => ({ skuId: line.skuId, receivedQuantity: Number(quantities[index]) })),
        ),
      );
    } catch (err) {
      const described = describeTransferError(err);
      setLineErrors(described.lineErrors);
      setFailure(described);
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
            Nhận hàng
          </h2>
          <p className="field__hint">Đếm hàng rồi đối chiếu từng dòng trước khi xác nhận.</p>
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
              const errorId = `receive-${line.skuId}-error`;
              const error = lineErrors[index];
              return (
                <tr key={line.skuId}>
                  <td>
                    <SkuCell line={line} />
                    {error && (
                      <p id={errorId} className="field__error line-error">
                        {error}
                      </p>
                    )}
                  </td>
                  <td className="cell-number">
                    {formatNumber(line.quantity)} {line.unit}
                  </td>
                  <td>
                    <div className="field line-quantity">
                      <input
                        ref={(node) => {
                          inputs.current[index] = node;
                        }}
                        type="text"
                        inputMode="numeric"
                        autoComplete="off"
                        maxLength={9}
                        value={quantities[index]}
                        disabled={busy}
                        aria-label={`Số thực nhận ${line.skuCode}, đơn vị ${line.unit}`}
                        aria-invalid={error ? 'true' : undefined}
                        aria-describedby={error ? errorId : undefined}
                        onChange={(event) => change(index, event.target.value)}
                      />
                      <span>{line.unit}</span>
                    </div>
                  </td>
                </tr>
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
