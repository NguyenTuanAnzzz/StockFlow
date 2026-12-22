import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import AppLayout from '../../shared/components/AppLayout.jsx';
import { SkuCell } from '../../shared/components/documents/LineEditor.jsx';
import { formatDateTime, formatDay, formatNumber, personName } from '../../shared/components/documents/format.js';
import '../../shared/components/documents/documents.css';
import ReceivedLines from './ReceivedLines.jsx';
import ReceiveForm from './ReceiveForm.jsx';
import ReturnForm from './ReturnForm.jsx';
import StepFailure from './StepFailure.jsx';
import TransferStatus from './TransferStatus.jsx';
import { describeTransferError, getTransfer, shipTransfer } from './transfersApi.js';

// T028: chi tiết phiếu chuyển. Nút nào hiện là theo canShip... của server, vì quyền phụ thuộc đầu kho và trạng thái.
export default function TransferDetailPage() {
  const { id } = useParams();
  const location = useLocation();
  const navigate = useNavigate();
  const [transfer, setTransfer] = useState(null);
  const [loadError, setLoadError] = useState('');
  const [notice, setNotice] = useState(location.state?.notice ?? '');
  // Lỗi của lần xác nhận gần nhất; lineErrors tính theo thứ tự dòng trên phiếu
  const [failure, setFailure] = useState(null);
  // Danh sách gửi kèm địa chỉ đang xem; mở thẳng trang này thì không có
  const [listPath] = useState(location.state?.listPath ?? '/transfers');

  useEffect(() => {
    if (location.state?.notice) navigate(location.pathname, { replace: true, state: null });
  }, [location, navigate]);

  const load = useCallback(
    (signal) =>
      getTransfer(id, signal)
        .then((data) => {
          setTransfer(data);
          setLoadError('');
          setFailure(null);
        })
        .catch((err) => {
          if (err.name === 'AbortError') return;
          setTransfer(null);
          setLoadError(describeTransferError(err).message);
        }),
    [id],
  );

  // Tới từ cuối form lập phiếu: về đầu trang để thấy số phiếu và thông báo
  useEffect(() => {
    window.scrollTo(0, 0);
  }, [id]);

  useEffect(() => {
    const controller = new AbortController();
    setTransfer(null);
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  function reload() {
    setNotice('');
    return load();
  }

  return (
    <AppLayout>
      <Link className="back-link" to={listPath}>
        Quay lại danh sách phiếu chuyển
      </Link>

      {loadError && (
        <div className="alert alert--action" role="alert">
          <p>{loadError}</p>
          <button type="button" className="btn btn--secondary" onClick={reload}>
            Tải lại
          </button>
        </div>
      )}
      {!transfer && !loadError && <p className="message message--spaced">Đang tải phiếu…</p>}

      {transfer && (
        <>
          <div className="page-head">
            <div>
              <h1 className="page-head__title">{transfer.code}</h1>
              <p className="page-head__lead">
                <TransferStatus status={transfer.status} /> · Từ {transfer.fromWarehouse.name} đến{' '}
                {transfer.toWarehouse.name}
              </p>
            </div>
          </div>

          {notice && (
            <p className="success" role="status">
              {notice}
            </p>
          )}

          <Facts transfer={transfer} />
          {transfer.canReceive ? (
            <ReceiveForm
              key={transfer.id}
              transfer={transfer}
              onStart={() => setNotice('')}
              onReceived={(next) => {
                setTransfer(next);
                setNotice(receivedNotice(next));
                window.scrollTo(0, 0);
              }}
              onReload={reload}
            />
          ) : transfer.status === 'RECEIVED' ? (
            <ReceivedLines transfer={transfer} />
          ) : (
            <Lines transfer={transfer} errors={failure?.lineErrors ?? {}} />
          )}

          {transfer.canShip && (
            <ShipAction
              transfer={transfer}
              failure={failure}
              onStart={() => {
                setNotice('');
                setFailure(null);
              }}
              onFailed={setFailure}
              onShipped={(next) => {
                setTransfer(next);
                setNotice(
                  `Đã xác nhận xuất. Tồn ở ${next.fromWarehouse.name} đã giảm, hàng đang trên đường tới ${next.toWarehouse.name}.`,
                );
                window.scrollTo(0, 0);
              }}
              onReload={reload}
            />
          )}

          {transfer.canReturn && (
            <ReturnForm
              key={`return-${transfer.id}`}
              transfer={transfer}
              onStart={() => setNotice('')}
              onReturned={(next) => {
                setTransfer(next);
                setNotice(`Đã nhận lại hàng. Tồn ở ${next.fromWarehouse.name} đã cộng lại đủ số đã chuyển.`);
                window.scrollTo(0, 0);
              }}
              onReload={reload}
            />
          )}

          <History transfer={transfer} />
        </>
      )}
    </AppLayout>
  );
}

function receivedNotice({ lines, toWarehouse }) {
  const stock = lines.some((line) => line.receivedQuantity > 0)
    ? `Đã nhận hàng. Tồn ở ${toWarehouse.name} đã tăng theo số thực nhận.`
    : `Đã xác nhận không nhận được hàng nào. Tồn ở ${toWarehouse.name} không đổi.`;
  const lossTotal = lines.reduce((sum, line) => sum + line.lossQuantity, 0);
  return lossTotal > 0 ? `${stock} Hao hụt tổng cộng ${formatNumber(lossTotal)}.` : stock;
}

function Facts({ transfer }) {
  return (
    <section className="panel panel--wide" aria-labelledby="facts-title">
      <h2 id="facts-title" className="panel__title">
        Thông tin phiếu
      </h2>
      <dl className="facts">
        <dt>Kho đi</dt>
        <dd>
          {transfer.fromWarehouse.name} (<span className="code">{transfer.fromWarehouse.code}</span>)
        </dd>
        <dt>Kho đến</dt>
        <dd>
          {transfer.toWarehouse.name} (<span className="code">{transfer.toWarehouse.code}</span>)
        </dd>
        <dt>Ngày trên phiếu</dt>
        <dd>{formatDay(transfer.documentDate)}</dd>
        <dt>Ghi chú</dt>
        <dd className="pre-line">{transfer.note || <span className="muted">Không có</span>}</dd>
        {transfer.returnReason && (
          <>
            <dt>Lý do trả về</dt>
            <dd className="pre-line">{transfer.returnReason}</dd>
          </>
        )}
      </dl>
    </section>
  );
}

/** Tồn ở kho đi chỉ có khi phiếu còn nháp, vì sau đó người của kho đến cũng xem được phiếu (FR-012, FR-016). */
function Lines({ transfer, errors }) {
  const showStock = transfer.status === 'DRAFT';
  return (
    <section className="section section--spaced" aria-labelledby="lines-title">
      <div className="section__head">
        <h2 id="lines-title" className="panel__title">
          Hàng chuyển
        </h2>
      </div>
      {transfer.lines.length === 0 ? (
        <p className="message">Phiếu chưa có dòng hàng nào.</p>
      ) : (
        <div className="table-wrap">
          <table className="data-table line-table">
            <caption className="sr-only">Các dòng hàng trên phiếu {transfer.code}</caption>
            <thead>
              <tr>
                <th scope="col">Hàng</th>
                <th scope="col" className="cell-number">
                  Số lượng
                </th>
                {showStock && (
                  <th scope="col" className="cell-number">
                    Tồn ở kho đi
                  </th>
                )}
              </tr>
            </thead>
            <tbody>
              {transfer.lines.map((line, index) => (
                <tr key={line.skuId}>
                  <td>
                    <SkuCell line={line} />
                    {errors[index] && <p className="field__error line-error">{errors[index]}</p>}
                  </td>
                  <td className="cell-number">
                    {formatNumber(line.quantity)} {line.unit}
                  </td>
                  {showStock && (
                    <td className="cell-number muted">
                      {formatNumber(line.stockQuantity)} {line.unit}
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}

function ShipAction({ transfer, failure, onStart, onFailed, onShipped, onReload }) {
  const [busy, setBusy] = useState(false);
  // Khóa ngay trong lúc xử lý cú bấm; state chỉ khóa được nút sau lần vẽ kế tiếp
  const locked = useRef(false);

  async function ship() {
    if (locked.current) return;
    onStart();
    if (transfer.lines.length === 0) {
      onFailed(describeTransferError({ code: 'DOCUMENT_EMPTY' }));
      return;
    }
    const question = [
      `Xác nhận xuất phiếu ${transfer.code}?`,
      `Tồn ở ${transfer.fromWarehouse.name} sẽ giảm theo ${transfer.lines.length} dòng hàng.`,
      'Không hoàn tác được: phiếu đã xuất thì không sửa hay xóa được nữa.',
    ];
    if (!window.confirm(question.join('\n'))) return;

    locked.current = true;
    setBusy(true);
    try {
      onShipped(await shipTransfer(transfer.id, transfer.version));
    } catch (err) {
      onFailed(describeTransferError(err));
      setBusy(false);
    } finally {
      locked.current = false;
    }
  }

  return (
    <>
      <StepFailure failure={failure} onReload={onReload} />
      <div className="form__actions document-actions">
        <button type="button" className="btn btn--primary" disabled={busy} onClick={ship}>
          {busy ? 'Đang xác nhận…' : 'Xác nhận xuất'}
        </button>
      </div>
    </>
  );
}

/** Ai làm bước nào, lúc nào (FR-006). */
function History({ transfer }) {
  const steps = [
    ['Tạo', transfer.createdBy, transfer.createdAt],
    ['Sửa gần nhất', transfer.updatedBy, transfer.updatedAt],
    ['Xác nhận xuất', transfer.shippedBy, transfer.shippedAt],
    ['Xác nhận nhận', transfer.receivedBy, transfer.receivedAt],
    ['Nhận lại hàng', transfer.returnedBy, transfer.returnedAt],
    ['Hủy', transfer.cancelledBy, transfer.cancelledAt],
  ].filter(([, , at]) => at);
  return (
    <section className="panel panel--wide document-history" aria-labelledby="history-title">
      <h2 id="history-title" className="panel__title">
        Quá trình xử lý
      </h2>
      <dl className="facts">
        {steps.map(([label, who, at]) => (
          <div key={label} className="facts__row">
            <dt>{label}</dt>
            <dd>
              {personName(who)}, {formatDateTime(at)}
            </dd>
          </div>
        ))}
      </dl>
    </section>
  );
}
