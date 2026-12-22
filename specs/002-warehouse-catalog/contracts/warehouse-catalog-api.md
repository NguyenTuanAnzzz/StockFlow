# API Contract: Kho, phân người vào kho và danh mục (002-warehouse-catalog)

Tiếp nối [contracts/auth-api.md](../../001-auth-rbac/contracts/auth-api.md) của tính năng 1: cùng định dạng lỗi,
cùng dạng trang kết quả, cùng ký hiệu 🔒 (cần `Authorization: Bearer`). Mọi endpoint ở đây đều 🔒.

## Mã lỗi mới

| HTTP | `code` | Khi nào |
|---|---|---|
| 404 | `WAREHOUSE_NOT_FOUND` | Admin gọi một kho không tồn tại (MANAGER, STAFF nhận 403 `FORBIDDEN`, research R2) |
| 404 | `PRODUCT_NOT_FOUND` | Không có sản phẩm |
| 404 | `SKU_NOT_FOUND` | Không có SKU |
| 404 | `SUPPLIER_NOT_FOUND` | Không có nhà cung cấp |
| 405 | `METHOD_NOT_ALLOWED` | Đường dẫn có nhưng không nhận method đó, ví dụ `DELETE /api/suppliers/{id}` (FR-025) |
| 409 | `WAREHOUSE_CODE_TAKEN` | Mã kho đã dùng (FR-001) |
| 409 | `SKU_CODE_TAKEN` | Mã SKU đã dùng (FR-017) |
| 409 | `WAREHOUSE_NOT_EMPTY` | Đóng kho khi còn tồn kho, phiếu nháp hoặc hàng đang chuyển; `message` liệt kê lý do (FR-003a) |
| 409 | `SKU_IN_USE` | Sửa mã, đơn vị tính hoặc xóa SKU đã có chứng từ (FR-018, FR-020) |
| 409 | `PRODUCT_HAS_SKUS` | Xóa sản phẩm còn SKU (FR-020) |
| 409 | `STALE_DATA` | `version` gửi lên khác bản hiện tại: người khác đã sửa (FR-028) |
| 409 | `ADMIN_PROTECTED` | Phân tài khoản Admin vào kho (FR-007; mã có sẵn từ tính năng 1) |
| 400 | `VALIDATION_FAILED` | Như tính năng 1; thêm trường hợp phân người không phải MANAGER/STAFF |

## Đối tượng dùng chung

**UserRef**: `{ "id": 7, "fullName": "Nguyễn An" }`. Dùng cho `createdBy`, `updatedBy`.

**WarehouseView**

```json
{ "id": 3, "code": "HN01", "name": "Kho Hà Nội", "address": "12 Láng Hạ, Hà Nội", "status": "ACTIVE",
  "memberCount": 4, "version": 2,
  "createdBy": { "id": 1, "fullName": "Admin" }, "createdAt": "2026-12-22T02:00:00Z",
  "updatedBy": { "id": 1, "fullName": "Admin" }, "updatedAt": "2026-12-22T03:00:00Z" }
```

**MemberView**: `{ "userId": 7, "fullName": "Nguyễn An", "role": "STAFF" }`. Khi người gọi là Admin, có thêm
`email`, `status` và `assignedAt` (FR-014).

**ProductView**: `{ id, name, description, status, skuCount, version, createdBy, createdAt, updatedBy, updatedAt }`.
Chi tiết (`GET /api/products/{id}`) có thêm `skus: [SkuView]`.

**SkuView**

```json
{ "id": 41, "productId": 9, "productName": "Giày chạy RunFast", "code": "RUNFAST-DEN-42",
  "variant": "Đen, size 42", "unit": "đôi", "status": "ACTIVE", "usable": true, "used": false,
  "version": 0, "createdBy": { "...": "UserRef" }, "createdAt": "...", "updatedBy": { "...": "UserRef" },
  "updatedAt": "..." }
```

- `usable` = SKU và sản phẩm đều đang sử dụng (research R9).
- `used` = đã xuất hiện trên chứng từ; khi `true` thì giao diện khóa ô mã và ô đơn vị tính.

