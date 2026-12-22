# API Contract: Nhập kho, xuất kho và thẻ kho (003-receipts-issues-ledger)

Tiếp nối [contract tính năng 1](../../001-auth-rbac/contracts/auth-api.md) và
[contract tính năng 2](../../002-warehouse-catalog/contracts/warehouse-catalog-api.md): cùng định dạng lỗi, cùng dạng trang kết
quả, cùng ký hiệu 🔒 (cần `Authorization: Bearer`). Mọi endpoint ở đây đều 🔒.

## Mã lỗi mới

| HTTP | `code` | Khi nào |
|---|---|---|
| 404 | `DOCUMENT_NOT_FOUND` | Admin gọi phiếu không tồn tại (MANAGER, STAFF nhận 403 `FORBIDDEN`, research R7) |
| 409 | `DOCUMENT_NOT_DRAFT` | Sửa, xác nhận, hủy, xóa phiếu không còn là nháp; `message` nêu ai đã xác nhận hoặc hủy, lúc nào (FR-005, FR-007, FR-021) |
| 409 | `DOCUMENT_EMPTY` | Xác nhận phiếu chưa có dòng hàng (FR-020) |
| 409 | `CATALOG_INACTIVE` | SKU, sản phẩm hoặc nhà cung cấp đã ngừng sử dụng (FR-011) |
| 409 | `INSUFFICIENT_STOCK` | Không đủ hàng (FR-018) |
| 409 | `OPENING_NOT_FIRST` | Phiếu "Tồn ban đầu" có SKU đã có biến động ở kho (FR-014a) |
| 409 | `COMPENSATION_NOT_ALLOWED` | Phiếu gốc chưa xác nhận, hoặc chính nó là phiếu bù (FR-025, FR-028) |
| 409 | `COMPENSATION_EXCEEDED` | Tổng bù vượt số lượng trên phiếu gốc (FR-026) |
| 409 | `RESOURCE_BUSY` | Đợi quá 5 giây vì người khác đang xác nhận phiếu có cùng SKU; thử lại được (research R4) |

Mã đã có được dùng lại: `VALIDATION_FAILED`, `FORBIDDEN`, `STALE_DATA`, `SKU_NOT_FOUND`, `WAREHOUSE_NOT_FOUND`.

**Lỗi theo dòng hàng**: `fieldErrors[].field` có dạng `lines[2].quantity` hoặc `lines[2].skuId`, chỉ số từ 0. Lỗi lúc lưu tính theo
thứ tự gửi lên; lỗi lúc xác nhận tính theo thứ tự `lines` trong `DocumentView`. `INSUFFICIENT_STOCK`, `OPENING_NOT_FIRST`,
`COMPENSATION_EXCEEDED`, `CATALOG_INACTIVE` liệt kê **mọi** dòng bị lỗi:

```json
{ "code": "INSUFFICIENT_STOCK", "message": "Không đủ hàng để xuất 2 SKU",
  "fieldErrors": [
    { "field": "lines[0].quantity", "message": "RUNFAST-DEN-42: cần 7, còn 6" },
    { "field": "lines[3].quantity", "message": "RUNFAST-DEN-43: cần 2, còn 0" } ] }
```

## Đối tượng dùng chung

`UserRef` như tính năng 2. `WarehouseRef`: `{ id, code, name }`. `DocumentRef`: `{ id, code, kind, status }`.

**DocumentSummary** (trong danh sách): `{ id, code, kind, reason, status, warehouse: WarehouseRef, supplier: { id, name } | null,
documentDate, lineCount, createdBy, createdAt, confirmedBy, confirmedAt }`

**DocumentView** (chi tiết)

```json
{ "id": 120, "code": "PX-000057", "kind": "ISSUE", "reason": "CUSTOMER", "status": "DRAFT",
  "warehouse": { "id": 3, "code": "HN01", "name": "Kho Hà Nội" }, "supplier": null,
  "documentDate": "2026-12-22", "note": null,
  "lines": [ { "skuId": 41, "skuCode": "RUNFAST-DEN-42", "productName": "Giày chạy RunFast",
               "variant": "Đen, size 42", "unit": "đôi", "usable": true, "quantity": 4,
               "stockQuantity": 10, "originalQuantity": null, "compensatedQuantity": 0 } ],
  "compensates": null, "compensations": [],
  "version": 1, "createdBy": { "...": "UserRef" }, "createdAt": "...", "updatedBy": { "...": "UserRef" }, "updatedAt": "...",
  "confirmedBy": null, "confirmedAt": null, "cancelledBy": null, "cancelledAt": null }
```

