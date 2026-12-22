# Data Model: Nhập kho, xuất kho và thẻ kho (003-receipts-issues-ledger)

Migration `V3__receipts_issues_ledger.sql`: 4 bảng, 2 sequence, các trigger ở mục cuối. Lý do lựa chọn: [research.md](research.md).

## Bảng `stock_document` (phiếu nhập, phiếu xuất)

Có 5 cột chung của tính năng 2 (`created_by`, `created_at`, `updated_by`, `updated_at`, `version`), cộng:

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | bigint | PK, tự tăng | |
| `code` | varchar(20) | NOT NULL, UNIQUE, không đổi sau khi tạo | `PN-000001` hoặc `PX-000001`, từ sequence (FR-004, R9) |
| `kind` | varchar(10) | NOT NULL, CHECK in (`RECEIPT`, `ISSUE`), không đổi | |
| `reason` | varchar(20) | NOT NULL, CHECK theo `kind` (bảng dưới) | FR-014, FR-016 |
| `warehouse_id` | bigint | NOT NULL, FK → `warehouse.id`, không đổi | FR-006 |
| `supplier_id` | bigint | FK → `supplier.id`; CHECK: có giá trị khi và chỉ khi `reason = SUPPLIER` | FR-014 |
| `document_date` | date | NOT NULL | Không ở tương lai, kiểm ở service theo giờ Việt Nam (FR-009) |
| `note` | varchar(500) | NULL; CHECK: không rỗng khi `reason` là `OTHER` hoặc `COMPENSATION` | FR-010, FR-017, FR-029 |
| `status` | varchar(20) | NOT NULL, CHECK in (`DRAFT`, `CONFIRMED`, `CANCELLED`), mặc định `DRAFT` | FR-005 |
| `compensates_id` | bigint | FK → `stock_document.id`, không đổi; CHECK: có giá trị khi và chỉ khi `reason = COMPENSATION` | FR-025, FR-028 |
| `confirmed_by`, `confirmed_at` | bigint FK → `app_user.id`, timestamptz | CHECK: có cả hai khi và chỉ khi `status = CONFIRMED` | FR-012 |
| `cancelled_by`, `cancelled_at` | bigint FK → `app_user.id`, timestamptz | CHECK: có cả hai khi và chỉ khi `status = CANCELLED` | FR-012 |

**Giá trị của `reason`**

| `kind` | `reason` | Tên trên giao diện | Ai đặt |
|---|---|---|---|
| `RECEIPT` | `SUPPLIER` | Nhập từ nhà cung cấp | Nhân viên (mặc định) |
| `RECEIPT` | `OPENING` | Tồn ban đầu | Nhân viên |
| `RECEIPT` | `COMPENSATION` | Bù phiếu sai | Hệ thống |
| `ISSUE` | `CUSTOMER` | Giao khách | Nhân viên |
| `ISSUE` | `INTERNAL` | Dùng nội bộ | Nhân viên |
| `ISSUE` | `DAMAGED` | Hàng hỏng | Nhân viên |
| `ISSUE` | `OTHER` | Lý do khác | Nhân viên, ghi chú bắt buộc |
| `ISSUE` | `COMPENSATION` | Bù phiếu sai | Hệ thống |

Phiếu nháp đổi được `reason` trong các giá trị Nhân viên được chọn của cùng `kind`. Phiếu bù không đổi được `reason`.

**Trạng thái**

```text
(tạo) → DRAFT → CONFIRMED
          │ └──→ CANCELLED
          └────→ (xóa hẳn)
```

Mọi chuyển đổi khác bị từ chối với 409 `DOCUMENT_NOT_DRAFT`.

Index: `(warehouse_id, id desc)`; `(warehouse_id)` với điều kiện `status = 'DRAFT'` để đếm phiếu nháp; `(compensates_id)`.

## Bảng `stock_document_line`

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | bigint | PK, tự tăng | |
| `document_id` | bigint | NOT NULL, FK → `stock_document.id`, xóa theo phiếu | |
| `sku_id` | bigint | NOT NULL, FK → `sku.id` | |
| `quantity` | integer | NOT NULL, CHECK từ 1 đến 1.000.000 | FR-008 |
| `position` | integer | NOT NULL | Thứ tự người dùng nhập, từ 0; dùng làm chỉ số trong lỗi `lines[i]` |

`unique (document_id, sku_id)` (FR-008). Tối đa 200 dòng, kiểm ở DTO. Index `(sku_id)` cho kiểm "đã có chứng từ".

"SKU đã có chứng từ" (FR-038) = có ít nhất một dòng ở bảng này, bất kể trạng thái phiếu. Xóa phiếu nháp thì dòng mất theo, và
SKU có thể trở lại "chưa dùng".

