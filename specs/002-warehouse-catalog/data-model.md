# Data Model: Kho, phân người vào kho và danh mục (002-warehouse-catalog)

Migration `V2__warehouse_catalog.sql`. Mọi bảng mới có 5 cột chung (research R6, R7):

| Cột | Kiểu | Ràng buộc |
|---|---|---|
| `created_by` | bigint | NOT NULL, FK → `app_user.id` |
| `created_at` | timestamptz | NOT NULL |
| `updated_by` | bigint | NOT NULL, FK → `app_user.id` |
| `updated_at` | timestamptz | NOT NULL |
| `version` | bigint | NOT NULL, mặc định 0; tăng mỗi lần sửa (optimistic locking, FR-028) |

Riêng `warehouse_assignment` chỉ có `assigned_by` và `assigned_at`, vì phân công không sửa được, chỉ thêm hoặc xóa.

Extension: `unaccent`, `pg_trgm`. Hàm `immutable_unaccent(text)` bọc `unaccent` để dùng được trong cột sinh và
index (research R5).

## Bảng `warehouse`

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | bigint | PK, tự tăng | |
| `code` | varchar(20) | NOT NULL, UNIQUE, CHECK `code = upper(code)` và `code ~ '^[A-Z0-9-]{2,20}$'` | Không đổi sau khi tạo — FR-001, FR-002 |
| `name` | varchar(100) | NOT NULL, không rỗng | FR-002 |
| `address` | varchar(255) | NOT NULL, không rỗng | FR-002 |
| `status` | varchar(20) | NOT NULL, CHECK in (`ACTIVE`, `INACTIVE`), mặc định `ACTIVE` | FR-003 |

**Trạng thái**

```text
ACTIVE ⇄ INACTIVE   (chỉ Admin; ACTIVE → INACTIVE bị từ chối khi WarehouseClosingCheck báo còn vướng — FR-003a)
```

Không có xóa. Kho `INACTIVE` không nhận chứng từ mới (FR-004, các tính năng sau kiểm qua `WarehouseAccessService`).

## Bảng `warehouse_assignment`

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `warehouse_id` | bigint | PK (ghép), FK → `warehouse.id` | |
| `user_id` | bigint | PK (ghép), FK → `app_user.id` | Chỉ MANAGER hoặc STAFF; kiểm ở service — FR-007 |
| `assigned_by` | bigint | NOT NULL, FK → `app_user.id` | |
| `assigned_at` | timestamptz | NOT NULL | |

Index phụ `(user_id)` để lấy nhanh các kho của một người (R1, FR-012). Khóa chính ghép bảo đảm mỗi cặp người–kho
có tối đa một dòng (FR-008). Gỡ phân công là xóa dòng; dấu vết nằm ở `security_event` (FR-013).

Đổi vai trò, khóa, mở khóa tài khoản không đụng tới bảng này (spec, Edge Cases).

## Bảng `product`

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | bigint | PK, tự tăng | |
| `name` | varchar(150) | NOT NULL, không rỗng | FR-015 |
| `description` | varchar(1000) | NULL | |
| `status` | varchar(20) | NOT NULL, CHECK in (`ACTIVE`, `INACTIVE`) | FR-021 |
| `search_text` | text | Sinh tự động: `lower(immutable_unaccent(name))`; index GIN trigram | FR-023 |

Xóa được khi chưa có SKU nào, nếu còn SKU thì trả 409 `PRODUCT_HAS_SKUS` (FR-020). Chưa có tên sản phẩm trùng thì
không chặn; hai sản phẩm cùng tên được phép.

