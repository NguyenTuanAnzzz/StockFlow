import { api } from '../../shared/api/client.js';

// Gọi API kho (contracts/warehouse-catalog-api.md "Kho" và "Quản trị kho").

export const WAREHOUSE_STATUS_LABELS = {
  ACTIVE: 'Đang hoạt động',
  INACTIVE: 'Ngừng hoạt động',
};

export function listWarehouses({ q = '', status = '', page = 0, size = 20 }, signal) {
  const params = new URLSearchParams();
  if (q.trim()) params.set('q', q.trim());
  if (status) params.set('status', status);
  params.set('page', String(page));
  params.set('size', String(size));
  return api(`/api/warehouses?${params}`, { signal });
}

export function getWarehouse(id, signal) {
  return api(`/api/warehouses/${encodeURIComponent(id)}`, { signal });
}

export function createWarehouse({ code, name, address }) {
  return api('/api/admin/warehouses', { method: 'POST', body: { code, name, address } });
}

export function updateWarehouse(id, { name, address, version }) {
  return api(`/api/admin/warehouses/${encodeURIComponent(id)}`, {
    method: 'PATCH',
    body: { name, address, version },
  });
}

export function deactivateWarehouse(id) {
  return api(`/api/admin/warehouses/${encodeURIComponent(id)}/deactivate`, { method: 'POST' });
}

export function activateWarehouse(id) {
  return api(`/api/admin/warehouses/${encodeURIComponent(id)}/activate`, { method: 'POST' });
}

/**
 * Chuyển lỗi của server thành { fieldErrors, message, stale } để hiện đúng chỗ.
 * stale = true khi người khác vừa sửa: giao diện hiện nút "Tải lại" (FR-028).
 */
export function describeWarehouseError(error) {
  const fieldErrors = Object.fromEntries((error?.fieldErrors ?? []).map((f) => [f.field, f.message]));
  switch (error?.code) {
    case 'WAREHOUSE_CODE_TAKEN':
      return { fieldErrors: { code: 'Mã kho này đã có kho khác dùng.' }, message: '', stale: false };
    case 'STALE_DATA':
      return {
        fieldErrors: {},
        message: 'Kho này vừa được người khác thay đổi. Tải lại để xem bản mới rồi sửa tiếp.',
        stale: true,
      };
    case 'WAREHOUSE_NOT_EMPTY':
      // Server trả lý do cụ thể, ví dụ "còn 3 phiếu nháp" (FR-003a)
      return { fieldErrors: {}, message: error.message, stale: false };
    case 'WAREHOUSE_NOT_FOUND':
      return { fieldErrors: {}, message: 'Không tìm thấy kho này.', stale: false };
    case 'FORBIDDEN':
      return { fieldErrors: {}, message: 'Bạn không có quyền xem hoặc thao tác với kho này.', stale: false };
    case 'VALIDATION_FAILED':
      return {
        fieldErrors,
        message: Object.keys(fieldErrors).length ? '' : 'Dữ liệu chưa hợp lệ.',
        stale: false,
      };
    default:
      return {
        fieldErrors: {},
        message: 'Không kết nối được tới máy chủ. Vui lòng thử lại sau ít phút.',
        stale: false,
      };
  }
}