## Bảng `stock` (tồn kho)

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `warehouse_id` | bigint | PK (ghép), FK → `warehouse.id` | |
| `sku_id` | bigint | PK (ghép), FK → `sku.id` | |
| `quantity` | bigint | NOT NULL, CHECK `>= 0` | FR-022, FR-030 |

Dòng được tạo ở biến động đầu tiên và không bị xóa, nên SKU về 0 vẫn hiện (FR-035). Index phụ `(sku_id)`.

## Bảng `stock_ledger` (thẻ kho)

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | bigint | PK, tự tăng | Thứ tự trong một cặp kho–SKU là thứ tự xác nhận (R12) |
| `warehouse_id` | bigint | NOT NULL | FK ghép `(warehouse_id, sku_id)` → `stock` |
| `sku_id` | bigint | NOT NULL | |
| `document_line_id` | bigint | NOT NULL, UNIQUE, FK → `stock_document_line.id` | Mỗi dòng phiếu sinh đúng một dòng (FR-031) |
| `change` | integer | NOT NULL, CHECK khác 0 | Dương là nhập, âm là xuất |
| `balance_after` | bigint | NOT NULL, CHECK `>= 0` | Tồn sau thay đổi |
| `confirmed_by` | bigint | NOT NULL, FK → `app_user.id` | |
| `confirmed_at` | timestamptz | NOT NULL | |

Phiếu gốc, loại nhập và lý do xuất lấy qua `document_line_id`, không chép lại. Index: `(warehouse_id, sku_id, id)`,
`(warehouse_id, sku_id, confirmed_at)`. Tính năng 4 và 6 sẽ thêm cột tham chiếu chứng từ của mình bằng migration riêng.

**Bất biến** (FR-033), đúng sau mọi transaction, với mỗi cặp kho–SKU:

- `sum(change) = stock.quantity`;
- `balance_after` của một dòng = `balance_after` của dòng trước (0 nếu là dòng đầu) + `change`;
- `balance_after` của dòng cuối = `stock.quantity`.

## Trigger bảo vệ (research R4)

| Bảng | Chặn |
|---|---|
| `stock_ledger` | `update`, `delete`, `truncate` |
| `stock_document` | `update`, `delete` khi trạng thái cũ khác `DRAFT` |
| `stock_document_line` | `insert`, `update`, `delete` khi phiếu của dòng có trạng thái khác `DRAFT` |

Xóa phiếu nháp kéo theo xóa dòng: lúc đó phiếu không còn, nên trigger của dòng cho qua.

## Quan hệ

```text
warehouse 1 ──< stock_document 1 ──< stock_document_line >── 1 sku
supplier  1 ──< stock_document (chỉ phiếu nhập từ nhà cung cấp)
stock_document (gốc) 1 ──< stock_document (phiếu bù)
stock_document_line 1 ── 0..1 stock_ledger >── 1 stock
warehouse 1 ──< stock >── 1 sku
```

## Kiểm lại lúc xác nhận

| Điều kiện | Phiếu thường | Phiếu bù | Lỗi |
|---|---|---|---|
| Là Nháp | ✓ | ✓ | `DOCUMENT_NOT_DRAFT` |
| `version` khớp | ✓ | ✓ | `STALE_DATA` |
| Có ít nhất một dòng | ✓ | ✓ | `DOCUMENT_EMPTY` |
| Kho đang hoạt động | ✓ | ✓ | `FORBIDDEN` (thông báo của tính năng 2) |
| SKU, sản phẩm, nhà cung cấp đang sử dụng | ✓ | miễn (FR-011) | `CATALOG_INACTIVE` |
| SKU chưa có biến động ở kho | chỉ `OPENING` | – | `OPENING_NOT_FIRST` |
| Tổng bù không vượt số gốc | – | ✓ | `COMPENSATION_EXCEEDED` |
| Đủ hàng | phiếu xuất | phiếu bù dạng xuất | `INSUFFICIENT_STOCK` |

## Quyền theo vai trò (phạm vi tính năng 3)

| Chức năng | ADMIN | MANAGER | STAFF |
|---|---|---|---|
| Tạo, sửa, xác nhận, hủy, xóa phiếu; tạo phiếu bù | ✗ | ✗ | kho được phân |
| Xem phiếu | mọi kho | kho được phân | kho được phân |
| Xem tồn kho, thẻ kho | mọi kho | kho được phân | kho được phân |
| Sửa trực tiếp tồn kho, thẻ kho | ✗ | ✗ | ✗ |
