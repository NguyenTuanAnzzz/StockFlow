import { api } from '../../shared/api/client.js';

// Gọi API tồn kho (contracts/stock-documents-api.md "Tồn kho và thẻ kho"). Chỉ có đọc (FR-030).

export function listStock({ q = '', warehouseId = '', page = 0, size = 20 }, signal) {
  const params = new URLSearchParams();
  if (q.trim()) params.set('q', q.trim());
  if (warehouseId) params.set('warehouseId', warehouseId);
  params.set('page', String(page));
  params.set('size', String(size));
  return api(`/api/stock?${params}`, { signal });
}

export function describeStockError(error) {
  switch (error?.code) {
    case 'FORBIDDEN':
      return 'Bạn không được phân vào kho này. Chọn kho khác để xem.';
    case 'WAREHOUSE_NOT_FOUND':
      return 'Không tìm thấy kho này. Chọn kho khác để xem.';
    case 'VALIDATION_FAILED':
      return 'Bộ lọc trên địa chỉ trang không hợp lệ. Chọn lại kho để xem.';
    default:
      return 'Không kết nối được tới máy chủ. Vui lòng thử lại sau ít phút.';
  }
}

/** from, to là ngày yyyy-MM-dd theo giờ Việt Nam, gồm cả hai đầu; rỗng là không giới hạn. */
export function getLedger({ warehouseId, skuId, from, to, page, size }, signal) {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  if (from) params.set('from', from);
  if (to) params.set('to', to);
  const path = `/api/warehouses/${encodeURIComponent(warehouseId)}/skus/${encodeURIComponent(skuId)}/ledger`;
  return api(`${path}?${params}`, { signal });
}

export function describeLedgerError(error) {
  switch (error?.code) {
    case 'FORBIDDEN':
      return 'Bạn không được phân vào kho này nên không xem được thẻ kho.';
    case 'WAREHOUSE_NOT_FOUND':
      return 'Không tìm thấy kho này.';
    case 'SKU_NOT_FOUND':
      return 'Không tìm thấy mặt hàng này.';
    case 'VALIDATION_FAILED':
      return 'Địa chỉ trang hoặc khoảng ngày không hợp lệ. Chọn lại khoảng thời gian để xem.';
    default:
      return 'Không kết nối được tới máy chủ. Vui lòng thử lại sau ít phút.';
  }
}
