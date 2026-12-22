import { TRANSFER_STATUS_LABELS } from './transfersApi.js';

/**
 * Ô tìm và bộ lọc của danh sách phiếu chuyển (FR-027). filters là giá trị đang có trên URL, onChange nhận phần thay đổi.
 * warehouses là null khi chưa tải xong.
 */
export default function TransferFilters({
  filters,
  filtered,
  rangeInvalid,
  warehouses,
  search,
  searchRef,
  onSearchChange,
  onSubmit,
  onChange,
  onClear,
}) {
  return (
    <>
      <form className="filters document-filters document-filters--grid" role="search" onSubmit={onSubmit}>
        <div className="field document-filters__search">
          <label htmlFor="transfer-search">Tìm theo số phiếu</label>
          <input
            ref={searchRef}
            id="transfer-search"
            type="search"
            autoComplete="off"
            value={search}
            onChange={(event) => onSearchChange(event.target.value)}
            placeholder="Ví dụ: CK-000012"
          />
        </div>
        <WarehouseFilter
          id="transfer-filter-from-warehouse"
          label="Kho đi"
          value={filters.fromWarehouseId}
          warehouses={warehouses}
          onChange={(value) => onChange({ fromWarehouseId: value })}
        />
        <WarehouseFilter
          id="transfer-filter-to-warehouse"
          label="Kho đến"
          value={filters.toWarehouseId}
          warehouses={warehouses}
          onChange={(value) => onChange({ toWarehouseId: value })}
        />
        <div className="field">
          <label htmlFor="transfer-filter-status">Trạng thái</label>
          <select
            id="transfer-filter-status"
            value={filters.status}
            onChange={(event) => onChange({ status: event.target.value })}
          >
            <option value="">Mọi trạng thái</option>
            {Object.entries(TRANSFER_STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>
                {label}
              </option>
            ))}
          </select>
        </div>
        <div className="field">
          <label htmlFor="transfer-filter-loss">Hao hụt</label>
          <select
            id="transfer-filter-loss"
            value={filters.hasLoss}
            onChange={(event) => onChange({ hasLoss: event.target.value })}
          >
            <option value="">Mọi phiếu</option>
            <option value="true">Có hao hụt</option>
          </select>
        </div>
        <div className="field">
          <label htmlFor="transfer-filter-from">Ngày trên phiếu, từ</label>
          <input
            id="transfer-filter-from"
            type="date"
            value={filters.from}
            onChange={(event) => onChange({ from: event.target.value })}
          />
        </div>
        <div className="field">
          <label htmlFor="transfer-filter-to">Đến hết ngày</label>
          <input
            id="transfer-filter-to"
            type="date"
            value={filters.to}
            onChange={(event) => onChange({ to: event.target.value })}
            aria-invalid={rangeInvalid ? 'true' : undefined}
            aria-describedby={rangeInvalid ? 'transfer-filter-to-error' : undefined}
          />
        </div>
        {filtered && (
          <button type="button" className="link-button" onClick={onClear}>
            Bỏ lọc
          </button>
        )}
      </form>
      {rangeInvalid && (
        <p id="transfer-filter-to-error" className="field__error document-range-error" role="alert">
          Ngày kết thúc phải từ ngày bắt đầu trở đi.
        </p>
      )}
    </>
  );
}

function WarehouseFilter({ id, label, value, warehouses, onChange }) {
  // Kho trên URL không có trong danh sách (liên kết cũ): vẫn hiện để biết đang lọc theo gì
  const unknown = value && warehouses && !warehouses.some((w) => String(w.id) === value);
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <select id={id} value={value} onChange={(event) => onChange(event.target.value)}>
        <option value="">Mọi kho</option>
        {unknown && <option value={value}>Kho không có trên phiếu nào</option>}
        {(warehouses ?? []).map((w) => (
          <option key={w.id} value={w.id}>
            {w.code} · {w.name}
          </option>
        ))}
      </select>
    </div>
  );
}
