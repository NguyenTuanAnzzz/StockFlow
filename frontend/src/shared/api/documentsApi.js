import { api } from './client.js';

// Gọi API phiếu nhập, phiếu xuất (specs/003-receipts-issues-ledger/contracts/stock-documents-api.md).

export const REASON_LABELS = {
  SUPPLIER: 'Nhập từ nhà cung cấp',
  OPENING: 'Tồn ban đầu',
  CUSTOMER: 'Giao khách',
  INTERNAL: 'Dùng nội bộ',
  DAMAGED: 'Hàng hỏng',
  OTHER: 'Lý do khác',
  COMPENSATION: 'Bù phiếu sai',
};

const DOCUMENT_PAGES = { RECEIPT: '/receipts', ISSUE: '/issues' };

/** Trang chi tiết của một phiếu; ref cần có kind và id. */
export const documentPagePath = (ref) => `${DOCUMENT_PAGES[ref.kind]}/${ref.id}`;

export const DOCUMENT_STATUS_LABELS = {
  DRAFT: 'Nháp',
  CONFIRMED: 'Đã xác nhận',
  CANCELLED: 'Đã hủy',
};

export const MAX_LINES = 200;
export const MAX_QUANTITY = 1_000_000;
export const MAX_NOTE = 500;

/** "Lý do khác" và phiếu bù phải kèm ghi chú (FR-017, FR-029). */
export const reasonNeedsNote = (reason) => reason === 'OTHER' || reason === 'COMPENSATION';

const documentPath = (id) => `/api/stock-documents/${encodeURIComponent(id)}`;

/** filters: q, warehouseId, status, from, to; rỗng là không lọc. from, to là ngày trên phiếu, gồm cả hai đầu (FR-013). */
export function listDocuments({ kind, page = 0, size = 20, ...filters }, signal) {
  const params = new URLSearchParams({ kind, page: String(page), size: String(size) });
  for (const [name, value] of Object.entries(filters)) {
    if (value) params.set(name, value);
  }
  return api(`/api/stock-documents?${params}`, { signal });
}

export function describeDocumentListError(error) {
  switch (error?.code) {
    case 'FORBIDDEN':
      return 'Bạn không được phân vào kho này. Chọn kho khác để xem.';
    case 'WAREHOUSE_NOT_FOUND':
      return 'Không tìm thấy kho này. Chọn kho khác để xem.';
    case 'VALIDATION_FAILED':
      return 'Bộ lọc trên địa chỉ trang không hợp lệ. Bỏ lọc rồi chọn lại.';
    default:
      return 'Không kết nối được tới máy chủ. Vui lòng thử lại sau ít phút.';
  }
}

export function getDocument(id, signal) {
  return api(documentPath(id), { signal });
}

export function createDocument(body) {
  return api('/api/stock-documents', { method: 'POST', body });
}

export function updateDocument(id, body) {
  return api(documentPath(id), { method: 'PATCH', body });
}

export function confirmDocument(id, version) {
  return api(`${documentPath(id)}/confirm`, { method: 'POST', body: { version } });
}

/** Bỏ phiếu nháp nhưng vẫn giữ lại để tra (FR-005). */
export function cancelDocument(id, version) {
  return api(`${documentPath(id)}/cancel`, { method: 'POST', body: { version } });
}

/** Xóa hẳn phiếu nháp (FR-006). */
export function deleteDocument(id, version) {
  return api(`${documentPath(id)}?version=${encodeURIComponent(version)}`, { method: 'DELETE' });
}

/** Lập phiếu bù nháp cho phiếu id. Loại phiếu, kho và lý do do server đặt theo phiếu gốc (FR-025). */
export function createCompensation(id, { documentDate, note, lines }) {
  return api(`${documentPath(id)}/compensations`, { method: 'POST', body: { documentDate, note, lines } });
}

const LINE_FIELD =/^lines\[(\d+)\]/;

/**
 * Chuyển lỗi của server thành { message, fieldErrors, lineErrors, stale } để hiện đúng chỗ.
 * lineErrors: vị trí dòng trong danh sách đã gửi → câu lỗi (FR-039).
 * stale = true khi phiếu đã khác bản đang xem: giao diện hiện nút "Tải lại" (FR-023).
 */
export function describeDocumentError(error) {
  const fieldErrors = {};
  const lineErrors = {};
  for (const { field, message } of error?.fieldErrors ?? []) {
    const line = LINE_FIELD.exec(field);
    if (line) lineErrors[Number(line[1])] ??= message;
    else fieldErrors[field] ??= message;
  }
  const result = (message, stale = false) => ({ message, fieldErrors, lineErrors, stale });

  switch (error?.code) {
    case 'VALIDATION_FAILED':
      return result('Phiếu có chỗ chưa hợp lệ. Xem lỗi ở từng ô rồi lưu lại.');
    case 'CATALOG_INACTIVE':
      return result('Phiếu có mục đã ngừng sử dụng. Bỏ mục đó ra, hoặc nhờ Quản lý kho cho dùng lại.');
    case 'OPENING_NOT_FIRST':
      return result('Có SKU đã từng nhập hoặc xuất ở kho này nên không khai tồn ban đầu được nữa. Bỏ các dòng báo lỗi.');
    case 'INSUFFICIENT_STOCK':
      return result('Kho không đủ hàng. Xem số còn lại ở từng dòng.');
    case 'COMPENSATION_EXCEEDED':
      return result('Số lượng bù vượt số còn bù được. Sửa các dòng báo lỗi rồi xác nhận lại.');
    case 'COMPENSATION_NOT_ALLOWED':
      return result(`${error.message}.`);
    case 'DOCUMENT_EMPTY':
      return result('Phiếu chưa có dòng hàng nào nên chưa xác nhận được.');
    case 'STALE_DATA':
      return result('Phiếu này vừa được người khác thay đổi. Tải lại để xem bản mới rồi làm tiếp.', true);
    case 'DOCUMENT_NOT_DRAFT':
      // Server nêu ai đã xác nhận hoặc hủy, và lúc nào
      return result(`${error.message}. Tải lại để xem phiếu.`, true);
    case 'RESOURCE_BUSY':
      return result('Có người đang thao tác với đúng các mặt hàng này. Chờ vài giây rồi thử lại.');
    case 'DOCUMENT_NOT_FOUND':
      return result('Không tìm thấy phiếu này, có thể đã bị xóa.');
    case 'FORBIDDEN':
      // Có vài lý do khác nhau: phiếu ngoài phạm vi, bị gỡ khỏi kho, kho đã ngừng hoạt động
      return result(error.message);
    default:
      return result('Không kết nối được tới máy chủ. Vui lòng thử lại sau ít phút.');
  }
}
