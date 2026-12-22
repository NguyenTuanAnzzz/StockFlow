---

description: "Task list for 002-warehouse-catalog"
---

# Tasks: Kho, phân người vào kho và danh mục

**Input**: Design documents from `/specs/002-warehouse-catalog/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/warehouse-catalog-api.md, quickstart.md

**Tests**: BẮT BUỘC. Constitution II (Test trước, không thương lượng): trong mỗi phase, task test đứng trước task
implement, phải chạy **đỏ** trước khi implement, và **không được sửa** sau khi đã duyệt.

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (US1…US5 trong spec.md)
- Đường dẫn backend gốc: `backend/src/main/java/com/stockflow/` (viết tắt `BE/`), test:
  `backend/src/test/java/com/stockflow/` (viết tắt `BT/`). Frontend: `frontend/src/` (viết tắt `FE/`).
- Contract: `contracts/warehouse-catalog-api.md` (viết tắt `contract`).

Thứ tự phase theo phụ thuộc: US1 (kho) → US2 (phân người, cần có kho) → US3 (sản phẩm, SKU) → US4 (nhà cung
cấp) → US5 (kho của tôi, cần phân công). US3 và US4 không phụ thuộc US1, US2, nên làm song song được.

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Chuẩn bị thư mục và kiểu dùng chung

- [X] T001 Tạo thư mục (gói backend được tạo cùng file đầu tiên ở Phase 2 vì git không lưu thư mục rỗng) gói backend `BE/warehouse/{controller,service,repository,domain,dto}`, `BE/catalog/{controller,service,repository,domain,dto}`, `BE/common/persistence/` và frontend `FE/features/warehouses/`, `FE/features/catalog/`, `FE/shared/styles/`
- [X] T002 [P] Chuyển kiểu bảng, form, nút (`btn`, `btn--secondary`, `btn--danger`), nhãn trạng thái, thông báo (`users__alert`, `users__success`), khối `panel` từ `FE/features/users/Users.css` sang `FE/shared/styles/ui.css` (đổi tiền tố `users__` thành tên trung tính, cập nhật mọi chỗ dùng trong `FE/features/users/`); import một lần trong `FE/main.jsx`. Giao diện trang người dùng không đổi (research R11)

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Bảng, lớp cha, mã lỗi, luật bảo mật mà mọi story đều cần

**⚠️ CRITICAL**: No user story work can begin until this phase is complete

### Tests nền tảng (viết trước, phải đỏ)

- [X] T003 [P] Test migration trong `BT/support/WarehouseCatalogSchemaTest.java`:
  - chèn 2 kho cùng mã bị từ chối; chèn mã chữ thường bị CHECK từ chối (data-model.md `warehouse.code`);
  - chèn 2 SKU cùng mã bị từ chối (data-model.md `sku.code`);
  - chèn 2 dòng cùng `(warehouse_id, user_id)` bị từ chối (data-model.md `warehouse_assignment.warehouse_id`, `warehouse_assignment.user_id`);
  - `sku.search_text` của mã `RUNFAST-DEN-42` biến thể "Đen, size 42" là `runfast-den-42 den, size 42` (data-model.md `sku.search_text`);
  - `supplier.phone_digits` của `+84 912.345-678` là `84912345678` (data-model.md `supplier.phone_digits`)
- [X] T004 [P] Test ánh xạ lỗi trong `BT/common/error/ConflictMappingTest.java` dùng controller thử trong thư mục test (như `ValidationProbeController` có sẵn): ném `ObjectOptimisticLockingFailureException` → 409 `STALE_DATA`; vi phạm unique có tên ràng buộc mã kho → 409 `WAREHOUSE_CODE_TAKEN`, mã SKU → 409 `SKU_CODE_TAKEN` (contract mục "Mã lỗi mới", research R3, R6)

### Implementation nền tảng

- [X] T005 Viết migration `backend/src/main/resources/db/migration/V2__warehouse_catalog.sql`:
  - extension `unaccent`, `pg_trgm` và hàm `immutable_unaccent(text)`;
  - 5 bảng mới theo data-model.md, đủ mọi cột, CHECK, UNIQUE (đặt tên ràng buộc rõ ràng để T008 nhận ra), FK, cột sinh tự động;
  - index `warehouse_assignment(user_id)` và index GIN `gin_trgm_ops` trên `product.search_text`, `sku.search_text`, `supplier.search_text`.

  Làm T003 xanh.
- [X] T006 [P] Lớp cha `BE/common/persistence/AuditedEntity.java` (`@MappedSuperclass`). Ánh xạ 5 cột chung ở đầu data-model.md: `created_by`, `created_at`, `updated_by`, `updated_at`, `version` (`@Version`). Có hàm `markCreated(userId, now)` và `markUpdated(userId, now)` (research R7).
- [X] T007 [P] DTO `BE/common/persistence/UserRef.java` (`{ id, fullName }`) và truy vấn lấy họ tên theo danh sách id trong `BE/user/repository/AppUserRepository.java`, để trả `createdBy`, `updatedBy` không bị N+1 (contract "Đối tượng dùng chung")
- [X] T008 Mã lỗi: thêm vào `BE/common/error/ErrorCode.java` mọi mã trong contract mục "Mã lỗi mới". Trong `BE/common/error/GlobalExceptionHandler.java`:
  - đổi `ObjectOptimisticLockingFailureException` thành `STALE_DATA`;
  - đổi `DataIntegrityViolationException` có tên ràng buộc unique của mã kho, mã SKU thành `WAREHOUSE_CODE_TAKEN`, `SKU_CODE_TAKEN`, kèm `fieldErrors` ở trường `code`.

  Làm T004 xanh.
- [X] T009 [P] Thêm `WAREHOUSE_ASSIGNED`, `WAREHOUSE_UNASSIGNED` vào `BE/audit/domain/SecurityEventType.java` (data-model.md `security_event` mục "Thêm 2 loại sự kiện") và nhãn tiếng Việt vào `EVENT_LABELS` trong `FE/shared/roles.js`
- [X] T010 Luật tầng filter trong `BE/security/SecurityConfig.java`: `POST`, `PATCH`, `DELETE` dưới `/api/products/**`, `/api/skus/**`, `/api/suppliers/**` chỉ cho `MANAGER`, đặt trước `anyRequest()`, để người không đủ quyền nhận 403 trước khi body được kiểm (contract mục "Sản phẩm và SKU"). `/api/admin/**` đã có từ tính năng 1.

**Checkpoint**: T003, T004 xanh; toàn bộ test tính năng 1 vẫn xanh (migration V2 không phá V1).

---

## Phase 3: User Story 1 - Admin tạo và quản lý kho (Priority: P1) 🎯 MVP

**Goal**: Admin tạo, sửa, đổi trạng thái kho; mã kho duy nhất, không đổi

**Independent Test**: Admin tạo kho, sửa tên, ngừng rồi mở lại; danh sách hiện đúng trạng thái (quickstart #1–#4, #11)

### Tests for User Story 1 ⚠️

- [X] T011 [P] [US1] Test `BT/warehouse/AdminWarehouseApiTest.java`:
  - **Tạo:** tạo kho được 201, mã `dn01` lưu thành `DN01`, có `createdBy` (FR-001, FR-027); mã trùng không phân biệt hoa thường → 409 `WAREHOUSE_CODE_TAKEN`.
  - **Tạo song song:** 2 luồng tạo cùng mã thì đúng một luồng thành công (SC-005).
  - **Validate:** mã sai định dạng, tên hoặc địa chỉ rỗng hay quá dài → 400 đúng `fieldErrors`.
  - **Sửa:** `PATCH` không đổi được mã (FR-002); `version` cũ → 409 `STALE_DATA` (FR-028).
  - **Đổi trạng thái:** `deactivate`, `activate` gọi 2 lần vẫn 200 và giữ trạng thái (FR-003).
  - **Đóng kho bị chặn:** đăng ký một bean `WarehouseClosingCheck` giả trả lý do "còn 3 phiếu nháp" → `deactivate` trả 409 `WAREHOUSE_NOT_EMPTY` và `message` chứa lý do (FR-003a, research R4).
  - **Kho không tồn tại:** Admin gọi → 404 `WAREHOUSE_NOT_FOUND`.
- [X] T012 [P] [US1] Thêm dòng vào bảng `BT/security/PermissionMatrixTest.java` cho `POST /api/admin/warehouses`, `PATCH /api/admin/warehouses/{id}`, `POST .../deactivate`, `POST .../activate` (khách 401, Admin 2xx, MANAGER và STAFF 403, FR-005) và `GET /api/warehouses` (khách 401, mọi vai trò 200)

### Implementation for User Story 1

- [X] T013 [P] [US1] Entity `BE/warehouse/domain/Warehouse.java` (kế thừa `AuditedEntity`), `BE/warehouse/domain/WarehouseStatus.java`, `BE/warehouse/repository/WarehouseRepository.java`. Ánh xạ data-model.md `warehouse.id`, `warehouse.code`, `warehouse.name`, `warehouse.address`, `warehouse.status`
- [X] T014 [P] [US1] Interface `BE/warehouse/service/WarehouseClosingCheck.java`, có `List<String> blockers(Long warehouseId)` (research R4); tính năng 2 chưa có bean nào cài nó
- [X] T015 [P] [US1] DTO trong `BE/warehouse/dto/`:
  - `CreateWarehouseRequest`: chuẩn hóa mã (trim, chữ hoa) rồi validate theo data-model.md `warehouse.code`, `warehouse.name`, `warehouse.address`;
  - `UpdateWarehouseRequest`: `name`, `address`, `version`, không có `code`;
  - `WarehouseView`: theo contract.
- [X] T016 [US1] `BE/warehouse/service/WarehouseService.java`:
  - tạo: kiểm trùng trước, unique ở database là lớp cuối;
  - sửa có `version`;
  - `deactivate` gọi mọi `WarehouseClosingCheck` và gom lý do; `activate`; cả hai idempotent;
  - danh sách có `q` (mã, tên), `status`, chia trang sắp theo mã; chi tiết.

  Ghi người tạo, người sửa từ `CurrentUser`.
- [X] T017 [US1] Controller:
  - `BE/warehouse/controller/AdminWarehouseController.java` (`/api/admin/warehouses`, 4 endpoint quản trị kho trong contract);
  - `BE/warehouse/controller/WarehouseController.java` (`GET /api/warehouses`, `GET /api/warehouses/{id}`; tạm thời mọi vai trò thấy mọi kho, US2 thêm phạm vi).

  Làm T011, T012 xanh.
- [X] T018 [P] [US1] Frontend `FE/features/warehouses/warehousesApi.js` (gọi mọi endpoint kho của contract) và hàm `describeWarehouseError` đổi mã lỗi thành câu tiếng Việt
- [X] T019 [US1] Frontend `FE/features/warehouses/WarehouseListPage.jsx` (Admin):
  - danh sách có tìm kiếm, lọc trạng thái, chia trang, nhãn "Đang hoạt động" / "Ngừng hoạt động";
  - form tạo kho báo lỗi dưới từng ô (FR-029).
- [X] T020 [US1] Frontend `FE/features/warehouses/WarehouseDetailPage.jsx` (Admin):
  - xem và sửa tên, địa chỉ; mã chỉ đọc;
  - nút ngừng hoặc mở hoạt động, có hộp xác nhận; `WAREHOUSE_NOT_EMPTY` hiện lý do;
  - `STALE_DATA` hiện thông báo kèm nút "Tải lại" (research R11);
  - người tạo, người sửa, thời điểm (FR-027).
- [X] T021 [US1] Thêm route `/admin/warehouses`, `/admin/warehouses/:id` (chỉ ADMIN) trong `FE/routes/AppRoutes.jsx` và mục menu "Kho" cho Admin trong `FE/shared/components/AppLayout.jsx`

**Checkpoint**: Admin quản lý được kho; quickstart #1–#4, #11 chạy được.

---

## Phase 4: User Story 2 - Admin phân người vào kho (Priority: P1)

**Goal**: Admin phân, gỡ Quản lý kho và Nhân viên kho; người dùng chỉ thấy kho được phân, gỡ là mất quyền ngay

**Independent Test**: Phân NV1 vào kho A; NV1 thấy kho A, không thấy kho B; gỡ thì request tiếp theo bị từ chối (quickstart #5–#10, #20)

### Tests for User Story 2 ⚠️

- [X] T022 [P] [US2] Test `BT/warehouse/WarehouseAssignmentApiTest.java`:
  - **Phân:** 204; phân lại vẫn 204 và nhật ký chỉ có 1 `WAREHOUSE_ASSIGNED` với `detail` là mã kho, `actor` là Admin, `target` là người được phân (FR-006, FR-008, FR-013).
  - **Gỡ:** 204; gỡ người không được phân vẫn 204 và không ghi nhật ký.
  - **Phân Admin:** 409 `ADMIN_PROTECTED` (FR-007).
  - **Tài khoản bị khóa:** phân được (spec, Edge Cases).
  - **Không tồn tại:** người dùng → 404 `USER_NOT_FOUND`; kho → 404 `WAREHOUSE_NOT_FOUND`.
  - **Kho của một người:** `GET /api/admin/users/{id}/warehouses` trả đúng các kho (FR-012).
  - **Đổi vai trò:** đổi vai trò người đó (tính năng 1) thì phân công giữ nguyên.
- [X] T023 [P] [US2] Test dạng bảng `BT/warehouse/WarehouseScopeTest.java` (research R10), cho STAFF và cho MANAGER:
  - **Danh sách:** `GET /api/warehouses` chỉ chứa kho được phân; chưa được phân thì danh sách rỗng.
  - **Chi tiết và thành viên:** `GET /api/warehouses/{id}` và `GET /api/warehouses/{id}/members` cho kho được phân → 200; kho không được phân và kho không tồn tại → 403 `FORBIDDEN` với **body giống hệt nhau** (bỏ qua `timestamp`, `path`) (FR-009, FR-010, research R2).
  - **Vừa bị gỡ:** request ngay sau đó → 403, dùng chính access token cũ (FR-011, SC-002).
  - Mọi endpoint nhận `{id}` kho trong contract đều có trong bảng (SC-001).
  - **Admin:** thấy mọi kho; `members` của Admin có `email`, của MANAGER/STAFF không có `email` (FR-014).
- [X] T024 [P] [US2] Unit test `BT/warehouse/WarehouseAccessServiceTest.java` (Mockito, mock repository):
  - Admin đọc được mọi kho;
  - MANAGER, STAFF chỉ đọc được khi có dòng phân công;
  - khi không có dòng phân công thì không tra bảng `warehouse`, để không lộ kho tồn tại (research R1, R2).
- [X] T025 [P] [US2] Thêm dòng vào `BT/security/PermissionMatrixTest.java` cho `PUT`, `DELETE /api/admin/warehouses/{id}/members/{userId}`, `GET /api/admin/users/{id}/warehouses` (khách 401, Admin 2xx, MANAGER và STAFF 403) và `GET /api/warehouses/{id}/members` (khách 401, Admin 200, người được phân 200, người không được phân 403)

### Implementation for User Story 2

- [X] T026 [P] [US2] Entity `BE/warehouse/domain/WarehouseAssignment.java` (khóa ghép `@EmbeddedId`), `BE/warehouse/repository/WarehouseAssignmentRepository.java` (kiểm tồn tại theo cặp; lấy kho của một người; lấy thành viên của một kho). Ánh xạ data-model.md `warehouse_assignment.warehouse_id`, `warehouse_assignment.user_id`, `warehouse_assignment.assigned_by`, `warehouse_assignment.assigned_at`
- [X] T027 [US2] `BE/warehouse/service/WarehouseAccessService.java`:
  - `requireReadable(currentUser, warehouseId)` theo research R1, R2; ném 403 `FORBIDDEN` cho MANAGER/STAFF không được phân, kể cả khi kho không tồn tại;
  - `accessibleWarehouseIds(currentUser)`;
  - để sẵn chữ ký `requireOperable(...)` cho tính năng 3, chưa dùng; nó sẽ từ chối kho `INACTIVE` (FR-004).

  Làm T024 xanh.
- [X] T028 [US2] `BE/warehouse/service/WarehouseAssignmentService.java`:
  - `assign`, `unassign` idempotent;
  - chặn Admin (`ADMIN_PROTECTED`); chỉ nhận vai trò MANAGER/STAFF;
  - chỉ ghi `security_event` khi thật sự có thay đổi;
  - `warehousesOf(userId)`; `members(warehouseId, currentUser)`, chỉ Admin thấy `email`, `status`, `assignedAt`.
- [X] T029 [US2] Gắn phạm vi kho vào `BE/warehouse/service/WarehouseService.java`: danh sách lọc trong câu truy vấn theo `accessibleWarehouseIds`, chi tiết gọi `requireReadable`. Thêm endpoint `GET /api/warehouses/{id}/members` vào `WarehouseController.java`; `PUT`, `DELETE .../members/{userId}` vào `AdminWarehouseController.java`; `GET /api/admin/users/{id}/warehouses` vào `BE/warehouse/controller/AdminUserWarehouseController.java`. Làm T022, T023, T025 xanh
- [X] T030 [US2] Frontend: khối "Người được phân" trong `FE/features/warehouses/WarehouseDetailPage.jsx`:
  - danh sách họ tên, email, vai trò, trạng thái;
  - chọn tài khoản MANAGER/STAFF chưa được phân để thêm;
  - nút gỡ có xác nhận.
- [X] T031 [P] [US2] Frontend: khối "Kho được phân" trong `FE/features/users/UserDetailPage.jsx`, gọi `GET /api/admin/users/{id}/warehouses` qua hàm mới trong `FE/features/users/usersApi.js` (không import từ `features/warehouses`, constitution); có liên kết sang trang chi tiết kho
- [X] T032 [P] [US2] (Đã có sẵn từ Phase 2: ô lọc đọc `EVENT_LABELS`, cột chi tiết hiện `detail`.) Frontend: ô lọc loại sự kiện trong `FE/features/users/SecurityLogPage.jsx` có thêm 2 loại mới; `detail` (mã kho) hiện trong cột chi tiết

**Checkpoint**: phạm vi kho hoạt động; quickstart #5–#10, #20 chạy được.

---

## Phase 5: User Story 3 - Quản lý kho quản lý sản phẩm và SKU (Priority: P1)

**Goal**: Quản lý kho thêm, sửa, xóa, đổi trạng thái sản phẩm và SKU; mọi vai trò xem và tìm được

**Independent Test**: QL tạo sản phẩm với 2 SKU, sửa, ngừng; tìm `giay 42` ra đúng SKU; NV xem được, không sửa được (quickstart #12–#17)

### Tests for User Story 3 ⚠️

- [X] T033 [P] [US3] Test `BT/catalog/ProductApiTest.java`:
  - **Tạo, sửa:** tạo, sửa, validate độ dài (FR-015); `version` cũ → 409 `STALE_DATA`.
  - **Xóa:** sản phẩm chưa có SKU xóa được 204; còn SKU → 409 `PRODUCT_HAS_SKUS` (FR-020).
  - **Đổi trạng thái:** `deactivate` làm mọi SKU của nó `usable=false`; `activate` trả lại `usable=true` (FR-021, research R9).
  - **Quyền:** Quản lý kho chưa được phân kho nào vẫn tạo được (clarify Q1).
  - **Chi tiết:** kèm `skus`.
- [X] T034 [P] [US3] Test `BT/catalog/SkuApiTest.java`:
  - **Tạo:** đủ mã, mô tả biến thể, đơn vị tính (FR-016); mã chuẩn hóa chữ hoa; trùng mã ở sản phẩm khác → 409 `SKU_CODE_TAKEN` (FR-017); 2 luồng song song cùng mã thì đúng một thành công (SC-005).
  - **Sửa:** không đổi được `productId` (FR-019); `version` cũ → `STALE_DATA`.
  - **SKU đã dùng:** đăng ký một bean `SkuUsageCheck` giả trả `true` cho một SKU (research R4). Khi đó đổi `code` hoặc `unit` → 409 `SKU_IN_USE`; gửi lại đúng giá trị cũ thì 200; đổi `variant` thì 200; xóa → 409 `SKU_IN_USE`; `used=true` trong response (FR-018, FR-020).
  - **SKU chưa dùng:** xóa 204, tạo lại cùng mã được (clarify Q3).
  - **Đổi trạng thái:** `deactivate`, `activate`.
- [X] T035 [P] [US3] Test `BT/catalog/CatalogSearchTest.java` (FR-023):
  - **Khớp từ:** `giay` tìm ra "Giày chạy RunFast"; `runfast 42` khớp mọi từ; `RUNF` khớp một phần mã.
  - **Lọc và chia trang:** lọc `status`, `usable`, `productId`; chia trang đúng `totalElements`.
  - **Hiệu năng:** sinh 10.000 SKU bằng một câu SQL `generate_series`, mỗi lần tìm dưới 1 giây (SC-004).
- [X] T036 [P] [US3] Thêm dòng vào `BT/security/PermissionMatrixTest.java` cho mọi endpoint `/api/products/**`, `/api/skus/**` trong contract: đọc thì mọi vai trò 200; ghi thì MANAGER 2xx, Admin và STAFF 403 kể cả khi body rỗng, khách 401

### Implementation for User Story 3

- [X] T037 [P] [US3] Entity `BE/catalog/domain/Product.java`, `BE/catalog/domain/Sku.java` (kế thừa `AuditedEntity`), `BE/catalog/domain/CatalogStatus.java`. Ánh xạ:
  - data-model.md `product.id`, `product.name`, `product.description`, `product.status`;
  - data-model.md `sku.id`, `sku.product_id`, `sku.code`, `sku.variant`, `sku.unit`, `sku.status`;
  - `product.search_text`, `sku.search_text` chỉ đọc (`insertable=false, updatable=false`).
- [X] T038 [P] [US3] Repository `BE/catalog/repository/ProductRepository.java`, `BE/catalog/repository/SkuRepository.java`: truy vấn tìm kiếm theo research R5 (tách từ ở service, mỗi từ một điều kiện `search_text ILIKE`, bỏ dấu tham số bằng `immutable_unaccent`), lọc `status`, `usable`, `productId`, đếm SKU theo sản phẩm
- [X] T039 [P] [US3] Interface `BE/catalog/service/SkuUsageCheck.java`, có `boolean isUsed(Long skuId)` (research R4); tính năng 2 chưa có bean nào cài nó
- [X] T040 [P] [US3] DTO trong `BE/catalog/dto/`:
  - `CreateProductRequest`, `UpdateProductRequest` (có `version`);
  - `CreateSkuRequest`, `UpdateSkuRequest`: chuẩn hóa mã rồi validate theo data-model.md `sku.code`, `sku.variant`, `sku.unit`;
  - `ProductView`, `SkuView`: tính `usable`, `used` (contract).
- [X] T041 [US3] `BE/catalog/service/ProductService.java` và `BE/catalog/service/SkuService.java`: đủ thao tác của contract, theo các quy tắc FR-015 đến FR-021, research R4, R6, R9
- [X] T042 [US3] Controller `BE/catalog/controller/ProductController.java` (`/api/products`, gồm `POST /{id}/skus`) và `BE/catalog/controller/SkuController.java` (`/api/skus`). Làm T033–T036 xanh
- [X] T043 [P] [US3] Frontend `FE/features/catalog/catalogApi.js` (sản phẩm, SKU) và `describeCatalogError`
- [X] T044 [US3] Frontend `FE/features/catalog/ProductListPage.jsx`:
  - ô tìm kiếm chờ 300 ms sau lần gõ cuối mới gọi API (research R11); lọc trạng thái; chia trang;
  - nút "Thêm sản phẩm" chỉ hiện với MANAGER.
- [X] T045 [US3] Frontend `FE/features/catalog/ProductDetailPage.jsx`:
  - **Sản phẩm:** sửa tên, mô tả; ngừng hoặc mở; xóa khi chưa có SKU.
  - **Bảng SKU:** thêm, sửa, xóa, ngừng; ô mã và đơn vị tính bị khóa khi `used=true`; nhãn "Không dùng được cho chứng từ mới" khi `usable=false`.
  - **Lỗi:** `STALE_DATA` có nút tải lại.
  - **Chỉ xem:** Admin và STAFF chỉ xem, không có nút sửa (FR-022).
- [X] T046 [US3] Thêm route `/catalog/products`, `/catalog/products/:id` (mọi vai trò) trong `FE/routes/AppRoutes.jsx` và mục menu "Sản phẩm" trong `FE/shared/components/AppLayout.jsx`

**Checkpoint**: danh mục sản phẩm, SKU hoạt động; quickstart #12–#17 chạy được.

---

## Phase 6: User Story 4 - Quản lý kho quản lý nhà cung cấp (Priority: P2)

**Goal**: Quản lý kho thêm, sửa, đổi trạng thái nhà cung cấp; không xóa

**Independent Test**: QL tạo, sửa, ngừng nhà cung cấp; tìm theo tên không dấu và theo số điện thoại (quickstart #18, #19)

### Tests for User Story 4 ⚠️

- [X] T047 [P] [US4] Test `BT/catalog/SupplierApiTest.java`:
  - **Validate số điện thoại:** `0912 abc` → 400 ở trường `phone`; ít hơn 8 hoặc nhiều hơn 15 chữ số → 400 (FR-024).
  - **Tìm kiếm:** `0912345` tìm ra `0912.345.678`; tên không dấu tìm ra tên có dấu (FR-026).
  - **Trùng:** hai nhà cung cấp cùng tên và số được phép (spec, Assumptions).
  - **Khác:** `deactivate`, `activate`; `version` cũ → `STALE_DATA`; `DELETE /api/suppliers/{id}` không tồn tại → 405 (FR-025).
- [X] T048 [P] [US4] Thêm dòng vào `BT/security/PermissionMatrixTest.java` cho mọi endpoint `/api/suppliers/**` trong contract (đọc mọi vai trò; ghi chỉ MANAGER)

### Implementation for User Story 4

- [X] T049 [P] [US4] Entity `BE/catalog/domain/Supplier.java` (kế thừa `AuditedEntity`), `BE/catalog/repository/SupplierRepository.java` (tìm theo `search_text` hoặc `phone_digits`). Ánh xạ data-model.md `supplier.id`, `supplier.name`, `supplier.phone`, `supplier.address`, `supplier.status`; `supplier.phone_digits`, `supplier.search_text` chỉ đọc
- [X] T050 [P] [US4] DTO `BE/catalog/dto/CreateSupplierRequest.java`, `UpdateSupplierRequest.java` (validate theo data-model.md `supplier.name`, `supplier.phone`, `supplier.address`), `SupplierView.java`
- [X] T051 [US4] `BE/catalog/service/SupplierService.java` và `BE/catalog/controller/SupplierController.java` (`/api/suppliers`, không có DELETE). Làm T047, T048 xanh
- [X] T052 [P] [US4] Frontend: thêm hàm nhà cung cấp vào `FE/features/catalog/catalogApi.js`; `FE/features/catalog/SupplierListPage.jsx` (tìm kiếm chờ 300 ms, lọc trạng thái, form tạo chỉ MANAGER); `FE/features/catalog/SupplierDetailPage.jsx` (sửa, ngừng hoặc mở, `STALE_DATA`, chỉ xem với Admin và STAFF)
- [X] T053 [US4] Thêm route `/catalog/suppliers`, `/catalog/suppliers/:id` trong `FE/routes/AppRoutes.jsx` và mục menu "Nhà cung cấp" trong `FE/shared/components/AppLayout.jsx`

**Checkpoint**: quickstart #18, #19 chạy được.

---

## Phase 7: User Story 5 - Quản lý và Nhân viên xem kho của mình (Priority: P2)

**Goal**: Trang "Kho của tôi" cho MANAGER và STAFF

**Independent Test**: NV được phân 2 kho thấy đúng 2 kho kèm người cùng kho; chưa được phân thì thấy hướng dẫn (quickstart #6, #7, #11)

Backend đã có từ US1, US2 (`GET /api/warehouses`, `GET /api/warehouses/{id}/members`, đã test phạm vi ở T023). Phase
này chỉ có frontend.

### Implementation for User Story 5

- [X] T054 [US5] Frontend `FE/features/warehouses/MyWarehousesPage.jsx`:
  - mỗi kho được phân là một khối: mã, tên, địa chỉ, nhãn trạng thái (có "Ngừng hoạt động");
  - danh sách người cùng kho (họ tên, vai trò; không có email, FR-014);
  - trạng thái rỗng "Bạn chưa được phân vào kho nào, hãy liên hệ Admin" (US2 kịch bản 1);
  - có trạng thái đang tải và trạng thái lỗi.
- [X] T055 [US5] Thêm route `/my-warehouses` (MANAGER, STAFF) trong `FE/routes/AppRoutes.jsx` và mục menu "Kho của tôi" trong `FE/shared/components/AppLayout.jsx`

**Checkpoint**: quickstart #6, #7 chạy được trên giao diện.

---

## Phase 8: Polish & Cross-Cutting Concerns

- [X] T056 (Phần "tập con" đã làm sớm ở Phase 3 để test hợp đồng không vỡ khi thêm endpoint kho; còn lại: siết thành bằng nhau.) Sửa `BT/common/OpenApiContractTest.java` để đọc bảng endpoint của cả `specs/001-auth-rbac/contracts/auth-api.md` và `specs/002-warehouse-catalog/contracts/warehouse-catalog-api.md`; `/v3/api-docs` phải khớp hợp của hai bảng (contract mục "Tài liệu sống")
- [X] T057 [P] Kiểm `BE/common/config/OpenApiConfig.java`: bảng mã lỗi trong Swagger có đủ mã mới (sinh từ `ErrorCode` nên tự có); test `descriptionListsEveryErrorCode` vẫn xanh
- [X] T058 [P] Cập nhật `README.md`: bảng trạng thái tính năng 2 là "Xong", thêm mô tả ngắn, liên kết tài liệu `specs/002-warehouse-catalog/`
- [X] T059 Chạy toàn bộ `mvnw test` xanh, `npm run build` thành công, bấm giờ SC-003 (một sản phẩm kèm 3 SKU dưới 2 phút) và SC-006 (trả lời "người này ở kho nào, ai phân, lúc nào" dưới 1 phút), và thực hiện 20 kịch bản trong `specs/002-warehouse-catalog/quickstart.md` cùng phép đo SC-004; ghi kết quả vào cột ghi chú của quickstart.md

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: không phụ thuộc
- **Foundational (Phase 2)**: sau Setup; CHẶN mọi user story
- **US1 (Phase 3)**: sau Foundational
- **US2 (Phase 4)**: sau US1 (cần kho để phân)
- **US3 (Phase 5)**: sau Foundational; độc lập với US1, US2
- **US4 (Phase 6)**: sau Foundational; dùng chung `catalogApi.js` và gói `catalog` với US3, nên làm sau US3 để khỏi đụng file
- **US5 (Phase 7)**: sau US2 (cần phân công)
- **Polish (Phase 8)**: sau mọi phase

### Within Each User Story

- Test viết trước, chạy **đỏ**, được duyệt, rồi mới implement; không sửa test đã duyệt (constitution II)
- Entity → service → controller → frontend

### Parallel Opportunities

- Phase 1: T002 song song với T001
- Phase 2: T003, T004 song song; T006, T007, T009 song song sau T005
- US1: T011, T012 song song; T013, T014, T015 song song; T018 song song với backend
- US2: T022–T025 song song; T031, T032 song song với T030
- US3 làm song song với US1 + US2 được (khác gói, khác thư mục frontend), trừ các file dùng chung `PermissionMatrixTest.java`, `App.jsx`, `AppLayout.jsx`: sửa lần lượt

---

## Parallel Example: User Story 2

```text
# Viết test song song:
Task: "T022 WarehouseAssignmentApiTest in backend/src/test/java/com/stockflow/warehouse/WarehouseAssignmentApiTest.java"
Task: "T023 WarehouseScopeTest in backend/src/test/java/com/stockflow/warehouse/WarehouseScopeTest.java"
Task: "T024 WarehouseAccessServiceTest in backend/src/test/java/com/stockflow/warehouse/WarehouseAccessServiceTest.java"

# Sau khi backend xong, frontend song song:
Task: "T031 Kho được phân trong UserDetailPage.jsx"
Task: "T032 Loại sự kiện mới trong SecurityLogPage.jsx"
```

---

## Implementation Strategy

### MVP

1. Phase 1 + 2 → nền tảng
2. Phase 3 (US1) → có kho
3. Phase 4 (US2) → phân người, phạm vi kho chạy được: **điểm dừng demo đầu tiên** (ranh giới bảo mật chính)
4. Phase 5 (US3) → có SKU: **MVP hoàn chỉnh**, đủ dữ liệu nền cho tính năng 3 (nhập, xuất)

### Incremental Delivery

- Sau mỗi phase: chạy test, commit "Phase N: ..." và push
- P2 (US4, US5) thêm sau MVP

---

## Notes

- [P] = khác file, không phụ thuộc task chưa xong
- Mọi ràng buộc trường dữ liệu lấy theo data-model.md, không chép lại trong task
- Các interface `WarehouseClosingCheck`, `SkuUsageCheck` chưa có implementation thật ở tính năng này; test dùng bean
  giả. Tính năng 3, 4 cắm implementation thật
- Dừng ở mỗi checkpoint để kiểm chứng story độc lập
