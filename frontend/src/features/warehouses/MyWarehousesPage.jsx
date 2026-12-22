import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import AppLayout from '../../shared/components/AppLayout.jsx';
import { ROLE_LABELS } from '../../shared/roles.js';
import { useAuth } from '../auth/AuthContext.jsx';
import { WarehouseStatus } from './WarehouseListPage.jsx';
import { describeWarehouseError, listMembers, listWarehouses } from './warehousesApi.js';

// T054: các kho mà Quản lý kho, Nhân viên kho được phân, kèm người cùng kho (US5, FR-014). Chỉ xem.
// Server chỉ trả kho được phân, nên trang không tự lọc theo người dùng.
const PAGE_SIZE = 20;

export default function MyWarehousesPage() {
  const [params, setParams] = useSearchParams();
  const page = Math.max(Number.parseInt(params.get('page') ?? '0', 10) || 0, 0);

  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  // Tăng lên để tải lại danh sách kho và người cùng kho
  const [refresh, setRefresh] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError('');
    listWarehouses({ page, size: PAGE_SIZE }, controller.signal)
      .then((data) => {
        setResult(data);
        // Vừa bị gỡ khỏi vài kho nên trang này không còn nữa: về trang cuối
        if (page > 0 && page >= data.totalPages) goTo(Math.max(data.totalPages - 1, 0), true);
      })
      .catch((err) => {
        if (err.name === 'AbortError') return;
        setResult(null);
        setError(describeWarehouseError(err).message);
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [page, refresh]);

  function goTo(next, replace = false) {
    setParams(next > 0 ? { page: String(next) } : {}, { replace });
  }

  const reload = () => setRefresh((r) => r + 1);
  const warehouses = result?.content ?? [];

  return (
    <AppLayout narrow>
      <div className="page-head">
        <div>
          <h1 className="page-head__title">Kho của tôi</h1>
          <p className="page-head__lead">Các kho bạn được phân và những người cùng làm ở đó.</p>
        </div>
      </div>

      {error && (
        <div className="alert alert--action" role="alert">
          <p>{error}</p>
          <button type="button" className="btn btn--secondary" onClick={reload}>
            Tải lại
          </button>
        </div>
      )}

      {loading && !result && <p className="message">Đang tải các kho của bạn…</p>}

      {result && result.totalElements === 0 && (
        <p className="message" role="status">
          Bạn chưa được phân vào kho nào, hãy liên hệ Admin.
        </p>
      )}

      {warehouses.map((w) => (
        <WarehouseCard key={w.id} warehouse={w} refresh={refresh} onReload={reload} />
      ))}

      {result && result.totalPages > 1 && (
        <nav className="pager" aria-label="Phân trang">
          <button type="button" className="btn btn--secondary" disabled={page === 0 || loading} onClick={() => goTo(page - 1)}>
            Trang trước
          </button>
          <p>
            Trang {result.page + 1} / {result.totalPages} · {result.totalElements} kho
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
    </AppLayout>
  );
}

function WarehouseCard({ warehouse, refresh, onReload }) {
  const { user } = useAuth();
  const [members, setMembers] = useState(null);
  const [error, setError] = useState('');
  const titleId = `warehouse-${warehouse.id}`;

  useEffect(() => {
    const controller = new AbortController();
    setError('');
    listMembers(warehouse.id, controller.signal)
      .then(setMembers)
      .catch((err) => {
        if (err.name === 'AbortError') return;
        setMembers(null);
        // 403 ở đây nghĩa là Admin vừa gỡ người này khỏi kho sau khi trang tải xong (FR-011)
        setError(
          err.code === 'FORBIDDEN' ? 'Bạn không còn được phân vào kho này.' : describeWarehouseError(err).message,
        );
      });
    return () => controller.abort();
  }, [warehouse.id, refresh]);

  return (
    <section className="panel" aria-labelledby={titleId}>
      <h2 id={titleId} className="panel__title">
        {warehouse.name}
      </h2>
      <dl className="facts">
        <dt>Mã kho</dt>
        <dd className="code">{warehouse.code}</dd>
        <dt>Địa chỉ</dt>
        <dd>{warehouse.address}</dd>
        <dt>Trạng thái</dt>
        <dd>
          <WarehouseStatus status={warehouse.status} />
        </dd>
      </dl>

      <h3 className="panel__subtitle">Người cùng kho</h3>
      {error && (
        <div className="alert alert--action" role="alert">
          <p>{error}</p>
          <button type="button" className="btn btn--secondary" onClick={onReload}>
            Tải lại
          </button>
        </div>
      )}
      {!members && !error && <p className="panel__text panel__text--flush">Đang tải người cùng kho…</p>}
      {members && (
        <ul className="member-list" aria-label={`Người cùng kho ${warehouse.code}, sắp theo họ tên`}>
          {members.map((m) => (
            <li key={m.userId} className="member-list__item">
              <span className="member-list__info">
                {m.fullName}
                {m.userId === user.id && ' (bạn)'}
              </span>
              <span className="muted">{ROLE_LABELS[m.role] ?? m.role}</span>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
