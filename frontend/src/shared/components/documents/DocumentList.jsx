import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import AppLayout from '../AppLayout.jsx';
import {
  DOCUMENT_STATUS_LABELS,
  REASON_LABELS,
  describeDocumentListError,
  listDocuments,
} from '../../api/documentsApi.js';
import { listReadableWarehouses } from '../../api/lookupsApi.js';
import { withChanges } from '../../listParams.js';
import { formatDateTime, formatDay, formatNumber, personName } from './format.js';
import './documents.css';

const PAGE_SIZE = 20;
const SEARCH_DELAY_MS = 300;
const NO_FILTERS = { q: '', warehouseId: '', status: '', from: '', to: '', page: 0 };

export function DocumentStatus({ status }) {
  return (
    <span className={`status${status === 'CANCELLED' ? ' status--inactive' : ''}`}>
      {DOCUMENT_STATUS_LABELS[status] ?? status}
    </span>
  );
}

/**
 * Danh sách phiếu một loại, mới nhất trước. Server chỉ trả phiếu của các kho người dùng được xem.
 * Bộ lọc nằm trên URL; trang chi tiết nhận lại địa chỉ này để nút quay lại không làm mất bộ lọc.
 */
export default function DocumentList({ kind, basePath, title, lead, reasonLabel, noun, createLabel, emptyMessage }) {
  const location = useLocation();
  const navigate = useNavigate();
  const [params, setParams] = useSearchParams();
  const q = params.get('q') ?? '';
  const warehouseId = params.get('warehouseId') ?? '';
  const status = params.get('status') ?? '';
  const from = params.get('from') ?? '';
  const to = params.get('to') ?? '';
  const page = Math.max(Number.parseInt(params.get('page') ?? '0', 10) || 0, 0);
  const filtered = Boolean(q || warehouseId || status || from || to);
  const rangeInvalid = Boolean(from && to && from > to);

  const [search, setSearch] = useState(q);
  const [notice, setNotice] = useState(location.state?.notice ?? '');
  const [warehouses, setWarehouses] = useState(null);
  const [warehousesFailed, setWarehousesFailed] = useState(false);
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [refresh, setRefresh] = useState(0);

  // Thông báo "đã xóa phiếu" chỉ hiện một lần, tải lại trang thì không hiện nữa
  useEffect(() => {
    if (location.state?.notice) navigate(`${location.pathname}${location.search}`, { replace: true, state: null });
  }, [location, navigate]);

  useEffect(() => {
    const controller = new AbortController();
    setWarehousesFailed(false);
    listReadableWarehouses(controller.signal)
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
    listDocuments({ kind, q, warehouseId, status, from, to, page, size: PAGE_SIZE }, controller.signal)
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
  }, [kind, q, warehouseId, status, from, to, page, rangeInvalid, refresh]);

  function change(changes, options) {
    setNotice('');
    setParams(withChanges(params, { page: 0, ...changes }), options);
  }

  function clearFilters() {
    setSearch('');
    change(NO_FILTERS);
  }

  // Enter tìm ngay, không chờ
  function handleSubmit(event) {
    event.preventDefault();
    if (search.trim() !== q) change({ q: search.trim() }, { replace: true });
  }

  const goTo = (next) => change({ page: next });
  const documents = rangeInvalid ? [] : (result?.content ?? []);
  // Kho trên URL không nằm trong danh sách (bị gỡ khỏi kho, liên kết cũ): vẫn hiện để biết đang lọc theo gì
  const unknownWarehouse = warehouseId && warehouses && !warehouses.some((w) => String(w.id) === warehouseId);

  return (
    <AppLayout>
      <div className="page-head">
        <div>
          <h1 className="page-head__title">{title}</h1>
          <p className="page-head__lead">{lead}</p>
        </div>
        {createLabel && (
          <Link className="btn btn--primary" to={`${basePath}/new`}>
            {createLabel}
          </Link>
        )}
      </div>

      {notice && (
        <p className="success" role="status">
          {notice}
        </p>
      )}

      <form className="filters document-filters" role="search" onSubmit={handleSubmit}>
        <div className="field document-filters__search">
          <label htmlFor="document-search">Tìm theo số phiếu</label>
          <input
            id="document-search"
            type="search"
            autoComplete="off"
            value={search}
            onChange={(event) => setSearch(event.target.value)}
            placeholder={kind === 'RECEIPT' ? 'Ví dụ: PN-000012' : 'Ví dụ: PX-000012'}
          />
        </div>
        <div className="field">
          <label htmlFor="document-warehouse">Kho</label>
          <select
            id="document-warehouse"
            value={warehouseId}
            onChange={(event) => change({ warehouseId: event.target.value })}
          >
            <option value="">Mọi kho</option>
            {unknownWarehouse && <option value={warehouseId}>Kho không xem được</option>}
            {(warehouses ?? []).map((w) => (
              <option key={w.id} value={w.id}>
                {w.code} · {w.name}
              </option>
            ))}
          </select>
        </div>
        <div className="field">
          <label htmlFor="document-status">Trạng thái</label>
          <select id="document-status" value={status} onChange={(event) => change({ status: event.target.value })}>
            <option value="">Mọi trạng thái</option>
            {Object.entries(DOCUMENT_STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>
                {label}
              </option>
            ))}
          </select>
        </div>
        <div className="field">
          <label htmlFor="document-from">Ngày trên phiếu, từ</label>
          <input
            id="document-from"
            type="date"
            value={from}
            onChange={(event) => change({ from: event.target.value })}
          />
        </div>
        <div className="field">
          <label htmlFor="document-to">Đến hết ngày</label>
          <input
            id="document-to"
            type="date"
            value={to}
            onChange={(event) => change({ to: event.target.value })}
            aria-invalid={rangeInvalid ? 'true' : undefined}
            aria-describedby={rangeInvalid ? 'document-to-error' : undefined}
          />
        </div>
        {filtered && (
          <button type="button" className="link-button" onClick={clearFilters}>
            Bỏ lọc
          </button>
        )}
      </form>
      {rangeInvalid && (
        <p id="document-to-error" className="field__error document-range-error" role="alert">
          Ngày kết thúc phải từ ngày bắt đầu trở đi.
        </p>
      )}

      {((error && !rangeInvalid) || warehousesFailed) && (
        <div className="alert alert--action" role="alert">
          <p>{error || 'Chưa tải được danh sách kho để lọc.'}</p>
          <button type="button" className="btn btn--secondary" onClick={() => setRefresh((r) => r + 1)}>
            Tải lại
          </button>
        </div>
      )}

      {loading && !result && <p className="message">Đang tải danh sách phiếu…</p>}

      {result && !rangeInvalid && documents.length === 0 && (
        <p className="message" role="status">
          {describeEmpty({ pastEnd: result.totalElements > 0, filtered, noun, emptyMessage })}{' '}
          {result.totalElements > 0 && (
            <button type="button" className="link-button" onClick={() => goTo(0)}>
              Về trang đầu
            </button>
          )}
        </p>
      )}

      {documents.length > 0 && (
        <>
          <div className="table-wrap" aria-busy={loading}>
            <table className="data-table data-table--wide">
              <caption className="sr-only">{title}, mới nhất trước</caption>
              <thead>
                <tr>
                  <th scope="col">Số phiếu</th>
                  <th scope="col">Trạng thái</th>
                  <th scope="col">Kho</th>
                  <th scope="col">{reasonLabel}</th>
                  <th scope="col">Ngày</th>
                  <th scope="col" className="cell-number">
                    Số dòng
                  </th>
                  <th scope="col">Người tạo</th>
                </tr>
              </thead>
              <tbody>
                {documents.map((d) => (
                  <tr key={d.id}>
                    <td className="nowrap">
                      <Link
                        className="row-link"
                        to={`${basePath}/${d.id}`}
                        state={{ listPath: `${basePath}${location.search}` }}
                      >
                        {d.code}
                      </Link>
                    </td>
                    <td>
                      <DocumentStatus status={d.status} />
                      {d.confirmedBy && <span className="cell-note">{personName(d.confirmedBy)}</span>}
                    </td>
                    <td>
                      <span className="code">{d.warehouse.code}</span>
                      <span className="cell-sub">{d.warehouse.name}</span>
                    </td>
                    <td>
                      {REASON_LABELS[d.reason] ?? d.reason}
                      {d.supplier && <span className="cell-sub">{d.supplier.name}</span>}
                    </td>
                    <td className="nowrap">{formatDay(d.documentDate)}</td>
                    <td className="cell-number">{formatNumber(d.lineCount)}</td>
                    <td>
                      {personName(d.createdBy)}
                      <span className="cell-note">{formatDateTime(d.createdAt)}</span>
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
                Trang {result.page + 1} / {result.totalPages} · {formatNumber(result.totalElements)} {noun}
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

function describeEmpty({ pastEnd, filtered, noun, emptyMessage }) {
  if (pastEnd) return 'Trang này không còn phiếu nào.';
  if (filtered) return `Không có ${noun} nào khớp với bộ lọc. Thử bỏ bớt điều kiện.`;
  return emptyMessage;
}
