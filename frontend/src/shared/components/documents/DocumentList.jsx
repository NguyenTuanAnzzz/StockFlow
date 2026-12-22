import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import AppLayout from '../AppLayout.jsx';
import {
  DOCUMENT_STATUS_LABELS,
  REASON_LABELS,
  describeDocumentError,
  listDocuments,
} from '../../api/documentsApi.js';
import { formatDateTime, formatDay, formatNumber, personName } from './format.js';

const PAGE_SIZE = 20;

export function DocumentStatus({ status }) {
  return (
    <span className={`status${status === 'CANCELLED' ? ' status--inactive' : ''}`}>
      {DOCUMENT_STATUS_LABELS[status] ?? status}
    </span>
  );
}

/** Danh sách phiếu một loại, mới nhất trước. Server chỉ trả phiếu của các kho người dùng được xem. */
export default function DocumentList({ kind, basePath, title, lead, reasonLabel, noun, createLabel, emptyMessage }) {
  const [params, setParams] = useSearchParams();
  const page = Math.max(Number.parseInt(params.get('page') ?? '0', 10) || 0, 0);

  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [refresh, setRefresh] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError('');
    listDocuments({ kind, page, size: PAGE_SIZE }, controller.signal)
      .then(setResult)
      .catch((err) => {
        if (err.name === 'AbortError') return;
        setResult(null);
        setError(describeDocumentError(err).message);
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [kind, page, refresh]);

  const goTo = (next) => setParams(next > 0 ? { page: String(next) } : {});
  const documents = result?.content ?? [];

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

      {error && (
        <div className="alert alert--action" role="alert">
          <p>{error}</p>
          <button type="button" className="btn btn--secondary" onClick={() => setRefresh((r) => r + 1)}>
            Tải lại
          </button>
        </div>
      )}

      {loading && !result && <p className="message">Đang tải danh sách phiếu…</p>}

      {result && documents.length === 0 && (
        <p className="message" role="status">
          {result.totalElements > 0 ? 'Trang này không còn phiếu nào.' : emptyMessage}{' '}
          {result.totalElements > 0 && <Link to={basePath}>Về trang đầu</Link>}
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
                      <Link className="row-link" to={`${basePath}/${d.id}`}>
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
