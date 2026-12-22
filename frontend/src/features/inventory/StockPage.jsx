import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { listReadableWarehouses } from '../../shared/api/lookupsApi.js';
import AppLayout from '../../shared/components/AppLayout.jsx';
import { formatNumber } from '../../shared/components/documents/format.js';
import { withChanges } from '../../shared/listParams.js';
import { useAuth } from '../auth/AuthContext.jsx';
import { describeStockError, listStock } from './inventoryApi.js';
import './inventory.css';

// T034: tồn kho hiện tại, mọi vai trò xem trong phạm vi kho của mình (FR-034, FR-035).
// Chỉ có đọc: tồn kho đổi khi xác nhận phiếu, không sửa ở đây (FR-030). Bộ lọc nằm trên URL.
const PAGE_SIZE = 20;
const SEARCH_DELAY_MS = 300;

export default function StockPage() {
  const { user } = useAuth();
  const isAdmin = user.role === 'ADMIN';
  const [params, setParams] = useSearchParams();
  const q = params.get('q') ?? '';
  const warehouseId = params.get('warehouseId') ?? '';
  const page = Math.max(Number.parseInt(params.get('page') ?? '0', 10) || 0, 0);

  const [search, setSearch] = useState(q);
  const [warehouses, setWarehouses] = useState(null);
  const [warehousesFailed, setWarehousesFailed] = useState(false);
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [refresh, setRefresh] = useState(0);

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
    const controller = new AbortController();
    setLoading(true);
    setError('');
    listStock({ q, warehouseId, page, size: PAGE_SIZE }, controller.signal)
      .then(setResult)
      .catch((err) => {
        if (err.name === 'AbortError') return;
        // Bỏ kết quả cũ: con số của bộ lọc trước nằm dưới bộ lọc mới dễ bị đọc nhầm
        setResult(null);
        setError(describeStockError(err));
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [q, warehouseId, page, refresh]);

  // Enter tìm ngay, không chờ
  function handleSubmit(event) {
    event.preventDefault();
    if (search.trim() !== q) setParams(withChanges(params, { q: search.trim(), page: 0 }), { replace: true });
  }

  const rows = result?.content ?? [];
  // Kho trên URL không nằm trong danh sách (bị gỡ khỏi kho, liên kết cũ): vẫn hiện để biết đang lọc theo gì
  const unknownWarehouse = warehouseId && warehouses && !warehouses.some((w) => String(w.id) === warehouseId);
  const noWarehouse = !isAdmin && warehouses?.length === 0;

  return (
    <AppLayout>
      <div className="page-head">
        <div>
          <h1 className="page-head__title">Tồn kho</h1>
          <p className="page-head__lead">
            {isAdmin ? 'Số hàng đang có ở mọi kho.' : 'Số hàng đang có ở các kho bạn được phân.'} Con số chỉ đổi khi một
            phiếu được xác nhận.
          </p>
        </div>
      </div>

      <form className="filters" role="search" onSubmit={handleSubmit}>
        <div className="field field--grow">
          <label htmlFor="stock-search">Tìm theo mã, tên sản phẩm, màu hoặc cỡ</label>
          <input
            id="stock-search"
            type="search"
            value={search}
            onChange={(event) => setSearch(event.target.value)}
            placeholder="Ví dụ: runfast 42"
          />
        </div>
        <div className="field">
          <label htmlFor="stock-warehouse">Kho</label>
          <select
            id="stock-warehouse"
            value={warehouseId}
            onChange={(event) => setParams(withChanges(params, { warehouseId: event.target.value, page: 0 }))}
          >
            <option value="">{isAdmin ? 'Mọi kho' : 'Mọi kho của tôi'}</option>
            {unknownWarehouse && <option value={warehouseId}>Kho không xem được</option>}
            {(warehouses ?? []).map((w) => (
              <option key={w.id} value={w.id}>
                {w.code} · {w.name}
              </option>
            ))}
          </select>
        </div>
      </form>

      {(error || warehousesFailed) && (
        <div className="alert alert--action" role="alert">
          <p>{error || 'Chưa tải được danh sách kho để lọc.'}</p>
          <button type="button" className="btn btn--secondary" onClick={() => setRefresh((r) => r + 1)}>
            Tải lại
          </button>
        </div>
      )}

      {loading && !result && <p className="message">Đang tải tồn kho…</p>}

      {result && rows.length === 0 && (
        <p className="message" role="status">
          {emptyMessage({ noWarehouse, pastEnd: result.totalElements > 0, filtered: Boolean(q || warehouseId) })}{' '}
          {result.totalElements > 0 && (
            <button type="button" className="link-button" onClick={() => setParams(withChanges(params, { page: 0 }))}>
              Về trang đầu
            </button>
          )}
        </p>
      )}

      {rows.length > 0 && (
        <>
          <div className="table-wrap" aria-busy={loading}>
            <table className="data-table data-table--fit">
              <caption className="sr-only">Tồn kho hiện tại, sắp theo mã SKU rồi mã kho</caption>
              <thead>
                <tr>
                  <th scope="col">Hàng</th>
                  <th scope="col">Kho</th>
                  <th scope="col" className="cell-number">
                    Tồn hiện tại
                  </th>
                </tr>
              </thead>
              <tbody>
                {rows.map((row) => (
                  <tr key={`${row.warehouse.id}-${row.skuId}`}>
                    <td>
                      <span className="code">{row.skuCode}</span>
                      <span className="cell-sub">
                        {row.productName}, {row.variant}
                      </span>
                      {!row.usable && <span className="cell-note">Đã ngừng sử dụng</span>}
                    </td>
                    <td>
                      <span className="code">{row.warehouse.code}</span>
                      <span className="cell-sub">{row.warehouse.name}</span>
                    </td>
                    <td className="cell-number">
                      <strong>{formatNumber(row.quantity)}</strong> {row.unit}
                      <br />
                      <Link
                        className="row-link stock-ledger-link"
                        to={`/stock/${row.warehouse.id}/${row.skuId}`}
                        state={{ stockPath: `/stock?${params}` }}
                        aria-label={`Thẻ kho ${row.skuCode} ở ${row.warehouse.name}`}
                      >
                        Thẻ kho
                      </Link>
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
                onClick={() => setParams(withChanges(params, { page: page - 1 }))}
              >
                Trang trước
              </button>
              <p>
                Trang {result.page + 1} / {result.totalPages} · {formatNumber(result.totalElements)} dòng tồn
              </p>
              <button
                type="button"
                className="btn btn--secondary"
                disabled={page + 1 >= result.totalPages || loading}
                onClick={() => setParams(withChanges(params, { page: page + 1 }))}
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

function emptyMessage({ noWarehouse, pastEnd, filtered }) {
  if (noWarehouse) return 'Bạn chưa được phân vào kho nào nên chưa có tồn kho để xem. Hãy liên hệ Admin.';
  if (pastEnd) return 'Trang này không còn dòng nào.';
  if (filtered) return 'Không có hàng nào khớp. Thử bỏ bớt từ khóa hoặc chọn kho khác.';
  return 'Chưa có hàng nào trong kho. Tồn kho xuất hiện ở đây sau khi phiếu nhập đầu tiên được xác nhận.';
}