**SupplierView**: `{ id, name, phone, address, status, version, createdBy, createdAt, updatedBy, updatedAt }`.

## Kho (mọi vai trò xem, theo phạm vi)

Admin thấy mọi kho. MANAGER và STAFF chỉ thấy kho được phân; kho khác hoặc không tồn tại trả 403 `FORBIDDEN`
(research R1, R2).

| Method | Path | Body / Query | Thành công | Lỗi |
|---|---|---|---|---|
| GET | `/api/warehouses` 🔒 | `?q=&status=&page=0&size=20` (`q` tìm theo mã, tên) | 200 trang `WarehouseView`, sắp theo mã | 400 |
| GET | `/api/warehouses/{id}` 🔒 | — | 200 `WarehouseView` | 403, 404 (chỉ Admin) |
| GET | `/api/warehouses/{id}/members` 🔒 | — | 200 `[MemberView]`, sắp theo họ tên | 403, 404 (chỉ Admin) |

Trang "Kho của tôi" của MANAGER và STAFF dùng chính `GET /api/warehouses`. Danh sách rỗng thì giao diện hiện "Bạn chưa
được phân vào kho nào, hãy liên hệ Admin".

## Quản trị kho (chỉ ADMIN, chặn ở tầng filter như `/api/admin/**` của tính năng 1)

| Method | Path | Body | Thành công | Lỗi |
|---|---|---|---|---|
| POST | `/api/admin/warehouses` 🔒 | `{ code, name, address }` | 201 `WarehouseView` | 400, 409 `WAREHOUSE_CODE_TAKEN` |
| PATCH | `/api/admin/warehouses/{id}` 🔒 | `{ name, address, version }` (không có `code`, FR-002) | 200 `WarehouseView` | 400, 404, 409 `STALE_DATA` |
| POST | `/api/admin/warehouses/{id}/deactivate` 🔒 | — | 200 `WarehouseView`; đã ngừng thì giữ nguyên | 404, 409 `WAREHOUSE_NOT_EMPTY` |
| POST | `/api/admin/warehouses/{id}/activate` 🔒 | — | 200 `WarehouseView`; đang hoạt động thì giữ nguyên | 404 |
| PUT | `/api/admin/warehouses/{id}/members/{userId}` 🔒 | — | 204; đã được phân thì không đổi, không ghi nhật ký (FR-008) | 400 (không phải MANAGER/STAFF), 404 `WAREHOUSE_NOT_FOUND`, `USER_NOT_FOUND`, 409 `ADMIN_PROTECTED` |
| DELETE | `/api/admin/warehouses/{id}/members/{userId}` 🔒 | — | 204; không được phân thì không đổi | 404 `WAREHOUSE_NOT_FOUND`, `USER_NOT_FOUND` |
| GET | `/api/admin/users/{id}/warehouses` 🔒 | — | 200 `[WarehouseView]` các kho của người đó (FR-012) | 404 `USER_NOT_FOUND` |

Phân và gỡ ghi `WAREHOUSE_ASSIGNED`, `WAREHOUSE_UNASSIGNED` vào nhật ký bảo mật, với `detail` là mã kho (FR-013).
Màn hình nhật ký có sẵn ở tính năng 1 lọc được 2 loại này.

## Sản phẩm và SKU

Đọc: mọi vai trò. Ghi (`POST`, `PATCH`, `DELETE`): chỉ MANAGER, chặn ở tầng filter để người không đủ quyền luôn
nhận 403 trước khi body được kiểm (như `/api/admin/**`).

