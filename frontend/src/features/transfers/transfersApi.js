import { api } from '../../shared/api/client.js';
import { describeDocumentError } from '../../shared/api/documentsApi.js';

// Gọi API phiếu chuyển (specs/004-warehouse-transfers/contracts/stock-transfers-api.md).

export const TRANSFER_STATUS_LABELS = {
  DRAFT: 'Nháp',
  IN_TRANSIT: 'Đang chuyển',
  RECEIVED: 'Đã nhận',
  RETURNED: 'Đã trả về',
  CANCELLED: 'Đã hủy',
};

const transferPath = (id) => `/api/stock-transfers/${encodeURIComponent(id)}`;

/** filters: { q, fromWarehouseId, toWarehouseId, status, hasLoss, from, to }; giá trị rỗng là không lọc. */
export function listTransfers({ page = 0, size = 20, ...filters }, signal) {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  for (const [name, value] of Object.entries(filters)) {
    if (value) params.set(name, value);
  }
  return api(`/api/stock-transfers?${params}`, { signal });
}

/** Các kho có trên những phiếu người dùng xem được, gồm cả kho đã ngừng; dùng cho bộ lọc. */
export function listFilterWarehouses(signal) {
  return api('/api/stock-transfers/warehouses', { signal });
}

export function getTransfer(id, signal) {
  return api(transferPath(id), { signal });
}

/** Mọi kho đang hoạt động, gồm cả kho người dùng không được phân; chỉ có mã và tên (FR-011). */
export function listDestinations(signal) {
  return api('/api/stock-transfers/destinations', { signal });
}

export function createTransfer(body) {
  return api('/api/stock-transfers', { method: 'POST', body });
}

/** body: { toWarehouseId, documentDate, note, lines, version }. Kho đi không đổi được sau khi lập (FR-004). */
export function updateTransfer(id, body) {
  return api(transferPath(id), { method: 'PATCH', body });
}

export function shipTransfer(id, version) {
  return api(`${transferPath(id)}/ship`, { method: 'POST', body: { version } });
}

/** Bỏ phiếu nháp nhưng vẫn giữ lại để tra. */
export function cancelTransfer(id, version) {
  return api(`${transferPath(id)}/cancel`, { method: 'POST', body: { version } });
}

/** Xóa hẳn phiếu nháp. */
export function deleteTransfer(id, version) {
  return api(`${transferPath(id)}?version=${encodeURIComponent(version)}`, { method: 'DELETE' });
}

export const LOSS_REASON_LABELS = {
  MISSING: 'Thất lạc',
  DAMAGED: 'Hư hỏng',
  SHORT_SHIPPED: 'Kho đi giao thiếu',
  OTHER: 'Lý do khác',
};

export const MAX_LOSS_NOTE = 200;

/** lines: [{ skuId, receivedQuantity, lossReason?, lossNote? }], đủ mọi SKU trên phiếu; lý do chỉ có ở dòng nhận thiếu. */
export function receiveTransfer(id, lines) {
  return api(`${transferPath(id)}/receive`, { method: 'POST', body: { lines } });
}

export const MAX_RETURN_REASON = 500;

/** Kho đi nhận lại toàn bộ hàng của phiếu đang chuyển. */
export function returnTransfer(id, reason) {
  return api(`${transferPath(id)}/return`, { method: 'POST', body: { reason } });
}

/** Cùng dạng kết quả với describeDocumentError; chỉ thêm mã lỗi riêng của phiếu chuyển. */
export function describeTransferError(error) {
  const described = describeDocumentError(error);
  if (error?.code === 'TRANSFER_NOT_IN_TRANSIT') {
    // Server nêu ai đã nhận hoặc nhận lại, và lúc nào
    return { ...described, message: `${error.message}. Tải lại để xem phiếu.`, stale: true };
  }
  if (error?.code === 'WAREHOUSE_INACTIVE') {
    return { ...described, message: 'Kho đến đã ngừng hoạt động nên không nhận hàng chuyển tới được.' };
  }
  return described;
}
