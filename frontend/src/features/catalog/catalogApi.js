import { api } from '../../shared/api/client.js';

// Gọi API danh mục (contracts/warehouse-catalog-api.md "Sản phẩm và SKU", "Nhà cung cấp").

export const CATALOG_STATUS_LABELS = {
  ACTIVE: 'Đang sử dụng',
  INACTIVE: 'Ngừng sử dụng',
};

const productPath = (id) => `/api/products/${encodeURIComponent(id)}`;
const skuPath = (id) => `/api/skus/${encodeURIComponent(id)}`;

export function listProducts({ q = '', status = '', page = 0, size = 20 }, signal) {
  const params = new URLSearchParams();
  if (q.trim()) params.set('q', q.trim());
  if (status) params.set('status', status);
  params.set('page', String(page));
  params.set('size', String(size));
  return api(`/api/products?${params}`, { signal });
}

/** Chi tiết sản phẩm, kèm mọi SKU của nó. */
export function getProduct(id, signal) {
  return api(productPath(id), { signal });
}

export function createProduct({ name, description }) {
  return api('/api/products', { method: 'POST', body: { name, description } });
}

export function updateProduct(id, { name, description, version }) {
  return api(productPath(id), { method: 'PATCH', body: { name, description, version } });
}

export function deleteProduct(id) {
  return api(productPath(id), { method: 'DELETE' });
}

export function deactivateProduct(id) {
  return api(`${productPath(id)}/deactivate`, { method: 'POST' });
}

export function activateProduct(id) {
  return api(`${productPath(id)}/activate`, { method: 'POST' });
}

export function createSku(productId, { code, variant, unit }) {
  return api(`${productPath(productId)}/skus`, { method: 'POST', body: { code, variant, unit } });
}

export function updateSku(id, { code, variant, unit, version }) {
  return api(skuPath(id), { method: 'PATCH', body: { code, variant, unit, version } });
}

export function deleteSku(id) {
  return api(skuPath(id), { method: 'DELETE' });
}

export function deactivateSku(id) {
  return api(`${skuPath(id)}/deactivate`, { method: 'POST' });
}

export function activateSku(id) {
  return api(`${skuPath(id)}/activate`, { method: 'POST' });
}

const supplierPath = (id) => `/api/suppliers/${encodeURIComponent(id)}`;

/** q tìm theo tên không dấu hoặc số điện thoại viết kiểu nào cũng được (FR-026). */
export function listSuppliers({ q = '', status = '', page = 0, size = 20 }, signal) {
  const params = new URLSearchParams();
  if (q.trim()) params.set('q', q.trim());
  if (status) params.set('status', status);
  params.set('page', String(page));
  params.set('size', String(size));
  return api(`/api/suppliers?${params}`, { signal });
}

export function getSupplier(id, signal) {
  return api(supplierPath(id), { signal });
}

export function createSupplier({ name, phone, address }) {
  return api('/api/suppliers', { method: 'POST', body: { name, phone, address } });
}

export function updateSupplier(id, { name, phone, address, version }) {
  return api(supplierPath(id), { method: 'PATCH', body: { name, phone, address, version } });
}

export function deactivateSupplier(id) {
  return api(`${supplierPath(id)}/deactivate`, { method: 'POST' });
}

export function activateSupplier(id) {
  return api(`${supplierPath(id)}/activate`, { method: 'POST' });
}

/**
 * Chuyển lỗi của server thành { fieldErrors, message, stale } để hiện đúng chỗ.
 * stale = true khi người khác vừa sửa: giao diện hiện nút "Tải lại" (FR-028).
 */
export function describeCatalogError(error) {
  const fieldErrors = Object.fromEntries((error?.fieldErrors ?? []).map((f) => [f.field, f.message]));
  const general = (message, stale = false) => ({ fieldErrors: {}, message, stale });
  switch (error?.code) {
    case 'SKU_CODE_TAKEN':
      return { fieldErrors: { code: 'Mã này đã có SKU khác dùng, có thể ở sản phẩm khác.' }, message: '', stale: false };
    case 'SKU_IN_USE':
      return general('SKU đã có trên chứng từ nên không đổi mã, đổi đơn vị tính hoặc xóa được. Có thể ngừng sử dụng.');
    case 'PRODUCT_HAS_SKUS':
      return general('Sản phẩm còn SKU. Xóa hết SKU trước, hoặc ngừng sử dụng sản phẩm.');
    case 'STALE_DATA':
      return general('Dữ liệu này vừa được người khác thay đổi. Tải lại để xem bản mới rồi sửa tiếp.', true);
    case 'PRODUCT_NOT_FOUND':
      return general('Không tìm thấy sản phẩm này, có thể đã bị xóa.');
    case 'SKU_NOT_FOUND':
      return general('Không tìm thấy SKU này, có thể đã bị xóa.');
    case 'SUPPLIER_NOT_FOUND':
      return general('Không tìm thấy nhà cung cấp này.');
    case 'FORBIDDEN':
      return general('Chỉ Quản lý kho được sửa danh mục.');
    case 'VALIDATION_FAILED':
      return {
        fieldErrors,
        message: Object.keys(fieldErrors).length ? '' : 'Dữ liệu chưa hợp lệ.',
        stale: false,
      };
    default:
      return general('Không kết nối được tới máy chủ. Vui lòng thử lại sau ít phút.');
  }
}
