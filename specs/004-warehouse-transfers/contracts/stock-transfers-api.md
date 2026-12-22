# API Contract: Chuyển kho (004-warehouse-transfers)

Tiếp nối [contract tính năng 3](../../003-receipts-issues-ledger/contracts/stock-documents-api.md): cùng định dạng lỗi, lỗi theo dòng
`lines[i].…`, dạng trang kết quả, `UserRef`, `WarehouseRef` và ký hiệu 🔒 (cần `Authorization: Bearer`). Mọi endpoint ở đây đều 🔒.

## Mã lỗi mới

| HTTP | `code` | Khi nào |
|---|---|---|
| 409 | `TRANSFER_NOT_IN_TRANSIT` | Nhận hoặc nhận lại phiếu không ở trạng thái Đang chuyển; `message` nêu ai đã nhận hoặc nhận lại, lúc nào (FR-003, FR-022) |
| 409 | `WAREHOUSE_INACTIVE` | Kho đến đã ngừng hoạt động, lúc lưu hoặc lúc xác nhận xuất; lỗi ở trường `toWarehouseId` (FR-015) |

Mã đã có được dùng lại: `VALIDATION_FAILED`, `FORBIDDEN`, `DOCUMENT_NOT_FOUND`, `DOCUMENT_NOT_DRAFT`, `DOCUMENT_EMPTY`, `STALE_DATA`,
`CATALOG_INACTIVE`, `INSUFFICIENT_STOCK`, `RESOURCE_BUSY`.

`INSUFFICIENT_STOCK` và `CATALOG_INACTIVE` liệt kê **mọi** dòng bị lỗi, theo thứ tự `lines` trong `TransferView`.

## Đối tượng dùng chung

**TransferSummary** (trong danh sách): `{ id, code, status, fromWarehouse: WarehouseRef, toWarehouse: WarehouseRef, documentDate,
lineCount, lossTotal, createdBy, createdAt, shippedAt, receivedAt }`. `lossTotal` là tổng hao hụt của phiếu, bằng 0 khi chưa nhận hoặc
nhận đủ.

**TransferView** (chi tiết)

```json
{ "id": 12, "code": "CK-000012", "status": "RECEIVED",
  "fromWarehouse": { "id": 3, "code": "HN01", "name": "Kho Hà Nội" },
  "toWarehouse": { "id": 5, "code": "DN01", "name": "Kho Đà Nẵng" },
  "documentDate": "2026-12-22", "note": null, "returnReason": null,
  "lines": [ { "skuId": 41, "skuCode": "RUNFAST-DEN-42", "productName": "Giày chạy RunFast",
               "variant": "Đen, size 42", "unit": "đôi", "usable": true, "quantity": 20,
               "stockQuantity": null,
               "receivedQuantity": 18, "lossQuantity": 2, "lossReason": "DAMAGED", "lossNote": "Rách thùng, ướt 2 đôi" } ],
  "canShip": false, "canReceive": false, "canReturn": false,
  "version": 3, "createdBy": { "...": "UserRef" }, "createdAt": "...", "updatedBy": { "...": "UserRef" }, "updatedAt": "...",
  "shippedBy": { "...": "UserRef" }, "shippedAt": "...", "receivedBy": { "...": "UserRef" }, "receivedAt": "...",
  "returnedBy": null, "returnedAt": null, "cancelledBy": null, "cancelledAt": null }
```

- `stockQuantity`: tồn hiện tại ở kho đi, chỉ có khi phiếu là Nháp; các trạng thái khác là null (FR-012, FR-016).
- `receivedQuantity`, `lossQuantity`: null cho tới khi nhận hàng. `lossReason`, `lossNote`: null khi nhận đủ.
- `canShip`, `canReceive`, `canReturn`: người đang xem có làm được bước đó không, tính theo trạng thái, vai trò và kho được phân. `canShip`
  cũng là quyền sửa, hủy, xóa. Đây chỉ để giao diện hiện đúng nút; server vẫn kiểm lại ở mọi yêu cầu (FR-010).

## Phiếu chuyển

Đọc: mọi vai trò, theo phạm vi ở [data-model.md](../data-model.md) mục "Quyền theo vai trò". Ghi: chỉ STAFF, chặn ở tầng filter.
Mọi endpoint có `{id}`: phiếu không tồn tại hoặc không được xem trả 403 `FORBIDDEN` cùng thông báo (Admin: 404 `DOCUMENT_NOT_FOUND`).

