---

description: "Task list for 003-receipts-issues-ledger"
---

# Tasks: Nhập kho, xuất kho và thẻ kho

**Input**: Design documents from `/specs/003-receipts-issues-ledger/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/stock-documents-api.md, quickstart.md

**Tests**: BẮT BUỘC. Constitution II (Test trước, không thương lượng): trong mỗi phase, task test đứng trước task implement, phải
chạy **đỏ** trước khi implement, và **không được sửa** sau khi đã duyệt.

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (US1…US6 trong spec.md)
- Đường dẫn backend gốc: `backend/src/main/java/com/stockflow/` (viết tắt `BE/`), test:
  `backend/src/test/java/com/stockflow/` (viết tắt `BT/`). Frontend: `frontend/src/` (viết tắt `FE/`).
- Contract: `contracts/stock-documents-api.md` (viết tắt `contract`).
- Mọi task giao diện theo `DESIGN.md` và bộ quy tắc antislop: dùng được bằng bàn phím, đủ trạng thái đang tải, rỗng và lỗi, không
  tràn ngang ở 375px, kiểm tương phản khi có cặp màu mới.

Thứ tự phase theo phụ thuộc, khác số thứ tự story ở một chỗ: US1 (nhập) → **US3 (tồn kho) → US2 (xuất)** → US4 (thẻ kho) → US5
(phiếu bù) → US6 (tìm, hủy, xóa). US3 làm trước US2 vì form phiếu xuất cần đọc tồn hiện tại (FR-019).

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Chuẩn bị chỗ đặt code và phần dùng lại từ tính năng 2

- [X] T001 Tạo thư mục `BE/inventory/{controller,service,repository,domain,dto}`, `BT/inventory/`, `FE/features/{receipts,issues,inventory}/`, `FE/shared/components/documents/` (git không lưu thư mục rỗng, nên chúng vào commit cùng file đầu tiên)
- [X] T002 [P] Đổi `BE/catalog/service/CatalogSearch.java` và các hàm `words`, `contains` thành `public` để gói `inventory` tìm cùng cách (research R8, FR-035); hành vi không đổi, `CatalogSearchTest` vẫn xanh

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Bảng, trigger, mã lỗi, cửa ghi tồn kho mà mọi story đều cần

**⚠️ CRITICAL**: No user story work can begin until this phase is complete

### Tests nền tảng (viết trước, phải đỏ)

- [X] T003 [P] Test migration trong `BT/support/InventorySchemaTest.java`:
  - **Phiếu:** trùng `code`; `reason` không thuộc `kind`; `SUPPLIER` thiếu nhà cung cấp, `OPENING` có nhà cung cấp; `OTHER` thiếu ghi chú; `CONFIRMED` thiếu người xác nhận; `COMPENSATION` thiếu phiếu gốc: đều bị từ chối.
  - **Dòng phiếu:** số lượng 0 và 1.000.001, hai dòng cùng SKU trong một phiếu: bị từ chối.
  - **Tồn kho, thẻ kho:** `quantity` âm, `balance_after` âm, `change` bằng 0, hai dòng thẻ kho cùng một dòng phiếu: bị từ chối.
  - **Trigger:** `update`, `delete`, `truncate` thẻ kho bị từ chối; sửa, xóa phiếu đã xác nhận hoặc đã hủy và dòng của chúng bị từ chối; xóa phiếu nháp thì dòng mất theo (FR-007, FR-032, research R4).
- [X] T004 [P] Test ánh xạ lỗi trong `BT/common/error/DocumentErrorMappingTest.java`, dùng controller thử trong thư mục test: JSON sai kiểu ở dòng thứ 3 → `fieldErrors[0].field` là `lines[2].quantity`; trường ở gốc vẫn trả tên như cũ; lỗi đợi khóa quá lâu và lỗi khóa chéo → 409 `RESOURCE_BUSY`; `ApiException` nhiều lỗi dòng trả đủ `fieldErrors` và `message` riêng (research R4, R11)
- [X] T005 [P] Test `BT/inventory/StockPostingServiceTest.java` trên PostgreSQL thật (research R2, R3):
  - cộng vào SKU chưa có tồn tạo dòng `stock` và một dòng thẻ kho; cộng, trừ tiếp thì `balance_after` nối đúng (FR-033);
  - trừ quá tồn trả danh sách **mọi** SKU thiếu kèm số cần và số còn, không ghi gì;
  - gọi ngoài transaction bị từ chối;
  - hai transaction ghi cùng hai SKU theo thứ tự ngược nhau, lặp 50 lần: đều hoàn tất, không khóa chéo;
  - thứ tự `id` và `confirmed_at` của thẻ kho cùng tăng.
- [X] T006 [P] Test `BT/warehouse/WarehouseLockOperableTest.java`: `lockOperable` cho STAFF được phân → trả kho; STAFF không được phân, kho không tồn tại, MANAGER, ADMIN, kho ngừng hoạt động → 403 `FORBIDDEN`; khi đang giữ khóa, transaction khác cập nhật dòng kho phải đợi (research R8)
- [X] T007 Trong `BT/common/OpenApiContractTest.java`, thêm đường dẫn contract tính năng 3: endpoint của tính năng 1, 2 vẫn phải có đủ, và mọi endpoint trong Swagger phải thuộc hợp của ba contract. T063 siết lại thành bằng nhau khi đã đủ 10 endpoint

### Implementation nền tảng

- [X] T008 Viết migration `backend/src/main/resources/db/migration/V3__receipts_issues_ledger.sql`: 4 bảng, 2 sequence, index, CHECK, UNIQUE, FK và trigger, đúng theo mọi mục của data-model.md. Đặt tên rõ ràng cho ràng buộc. Làm T003 xanh
- [X] T009 [P] Lỗi: thêm mọi mã ở contract mục "Mã lỗi mới" vào `BE/common/error/ErrorCode.java`; thêm vào `BE/common/error/ApiException.java` hàm tạo lỗi có `message` riêng và nhiều `fieldErrors`; trong `BE/common/error/GlobalExceptionHandler.java` trả đủ đường dẫn trường khi JSON sai kiểu và đổi `PessimisticLockingFailureException` thành `RESOURCE_BUSY`. Làm T004 xanh
- [X] T010 [P] Entity phiếu trong `BE/inventory/domain/`: `StockDocument.java` (kế thừa `AuditedEntity`), `StockDocumentLine.java`, `DocumentKind.java`, `DocumentReason.java` (biết `kind` của mình, Nhân viên có được chọn không), `DocumentStatus.java`; `BE/inventory/repository/StockDocumentRepository.java`. Ánh xạ:
  - data-model.md `stock_document.id`, `stock_document.code`, `stock_document.kind`, `stock_document.reason`, `stock_document.warehouse_id`, `stock_document.supplier_id`;
  - data-model.md `stock_document.document_date`, `stock_document.note`, `stock_document.status`, `stock_document.compensates_id`;
  - data-model.md `stock_document.confirmed_by`, `stock_document.confirmed_at`, `stock_document.cancelled_by`, `stock_document.cancelled_at`;
  - data-model.md `stock_document_line.id`, `stock_document_line.document_id`, `stock_document_line.sku_id`, `stock_document_line.quantity`, `stock_document_line.position`.
- [X] T011 [P] Entity `BE/inventory/domain/Stock.java` (khóa ghép), `BE/inventory/domain/StockLedgerEntry.java` (chỉ thêm, không có hàm sửa) và repository tương ứng trong `BE/inventory/repository/`. Ánh xạ:
  - data-model.md `stock.warehouse_id`, `stock.sku_id`, `stock.quantity`;
  - data-model.md `stock_ledger.id`, `stock_ledger.warehouse_id`, `stock_ledger.sku_id`, `stock_ledger.document_line_id`, `stock_ledger.change`, `stock_ledger.balance_after`, `stock_ledger.confirmed_by`, `stock_ledger.confirmed_at`.
- [X] T012 `BE/inventory/service/StockPostingService.java`: hai bước khóa rồi ghi theo research R3 (tạo dòng thiếu, khóa theo `sku_id` tăng dần, đặt `lock_timeout` 5 giây, lấy thời điểm sau khi khóa); bắt buộc chạy trong transaction có sẵn. Làm T005 xanh
- [X] T013 [P] Thêm `lockOperable(caller, warehouseId, roles)` (thay `requireOperable` để sẵn từ tính năng 2, chưa nơi nào dùng) vào `BE/warehouse/service/WarehouseAccessService.java` và truy vấn khóa chia sẻ, khóa ghi vào `BE/warehouse/repository/WarehouseRepository.java`: kiểm quyền trước, khóa, rồi kiểm kho đang hoạt động (research R8). Làm T006 xanh; `WarehouseAccessServiceTest` không phải sửa
- [X] T014 [P] Luật tầng filter trong `BE/security/SecurityConfig.java`: `POST`, `PATCH`, `DELETE` dưới `/api/stock-documents/**` chỉ cho `STAFF` (research R7). Ma trận quyền ở T020 kiểm luật này

**Checkpoint**: T003–T007 xanh; toàn bộ test tính năng 1, 2 vẫn xanh.

---

## Phase 3: User Story 1 - Nhân viên nhập hàng vào kho (Priority: P1) 🎯 MVP

**Goal**: Lập, sửa, xác nhận phiếu nhập từ nhà cung cấp và phiếu tồn ban đầu; tồn kho tăng đúng

**Independent Test**: NV tạo phiếu nhập 2 SKU, xác nhận; tồn của 2 SKU tăng đúng, mỗi SKU có một dòng thẻ kho (quickstart #1, #2, #4–#6, #10–#12, #16, #19, #22, #23)

### Tests for User Story 1 ⚠️

- [X] T015 [P] [US1] Test `BT/inventory/ReceiptApiTest.java`, kèm lớp nền `BT/inventory/InventoryTestBase.java` tạo nhanh kho, SKU, nhà cung cấp, phiếu:
  - **Tạo:** 201, trạng thái `DRAFT`, số `PN-…`, tồn kho chưa đổi (FR-004, FR-006); phiếu không dòng được phép; bỏ trống ngày thì là hôm nay theo giờ Việt Nam, kiểm lúc 23:30 UTC (FR-009).
  - **Validate:** `quantity` là 0, -1, 1.5, 1000001; SKU trùng; SKU không tồn tại; 201 dòng; ngày mai; ghi chú 501 ký tự; `SUPPLIER` thiếu nhà cung cấp; `OPENING` có nhà cung cấp; `reason` của phiếu xuất; `COMPENSATION`: đều 400 ở đúng trường, đúng chỉ số dòng (FR-008, FR-010, FR-014, FR-039).
  - **Ngừng sử dụng:** SKU, sản phẩm, nhà cung cấp đã ngừng → 409 `CATALOG_INACTIVE`; kho đã ngừng → 403 (FR-011).
  - **Sửa:** thêm, bớt, đổi thứ tự, đổi số lượng dòng trong một lần `PATCH`; chỉ đổi dòng hàng cũng làm `version` tăng; `version` cũ → 409 `STALE_DATA`; không đổi được kho (FR-006, FR-023, research R10).
  - **Làm tiếp:** NV khác cùng kho sửa được phiếu; `createdBy`, `updatedBy` đúng (FR-001, FR-012).
- [X] T016 [P] [US1] Test `BT/inventory/ReceiptConfirmTest.java`:
  - **Xác nhận:** tồn 5, nhập 20 → 25; mỗi dòng phiếu đúng một dòng thẻ kho; `confirmedBy`, `confirmedAt` đúng (FR-015, FR-031).
  - **Từ chối, phiếu vẫn nháp:** phiếu rỗng → `DOCUMENT_EMPTY`; `version` cũ → `STALE_DATA`; SKU, sản phẩm, nhà cung cấp ngừng sau khi tạo → `CATALOG_INACTIVE` nêu SKU (FR-011, FR-020, FR-023).
  - **Đã xác nhận:** xác nhận lại hoặc `PATCH` → 409 `DOCUMENT_NOT_DRAFT`, `message` có tên người xác nhận (FR-005, FR-007, FR-021).
  - **Tồn ban đầu:** SKU mới thì được; một trong ba SKU đã có thẻ kho → `OPENING_NOT_FIRST` nêu đúng SKU đó, không SKU nào đổi (FR-014a).
  - **Lỗi giữa chừng:** làm hỏng bước ghi thẻ kho → tồn kho, thẻ kho, phiếu không đổi (FR-020).
- [X] T017 [P] [US1] Test chạy song song `BT/inventory/ReceiptConcurrencyTest.java`: một phiếu xác nhận 2 lần cùng lúc → đúng một lần có hiệu lực (FR-021); hai phiếu tồn ban đầu cùng SKU → đúng một phiếu được; hai phiếu cùng SKU ngược thứ tự dòng → cả hai hoàn tất; xác nhận cùng lúc với `PATCH` → chỉ một thao tác thành công (spec, Edge Cases)
- [X] T018 [P] [US1] Test phạm vi kho `BT/inventory/DocumentScopeTest.java`: STAFF, MANAGER gọi phiếu của kho không được phân và phiếu không tồn tại → 403 với **body giống hệt nhau** (bỏ qua `timestamp`, `path`); Admin gọi phiếu không tồn tại → 404 `DOCUMENT_NOT_FOUND`; danh sách chỉ có phiếu của kho được phân; vừa bị gỡ khỏi kho → 403 ngay (FR-001 đến FR-003, SC-004). Dạng bảng, để story sau thêm endpoint
- [X] T019 [P] [US1] Test `BT/inventory/ClosingAndUsageTest.java` với hai bean thật:
  - **Đóng kho:** còn tồn hoặc còn phiếu nháp → 409 `WAREHOUSE_NOT_EMPTY`, `message` nêu số SKU và số phiếu; hết cả hai thì đóng được (FR-037).
  - **SKU đã dùng:** SKU có trên phiếu nháp → `used=true`, đổi mã, đổi đơn vị tính, xóa đều 409 `SKU_IN_USE`; bỏ SKU khỏi phiếu nháp thì sửa được lại (FR-038).
  - **Song song, lặp nhiều lần:** tạo phiếu cùng lúc đóng kho → không bao giờ có phiếu nháp ở kho đã ngừng; lưu dòng phiếu cùng lúc đổi mã hoặc xóa SKU → không bao giờ cả hai cùng thành công (research R8).
- [X] T020 [P] [US1] Thêm dòng vào `BT/security/PermissionMatrixTest.java` cho `GET`, `POST /api/stock-documents`, `GET`, `PATCH /api/stock-documents/{id}`, `POST /api/stock-documents/{id}/confirm`: khách 401; đọc thì mọi vai trò trong phạm vi 200; ghi thì ADMIN và MANAGER 403 kể cả khi body rỗng, STAFF 400 khi body rỗng (FR-002)

### Implementation for User Story 1

- [X] T021 [P] [US1] DTO trong `BE/inventory/dto/`: `CreateDocumentRequest`, `UpdateDocumentRequest`, `DocumentLineRequest` (`quantity` là `BigDecimal`, research R11), `VersionRequest`, `DocumentSummary`, `DocumentView`, `DocumentLineView`, `WarehouseRef`, `DocumentRef` theo contract. Validate theo data-model.md `stock_document.note`, `stock_document.document_date`, `stock_document_line.quantity`
- [X] T022 [US1] `BE/inventory/service/StockDocumentService.java`:
  - **Tạo:** `lockOperable`, khóa chia sẻ các SKU theo `id` tăng dần, kiểm quy tắc lưu ở contract, cấp số phiếu (research R9).
  - **Sửa:** khóa phiếu, kiểm trạng thái trước rồi `version`, ghép dòng theo SKU, buộc tăng `version` (research R10).
  - **Đọc:** chi tiết và danh sách cơ bản (`kind`, chia trang, mới nhất trước), lọc phạm vi trong câu truy vấn, không N+1.
  - **Quyền:** đọc mã kho của phiếu trước, theo research R7.
- [X] T023 [US1] `BE/inventory/service/DocumentConfirmationService.java`: đúng 8 bước của research R3 cho phiếu nhập, kiểm "Tồn ban đầu" sau khi khóa (R6). Tồn kho chỉ ghi qua `StockPostingService`
- [X] T024 [US1] Nối quy tắc tính năng 2: bean `BE/inventory/service/StockWarehouseClosingCheck.java` và `BE/inventory/service/DocumentSkuUsageCheck.java`; `deactivate` trong `BE/warehouse/service/WarehouseService.java` khóa dòng kho trước khi kiểm; `update`, `delete` trong `BE/catalog/service/SkuService.java` khóa dòng SKU trước khi kiểm, qua truy vấn khóa mới trong `BE/catalog/repository/SkuRepository.java` (research R8). Làm T019 xanh; test tính năng 2 không phải sửa
- [X] T025 [US1] Controller `BE/inventory/controller/StockDocumentController.java` với 5 endpoint ở T020. Làm T015–T018, T020 xanh
- [X] T026 [P] [US1] Frontend `FE/shared/api/documentsApi.js`: gọi các endpoint phiếu, nhãn tiếng Việt của `kind`, `reason`, `status`, và `describeDocumentError` đổi mã lỗi thành câu tiếng Việt, tách lỗi theo dòng hàng
- [X] T027 [P] [US1] Frontend `FE/shared/api/lookupsApi.js`: tra kho được phân đang hoạt động, SKU dùng được (`usable=true`), nhà cung cấp đang sử dụng; không import từ `features/` (constitution)
- [X] T028 [US1] Frontend trong `FE/shared/components/documents/`:
  - `SkuPicker.jsx`: ô tìm SKU chờ 300 ms, chọn được bằng phím mũi tên và Enter;
  - `LineEditor.jsx`: bảng dòng hàng, thêm, bớt, sửa số lượng, chặn SKU trùng, lỗi hiện ở đúng dòng (FR-039);
  - `DocumentList.jsx`: bảng phiếu chia trang;
  - `DocumentDetail.jsx`: thông tin phiếu, người và thời điểm từng bước (FR-012), chế độ sửa cho STAFF khi là nháp, nút xác nhận.

  Xác nhận: hỏi lại và nói rõ không sửa được nữa (FR-024); đang sửa dở thì lưu trước (research R14); khóa nút khi đang gửi; `STALE_DATA` có nút "Tải lại".
- [X] T029 [US1] Frontend `FE/features/receipts/ReceiptListPage.jsx`, `ReceiptCreatePage.jsx`, `ReceiptDetailPage.jsx`: chọn loại nhập, ô nhà cung cấp chỉ hiện với "Nhập từ nhà cung cấp"; STAFF chưa có kho nào thì thấy hướng dẫn liên hệ Admin
- [X] T030 [US1] Thêm route `/receipts`, `/receipts/new` (chỉ STAFF), `/receipts/:id` trong `FE/routes/AppRoutes.jsx` và mục menu "Nhập kho" trong `FE/shared/components/AppLayout.jsx`

**Checkpoint**: nhập hàng chạy từ đầu tới cuối; mọi test của phase xanh.

---

## Phase 4: User Story 3 - Xem tồn kho hiện tại (Priority: P1)

**Goal**: Mọi vai trò xem tồn từng SKU ở các kho trong phạm vi của mình

**Independent Test**: Sau vài phiếu nhập ở 2 kho, người của một kho chỉ thấy kho đó, Admin thấy cả hai (quickstart #13, #14)

### Tests for User Story 3 ⚠️

- [X] T031 [P] [US3] Test `BT/inventory/StockApiTest.java`:
  - **Phạm vi:** MANAGER, STAFF chỉ thấy kho được phân; `warehouseId` ngoài phạm vi hoặc không tồn tại → 403 cùng nội dung; Admin thấy mọi kho, kho không tồn tại → 404 (FR-034).
  - **Tìm, lọc:** `runfast 42`, `giay` không dấu, `warehouseId`, nhiều `skuId`; chia trang đúng; quá 200 `skuId` → 400 (FR-035).
  - **Nội dung:** tồn khớp phiếu đã xác nhận; SKU về 0 vẫn hiện; SKU chưa có biến động không hiện.
  - **Không sửa được:** `POST`, `PUT`, `PATCH`, `DELETE /api/stock` → 405 (FR-030).
  - **Hiệu năng:** 10.000 dòng tồn sinh bằng SQL, mỗi lần tải dưới 1 giây (SC-006).
- [X] T032 [P] [US3] Thêm dòng cho `GET /api/stock` vào `BT/security/PermissionMatrixTest.java` (khách 401, mọi vai trò 200)

### Implementation for User Story 3

- [X] T033 [US3] `BE/inventory/dto/StockView.java`, `BE/inventory/service/StockQueryService.java` (tìm bằng `CatalogSearch`, lọc phạm vi trong câu truy vấn, nạp sẵn SKU, sản phẩm, kho) và `BE/inventory/controller/StockController.java` với `GET /api/stock`. Làm T031, T032 xanh
- [X] T034 [US3] Frontend `FE/features/inventory/inventoryApi.js` và `FE/features/inventory/StockPage.jsx`: tìm chờ 300 ms, lọc kho, chia trang, số lượng căn phải; không có ô sửa số
- [X] T035 [US3] Thêm route `/stock` (mọi vai trò) trong `FE/routes/AppRoutes.jsx` và mục menu "Tồn kho" trong `FE/shared/components/AppLayout.jsx`

**Checkpoint**: quickstart #13, #14 chạy được.

---

## Phase 5: User Story 2 - Nhân viên xuất hàng khỏi kho (Priority: P1)

**Goal**: Lập, xác nhận phiếu xuất; tồn kho giảm và không bao giờ âm

**Independent Test**: Tồn 10, xuất 4 còn 6; xuất tiếp 7 bị từ chối, tồn vẫn 6 (quickstart #7–#9)

### Tests for User Story 2 ⚠️

- [X] T036 [P] [US2] Test `BT/inventory/IssueApiTest.java`: số `PX-…`; đủ 4 lý do; `OTHER` thiếu ghi chú → 400 ở `note` (FR-016, FR-017); gửi `supplierId` hoặc lý do của phiếu nhập → 400; lưu nháp với số lớn hơn tồn được phép; `stockQuantity` trong chi tiết đúng (FR-019)
- [X] T037 [P] [US2] Test `BT/inventory/IssueConfirmTest.java`: tồn 10 xuất 4 → 6, thẻ kho -4; thiếu 2 trong 3 SKU → `INSUFFICIENT_STOCK` nêu đủ 2 SKU với số cần và số còn, không SKU nào bị trừ; SKU chưa từng có tồn → còn 0; phiếu nháp lúc tạo đủ, lúc xác nhận thiếu → từ chối, vẫn là nháp (FR-018, FR-020, FR-022)
- [X] T038 [P] [US2] Test chạy song song `BT/inventory/IssueConcurrencyTest.java`: còn 1 cái, hai phiếu cùng lúc → đúng một phiếu được; 50 phiếu tranh 10 cái, lặp 20 lần → luôn đúng 10 phiếu được, tồn bằng 0 (SC-002); một phiếu xác nhận hai lần cùng lúc → chỉ trừ một lần; nhập và xuất cùng SKU cùng lúc → tổng thẻ kho bằng tồn

### Implementation for User Story 2

- [X] T039 [US2] Bổ sung phiếu xuất vào `BE/inventory/service/StockDocumentService.java` (lý do, ghi chú bắt buộc, `stockQuantity`) và `BE/inventory/service/DocumentConfirmationService.java` (trừ tồn, `INSUFFICIENT_STOCK` theo dòng). Làm T036–T038 xanh
- [X] T040 [US2] Frontend `FE/features/issues/IssueListPage.jsx`, `IssueCreatePage.jsx`, `IssueDetailPage.jsx`, dùng lại `FE/shared/components/documents/`: chọn lý do; cột tồn hiện tại lấy từ `GET /api/stock`, tải lại khi đổi kho (FR-019); cảnh báo bằng chữ khi số xuất lớn hơn tồn nhưng vẫn lưu được; lỗi thiếu hàng hiện ở từng dòng
- [X] T041 [US2] Thêm route `/issues`, `/issues/new` (chỉ STAFF), `/issues/:id` trong `FE/routes/AppRoutes.jsx` và mục menu "Xuất kho" trong `FE/shared/components/AppLayout.jsx`

**Checkpoint**: nhập, xuất, xem tồn chạy được; quickstart #7–#9 đạt.

---

## Phase 6: User Story 4 - Tra thẻ kho của một SKU (Priority: P1)

**Goal**: Xem từng lần tồn kho thay đổi của một SKU ở một kho và mở được phiếu gốc

**Independent Test**: Nhập 20, xuất 4, xuất 6 → 3 dòng với tồn 20, 16, 10; dòng cuối bằng tồn hiện tại (quickstart #15)

### Tests for User Story 4 ⚠️

- [X] T042 [P] [US4] Test `BT/inventory/LedgerApiTest.java`:
  - **Nội dung:** 3 dòng 20, 16, 10 theo thứ tự xác nhận; mỗi dòng có phiếu gốc, `reason`, người và thời điểm (FR-031, FR-036); phiếu ghi ngày cũ vẫn xếp theo lúc xác nhận.
  - **Khoảng ngày:** tồn đầu và cuối kỳ đúng, kể cả khoảng không có dòng nào và khoảng trước biến động đầu tiên; ranh giới ngày theo giờ Việt Nam; `from` sau `to` → 400; tồn đầu, cuối kỳ không đổi khi chuyển trang.
  - **Phạm vi:** kho ngoài phạm vi → 403; Admin với kho không tồn tại → 404; SKU không tồn tại → 404 `SKU_NOT_FOUND`; SKU chưa có biến động → danh sách rỗng, các số bằng 0 (FR-034).
  - **Hiệu năng:** 100.000 dòng thẻ kho sinh bằng SQL, mỗi lần tải dưới 1 giây (SC-006).
- [X] T043 [P] [US4] Thêm dòng cho `GET /api/warehouses/{warehouseId}/skus/{skuId}/ledger` vào `BT/security/PermissionMatrixTest.java` (khách 401; Admin và người được phân 200; người không được phân 403)

### Implementation for User Story 4

- [X] T044 [US4] `BE/inventory/dto/LedgerView.java`, truy vấn thẻ kho và tồn đầu, cuối kỳ (research R12) trong `BE/inventory/service/StockQueryService.java`, endpoint trong `BE/inventory/controller/StockController.java`. Làm T042, T043 xanh
- [X] T045 [US4] Frontend `FE/features/inventory/LedgerPage.jsx`: mặc định 30 ngày gần nhất, chọn khoảng ngày hoặc toàn bộ; tồn đầu và cuối kỳ; tăng giảm có dấu `+`, `-`, không chỉ phân biệt bằng màu; số phiếu là liên kết tới `/receipts/:id` hoặc `/issues/:id`
- [X] T046 [US4] Thêm route `/stock/:warehouseId/:skuId` trong `FE/routes/AppRoutes.jsx`; liên kết "Thẻ kho" trên mỗi dòng của `FE/features/inventory/StockPage.jsx`

**Checkpoint**: MVP hoàn chỉnh: nhập, xuất, xem tồn, giải thích được mọi con số; quickstart #15 đạt.

---

## Phase 7: User Story 5 - Sửa sai bằng phiếu bù (Priority: P2)

**Goal**: Từ phiếu đã xác nhận, lập phiếu ngược chiều để bù

**Independent Test**: Nhập 20, bù 2 → tồn 18, thẻ kho +20 và -2, phiếu gốc không đổi (quickstart #17, #18)

### Tests for User Story 5 ⚠️

- [ ] T047 [P] [US5] Test `BT/inventory/CompensationApiTest.java`:
  - **Tạo:** từ phiếu nhập ra phiếu xuất, từ phiếu xuất ra phiếu nhập không cần nhà cung cấp; cùng kho; `reason` là `COMPENSATION`; hai phiếu hiện liên kết tới nhau (FR-025, FR-028).
  - **Từ chối lúc tạo:** phiếu gốc còn nháp, đã hủy hoặc là phiếu bù → `COMPENSATION_NOT_ALLOWED`; thiếu ghi chú, SKU không có trên phiếu gốc → 400 ở đúng trường (FR-026, FR-029).
  - **Sửa phiếu bù nháp:** `PATCH` thêm SKU ngoài phiếu gốc, bỏ ghi chú, đổi `reason` → 400.
  - **Xác nhận:** gốc 20 đã bù 2, bù thêm 19 → `COMPENSATION_EXCEEDED`, bù thêm 18 thì được; làm tồn âm → `INSUFFICIENT_STOCK`; SKU và nhà cung cấp đã ngừng vẫn bù được (FR-011, FR-027).
  - **Số đã bù:** `originalQuantity`, `compensatedQuantity` đúng, phiếu bù nháp và đã hủy không tính.
  - **Hai phiếu bù cùng lúc:** mỗi phiếu 15 trên gốc 20 → đúng một phiếu được.
- [ ] T048 [P] [US5] Thêm dòng cho `POST /api/stock-documents/{id}/compensations` vào `BT/security/PermissionMatrixTest.java` và vào bảng của `BT/inventory/DocumentScopeTest.java`

### Implementation for User Story 5

- [ ] T049 [US5] `BE/inventory/dto/CreateCompensationRequest.java`, `BE/inventory/service/CompensationService.java` (tạo phiếu bù, tính số đã bù) và endpoint trong `BE/inventory/controller/StockDocumentController.java` (research R5)
- [ ] T050 [US5] Bổ sung phiếu bù vào `BE/inventory/service/StockDocumentService.java` (quy tắc sửa, `compensates`, `compensations`) và `BE/inventory/service/DocumentConfirmationService.java` (khóa phiếu gốc, kiểm tổng bù, miễn kiểm ngừng sử dụng). Làm T047, T048 xanh
- [ ] T051 [US5] Frontend: `FE/shared/components/documents/CompensationForm.jsx` và nút "Tạo phiếu bù" trong `DocumentDetail.jsx`, chỉ hiện với STAFF trên phiếu đã xác nhận không phải phiếu bù; hiện số gốc, đã bù, còn bù được; khối liên kết hai chiều giữa phiếu gốc và phiếu bù

**Checkpoint**: quickstart #17, #18 chạy được.

---

## Phase 8: User Story 6 - Tìm và theo dõi phiếu (Priority: P2)

**Goal**: Lọc, tìm phiếu; hủy và xóa phiếu nháp

**Independent Test**: 30 phiếu nhiều trạng thái; lọc theo kho, trạng thái, ngày và tìm số phiếu ra đúng (quickstart #3, #20, #21)

### Tests for User Story 6 ⚠️

- [ ] T052 [P] [US6] Test `BT/inventory/DocumentListTest.java`: lọc từng tiêu chí và kết hợp `kind`, `reason`, `warehouseId`, `status`, `from`, `to`; `q` khớp một phần số phiếu, không phân biệt hoa thường; mới nhất trước; chia trang đúng; `from` sau `to` → 400; `warehouseId` ngoài phạm vi → 403 (FR-013)
- [ ] T053 [P] [US6] Test `BT/inventory/CancelDeleteApiTest.java`:
  - **Hủy:** `CANCELLED`, có người và thời điểm, vẫn xem được, tồn không đổi; sau đó sửa, xác nhận, hủy, xóa → `DOCUMENT_NOT_DRAFT` (FR-005, FR-007).
  - **Xóa:** 204, phiếu mất khỏi danh sách, số phiếu không dùng lại (FR-004); SKU chỉ có trên phiếu đó thành chưa dùng, SKU trên phiếu đã hủy vẫn là đã dùng (FR-038).
  - **`version`:** thiếu → 400; cũ → `STALE_DATA`.
  - **Song song:** xác nhận cùng lúc với hủy, xác nhận cùng lúc với xóa → chỉ một thao tác thành công, tồn khớp với kết quả.
- [ ] T054 [P] [US6] Thêm dòng cho `POST /api/stock-documents/{id}/cancel`, `DELETE /api/stock-documents/{id}` vào `BT/security/PermissionMatrixTest.java` và vào bảng của `BT/inventory/DocumentScopeTest.java`

### Implementation for User Story 6

- [ ] T055 [US6] Bộ lọc đầy đủ của danh sách, `cancel` và `delete` trong `BE/inventory/service/StockDocumentService.java`, endpoint trong `BE/inventory/controller/StockDocumentController.java`. Làm T052–T054 xanh
- [ ] T056 [US6] Frontend: bộ lọc và ô tìm số phiếu trong `FE/shared/components/documents/DocumentList.jsx` (giữ bộ lọc trên URL để quay lại không mất); nút "Hủy phiếu", "Xóa phiếu" trong `DocumentDetail.jsx`, chỉ hiện với STAFF trên phiếu nháp, hỏi lại và nói rõ khác nhau giữa hai nút

**Checkpoint**: quickstart #3, #20, #21 chạy được; đủ 6 user story.

---

## Phase 9: Polish & Cross-Cutting Concerns

- [ ] T057 [P] Test ngẫu nhiên `BT/inventory/RandomOperationsTest.java`: 1.000 thao tác nhập, xuất, bù, hủy với seed cố định, chạy bằng nhiều luồng; sau đó kiểm cả ba bất biến ở data-model.md cho mọi cặp kho–SKU; in seed khi hỏng (SC-003, FR-033)
- [ ] T058 [P] Test `BT/inventory/LargeDocumentTest.java`: xác nhận phiếu nhập và phiếu xuất 200 dòng, mỗi lần dưới 2 giây (SC-007)
- [ ] T059 [P] Rà frontend: `FE/features/{receipts,issues,inventory}/` không import chéo nhau; các trang mới dùng được bằng bàn phím và không tràn ngang ở 375px
- [ ] T060 [P] Cập nhật `README.md`: tính năng 3 là "Xong", mô tả ngắn, liên kết `specs/003-receipts-issues-ledger/`
- [ ] T061 [P] Thêm liên kết contract tính năng 3 vào `BE/common/config/OpenApiConfig.java`; `descriptionListsEveryErrorCode` vẫn xanh
- [ ] T062 [P] Kiểm log khi xác nhận bị từ chối và khi lỗi 500: không có token hay nội dung body request (`BT/security/NoSecretsInLogsTest.java` vẫn xanh)
- [ ] T063 Siết `BT/common/OpenApiContractTest.java`: Swagger bằng đúng hợp của ba contract, contract tính năng 3 có đúng 10 endpoint (contract mục "Tài liệu sống")
- [ ] T064 Chạy toàn bộ `mvnw test` xanh, `npm run build` thành công; trong môi trường riêng, thực hiện 23 kịch bản và đo SC-001, SC-005, SC-006, SC-007 theo `specs/003-receipts-issues-ledger/quickstart.md`, rồi ghi kết quả vào file đó

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: không phụ thuộc
- **Foundational (Phase 2)**: sau Setup; CHẶN mọi user story
- **US1 (Phase 3)**: sau Foundational
- **US3 (Phase 4)**: sau US1 (cần phiếu nhập để có tồn thật)
- **US2 (Phase 5)**: sau US1 và US3 (dùng khung phiếu của US1, API tồn kho của US3)
- **US4 (Phase 6)**: sau US2 (kịch bản cần cả nhập và xuất)
- **US5 (Phase 7)**: sau US2 (bù được cả hai chiều)
- **US6 (Phase 8)**: sau US1; làm sau US5 để khỏi sửa cùng file một lúc
- **Polish (Phase 9)**: sau mọi phase

### Within Each User Story

- Test viết trước, chạy **đỏ**, được duyệt, rồi mới implement; không sửa test đã duyệt (constitution II). Thêm dòng vào bảng của `PermissionMatrixTest`, `DocumentScopeTest` không phải là sửa test cũ
- DTO, entity → service → controller → frontend

### Parallel Opportunities

- Phase 2: T003–T006 song song; T009, T010, T011, T013, T014 song song sau T008
- US1: T015–T020 song song (T016–T019 cần `InventoryTestBase` của T015); T026, T027 song song với backend
- US2: T036–T038 song song. US4: T042, T043 song song. US5: T047, T048 song song. US6: T052–T054 song song
- Phase 9: T057–T062 song song
- Sửa lần lượt các file dùng chung: `PermissionMatrixTest.java`, `DocumentScopeTest.java`, `AppRoutes.jsx`, `AppLayout.jsx`, `DocumentDetail.jsx`

---

## Parallel Example: User Story 2

```text
# Viết test song song:
Task: "T036 IssueApiTest in backend/src/test/java/com/stockflow/inventory/IssueApiTest.java"
Task: "T037 IssueConfirmTest in backend/src/test/java/com/stockflow/inventory/IssueConfirmTest.java"
Task: "T038 IssueConcurrencyTest in backend/src/test/java/com/stockflow/inventory/IssueConcurrencyTest.java"
```

---

## Implementation Strategy

### MVP

1. Phase 1 + 2 → nền tảng, gồm cửa ghi tồn kho đã test
2. Phase 3 (US1) → nhập được hàng: **điểm dừng demo đầu tiên**
3. Phase 4 + 5 (US3, US2) → xem tồn và xuất hàng
4. Phase 6 (US4) → thẻ kho: **MVP hoàn chỉnh**, đủ 4 story P1

### Incremental Delivery

- Sau mỗi phase: chạy test, commit "Phase N (tính năng 3): ..." và push
- P2 (US5, US6) thêm sau MVP

---

## Notes

- [P] = khác file, không phụ thuộc task chưa xong
- Mọi ràng buộc trường dữ liệu lấy theo data-model.md, không chép lại trong task
- Không chạy test hay kịch bản nào trên database phát triển
- Dừng ở mỗi checkpoint để kiểm chứng story độc lập