- `stockQuantity`: tồn hiện tại của SKU ở kho của phiếu, chỉ để tham khảo (FR-019).
- `compensatedQuantity`: tổng đã bù bởi các phiếu bù đã xác nhận. Trên phiếu bù, đây là số đã bù của phiếu gốc, và
  `originalQuantity` là số lượng trên phiếu gốc. Phiếu thường có `originalQuantity = null`.
- `compensates`: `DocumentRef` của phiếu gốc. `compensations`: các `DocumentRef` phiếu bù, mọi trạng thái (FR-028).

## Phiếu nhập, phiếu xuất

Đọc: mọi vai trò, theo phạm vi kho. Ghi: chỉ STAFF, chặn ở tầng filter, và kho phải được phân và đang hoạt động.
Mọi endpoint có `{id}`: phiếu không tồn tại hoặc ngoài phạm vi trả 403 `FORBIDDEN` cùng thông báo (Admin: 404).

| Method | Path | Body / Query | Thành công | Lỗi |
|---|---|---|---|---|
| GET | `/api/stock-documents` 🔒 | `?q=&kind=&reason=&warehouseId=&status=&from=&to=&page=0&size=20` | 200 trang `DocumentSummary`, mới tạo nhất trước | 400, 403 |
| POST | `/api/stock-documents` 🔒 | `{ kind, reason, warehouseId, supplierId?, documentDate?, note?, lines: [{ skuId, quantity }] }` | 201 `DocumentView`, trạng thái `DRAFT` | 400, 403, 409 `CATALOG_INACTIVE` |
| GET | `/api/stock-documents/{id}` 🔒 | — | 200 `DocumentView` | 403, 404 |
| PATCH | `/api/stock-documents/{id}` 🔒 | `{ reason, supplierId?, documentDate, note?, lines, version }` (không có `kind`, `warehouseId`) | 200 `DocumentView` | 400, 403, 409 `DOCUMENT_NOT_DRAFT`, `STALE_DATA`, `CATALOG_INACTIVE` |
| DELETE | `/api/stock-documents/{id}` 🔒 | `?version=` (bắt buộc) | 204 | 400, 403, 409 `DOCUMENT_NOT_DRAFT`, `STALE_DATA` |
| POST | `/api/stock-documents/{id}/confirm` 🔒 | `{ version }` | 200 `DocumentView`, trạng thái `CONFIRMED` | 400, 403, 409 `DOCUMENT_NOT_DRAFT`, `STALE_DATA`, `DOCUMENT_EMPTY`, `CATALOG_INACTIVE`, `INSUFFICIENT_STOCK`, `OPENING_NOT_FIRST`, `COMPENSATION_EXCEEDED`, `RESOURCE_BUSY` |
| POST | `/api/stock-documents/{id}/cancel` 🔒 | `{ version }` | 200 `DocumentView`, trạng thái `CANCELLED` | 400, 403, 409 `DOCUMENT_NOT_DRAFT`, `STALE_DATA` |
| POST | `/api/stock-documents/{id}/compensations` 🔒 | `{ documentDate?, note, lines: [{ skuId, quantity }] }` | 201 `DocumentView` của phiếu bù, trạng thái `DRAFT` | 400, 403, 409 `COMPENSATION_NOT_ALLOWED` |

**Quy tắc khi lưu** (sai thì 400 `VALIDATION_FAILED` ở đúng trường):