| Method | Path | Body / Query | Thành công | Lỗi |
|---|---|---|---|---|
| GET | `/api/products` 🔒 | `?q=&status=&page=0&size=20` | 200 trang `ProductView` | 400 |
| GET | `/api/products/{id}` 🔒 | — | 200 `ProductView` kèm `skus` | 404 `PRODUCT_NOT_FOUND` |
| POST | `/api/products` 🔒 | `{ name, description? }` | 201 `ProductView` | 400 |
| PATCH | `/api/products/{id}` 🔒 | `{ name, description?, version }` | 200 `ProductView` | 400, 404, 409 `STALE_DATA` |
| DELETE | `/api/products/{id}` 🔒 | — | 204 | 404, 409 `PRODUCT_HAS_SKUS` |
| POST | `/api/products/{id}/deactivate` 🔒 | — | 200 `ProductView`; mọi SKU của nó thành `usable=false` | 404 |
| POST | `/api/products/{id}/activate` 🔒 | — | 200 `ProductView` | 404 |
| POST | `/api/products/{id}/skus` 🔒 | `{ code, variant, unit }` | 201 `SkuView` | 400, 404, 409 `SKU_CODE_TAKEN` |
| GET | `/api/skus` 🔒 | `?q=&status=&usable=&productId=&page=0&size=20` | 200 trang `SkuView`, sắp theo mã | 400 |
| GET | `/api/skus/{id}` 🔒 | — | 200 `SkuView` | 404 `SKU_NOT_FOUND` |
| PATCH | `/api/skus/{id}` 🔒 | `{ code, variant, unit, version }` | 200 `SkuView` | 400, 404, 409 `SKU_CODE_TAKEN`, `SKU_IN_USE`, `STALE_DATA` |
| DELETE | `/api/skus/{id}` 🔒 | — | 204; mã được dùng lại (clarify Q3) | 404, 409 `SKU_IN_USE` |
| POST | `/api/skus/{id}/deactivate` 🔒 | — | 200 `SkuView` | 404 |
| POST | `/api/skus/{id}/activate` 🔒 | — | 200 `SkuView` | 404 |

**Tìm kiếm** (`q`, FR-023):

- Không phân biệt hoa thường, không phân biệt dấu tiếng Việt.
- Tách theo khoảng trắng; mọi từ phải có trong mã SKU, mô tả biến thể hoặc tên sản phẩm.
- Ví dụ: `runfast 42` tìm ra `RUNFAST-DEN-42`, và `giay` tìm ra "Giày chạy RunFast".
- `GET /api/products?q=` tìm theo tên sản phẩm và mã SKU của nó.

`PATCH /api/skus/{id}` gửi `code` hoặc `unit` khác giá trị hiện tại khi SKU đã dùng thì trả 409 `SKU_IN_USE`. Gửi lại
đúng giá trị cũ thì được.

## Nhà cung cấp

Đọc: mọi vai trò. Ghi: chỉ MANAGER (chặn ở tầng filter). Không có `DELETE` (FR-025).

| Method | Path | Body / Query | Thành công | Lỗi |
|---|---|---|---|---|
| GET | `/api/suppliers` 🔒 | `?q=&status=&page=0&size=20` (`q` tìm theo tên không dấu hoặc số điện thoại) | 200 trang `SupplierView`, sắp theo tên | 400 |
| GET | `/api/suppliers/{id}` 🔒 | — | 200 `SupplierView` | 404 `SUPPLIER_NOT_FOUND` |
| POST | `/api/suppliers` 🔒 | `{ name, phone, address? }` | 201 `SupplierView` | 400 |
| PATCH | `/api/suppliers/{id}` 🔒 | `{ name, phone, address?, version }` | 200 `SupplierView` | 400, 404, 409 `STALE_DATA` |
| POST | `/api/suppliers/{id}/deactivate` 🔒 | — | 200 `SupplierView` | 404 |
| POST | `/api/suppliers/{id}/activate` 🔒 | — | 200 `SupplierView` | 404 |

Số điện thoại tìm theo chữ số, bỏ qua dấu cách, chấm, gạch ngang và `+`. Gõ `0912345` tìm ra cả `0912 345 678` lẫn
`0912.345.678`. Không đổi qua lại giữa `+84` và `0`: `+84912345678` chỉ khớp khi gõ `849...` (research R5).

## Tài liệu sống

Swagger ở `/swagger-ui.html` phải khớp với **cả** file này và `contracts/auth-api.md`. `OpenApiContractTest` của
tính năng 1 cần đọc bảng endpoint của cả hai file.
