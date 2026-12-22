import { useRef, useState } from 'react';
import './documents.css';

/**
 * Hai cách bỏ một phiếu nháp (nhập, xuất hoặc chuyển). Nói rõ khác nhau ở đâu ngay cạnh nút, vì cả hai đều không hoàn tác
 * được. onCancel, onDelete gọi API rồi cập nhật trang; describeError chuyển lỗi của server thành { message, stale }.
 */
export default function DiscardDraft({ code, onCancel, onDelete, describeError, onReload }) {
  const [busy, setBusy] = useState('');
  const [error, setError] = useState(null);
  // Khóa ngay trong lúc xử lý cú bấm; state chỉ khóa được nút sau lần vẽ kế tiếp
  const locked = useRef(false);

  async function run(name, question, action) {
    if (locked.current || !window.confirm(question.join('\n'))) return;
    locked.current = true;
    setBusy(name);
    setError(null);
    try {
      await action();
    } catch (err) {
      setError(describeError(err));
      setBusy('');
    } finally {
      locked.current = false;
    }
  }

  const cancel = () =>
    run(
      'cancel',
      [
        `Hủy phiếu ${code}?`,
        'Phiếu được giữ lại theo bản đã lưu gần nhất, ai có quyền vẫn xem được.',
        'Phiếu đã hủy thì không sửa, xác nhận hay xóa được nữa.',
      ],
      onCancel,
    );

  const remove = () =>
    run(
      'delete',
      [`Xóa hẳn phiếu ${code}?`, 'Phiếu và các dòng hàng trên phiếu sẽ mất, không lấy lại được.'],
      onDelete,
    );

  return (
    <section className="panel panel--wide discard" aria-labelledby="discard-title">
      <h2 id="discard-title" className="panel__title">
        Không dùng phiếu này nữa
      </h2>
      {error && (
        <div className="alert alert--action" role="alert">
          <p>{error.message}</p>
          {error.stale && (
            <button type="button" className="btn btn--secondary" onClick={onReload}>
              Tải lại
            </button>
          )}
        </div>
      )}
      <div className="discard__choice">
        <p id="cancel-help">
          Hủy thì phiếu vẫn còn trong danh sách với trạng thái Đã hủy, để sau này tra lại được.
        </p>
        <button
          type="button"
          className="btn btn--secondary"
          aria-describedby="cancel-help"
          disabled={Boolean(busy)}
          onClick={cancel}
        >
          {busy === 'cancel' ? 'Đang hủy…' : 'Hủy phiếu'}
        </button>
      </div>
      <div className="discard__choice">
        <p id="delete-help">Xóa thì phiếu mất hẳn. Hợp khi lập nhầm; số phiếu này không được dùng lại.</p>
        <button
          type="button"
          className="btn btn--danger"
          aria-describedby="delete-help"
          disabled={Boolean(busy)}
          onClick={remove}
        >
          {busy === 'delete' ? 'Đang xóa…' : 'Xóa phiếu'}
        </button>
      </div>
    </section>
  );
}
