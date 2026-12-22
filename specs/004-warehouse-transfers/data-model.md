# Data Model: Chuyển kho (004-warehouse-transfers)

Migration `V4__warehouse_transfers.sql`: 2 bảng mới, 1 sequence, thêm cột cho `stock_ledger`, trigger ở mục cuối. Lý do lựa chọn:
[research.md](research.md).

## Bảng `stock_transfer` (phiếu chuyển)

Có 5 cột chung của tính năng 2 (`created_by`, `created_at`, `updated_by`, `updated_at`, `version`), cộng:

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | bigint | PK, tự tăng | |
| `code` | varchar(20) | NOT NULL, UNIQUE, không đổi | `CK-000001`, từ `transfer_number_seq` (FR-002, R9) |
| `from_warehouse_id` | bigint | NOT NULL, FK → `warehouse.id`, không đổi | FR-004 |
| `to_warehouse_id` | bigint | NOT NULL, FK → `warehouse.id`; CHECK khác `from_warehouse_id` | Đổi được khi còn nháp (FR-001, FR-004) |
| `document_date` | date | NOT NULL | Không ở tương lai, kiểm ở service theo giờ Việt Nam |
| `note` | varchar(500) | NULL | |
| `status` | varchar(20) | NOT NULL, CHECK theo bảng dưới, mặc định `DRAFT` | FR-003 |
| `shipped_by`, `shipped_at` | bigint FK → `app_user.id`, timestamptz | CHECK: có cả hai khi và chỉ khi `status` là `IN_TRANSIT`, `RECEIVED`, `RETURNED` | FR-006, FR-028 |
| `received_by`, `received_at` | như trên | CHECK: có cả hai khi và chỉ khi `status = RECEIVED` | FR-006 |
| `returned_by`, `returned_at` | như trên | CHECK: có cả hai khi và chỉ khi `status = RETURNED` | FR-006 |
| `return_reason` | varchar(500) | CHECK: không rỗng khi và chỉ khi `status = RETURNED` | FR-021b |
| `cancelled_by`, `cancelled_at` | như trên | CHECK: có cả hai khi và chỉ khi `status = CANCELLED` | FR-006 |

**Trạng thái**

| `status` | Tên trên giao diện | Người của kho đến xem được |
|---|---|---|
| `DRAFT` | Nháp | ✗ |
| `IN_TRANSIT` | Đang chuyển | ✓ |
| `RECEIVED` | Đã nhận | ✓ |
| `RETURNED` | Đã trả về | ✓ |
| `CANCELLED` | Đã hủy | ✗ |

```text
(tạo) → DRAFT ──(xác nhận xuất)──→ IN_TRANSIT ──(xác nhận nhận)──→ RECEIVED
          │ └──→ CANCELLED              └─────(nhận lại hàng)─────→ RETURNED
          └────→ (xóa hẳn)
```

Thao tác trên nháp khi phiếu không còn là nháp: 409 `DOCUMENT_NOT_DRAFT`. Nhận hoặc nhận lại khi phiếu không ở `IN_TRANSIT`: 409
`TRANSFER_NOT_IN_TRANSIT`.

Index: `(from_warehouse_id, id desc)`; `(to_warehouse_id, id desc)`; hai index một phần cho kiểm ngừng kho: `(from_warehouse_id)` khi
`status in ('DRAFT', 'IN_TRANSIT')` và `(to_warehouse_id)` khi `status = 'IN_TRANSIT'`.

## Bảng `stock_transfer_line`

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | bigint | PK, tự tăng | |
| `transfer_id` | bigint | NOT NULL, FK → `stock_transfer.id`, xóa theo phiếu | |
| `sku_id` | bigint | NOT NULL, FK → `sku.id` | |
| `quantity` | integer | NOT NULL, CHECK từ 1 đến 1.000.000 | Số đã chuyển |
| `position` | integer | NOT NULL | Thứ tự người dùng nhập, từ 0 |
| `received_quantity` | integer | NULL tới khi nhận; CHECK từ 0 đến `quantity` | FR-017 |
| `loss_reason` | varchar(20) | CHECK in (`MISSING`, `DAMAGED`, `SHORT_SHIPPED`, `OTHER`); có giá trị khi và chỉ khi `received_quantity < quantity` | FR-018 |
| `loss_note` | varchar(200) | Chỉ có khi có `loss_reason`; không rỗng khi `loss_reason = OTHER` | FR-018 |

`unique (transfer_id, sku_id)`. Tối đa 200 dòng, kiểm ở DTO. Index `(sku_id)` cho "đã có chứng từ"; index một phần `(transfer_id)` khi
`loss_reason is not null` cho bộ lọc "có hao hụt".

Hao hụt = `quantity - received_quantity`, tính khi đọc (R2).

| `loss_reason` | Tên trên giao diện |
|---|---|
| `MISSING` | Thất lạc |
| `DAMAGED` | Hư hỏng |
| `SHORT_SHIPPED` | Kho đi giao thiếu |
| `OTHER` | Lý do khác (ghi chú bắt buộc) |

## Thay đổi bảng `stock_ledger`

