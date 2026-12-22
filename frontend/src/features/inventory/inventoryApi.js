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