## Bảng `sku`

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | bigint | PK, tự tăng | Các tính năng sau tham chiếu SKU bằng `id` |
| `product_id` | bigint | NOT NULL, FK → `product.id` | Không đổi sau khi tạo — FR-019 |
| `code` | varchar(40) | NOT NULL, UNIQUE, CHECK `code = upper(code)` và `code ~ '^[A-Z0-9-]{3,40}$'` | FR-017; sửa được khi chưa dùng — FR-018 |
| `variant` | varchar(100) | NOT NULL, không rỗng | Mô tả biến thể tự do — FR-016, clarify Q4 |
| `unit` | varchar(20) | NOT NULL, không rỗng | Sửa được khi chưa dùng — FR-018 |
| `status` | varchar(20) | NOT NULL, CHECK in (`ACTIVE`, `INACTIVE`) | FR-021 |
| `search_text` | text | Sinh tự động: `lower(immutable_unaccent(code || ' ' || variant))`; index GIN trigram | FR-023 |

"Đã dùng" = `SkuUsageCheck` có bean nào trả `true` (research R4). Đã dùng thì: sửa `code` hoặc `unit`, hoặc xóa, đều
bị từ chối với 409 `SKU_IN_USE`. Chưa dùng thì xóa thật dòng, và mã được giải phóng để dùng lại (clarify Q3).

**Dùng được cho chứng từ mới** (`usable`, tính khi đọc, research R9) = `sku.status = ACTIVE` và
`product.status = ACTIVE`.

## Bảng `supplier`

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | bigint | PK, tự tăng | |
| `name` | varchar(150) | NOT NULL, không rỗng | FR-024 |
| `phone` | varchar(30) | NOT NULL | Lưu như người dùng nhập (đã trim); validate ở DTO: `^\+?[0-9 .-]+$` và 8–15 chữ số |
| `phone_digits` | varchar(15) | Sinh tự động: bỏ mọi ký tự không phải số khỏi `phone` | Tìm theo số điện thoại bất kể cách viết |
| `address` | varchar(255) | NULL | |
| `status` | varchar(20) | NOT NULL, CHECK in (`ACTIVE`, `INACTIVE`) | FR-025; không có xóa |
| `search_text` | text | Sinh tự động: `lower(immutable_unaccent(name))`; index GIN trigram | FR-026 |

Tên và số điện thoại không bắt buộc duy nhất (spec, Assumptions).

## Bảng `security_event` (đã có, tính năng 1)

Thêm 2 loại sự kiện. `target_user_id` là người được phân hoặc gỡ, `detail` là mã kho (FR-013):

| Loại | Khi nào |
|---|---|
| `WAREHOUSE_ASSIGNED` | Admin phân một người vào kho (lần phân lại không ghi) |
| `WAREHOUSE_UNASSIGNED` | Admin gỡ một người khỏi kho (gỡ người không có không ghi) |

## Quan hệ

```text
warehouse 1 ──< warehouse_assignment >── 1 app_user
product   1 ──< sku
app_user  1 ──< (created_by, updated_by) của warehouse, product, sku, supplier
```

## Quyền theo vai trò (phạm vi tính năng 2)

| Chức năng | ADMIN | MANAGER | STAFF |
|---|---|---|---|
| Tạo, sửa, đổi trạng thái kho | ✓ | ✗ | ✗ |
| Phân, gỡ người khỏi kho | ✓ | ✗ | ✗ |
| Xem kho | mọi kho | kho được phân | kho được phân |
| Xem người được phân ở một kho | ✓ (kèm email) | kho được phân (họ tên, vai trò) | kho được phân (họ tên, vai trò) |
| Xem các kho của một người bất kỳ | ✓ | ✗ | ✗ |
| Xem sản phẩm, SKU, nhà cung cấp | ✓ | ✓ | ✓ |
| Thêm, sửa, xóa, đổi trạng thái sản phẩm và SKU | ✗ | ✓ (mọi Quản lý kho, clarify Q1) | ✗ |
| Thêm, sửa, đổi trạng thái nhà cung cấp | ✗ | ✓ | ✗ |

"Kho được phân" kiểm ở server mỗi request qua `WarehouseAccessService` (research R1). Kho không được phân hoặc không
tồn tại trả cùng lỗi 403 `FORBIDDEN` với MANAGER và STAFF (research R2).