| Cột | Thay đổi |
|---|---|
| `document_line_id` | Cho phép NULL; vẫn UNIQUE |
| `transfer_line_id` | Mới: bigint, FK → `stock_transfer_line.id` |
| `transfer_leg` | Mới: varchar(10), CHECK in (`OUT`, `IN`, `RETURN`) |

Ràng buộc mới:

- đúng một trong hai cột `document_line_id`, `transfer_line_id` có giá trị;
- `transfer_leg` có giá trị khi và chỉ khi `transfer_line_id` có giá trị;
- `OUT` thì `change < 0`; `IN`, `RETURN` thì `change > 0`;
- mỗi dòng phiếu chuyển có tối đa một dòng `OUT`, và tối đa một dòng trong hai loại `IN`, `RETURN`: một unique index trên
  `(transfer_line_id, transfer_leg = 'OUT')`, dùng chung được cho khóa ngoại khi xóa dòng phiếu nháp.

Dòng đã có giữ nguyên. Thêm cột không đụng trigger cấm sửa của V3, vì trigger chặn lệnh sửa dữ liệu, không chặn đổi cấu trúc bảng.

| `transfer_leg` | Kho của dòng thẻ kho | `change` |
|---|---|---|
| `OUT` | kho đi | `-quantity` |
| `IN` | kho đến | `+received_quantity`, không có dòng nếu bằng 0 |
| `RETURN` | kho đi | `+quantity` |

## Bất biến

Ba bất biến thẻ kho của tính năng 3 vẫn đúng với mọi cặp kho–SKU. Thêm cho phiếu chuyển:

- Mỗi dòng của phiếu `RECEIVED`: `quantity = received_quantity + hao hụt`.
- Với mỗi SKU, tính trên toàn hệ thống: `sum(stock.quantity)` + hàng trên phiếu `IN_TRANSIT` + hao hụt trên phiếu `RECEIVED` = tổng nhập −
  tổng xuất của các phiếu nhập, xuất đã xác nhận (FR-023, SC-003).

## Trigger bảo vệ (R5)

| Bảng | Cho phép | Còn lại |
|---|---|---|
| `stock_transfer` | Sửa khi `DRAFT` (trừ `code`, `from_warehouse_id`); `DRAFT` → `IN_TRANSIT`, `CANCELLED`; `IN_TRANSIT` → `RECEIVED`, `RETURNED` mà không đổi số phiếu, hai kho, ngày, ghi chú; xóa khi `DRAFT` | từ chối |
| `stock_transfer_line` | Thêm, sửa, xóa khi phiếu `DRAFT`; khi `IN_TRANSIT` chỉ sửa `received_quantity`, `loss_reason`, `loss_note` | từ chối |

Sang `RECEIVED` cần mọi dòng đã có `received_quantity`; sang `IN_TRANSIT` hoặc `RETURNED` cần mọi dòng chưa có.

## Quan hệ

```text
warehouse 1 ──< stock_transfer (kho đi)
warehouse 1 ──< stock_transfer (kho đến)
stock_transfer 1 ──< stock_transfer_line >── 1 sku
stock_transfer_line 1 ── 0..2 stock_ledger   (OUT, rồi IN hoặc RETURN)
```

## Kiểm lại ở từng bước

| Điều kiện | Xuất | Nhận | Nhận lại | Lỗi |
|---|---|---|---|---|
| Thuộc đúng đầu kho, vai trò STAFF | kho đi | kho đến | kho đi | `FORBIDDEN` |
| Trạng thái | `DRAFT` | `IN_TRANSIT` | `IN_TRANSIT` | `DOCUMENT_NOT_DRAFT`, `TRANSFER_NOT_IN_TRANSIT` |
| `version` khớp (FR-026) | ✓ | – | – | `STALE_DATA` |
| Có ít nhất một dòng | ✓ | – | – | `DOCUMENT_EMPTY` |
| Kho đến đang hoạt động | ✓ | luôn đúng (FR-030) | – | `WAREHOUSE_INACTIVE` |
| SKU, sản phẩm đang sử dụng | ✓ | miễn (FR-020) | miễn (FR-021c) | `CATALOG_INACTIVE` |
| Đủ hàng ở kho đi | ✓ | – | – | `INSUFFICIENT_STOCK` |
| Đủ mọi SKU, số thực nhận và lý do hợp lệ | – | ✓ | – | `VALIDATION_FAILED` |
| Có lý do trả về | – | – | ✓ | `VALIDATION_FAILED` |

## Quyền theo vai trò (phạm vi tính năng 4)

| Chức năng | ADMIN | MANAGER | STAFF |
|---|---|---|---|
| Tạo, sửa, hủy, xóa, xác nhận xuất, nhận lại hàng | ✗ | ✗ | được phân vào kho đi |
| Xác nhận nhận | ✗ | ✗ | được phân vào kho đến |
| Xem phiếu Nháp, Đã hủy | mọi phiếu | kho đi | kho đi |
| Xem phiếu Đang chuyển, Đã nhận, Đã trả về | mọi phiếu | kho đi hoặc kho đến | kho đi hoặc kho đến |
| Mã và tên mọi kho đang hoạt động | có sẵn ở trang kho | ✗ | ✓ |
