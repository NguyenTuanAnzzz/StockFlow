/** Lỗi của lần xác nhận gần nhất. Phiếu đã khác bản đang xem thì kèm nút "Tải lại". */
export default function StepFailure({ failure, onReload }) {
  if (!failure) return null;
  return (
    <div className="document-feedback">
      <div className="alert alert--action" role="alert">
        <p>{failure.message}</p>
        {failure.stale && (
          <button type="button" className="btn btn--secondary" onClick={onReload}>
            Tải lại
          </button>
        )}
      </div>
    </div>
  );
}