- `reason` phải thuộc `kind`. Gửi `COMPENSATION` khi tạo phiếu thường bị từ chối; `PATCH` phiếu bù phải gửi đúng `COMPENSATION`.
- `supplierId` bắt buộc với `SUPPLIER`, và không được gửi với các `reason` khác.
- `documentDate` bỏ trống khi tạo thì là hôm nay theo giờ Việt Nam; không ở tương lai.
- `note` tối đa 500 ký tự; bắt buộc với `OTHER` và `COMPENSATION`.
- `lines` có thể rỗng, tối đa 200 dòng, không trùng `skuId`; `quantity` là số nguyên từ 1 đến 1.000.000.
- `skuId` hoặc `supplierId` không tồn tại: báo ở đúng trường đó.
- Phiếu bù: mọi `skuId` phải có trên phiếu gốc. Số lượng vượt mức chỉ bị chặn lúc xác nhận.

SKU, sản phẩm hoặc nhà cung cấp đã ngừng sử dụng thì trả 409 `CATALOG_INACTIVE` ở đúng dòng, kể cả dòng đã có từ trước khi ngừng.
Phiếu bù được miễn (FR-011).

**Danh sách**: `q` tìm một phần số phiếu, không phân biệt hoa thường. `from`, `to` là ngày trên phiếu (`yyyy-MM-dd`), gồm cả hai đầu;
`from` sau `to` trả 400. `warehouseId` ngoài phạm vi trả 403 (Admin: 404 `WAREHOUSE_NOT_FOUND` nếu không có kho).

## Tồn kho và thẻ kho

Chỉ có đọc. Không endpoint nào sửa được tồn kho hay thẻ kho (FR-030, FR-032).

| Method | Path | Body / Query | Thành công | Lỗi |
|---|---|---|---|---|
| GET | `/api/stock` 🔒 | `?q=&warehouseId=&skuId=&page=0&size=20` (`skuId` lặp lại được, tối đa 200) | 200 trang `StockView`, sắp theo mã SKU rồi mã kho | 400, 403, 404 `WAREHOUSE_NOT_FOUND` (chỉ Admin) |
| GET | `/api/warehouses/{warehouseId}/skus/{skuId}/ledger` 🔒 | `?from=&to=&page=0&size=20` | 200 `LedgerView` | 400, 403, 404 `WAREHOUSE_NOT_FOUND` (chỉ Admin), `SKU_NOT_FOUND` |

**StockView**: `{ warehouse: WarehouseRef, skuId, skuCode, productName, variant, unit, usable, quantity }`. `q` tìm như danh mục
(tính năng 2, FR-023). SKU chưa từng có biến động ở kho thì không có dòng; giao diện hiểu là 0.

**LedgerView**

```json
{ "warehouse": { "id": 3, "code": "HN01", "name": "Kho Hà Nội" },
  "sku": { "id": 41, "code": "RUNFAST-DEN-42", "productName": "Giày chạy RunFast", "variant": "Đen, size 42", "unit": "đôi" },
  "currentQuantity": 10, "openingBalance": 0, "closingBalance": 10,
  "entries": { "content": [
      { "id": 900, "change": 20, "balanceAfter": 20, "document": { "id": 118, "code": "PN-000031", "kind": "RECEIPT", "status": "CONFIRMED" },
        "reason": "SUPPLIER", "confirmedBy": { "...": "UserRef" }, "confirmedAt": "2026-12-22T02:00:00Z" } ],
    "page": 0, "size": 20, "totalElements": 3, "totalPages": 1 } }
```

- `entries` xếp theo thứ tự xác nhận, cũ trước.
- `from`, `to` là ngày xác nhận theo giờ Việt Nam, gồm cả hai đầu; bỏ trống là không giới hạn. `from` sau `to` trả 400.
- `openingBalance`, `closingBalance` tính cho cả khoảng đã chọn, không phải cho trang đang xem.

## Thay đổi với endpoint đã có

Không đổi đường dẫn hay định dạng, chỉ có dữ liệu thật để kiểm:

- `POST /api/admin/warehouses/{id}/deactivate`: trả 409 `WAREHOUSE_NOT_EMPTY`, nêu lý do như "còn tồn kho ở 12 SKU; còn 3 phiếu nháp"
  (FR-037).
- `PATCH`, `DELETE /api/skus/{id}` và trường `used` của `SkuView`: tính theo dòng phiếu còn tồn tại (FR-038).

## Tài liệu sống

`OpenApiContractTest` đọc thêm bảng endpoint của file này (10 endpoint). `OpenApiConfig` thêm liên kết tới file này.
