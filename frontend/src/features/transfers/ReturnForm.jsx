import { useRef, useState } from 'react';
import TextField from '../../shared/components/TextField.jsx';
import StepFailure from './StepFailure.jsx';
import { describeTransferError, MAX_RETURN_REASON, returnTransfer } from './transfersApi.js';

const REASON_REQUIRED = 'Ghi lý do nhận lại hàng';

/** T041: người của kho đi lấy lại toàn bộ hàng khi phiếu còn đang chuyển, bắt buộc ghi lý do (FR-021a, FR-021b). */
export default function ReturnForm({ transfer, onStart, onReturned, onReload }) {
  const { fromWarehouse, toWarehouse } = transfer;
  const [reason, setReason] = useState('');
  const [reasonError, setReasonError] = useState('');
  const [failure, setFailure] = useState(null);
  const [busy, setBusy] = useState(false);
  // Khóa ngay trong lúc xử lý cú bấm; state chỉ khóa được nút sau lần vẽ kế tiếp
  const locked = useRef(false);
  const reasonInput = useRef(null);

  async function submit(event) {
    event.preventDefault();
    if (locked.current) return;
    onStart();
    setFailure(null);
    if (!reason.trim()) {
      setReasonError(REASON_REQUIRED);
      reasonInput.current?.focus();
      return;
    }

    const question = [
      `Nhận lại toàn bộ hàng của phiếu ${transfer.code} về ${fromWarehouse.name}?`,
      `Tồn ở ${fromWarehouse.name} sẽ cộng lại đủ số đã chuyển, và ${toWarehouse.name} không nhận được phiếu này nữa.`,
      'Không hoàn tác được: muốn chuyển lại thì phải lập phiếu mới.',
    ];
    if (!window.confirm(question.join('\n'))) return;

    locked.current = true;
    setBusy(true);
    try {
      onReturned(await returnTransfer(transfer.id, reason.trim()));
    } catch (err) {
      const described = describeTransferError(err);
      const serverReasonError = described.fieldErrors.reason;
      if (serverReasonError) setReasonError(serverReasonError);
      else setFailure(described);
      setBusy(false);
    } finally {
      locked.current = false;
    }
  }

  return (
    <form className="panel panel--wide" aria-labelledby="return-title" noValidate onSubmit={submit}>
      <h2 id="return-title" className="panel__title">
        Nhận lại hàng về {fromWarehouse.name}
      </h2>
      <p>
        Chỉ dùng khi hàng chưa tới {toWarehouse.name} mà phải quay về. Toàn bộ số đã chuyển được cộng lại, không nhận
        lại từng phần.
      </p>
      <TextField
        id="return-reason"
        label="Lý do nhận lại"
        multiline
        rows={3}
        maxLength={MAX_RETURN_REASON}
        value={reason}
        disabled={busy}
        error={reasonError}
        inputRef={reasonInput}
        onChange={(value) => {
          setReason(value);
          setReasonError('');
        }}
      />
      <StepFailure failure={failure} onReload={onReload} />
      <div className="form__actions document-actions">
        <button type="submit" className="btn btn--danger" disabled={busy}>
          {busy ? 'Đang nhận lại…' : 'Nhận lại toàn bộ hàng'}
        </button>
      </div>
    </form>
  );
}
