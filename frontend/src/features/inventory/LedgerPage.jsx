import { useEffect, useState } from 'react';
import { Link, useLocation, useParams, useSearchParams } from 'react-router-dom';
import { REASON_LABELS, documentPagePath } from '../../shared/api/documentsApi.js';
import AppLayout from '../../shared/components/AppLayout.jsx';
import {
  formatChange,
  formatDateTime,
  formatNumber,
  personName,
  todayInVietnam,
} from '../../shared/components/documents/format.js';
import { withChanges } from '../../shared/listParams.js';
import { describeLedgerError, getLedger } from './inventoryApi.js';
import './inventory.css';

// T045: thẻ kho của một SKU ở một kho (US4, FR-036). Chỉ có đọc, không ai sửa được (FR-032).
// Khoảng ngày nằm trên URL: không có range là 30 ngày gần nhất, "all" là toàn bộ, "custom" là theo from, to.
const PAGE_SIZE = 20;
const RECENT_DAYS = 30;

const TRANSFER_LEG_TEXT = {
  OUT: (warehouse) => `Chuyển đi, tới ${warehouse}`,
  IN: (warehouse) => `Chuyển đến, từ ${warehouse}`,
  RETURN: (warehouse) => `Hàng trả về, không giao được tới ${warehouse}`,
};

/** Lùi n ngày, tính trên ngày thuần nên không lệch múi giờ. */
function daysBefore(day, n) {
  const date = new Date(`${day}T00:00:00Z`);
  date.setUTCDate(date.getUTCDate() - n);
  return date.toISOString().slice(0, 10);
}

function readRange(params) {
  const range = params.get('range');
  if (range === 'all') return { range, from: '', to: '' };
  if (range === 'custom') return { range, from: params.get('from') ?? '', to: params.get('to') ?? '' };
  const today = todayInVietnam();
  return { range: 'recent', from: daysBefore(today, RECENT_DAYS - 1), to: today };
}

