import { api } from './client.js';

// Tra cứu để chọn khi lập phiếu. Gọi thẳng API vì các feature không import lẫn nhau (constitution).

async function allPages(path, params, signal) {
  const items = [];
  for (let page = 0; ; page += 1) {
    const query = new URLSearchParams({ ...params, page: String(page), size: '100' });
    const result = await api(`${path}?${query}`, { signal });
    items.push(...result.content);
    if (page + 1 >= result.totalPages) return items;
  }
}

/** Kho đang hoạt động mà người dùng được phân; server tự giới hạn theo người gọi. */
export function listMyActiveWarehouses(signal) {
  return allPages('/api/warehouses', { status: 'ACTIVE' }, signal);
}

/** Mọi kho người dùng xem được, kể cả kho đã ngừng hoạt động, để lọc danh sách. */
export function listReadableWarehouses(signal) {
  return allPages('/api/warehouses', {}, signal);
}

export function listActiveSuppliers(signal) {
  return allPages('/api/suppliers', { status: 'ACTIVE' }, signal);
}

/**
 * Tồn hiện tại của các SKU ở một kho: Map từ mã số SKU tới số lượng. SKU chưa từng có ở kho không có trong kết quả của
 * server nên ghi là 0. Tối đa 200 SKU, bằng số dòng tối đa của một phiếu.
 */
export async function findStockQuantities(warehouseId, skuIds, signal) {
  const filter = [['warehouseId', warehouseId], ...skuIds.map((id) => ['skuId', id])];
  const quantities = new Map(skuIds.map((id) => [id, 0]));
  for (let page = 0; ; page += 1) {
    const query = new URLSearchParams([...filter, ['page', page], ['size', 100]]);
    const result = await api(`/api/stock?${query}`, { signal });
    result.content.forEach((row) => quantities.set(row.skuId, row.quantity));
    if (page + 1 >= result.totalPages) return quantities;
  }
}

/** SKU còn dùng được, tìm theo mã, tên sản phẩm hoặc phân loại. Trả về cả trang để biết còn kết quả hay không. */
export function searchUsableSkus(q, signal) {
  const params = new URLSearchParams({ q: q.trim(), usable: 'true', page: '0', size: '10' });
  return api(`/api/skus?${params}`, { signal });
}
