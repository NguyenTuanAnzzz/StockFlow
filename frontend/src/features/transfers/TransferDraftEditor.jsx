import { useEffect, useRef, useState } from 'react';
import TextField from '../../shared/components/TextField.jsx';
import { useDocumentForm, valuesOf } from '../../shared/components/documents/useDocumentForm.js';
import TransferForm from './TransferForm.jsx';
import { describeTransferError, listDestinations, shipTransfer, updateTransfer } from './transfersApi.js';

/**
 * T045: sửa phiếu chuyển nháp và xác nhận xuất (US5, US1). Đang sửa dở mà xác nhận xuất thì lưu trước.
 * onSaved(phiếu): đã lưu, vẫn là nháp. onShipped(phiếu): đã xuất.
 */
export default function TransferDraftEditor({ transfer, onStart, onSaved, onShipped, onReload }) {
  const { fromWarehouse, toWarehouse } = transfer;
  const form = useDocumentForm(valuesOf(transfer), transfer.lines);
  const [toId, setToId] = useState(String(toWarehouse.id));
  const [destinations, setDestinations] = useState(null);
  const [destinationsFailed, setDestinationsFailed] = useState(false);
  const [attempt, setAttempt] = useState(0);
  const [failure, setFailure] = useState(null);
  const [savedNotice, setSavedNotice] = useState('');
  const [busy, setBusy] = useState('');
  // Khóa ngay trong lúc xử lý cú bấm; state chỉ khóa được nút sau lần vẽ kế tiếp
  const locked = useRef(false);

  useEffect(() => {
    const controller = new AbortController();
    setDestinationsFailed(false);
    listDestinations(controller.signal)
      .then(setDestinations)
      .catch((err) => {
        if (err.name !== 'AbortError') setDestinationsFailed(true);
      });
    return () => controller.abort();
  }, [attempt]);

  const dirty = form.dirty || toId !== String(toWarehouse.id);
  const options = destinationOptions(destinations, toWarehouse);

  async function exclusively(action) {
    if (locked.current) return;
    locked.current = true;
    try {
      await action();
    } finally {
      locked.current = false;
      setBusy('');
    }
  }

  function fail(err, prefix = '') {
    const described = describeTransferError(err);
    form.showErrors(described);
    setFailure({ ...described, message: prefix + described.message });
  }

  function readyToSend() {
    onStart();
    setFailure(null);
    setSavedNotice('');
    if (form.validate()) return true;
    setFailure({ message: 'Phiếu có chỗ chưa hợp lệ. Xem lỗi ở từng ô rồi thử lại.' });
    return false;
  }

  async function sendChanges() {
    const { documentDate, note, lines } = form.content;
    const saved = await updateTransfer(transfer.id, {
      toWarehouseId: Number(toId),
      documentDate,
      note,
      lines,
      version: transfer.version,
    });
    form.accept(saved);
    onSaved(saved);
    return saved;
  }

  async function save() {
    if (!readyToSend()) return;
    setBusy('save');
    try {
      await sendChanges();
      setSavedNotice('Đã lưu phiếu nháp.');
    } catch (err) {
      fail(err);
    }
  }

  async function ship() {
    if (!readyToSend()) return;
    const lineCount = form.content.lines.length;
    if (lineCount === 0) {
      setFailure(describeTransferError({ code: 'DOCUMENT_EMPTY' }));
      return;
    }
    const destination = options.find((w) => String(w.id) === toId);
    const question = [
      `Xác nhận xuất phiếu ${transfer.code}?`,
      `Tồn ở ${fromWarehouse.name} sẽ giảm theo ${lineCount} dòng hàng, hàng chuyển tới ${destination.name}.`,
      dirty ? 'Thay đổi chưa lưu sẽ được lưu trước.' : '',
      'Không hoàn tác được: phiếu đã xuất thì không sửa hay xóa được nữa.',
    ];
    if (!window.confirm(question.filter(Boolean).join('\n'))) return;

    setBusy('ship');
    let savedFirst = false;
    try {
      let current = transfer;
      if (dirty) {
        current = await sendChanges();
        savedFirst = true;
      }
      onShipped(await shipTransfer(current.id, current.version));
    } catch (err) {
      fail(err, savedFirst ? 'Đã lưu thay đổi nhưng chưa xác nhận xuất được. ' : '');
    }
  }

  const feedback = failure ? (
    <div className="alert alert--action" role="alert">
      <p>{failure.message}</p>
      {failure.stale && (
        <button type="button" className="btn btn--secondary" onClick={onReload}>
          Tải lại
        </button>
      )}
    </div>
  ) : (
    savedNotice && (
      <p className="success" role="status">
        {savedNotice}
      </p>
    )
  );

  return (
    <>
      {destinationsFailed && (
        <div className="alert alert--action" role="alert">
          <p>Chưa tải được danh sách kho nên chưa đổi được kho đến. Các phần khác vẫn sửa được.</p>
          <button type="button" className="btn btn--secondary" onClick={() => setAttempt((n) => n + 1)}>
            Tải lại danh sách kho
          </button>
        </div>
      )}
      <TransferForm
        form={form}
        sourceId={String(fromWarehouse.id)}
        sourceField={
          <TextField
            id="transfer-from"
            label="Kho đi"
            hint="Không đổi được sau khi lập phiếu. Cần chuyển từ kho khác thì lập phiếu mới."
            value={`${fromWarehouse.code}, ${fromWarehouse.name}`}
            onChange={() => {}}
            readOnly
          />
        }
        destinations={options}
        toId={toId}
        onToChange={setToId}
        busy={Boolean(busy)}
        onSubmit={() => exclusively(save)}
        feedback={feedback}
        actions={
          <>
            <button type="button" className="btn btn--primary" disabled={Boolean(busy)} onClick={() => exclusively(ship)}>
              {busy === 'ship' ? 'Đang xác nhận…' : 'Xác nhận xuất'}
            </button>
            <button type="submit" className="btn btn--secondary" disabled={Boolean(busy) || !dirty}>
              {busy === 'save' ? 'Đang lưu…' : 'Lưu nháp'}
            </button>
          </>
        }
      />
    </>
  );
}

/** Kho đến đang ghi trên phiếu luôn có trong danh sách, kể cả khi chưa tải xong hoặc kho đó đã ngừng. */
function destinationOptions(destinations, current) {
  if (!destinations) return [current];
  if (destinations.some((w) => w.id === current.id)) return destinations;
  return [{ ...current, closed: true }, ...destinations];
}