export default function LedgerPage() {
  const { warehouseId, skuId } = useParams();
  const location = useLocation();
  const [params, setParams] = useSearchParams();
  const { range, from, to } = readRange(params);
  const page = Math.max(Number.parseInt(params.get('page') ?? '0', 10) || 0, 0);
  const rangeInvalid = Boolean(from && to && from > to);

  const [ledger, setLedger] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [refresh, setRefresh] = useState(0);

  useEffect(() => {
    if (rangeInvalid) {
      setLoading(false);
      return undefined;
    }
    const controller = new AbortController();
    setLoading(true);
    setError('');
    getLedger({ warehouseId, skuId, from, to, page, size: PAGE_SIZE }, controller.signal)
      .then(setLedger)
      .catch((err) => {
        if (err.name === 'AbortError') return;
        // Bỏ số cũ: tồn đầu, cuối kỳ của khoảng trước nằm dưới khoảng mới dễ bị đọc nhầm
        setLedger(null);
        setError(describeLedgerError(err));
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [warehouseId, skuId, from, to, page, rangeInvalid, refresh]);

  // Giữ state để liên kết quay lại vẫn về đúng bộ lọc của trang tồn kho
  const change = (changes) => setParams(withChanges(params, changes), { state: location.state });

  function changeRange(next) {
    if (next === 'custom') change({ range: next, from, to, page: 0 });
    else change({ range: next === 'recent' ? '' : next, from: '', to: '', page: 0 });
  }

  const changeDay = (day) => change({ range: 'custom', from, to, ...day, page: 0 });

  const entries = ledger?.entries;
  const rows = entries?.content ?? [];
  const unit = ledger?.sku.unit;

  return (
    <AppLayout>
      <Link className="back-link" to={location.state?.stockPath ?? `/stock?warehouseId=${warehouseId}`}>
        Quay lại tồn kho
      </Link>

      <div className="page-head">
        <div>
          <h1 className="page-head__title ledger-title">Thẻ kho {ledger?.sku.code}</h1>
          {ledger && (
            <p className="page-head__lead">
              {ledger.sku.productName}, {ledger.sku.variant} · {ledger.warehouse.name} (
              <span className="code">{ledger.warehouse.code}</span>)
            </p>
          )}
        </div>
        {ledger && (
          <p className="ledger-current">
            <span className="ledger-current__label">Tồn hiện tại</span>{' '}
            <strong className="ledger-current__value">{formatNumber(ledger.currentQuantity)}</strong> {unit}
          </p>
        )}
      </div>

      <div className="filters">
        <div className="field">
          <label htmlFor="ledger-range">Khoảng thời gian</label>
          <select id="ledger-range" value={range} onChange={(event) => changeRange(event.target.value)}>
            <option value="recent">{RECENT_DAYS} ngày gần nhất</option>
            <option value="all">Toàn bộ</option>
            <option value="custom">Tự chọn ngày</option>
          </select>
        </div>
        <div className="field">
          <label htmlFor="ledger-from">Từ ngày</label>
          <input
            id="ledger-from"
            type="date"
            value={from}
            onChange={(event) => changeDay({ from: event.target.value })}
          />
        </div>
        <div className="field">
          <label htmlFor="ledger-to">Đến hết ngày</label>
          <input
            id="ledger-to"
            type="date"
            value={to}
            onChange={(event) => changeDay({ to: event.target.value })}
            aria-invalid={rangeInvalid ? 'true' : undefined}
            aria-describedby={rangeInvalid ? 'ledger-to-error' : undefined}
          />
        </div>
      </div>
      {rangeInvalid && (
        <p id="ledger-to-error" className="field__error ledger-range-error" role="alert">
          Ngày kết thúc phải từ ngày bắt đầu trở đi.
        </p>
      )}

      {error && !rangeInvalid && (
        <div className="alert alert--action" role="alert">
          <p>{error}</p>
          <button type="button" className="btn btn--secondary" onClick={() => setRefresh((r) => r + 1)}>
            Tải lại
          </button>
        </div>
      )}

      {loading && !ledger && <p className="message">Đang tải thẻ kho…</p>}

      {ledger && !rangeInvalid && (
        <div aria-busy={loading}>
          <dl className="ledger-balances">
            <div>
              <dt>Tồn đầu kỳ</dt>
              <dd>
                {formatNumber(ledger.openingBalance)} {unit}
              </dd>
            </div>
            <div>
              <dt>Tồn cuối kỳ</dt>
              <dd>
                {formatNumber(ledger.closingBalance)} {unit}
              </dd>
            </div>
          </dl>

          {rows.length === 0 && (
            <p className="message" role="status">
              {emptyMessage(range, entries.totalElements > 0)}{' '}
              {entries.totalElements > 0 && (
                <button type="button" className="link-button" onClick={() => change({ page: 0 })}>
                  Về trang đầu
                </button>
              )}
              {entries.totalElements === 0 && range !== 'all' && (
                <button type="button" className="link-button" onClick={() => changeRange('all')}>
                  Xem toàn bộ
                </button>
              )}
            </p>
          )}

          {rows.length > 0 && (
            <div className="table-wrap">
              <table className="data-table data-table--fit">
                <caption className="sr-only">
                  Các lần nhập, xuất của {ledger.sku.code} ở {ledger.warehouse.name}, cũ trước
                </caption>
                <thead>
                  <tr>
                    <th scope="col">Phiếu</th>
                    <th scope="col">Xác nhận</th>
                    <th scope="col" className="cell-number">
                      Thay đổi
                    </th>
                    <th scope="col" className="cell-number">
                      Tồn sau
                    </th>
                  </tr>
                </thead>
                <tbody>
                  {rows.map((entry) => (
                    <tr key={entry.id}>
                      <td>
                        <EntrySource entry={entry} />
                      </td>
                      <td>
                        {formatDateTime(entry.confirmedAt)}
                        <span className="cell-note">{personName(entry.confirmedBy)}</span>
                      </td>
                      <td className="cell-number nowrap">{formatChange(entry.change)}</td>
                      <td className="cell-number nowrap">
                        <strong>{formatNumber(entry.balanceAfter)}</strong>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {rows.length > 0 && entries.totalPages > 1 && (
            <nav className="pager" aria-label="Phân trang">
              <button
                type="button"
                className="btn btn--secondary"
                disabled={page === 0 || loading}
                onClick={() => change({ page: page - 1 })}
              >
                Trang trước
              </button>
              <p>
                Trang {entries.page + 1} / {entries.totalPages} · {formatNumber(entries.totalElements)} lần thay đổi
              </p>
              <button
                type="button"
                className="btn btn--secondary"
                disabled={page + 1 >= entries.totalPages || loading}
                onClick={() => change({ page: page + 1 })}
              >
                Trang sau
              </button>
            </nav>
          )}
        </div>
      )}
    </AppLayout>
  );
}

/** Phiếu sinh ra dòng thẻ kho: phiếu nhập, xuất kèm lý do, hoặc phiếu chuyển kèm kho ở đầu kia (FR-025 tính năng 4). */
function EntrySource({ entry }) {
  const { transfer, document } = entry;
  return (
    <>
      <Link className="row-link nowrap" to={transfer ? `/transfers/${transfer.id}` : documentPagePath(document)}>
        {(transfer ?? document).code}
      </Link>
      <span className="cell-sub">
        {transfer
          ? TRANSFER_LEG_TEXT[transfer.leg](transfer.otherWarehouse.name)
          : (REASON_LABELS[entry.reason] ?? entry.reason)}
      </span>
    </>
  );
}

function emptyMessage(range, pastEnd) {
  if (pastEnd) return 'Trang này không còn dòng nào.';
  if (range === 'all') return 'Kho này chưa từng nhập hay xuất mặt hàng này.';
  return 'Không có lần nhập, xuất nào trong khoảng ngày này nên tồn không đổi.';
}
