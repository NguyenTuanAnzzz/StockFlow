import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import AppLayout from '../../shared/components/AppLayout.jsx';
import { formatDateTime, formatDay, formatNumber, personName } from '../../shared/components/documents/format.js';
import '../../shared/components/documents/documents.css';
import { withChanges } from '../../shared/listParams.js';
import { useAuth } from '../auth/AuthContext.jsx';
import TransferStatus from './TransferStatus.jsx';
import { describeTransferError, listTransfers } from './transfersApi.js';

// T028: danh sách phiếu chuyển, mới nhất trước. Server chỉ trả phiếu người dùng được xem (FR-009).
const PAGE_SIZE = 20;

const LEADS = {
  ADMIN: 'Phiếu chuyển giữa mọi kho.',
  MANAGER: 'Phiếu chuyển đi từ các kho bạn phụ trách, và phiếu đã xuất tới các kho đó.',
  STAFF: 'Phiếu chuyển đi từ các kho bạn được phân, và phiếu đã xuất tới các kho đó.',
};

function WarehouseCell({ warehouse }) {
  return (
    <>
      <span className="code">{warehouse.code}</span>
      <span className="cell-sub">{warehouse.name}</span>
    </>
  );
}

export default function TransferListPage() {
  const { user } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();
  const [params, setParams] = useSearchParams();
  const page = Math.max(Number.parseInt(params.get('page') ?? '0', 10) || 0, 0);
  const canCreate = user.role === 'STAFF';

  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [refresh, setRefresh] = useState(0);
  // Trang chi tiết gửi kèm khi vừa xóa phiếu
  const [notice] = useState(location.state?.notice ?? '');

  // Bỏ khỏi lịch sử để tải lại trang không hiện lại thông báo cũ
  useEffect(() => {
    if (location.state?.notice) navigate(`${location.pathname}${location.search}`, { replace: true, state: null });
  }, [location, navigate]);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError('');
    listTransfers({ page, size: PAGE_SIZE }, controller.signal)
      .then(setResult)
      .catch((err) => {
        if (err.name === 'AbortError') return;
        setResult(null);
        setError(describeTransferError(err).message);
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [page, refresh]);

  const goTo = (next) => setParams(withChanges(params, { page: next }));
  const transfers = result?.content ?? [];

  return (
    <AppLayout>
      <div className="page-head">
        <div>
          <h1 className="page-head__title">Chuyển kho</h1>
          <p className="page-head__lead">{LEADS[user.role]}</p>
        </div>
        {canCreate && (
          <Link className="btn btn--primary" to="/transfers/new">
            Lập phiếu chuyển
          </Link>
        )}
      </div>

      {notice && (
        <p className="success" role="status">
          {notice}
        </p>
      )}

      {error && (
        <div className="alert alert--action" role="alert">
          <p>{error}</p>
          <button type="button" className="btn btn--secondary" onClick={() => setRefresh((r) => r + 1)}>
            Tải lại
          </button>
        </div>
      )}

      {loading && !result && <p className="message">Đang tải danh sách phiếu…</p>}

      {result && transfers.length === 0 && (
        <p className="message" role="status">
          {describeEmpty(result.totalElements > 0, canCreate)}{' '}
          {result.totalElements > 0 && (
            <button type="button" className="link-button" onClick={() => goTo(0)}>
              Về trang đầu
            </button>
          )}
        </p>
      )}

      {transfers.length > 0 && (
        <>
          <div className="table-wrap" aria-busy={loading}>
            <table className="data-table data-table--wide">
              <caption className="sr-only">Phiếu chuyển kho, mới nhất trước</caption>
              <thead>
                <tr>
                  <th scope="col">Số phiếu</th>
                  <th scope="col">Trạng thái</th>
                  <th scope="col">Kho đi</th>
                  <th scope="col">Kho đến</th>
                  <th scope="col">Ngày</th>
                  <th scope="col" className="cell-number">
                    Số dòng
                  </th>
                  <th scope="col">Người tạo</th>
                </tr>
              </thead>
              <tbody>
                {transfers.map((t) => (
                  <tr key={t.id}>
                    <td className="nowrap">
                      <Link
                        className="row-link"
                        to={`/transfers/${t.id}`}
                        state={{ listPath: `/transfers${location.search}` }}
                      >
                        {t.code}
                      </Link>
                    </td>
                    <td className="nowrap">
                      <TransferStatus status={t.status} />
                      {t.shippedAt && <span className="cell-note">Xuất {formatDateTime(t.shippedAt)}</span>}
                    </td>
                    <td>
                      <WarehouseCell warehouse={t.fromWarehouse} />
                    </td>
                    <td>
                      <WarehouseCell warehouse={t.toWarehouse} />
                    </td>
                    <td className="nowrap">{formatDay(t.documentDate)}</td>
                    <td className="cell-number">{formatNumber(t.lineCount)}</td>
                    <td>
                      {personName(t.createdBy)}
                      <span className="cell-note">{formatDateTime(t.createdAt)}</span>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {result.totalPages > 1 && (
            <nav className="pager" aria-label="Phân trang">
              <button
                type="button"
                className="btn btn--secondary"
                disabled={page === 0 || loading}
                onClick={() => goTo(page - 1)}
              >
                Trang trước
              </button>
              <p>
                Trang {result.page + 1} / {result.totalPages} · {formatNumber(result.totalElements)} phiếu chuyển
              </p>
              <button
                type="button"
                className="btn btn--secondary"
                disabled={page + 1 >= result.totalPages || loading}
                onClick={() => goTo(page + 1)}
              >
                Trang sau
              </button>
            </nav>
          )}
        </>
      )}
    </AppLayout>
  );
}

function describeEmpty(pastEnd, canCreate) {
  if (pastEnd) return 'Trang này không còn phiếu nào.';
  if (canCreate) return 'Chưa có phiếu chuyển nào. Bấm "Lập phiếu chuyển" khi cần đưa hàng sang kho khác.';
  return 'Chưa có phiếu chuyển nào. Phiếu do Nhân viên kho lập sẽ hiện ở đây.';
}
