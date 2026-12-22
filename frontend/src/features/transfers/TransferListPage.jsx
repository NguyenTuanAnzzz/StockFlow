import { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import { describeDocumentListError } from '../../shared/api/documentsApi.js';
import AppLayout from '../../shared/components/AppLayout.jsx';
import { formatDateTime, formatDay, formatNumber, personName } from '../../shared/components/documents/format.js';
import '../../shared/components/documents/documents.css';
import { withChanges } from '../../shared/listParams.js';
import { useAuth } from '../auth/AuthContext.jsx';
import TransferFilters from './TransferFilters.jsx';
import TransferStatus from './TransferStatus.jsx';
import { listFilterWarehouses, listTransfers } from './transfersApi.js';

// T028, T049: danh sách phiếu chuyển, mới nhất trước. Server chỉ trả phiếu người dùng được xem (FR-009).
// Bộ lọc nằm trên URL; trang chi tiết nhận lại địa chỉ này để nút quay lại không làm mất bộ lọc.
const PAGE_SIZE = 20;
const SEARCH_DELAY_MS = 300;
const NO_FILTERS = {
  q: '',
  fromWarehouseId: '',
  toWarehouseId: '',
  status: '',
  hasLoss: '',
  from: '',
  to: '',
};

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
  const filters = Object.fromEntries(Object.keys(NO_FILTERS).map((name) => [name, params.get(name) ?? '']));
  const { q, fromWarehouseId, toWarehouseId, status, hasLoss, from, to } = filters;
  const filtered = Object.values(filters).some(Boolean);
  const rangeInvalid = Boolean(from && to && from > to);

  const [search, setSearch] = useState(q);
  const [warehouses, setWarehouses] = useState(null);
  const [warehousesFailed, setWarehousesFailed] = useState(false);
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [refresh, setRefresh] = useState(0);
  // Trang chi tiết gửi kèm khi vừa xóa phiếu
  const [notice, setNotice] = useState(location.state?.notice ?? '');
  const searchRef = useRef(null);

  // Bỏ khỏi lịch sử để tải lại trang không hiện lại thông báo cũ
  useEffect(() => {
    if (location.state?.notice) navigate(`${location.pathname}${location.search}`, { replace: true, state: null });
  }, [location, navigate]);

  useEffect(() => {
    const controller = new AbortController();
    setWarehousesFailed(false);
    listFilterWarehouses(controller.signal)
      .then(setWarehouses)
      .catch((err) => {
        if (err.name !== 'AbortError') setWarehousesFailed(true);
      });
    return () => controller.abort();
  }, [refresh]);

  // Bấm Quay lại đổi q trên URL: ô tìm theo kịp. Giữ dấu cách cuối mà người dùng đang gõ dở.
  useEffect(() => {
    setSearch((prev) => (prev.trim() === q ? prev : q));
  }, [q]);

  // Chờ 300 ms sau lần gõ cuối mới tìm. replace để mỗi lần gõ không thành một mục lịch sử.
  useEffect(() => {
    const next = search.trim();
    if (next === q) return undefined;
    const timer = setTimeout(() => setParams(withChanges(params, { q: next, page: 0 }), { replace: true }), SEARCH_DELAY_MS);
    return () => clearTimeout(timer);
  }, [search, q, params, setParams]);

  useEffect(() => {
    if (rangeInvalid) {
      setLoading(false);
      return undefined;
    }
    const controller = new AbortController();
    setLoading(true);
    setError('');
    listTransfers(
      { q, fromWarehouseId, toWarehouseId, status, hasLoss, from, to, page, size: PAGE_SIZE },
      controller.signal,
    )
      .then(setResult)
      .catch((err) => {
        if (err.name === 'AbortError') return;
        // Bỏ kết quả cũ: phiếu của bộ lọc trước nằm dưới bộ lọc mới dễ bị đọc nhầm
        setResult(null);
        setError(describeDocumentListError(err));
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [q, fromWarehouseId, toWarehouseId, status, hasLoss, from, to, page, rangeInvalid, refresh]);

  function change(changes, options) {
    setNotice('');
    setParams(withChanges(params, { page: 0, ...changes }), options);
  }

  function clearFilters() {
    setSearch('');
    change(NO_FILTERS);
    // Nút vừa bấm biến mất, đưa con trỏ về chỗ còn dùng được
    searchRef.current?.focus();
  }

  // Enter tìm ngay, không chờ
  function handleSubmit(event) {
    event.preventDefault();
    if (search.trim() !== q) change({ q: search.trim() }, { replace: true });
  }

  const goTo = (next) => change({ page: next });
  const transfers = rangeInvalid ? [] : (result?.content ?? []);
  const pastEnd = result?.totalElements > 0;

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

      <TransferFilters
        filters={filters}
        filtered={filtered}
        rangeInvalid={rangeInvalid}
        warehouses={warehouses}
        search={search}
        searchRef={searchRef}
        onSearchChange={setSearch}
        onSubmit={handleSubmit}
        onChange={change}
        onClear={clearFilters}
      />

      {((error && !rangeInvalid) || warehousesFailed) && (
        <div className="alert alert--action" role="alert">
          <p>{error || 'Chưa tải được danh sách kho để lọc.'}</p>
          <button type="button" className="btn btn--secondary" onClick={() => setRefresh((r) => r + 1)}>
            Tải lại
          </button>
        </div>
      )}

      {loading && !result && <p className="message">Đang tải danh sách phiếu…</p>}

      {result && !rangeInvalid && transfers.length === 0 && (
        <p className="message" role="status">
          {describeEmpty({ pastEnd, filtered, canCreate })}{' '}
          {pastEnd && (
            <button type="button" className="link-button" onClick={() => goTo(0)}>
              Về trang đầu
            </button>
          )}
          {!pastEnd && filtered && (
            <button type="button" className="link-button" onClick={clearFilters}>
              Bỏ lọc để xem mọi phiếu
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
                      {t.lossTotal > 0 && <span className="cell-loss">Hao hụt {formatNumber(t.lossTotal)}</span>}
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

function describeEmpty({ pastEnd, filtered, canCreate }) {
  if (pastEnd) return 'Trang này không còn phiếu nào.';
  if (filtered) return 'Không có phiếu chuyển nào khớp với bộ lọc.';
  if (canCreate) return 'Chưa có phiếu chuyển nào. Bấm "Lập phiếu chuyển" khi cần đưa hàng sang kho khác.';
  return 'Chưa có phiếu chuyển nào. Phiếu do Nhân viên kho lập sẽ hiện ở đây.';
}