| Method | Path | Body / Query | Thành công | Lỗi |
|---|---|---|---|---|
| GET | `/api/stock-transfers` 🔒 | `?q=&fromWarehouseId=&toWarehouseId=&status=&from=&to=&hasLoss=&page=0&size=20` | 200 trang `TransferSummary`, mới tạo nhất trước | 400 |
| POST | `/api/stock-transfers` 🔒 | `{ fromWarehouseId, toWarehouseId, documentDate?, note?, lines: [{ skuId, quantity }] }` | 201 `TransferView`, trạng thái `DRAFT` | 400, 403, 409 `CATALOG_INACTIVE`, `WAREHOUSE_INACTIVE` |
| GET | `/api/stock-transfers/destinations` 🔒 | không có | 200 `[WarehouseRef]`, mọi kho đang hoạt động, sắp theo mã; chỉ STAFF | 403 |
| GET | `/api/stock-transfers/warehouses` 🔒 | không có | 200 `[WarehouseRef]`, các kho có trên phiếu người gọi xem được, sắp theo mã | không có |
| GET | `/api/stock-transfers/{id}` 🔒 | không có | 200 `TransferView` | 403, 404 |
| PATCH | `/api/stock-transfers/{id}` 🔒 | `{ toWarehouseId, documentDate, note?, lines, version }` (không có `fromWarehouseId`) | 200 `TransferView` | 400, 403, 409 `DOCUMENT_NOT_DRAFT`, `STALE_DATA`, `CATALOG_INACTIVE`, `WAREHOUSE_INACTIVE` |
| DELETE | `/api/stock-transfers/{id}` 🔒 | `?version=` (bắt buộc) | 204 | 400, 403, 409 `DOCUMENT_NOT_DRAFT`, `STALE_DATA` |
| POST | `/api/stock-transfers/{id}/cancel` 🔒 | `{ version }` | 200 `TransferView`, trạng thái `CANCELLED` | 400, 403, 409 `DOCUMENT_NOT_DRAFT`, `STALE_DATA` |
| POST | `/api/stock-transfers/{id}/ship` 🔒 | `{ version }` | 200 `TransferView`, trạng thái `IN_TRANSIT` | 400, 403, 409 `DOCUMENT_NOT_DRAFT`, `STALE_DATA`, `DOCUMENT_EMPTY`, `CATALOG_INACTIVE`, `WAREHOUSE_INACTIVE`, `INSUFFICIENT_STOCK`, `RESOURCE_BUSY` |
| POST | `/api/stock-transfers/{id}/receive` 🔒 | `{ lines: [{ skuId, receivedQuantity, lossReason?, lossNote? }] }` | 200 `TransferView`, trạng thái `RECEIVED` | 400, 403, 409 `TRANSFER_NOT_IN_TRANSIT`, `RESOURCE_BUSY` |
| POST | `/api/stock-transfers/{id}/return` 🔒 | `{ reason }` | 200 `TransferView`, trạng thái `RETURNED` | 400, 403, 409 `TRANSFER_NOT_IN_TRANSIT`, `RESOURCE_BUSY` |

**Quy tắc khi lưu nháp** (FR-032; sai thì 400 `VALIDATION_FAILED` ở đúng trường):

- `toWarehouseId` phải khác kho đi và phải tồn tại. Kho đi phải được phân và đang hoạt động (403 như tính năng 3).
- `documentDate`, `note`, `lines` theo quy tắc của phiếu nhập, xuất: ngày không ở tương lai, ghi chú tối đa 500 ký tự, tối đa 200 dòng,
  không trùng `skuId`, `quantity` là số nguyên từ 1 đến 1.000.000. `lines` có thể rỗng khi lưu nháp.

**Quy tắc khi nhận hàng** (sai thì 400 `VALIDATION_FAILED`, phiếu vẫn Đang chuyển):

- `lines` phải có đủ mọi SKU trên phiếu, mỗi SKU đúng một lần. SKU lạ hoặc trùng báo ở `lines[i].skuId`; thiếu SKU báo ở `lines`.
- `receivedQuantity` là số nguyên từ 0 đến số đã chuyển.
- Nhận thiếu: `lossReason` bắt buộc, là một trong `MISSING`, `DAMAGED`, `SHORT_SHIPPED`, `OTHER`; `lossNote` tối đa 200 ký tự, bắt buộc
  với `OTHER`. Nhận đủ: không được gửi `lossReason`, `lossNote`.
- Chỉ số `i` tính theo thứ tự gửi lên.

**Nhận lại hàng**: `reason` bắt buộc, tối đa 500 ký tự. Luôn trả về toàn bộ số đã chuyển.

**Danh sách**: `q`, `from`, `to` như danh sách phiếu nhập, xuất. `hasLoss=true` chỉ lấy phiếu có dòng nhận thiếu; bỏ trống là không lọc.
Lọc theo kho không được phân không phải lỗi: kết quả chỉ gồm phiếu người gọi vốn xem được.

## Thay đổi với endpoint đã có

- `GET /api/warehouses/{warehouseId}/skus/{skuId}/ledger`: `entries.content[]` thêm trường `transfer`. Dòng từ phiếu chuyển có `document` và
  `reason` là null; dòng từ phiếu nhập, xuất có `transfer` là null.

  ```json
  { "id": 910, "change": -4, "balanceAfter": 6, "document": null, "reason": null,
    "transfer": { "id": 12, "code": "CK-000012", "leg": "OUT",
                  "otherWarehouse": { "id": 5, "code": "DN01", "name": "Kho Đà Nẵng" } },
    "confirmedBy": { "...": "UserRef" }, "confirmedAt": "2026-12-22T03:00:00Z" }
  ```

  `leg`: `OUT` là chuyển đi, `IN` là chuyển đến, `RETURN` là hàng trả về. `otherWarehouse` là kho ở đầu kia của phiếu.
- `POST /api/admin/warehouses/{id}/deactivate`: 409 `WAREHOUSE_NOT_EMPTY` có thêm lý do như "còn 1 phiếu chuyển nháp; còn 2 phiếu đang
  chuyển" (FR-030).
- `PATCH`, `DELETE /api/skus/{id}` và trường `used` của `SkuView`: tính thêm dòng phiếu chuyển (FR-031).

## Tài liệu sống

`OpenApiContractTest` đọc thêm bảng endpoint của file này (11 endpoint). `OpenApiConfig` thêm liên kết tới file này.
