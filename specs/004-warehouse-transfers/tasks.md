---

description: "Task list for 004-warehouse-transfers"
---

# Tasks: Chuyển kho

**Input**: Design documents from `/specs/004-warehouse-transfers/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/stock-transfers-api.md, quickstart.md

**Tests**: BẮT BUỘC. Constitution II (Test trước, không thương lượng): trong mỗi phase, task test đứng trước task implement, phải
chạy **đỏ** trước khi implement, và **không được sửa** sau khi đã duyệt.

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (US1…US6 trong spec.md)
- Đường dẫn backend gốc: `backend/src/main/java/com/stockflow/` (viết tắt `BE/`), test:
  `backend/src/test/java/com/stockflow/` (viết tắt `BT/`). Frontend: `frontend/src/` (viết tắt `FE/`).
- Contract: `contracts/stock-transfers-api.md` (viết tắt `contract`).
- Mọi task giao diện theo `DESIGN.md` và bộ quy tắc antislop: dùng được bằng bàn phím, đủ trạng thái đang tải, rỗng và lỗi, không
  tràn ngang ở 375px, kiểm tương phản khi có cặp màu mới.

Thứ tự phase theo phụ thuộc, khác số thứ tự story ở phần sau: US1 (xuất) → US2 (nhận đủ) → US3 (nhận thiếu) → **US6 (nhận lại hàng)** →
**US5 (sửa, bỏ nháp)** → **US4 (theo dõi)**. US6 làm sớm để mọi đường đi của hàng đang chuyển xong trước. US4 làm cuối vì bộ lọc cần
phiếu ở đủ trạng thái.

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Chuẩn bị phần dùng lại từ tính năng 3

- [ ] T001 Tách phần đọc, khóa chia sẻ và báo lỗi SKU của dòng hàng trong `BE/inventory/service/DocumentDraftWriter.java` thành `BE/inventory/service/LineSkuLoader.java`, không đổi hành vi (research R8). Mọi test tính năng 3 vẫn xanh, không sửa test nào

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Bảng, trigger, mã lỗi, nguồn thẻ kho mà mọi story đều cần

**⚠️ CRITICAL**: No user story work can begin until this phase is complete

### Tests nền tảng (viết trước, phải đỏ)

- [ ] T002 [P] Test migration trong `BT/support/TransferSchemaTest.java`:
  - **Phiếu:** trùng `code`; kho đi trùng kho đến; `IN_TRANSIT` thiếu người xuất; `RECEIVED` thiếu người nhận; `RETURNED` thiếu lý do; `CANCELLED` thiếu người hủy: đều bị từ chối.
  - **Dòng phiếu:** số lượng 0 và 1.000.001; hai dòng cùng SKU; số thực nhận âm hoặc lớn hơn số chuyển; nhận thiếu không có lý do; nhận đủ mà có lý do; `OTHER` thiếu ghi chú: bị từ chối.
  - **Thẻ kho:** có cả hai nguồn hoặc không có nguồn nào; thiếu `transfer_leg`; `OUT` mang dấu dương, `IN` mang dấu âm; hai dòng `OUT`, hoặc cả `IN` và `RETURN` cho một dòng phiếu: bị từ chối; dòng thẻ kho của phiếu nhập, xuất vẫn ghi được như cũ.
  - **Trigger:** mọi cặp trạng thái ngoài 4 bước của FR-003 bị từ chối; đổi kho đi; đổi nội dung khi đang chuyển; sửa `quantity` khi đang chuyển; sửa, xóa phiếu và dòng ở `RECEIVED`, `RETURNED`, `CANCELLED`; sang `RECEIVED` khi còn dòng chưa có số thực nhận: bị từ chối; xóa phiếu nháp thì dòng mất theo (research R5).
- [ ] T003 [P] Test `BT/inventory/TransferPostingTest.java` trên PostgreSQL thật: hàm `post` mới ghi đúng `transfer_line_id`, `transfer_leg` và `balance_after` cho cả ba chiều; danh sách biến động rỗng thì không ghi gì nhưng vẫn trả thời điểm; gọi ngoài transaction bị từ chối (research R4). `StockPostingServiceTest` không sửa và vẫn xanh
- [ ] T004 [P] Test `BT/warehouse/WarehouseLockManyTest.java`: khóa chia sẻ nhiều kho trả đủ kho theo `id` tăng dần, bỏ qua kho không tồn tại; khi đang giữ khóa, transaction khác cho một trong các kho ngừng hoạt động phải đợi (research R3)
- [ ] T005 Trong `BT/common/OpenApiContractTest.java`, thêm đường dẫn contract tính năng 4: endpoint của tính năng 1, 2, 3 vẫn phải có đủ, và mọi endpoint trong Swagger phải thuộc hợp của bốn contract. T050 siết lại thành bằng nhau khi đủ 11 endpoint

### Implementation nền tảng

- [ ] T006 Viết migration `backend/src/main/resources/db/migration/V4__warehouse_transfers.sql`: 2 bảng, 1 sequence, thay đổi `stock_ledger`, index, ràng buộc có tên và trigger, đúng theo mọi mục của data-model.md. Làm T002 xanh
- [ ] T007 [P] Thêm `TRANSFER_NOT_IN_TRANSIT`, `WAREHOUSE_INACTIVE` vào `BE/common/error/ErrorCode.java` theo contract mục "Mã lỗi mới", và vào danh sách mã lỗi ở `BE/common/config/OpenApiConfig.java` cùng liên kết contract tính năng 4 (`descriptionListsEveryErrorCode` vẫn xanh)
- [ ] T008 [P] Entity trong `BE/inventory/domain/`: `StockTransfer.java` (kế thừa `AuditedEntity`), `StockTransferLine.java`, `TransferStatus.java`, `LossReason.java`; và `BE/inventory/repository/StockTransferRepository.java`. Ánh xạ:
  - data-model.md `stock_transfer.id`, `stock_transfer.code`, `stock_transfer.from_warehouse_id`, `stock_transfer.to_warehouse_id`, `stock_transfer.document_date`, `stock_transfer.note`, `stock_transfer.status`;
  - data-model.md `stock_transfer.shipped_by`, `stock_transfer.shipped_at`, `stock_transfer.received_by`, `stock_transfer.received_at`, `stock_transfer.returned_by`, `stock_transfer.returned_at`, `stock_transfer.return_reason`, `stock_transfer.cancelled_by`, `stock_transfer.cancelled_at`;
  - data-model.md `stock_transfer_line.id`, `stock_transfer_line.transfer_id`, `stock_transfer_line.sku_id`, `stock_transfer_line.quantity`, `stock_transfer_line.position`, `stock_transfer_line.received_quantity`, `stock_transfer_line.loss_reason`, `stock_transfer_line.loss_note`.
- [ ] T009 [P] Thẻ kho nhận nguồn mới: `BE/inventory/domain/TransferLeg.java`; `BE/inventory/domain/StockLedgerEntry.java` ánh xạ data-model.md `stock_ledger.document_line_id` (nay cho phép trống), `stock_ledger.transfer_line_id`, `stock_ledger.transfer_leg`; `BE/inventory/repository/StockLedgerRepository.java` thêm câu ghi cho phiếu chuyển
- [ ] T010 Thêm hàm `post` nhận loại nguồn vào `BE/inventory/service/StockPostingService.java`; hàm cũ giữ nguyên chữ ký và gọi chung phần lõi. Làm T003 xanh
- [ ] T011 [P] Thêm hàm khóa chia sẻ nhiều kho theo `id` tăng dần và danh sách kho đang hoạt động sắp theo mã vào `BE/warehouse/repository/WarehouseRepository.java`, mở ra qua `BE/warehouse/service/WarehouseAccessService.java`. Làm T004 xanh; `WarehouseAccessServiceTest`, `WarehouseLockOperableTest` không sửa
- [ ] T012 [P] Luật tầng filter trong `BE/security/SecurityConfig.java`: `POST`, `PATCH`, `DELETE` dưới `/api/stock-transfers/**` và `GET /api/stock-transfers/destinations` chỉ cho `STAFF` (research R6, R7)

**Checkpoint**: T002–T005 xanh; toàn bộ test tính năng 1, 2, 3 vẫn xanh.

---

## Phase 3: User Story 1 - Kho đi lập phiếu và xác nhận xuất (Priority: P1) 🎯 MVP

**Goal**: Lập phiếu chuyển, xác nhận xuất; tồn kho đi giảm, phiếu thành "Đang chuyển"

**Independent Test**: Kho A còn 10, chuyển 4 sang kho B rồi xác nhận xuất; A còn 6, B chưa đổi (quickstart #1, #2, #3, #5, #6, #7, #23, #24)

### Tests for User Story 1 ⚠️

- [ ] T013 [P] [US1] Test `BT/inventory/TransferCreateTest.java`, kèm lớp nền `BT/inventory/TransferTestBase.java` (mở rộng `InventoryTestBase`, tạo nhanh hai kho, người của từng kho, phiếu ở từng trạng thái, và dọn dữ liệu phiếu chuyển):
  - **Tạo:** 201, `DRAFT`, số `CK-…`, tồn hai kho chưa đổi; không dòng vẫn lưu được; bỏ trống ngày thì là hôm nay theo giờ Việt Nam; `stockQuantity` đúng tồn ở kho đi (FR-001, FR-002, FR-004, FR-016).
  - **Validate:** kho đến trùng kho đi, không tồn tại; `quantity` là 0, 1.5, 1000001; SKU trùng, không tồn tại; 201 dòng; ngày mai; ghi chú 501 ký tự: đều 400 ở đúng trường (FR-032).
  - **Ngừng sử dụng:** kho đến ngừng → 409 `WAREHOUSE_INACTIVE` ở `toWarehouseId`; kho đi ngừng → 403; SKU, sản phẩm ngừng → `CATALOG_INACTIVE` (FR-015).
  - **Chọn kho đến:** `GET /api/stock-transfers/destinations` có kho không được phân, không có kho đã ngừng, mỗi phần tử chỉ có `id`, `code`, `name` (FR-011).
- [ ] T014 [P] [US1] Test `BT/inventory/TransferShipTest.java`:
  - **Xuất:** tồn 10 chuyển 4 → kho đi 6, thẻ kho -4 chiều `OUT`, kho đến không đổi; `shippedBy`, `shippedAt` đúng (FR-006, FR-013, FR-024).
  - **Từ chối, phiếu vẫn nháp:** thiếu 2 trong 3 SKU → `INSUFFICIENT_STOCK` nêu đủ 2 SKU với số cần và số còn, không SKU nào bị trừ; phiếu rỗng → `DOCUMENT_EMPTY`; `version` cũ → `STALE_DATA`; kho đến, SKU ngừng sau khi tạo (FR-014, FR-015, FR-026).
  - **Đã xuất:** xuất lại → `DOCUMENT_NOT_DRAFT`, `message` có tên người xuất (FR-005, FR-022).
  - **Lỗi giữa chừng:** làm hỏng bước ghi thẻ kho → tồn, thẻ kho, phiếu không đổi (FR-022).
- [ ] T015 [P] [US1] Test chạy song song `BT/inventory/TransferShipConcurrencyTest.java`: một phiếu xuất hai lần cùng lúc → chỉ trừ một lần; 50 phiếu gồm phiếu xuất và phiếu chuyển tranh 10 cái, lặp 20 lần → luôn đúng 10 phiếu được, tồn bằng 0 (SC-004); hai phiếu ngược chiều cùng các SKU, lặp nhiều lần → đều hoàn tất, không khóa chéo; xuất cùng lúc với cho kho đến ngừng → không bao giờ có phiếu đang chuyển tới kho đã ngừng (spec, Edge Cases)
- [ ] T016 [P] [US1] Test phạm vi `BT/inventory/TransferScopeTest.java`, dạng bảng theo vai trò × đầu kho × trạng thái, để story sau thêm thao tác:
  - người của kho đến đọc phiếu nháp, người ngoài hai kho đọc phiếu bất kỳ, và phiếu không tồn tại → 403 với **body giống hệt nhau** (bỏ qua `timestamp`, `path`); Admin với phiếu không tồn tại → 404 (FR-009, FR-010);
  - người chỉ thuộc kho đến không lập, không xuất được phiếu của kho đi; danh sách chỉ có phiếu được xem; bị gỡ khỏi kho → 403 ngay (FR-007, SC-005);
  - xem được phiếu không mở thêm quyền xem tồn, thẻ kho của kho đầu kia (FR-012).
- [ ] T017 [P] [US1] Test `BT/inventory/TransferClosingAndUsageTest.java`:
  - **Đóng kho:** kho đi của phiếu nháp, kho đi và kho đến của phiếu đang chuyển → 409 `WAREHOUSE_NOT_EMPTY` nêu đúng lý do; kho đến của phiếu nháp vẫn đóng được (FR-030).
  - **SKU đã dùng:** SKU có trên phiếu chuyển nháp → `used=true`, không đổi mã, không xóa được (FR-031).
- [ ] T018 [P] [US1] Test `BT/inventory/TransferLedgerTest.java`: thẻ kho ở kho đi có dòng `transfer` với `leg` là `OUT`, đúng số phiếu và kho đầu kia, `document` và `reason` là null; dòng của phiếu nhập, xuất có `transfer` là null và không đổi gì khác; tổng số dòng, tồn đầu và cuối kỳ đúng khi trộn hai loại (FR-025, research R10)
- [ ] T019 [P] [US1] Thêm dòng vào `BT/security/PermissionMatrixTest.java` cho `GET`, `POST /api/stock-transfers`, `GET /api/stock-transfers/{id}`, `GET /api/stock-transfers/destinations`, `POST /api/stock-transfers/{id}/ship`: khách 401; ghi và `destinations` thì ADMIN, MANAGER 403 kể cả khi body rỗng (FR-008)

### Implementation for User Story 1

- [ ] T020 [P] [US1] DTO trong `BE/inventory/dto/`: `CreateTransferRequest`, `TransferSummary`, `TransferView`, `TransferLineView`, `TransferLedgerRef`; thêm trường `transfer` vào `LedgerView.Entry`, theo contract. Dòng hàng dùng lại `DocumentLineRequest`. Validate theo data-model.md `stock_transfer.note`, `stock_transfer.document_date`, `stock_transfer_line.quantity`
- [ ] T021 [US1] `BE/inventory/service/TransferAccess.java` (xem, thao tác theo từng đầu kho, khóa phiếu, câu báo lỗi có tên người đã xử lý) và `BE/inventory/service/TransferViews.java` (tính `canShip`, `canReceive`, `canReturn`, `stockQuantity` chỉ khi nháp), theo research R6
- [ ] T022 [US1] `BE/inventory/service/TransferService.java`: tạo phiếu (khóa hai kho, kiểm quy tắc lưu, cấp số `CK-…`), chi tiết, danh sách cơ bản mới nhất trước lọc phạm vi trong câu truy vấn, danh sách kho đến; không N+1
- [ ] T023 [US1] `BE/inventory/service/TransferShippingService.java`: đúng thứ tự khóa và kiểm của cột "Xác nhận xuất" ở research R3. Tồn kho chỉ ghi qua `StockPostingService`
- [ ] T024 [US1] Thẻ kho: đổi truy vấn trong `BE/inventory/repository/StockLedgerRepository.java` sang left join hai loại phiếu, `BE/inventory/repository/LedgerRow.java` và `BE/inventory/service/StockQueryService.java` trả trường `transfer`. Làm T018 xanh; `LedgerApiTest` không sửa và vẫn xanh, kể cả phần hiệu năng
- [ ] T025 [P] [US1] Bean `BE/inventory/service/TransferWarehouseClosingCheck.java` và `BE/inventory/service/TransferSkuUsageCheck.java` (research R8). Làm T017 xanh
- [ ] T026 [US1] Controller `BE/inventory/controller/StockTransferController.java` với 5 endpoint ở T019. Làm T013–T016, T019 xanh
- [ ] T027 [P] [US1] Frontend `FE/features/transfers/transfersApi.js`: gọi các endpoint phiếu chuyển, nhãn tiếng Việt của trạng thái, và đổi mã lỗi thành câu tiếng Việt, dùng lại `describeDocumentError` cho mã lỗi chung
- [ ] T028 [US1] Frontend trong `FE/features/transfers/`:
  - `TransferListPage.jsx`: bảng phiếu chia trang, có kho đi, kho đến, trạng thái, giờ xuất;
  - `TransferCreatePage.jsx`: chọn kho đi (kho được phân), kho đến (mọi kho trừ kho đi), dòng hàng bằng `LineEditor` với cột tồn ở kho đi (FR-016);
  - `TransferDetailPage.jsx`: thông tin phiếu, người và thời điểm từng bước, nút "Xác nhận xuất" khi `canShip`, có hỏi lại (FR-021), khóa nút khi đang gửi, `STALE_DATA` có nút "Tải lại".
- [ ] T029 [US1] Thêm route `/transfers`, `/transfers/new` (chỉ STAFF), `/transfers/:id` trong `FE/routes/AppRoutes.jsx` và mục menu "Chuyển kho" trong `FE/shared/components/AppLayout.jsx`
- [ ] T030 [US1] `FE/features/inventory/LedgerPage.jsx`: dòng từ phiếu chuyển ghi "Chuyển đi", "Chuyển đến" hoặc "Hàng trả về" kèm kho đầu kia, số phiếu liên kết tới `/transfers/:id` (FR-025)

**Checkpoint**: lập phiếu và xuất đi chạy từ đầu tới cuối; mọi test của phase xanh.

---

## Phase 4: User Story 2 - Kho đến xác nhận nhận đủ hàng (Priority: P1)

**Goal**: Kho đến nhận đủ; tồn kho đến tăng đúng số đã chuyển

**Independent Test**: Phiếu đang chuyển 4 cái, kho B nhận đủ; tồn B tăng 4, phiếu "Đã nhận" (quickstart #8, #9, #10, #22, #25)

### Tests for User Story 2 ⚠️

- [ ] T031 [P] [US2] Test `BT/inventory/TransferReceiveTest.java`:
  - **Nhận đủ:** tồn 1 nhận 4 → 5; SKU chưa từng có ở kho đến → tồn bằng 4; thẻ kho +4 chiều `IN`, kho đầu kia là kho đi; `receivedBy`, `receivedAt` đúng; kho đi không đổi (FR-019, FR-024).
  - **Danh sách gửi lên:** thiếu SKU → 400 ở `lines`; SKU lạ, SKU trùng → 400 ở `lines[i].skuId`; `receivedQuantity` bỏ trống, -1, 1.5, lớn hơn số chuyển → 400 ở đúng dòng; phiếu vẫn đang chuyển (FR-017, contract "Quy tắc khi nhận hàng").
  - **Trạng thái:** nhận phiếu nháp bởi người thuộc cả hai kho, nhận lại phiếu đã nhận → `TRANSFER_NOT_IN_TRANSIT`, `message` có tên người đã nhận (FR-003).
  - **Ngừng sử dụng:** SKU, sản phẩm ngừng khi hàng đang đi → vẫn nhận được (FR-020).
  - **Tồn ban đầu:** sau khi nhận, phiếu tồn ban đầu cho SKU đó ở kho đến → `OPENING_NOT_FIRST`.
  - **Song song:** hai người cùng nhận → chỉ cộng một lần (FR-022). **Lỗi giữa chừng:** hỏng bước ghi thẻ kho → không gì đổi.
- [ ] T032 [P] [US2] Thêm `POST /api/stock-transfers/{id}/receive` vào `BT/security/PermissionMatrixTest.java` và bảng của `BT/inventory/TransferScopeTest.java`: người chỉ thuộc kho đi → 403; người thuộc cả hai kho → được (FR-007)

### Implementation for User Story 2

- [ ] T033 [US2] `BE/inventory/dto/ReceiveTransferRequest.java` (`receivedQuantity` là `BigDecimal`) và `BE/inventory/service/TransferReceivingService.java` theo cột "Xác nhận nhận" ở research R3: ghi mọi dòng bằng một câu SQL trước, rồi mới đổi trạng thái, rồi đọc lại phiếu (R5); endpoint trong `BE/inventory/controller/StockTransferController.java`. Áp data-model.md `stock_transfer_line.received_quantity`. Làm T031, T032 xanh
- [ ] T034 [US2] Frontend `FE/features/transfers/ReceiveForm.jsx`, hiện trong `TransferDetailPage.jsx` khi `canReceive`: số thực nhận điền sẵn bằng số đã chuyển, có hỏi lại, lỗi hiện ở đúng dòng (FR-017, FR-021)

**Checkpoint**: MVP hoàn chỉnh: hàng đi từ kho này sang kho kia, thẻ kho hai bên giải thích được.

---

## Phase 5: User Story 3 - Kho đến nhận thiếu và ghi hao hụt (Priority: P1)

**Goal**: Ghi số thực nhận ít hơn số chuyển, kèm lý do; phần thiếu là hao hụt

**Independent Test**: Chuyển 20 nhận 18 kèm lý do; kho đi giảm 20, kho đến tăng 18, phiếu ghi hao hụt 2 (quickstart #11–#14)

### Tests for User Story 3 ⚠️

- [ ] T035 [P] [US3] Test `BT/inventory/TransferLossTest.java`:
  - **Nhận thiếu:** 20 nhận 18 `DAMAGED` → tồn +18, `lossQuantity` là 2, đúng lý do và ghi chú; đủ 4 lý do; phiếu trộn dòng đủ và dòng thiếu (FR-018, FR-023, FR-029).
  - **Nhận 0:** mọi dòng 0 → `RECEIVED`, kho đến không đổi, không sinh dòng tồn hay dòng thẻ kho; một dòng 0 trong phiếu nhiều dòng (FR-024).
  - **Validate:** thiếu không có lý do; `OTHER` thiếu ghi chú; ghi chú 201 ký tự; nhận đủ mà gửi lý do hoặc ghi chú; lý do lạ: đều 400 ở đúng dòng, phiếu vẫn đang chuyển (FR-018).
  - **Bảo toàn:** sau mỗi bước, tồn hai kho + đang chuyển + hao hụt không đổi (FR-023).

### Implementation for User Story 3

- [ ] T036 [US3] Bổ sung lý do và ghi chú hao hụt vào `BE/inventory/dto/ReceiveTransferRequest.java`, `BE/inventory/service/TransferReceivingService.java` và `BE/inventory/service/TransferViews.java`, theo data-model.md `stock_transfer_line.loss_reason`, `stock_transfer_line.loss_note`. Làm T035 xanh
- [ ] T037 [US3] Frontend: `FE/features/transfers/ReceiveForm.jsx` hiện ô lý do và ghi chú ở dòng nhận thiếu, hỏi lại nêu tổng hao hụt (FR-021); `TransferDetailPage.jsx` của phiếu đã nhận hiện số chuyển, thực nhận, hao hụt, lý do, ghi chú từng dòng (FR-029)

**Checkpoint**: quickstart #11–#14 chạy được.

---

## Phase 6: User Story 6 - Kho đi nhận lại hàng chưa tới nơi (Priority: P2)

**Goal**: Phiếu đang chuyển được trả về toàn bộ; tồn kho đi cộng lại

**Independent Test**: Kho đi có 10, chuyển 4 rồi nhận lại; tồn về 10, thẻ kho có -4 và +4 (quickstart #15, #16)

### Tests for User Story 6 ⚠️

- [ ] T038 [P] [US6] Test `BT/inventory/TransferReturnTest.java`:
  - **Nhận lại:** tồn 6 → 10; thẻ kho +4 chiều `RETURN`; kho đến không đổi; `returnedBy`, `returnedAt`, `returnReason` đúng (FR-021a, FR-024).
  - **Từ chối:** lý do bỏ trống, 501 ký tự → 400 ở `reason`; phiếu nháp, đã nhận, đã trả về → `TRANSFER_NOT_IN_TRANSIT` (FR-003, FR-021b); SKU đã ngừng vẫn nhận lại được (FR-021c).
  - **Song song, lặp nhiều lần:** kho đến nhận cùng lúc kho đi nhận lại → đúng một bên thành công, tổng số hàng không đổi; nhận lại hai lần cùng lúc → cộng một lần (FR-021c, FR-022). **Lỗi giữa chừng:** không gì đổi.
- [ ] T039 [P] [US6] Thêm `POST /api/stock-transfers/{id}/return` vào `BT/security/PermissionMatrixTest.java` và bảng của `BT/inventory/TransferScopeTest.java`: người chỉ thuộc kho đến → 403 (FR-007)

### Implementation for User Story 6

- [ ] T040 [US6] `BE/inventory/dto/ReturnTransferRequest.java`, thao tác nhận lại trong `BE/inventory/service/TransferReceivingService.java` theo cột "Nhận lại hàng" ở research R3, endpoint trong `BE/inventory/controller/StockTransferController.java`. Áp data-model.md `stock_transfer.return_reason`. Làm T038, T039 xanh
- [ ] T041 [US6] Frontend `FE/features/transfers/ReturnForm.jsx`, hiện trong `TransferDetailPage.jsx` khi `canReturn`: ô lý do bắt buộc, có hỏi lại; phiếu đã trả về hiện lý do, người và thời điểm. Người thuộc cả hai kho thấy rõ hai việc khác nhau

**Checkpoint**: mọi đường đi của hàng đang chuyển đã xong; quickstart #15, #16 đạt.

---

## Phase 7: User Story 5 - Sửa hoặc bỏ phiếu chuyển nháp (Priority: P2)

**Goal**: Sửa, hủy, xóa phiếu nháp

**Independent Test**: Đổi kho đến và số lượng rồi lưu; hủy một phiếu, xóa một phiếu; tồn mọi kho không đổi (quickstart #4, #4a, #7, #17)

### Tests for User Story 5 ⚠️

- [ ] T042 [P] [US5] Test `BT/inventory/TransferDraftTest.java`:
  - **Sửa:** đổi kho đến, ngày, ghi chú, thêm bớt dòng trong một lần; chỉ đổi dòng cũng tăng `version`; đồng nghiệp cùng kho đi sửa được; gửi `fromWarehouseId` không làm đổi kho đi; validate như khi tạo (FR-004).
  - **Hủy:** `CANCELLED`, có người và thời điểm, kho đi vẫn xem được. **Xóa:** 204, biến mất, số không dùng lại, SKU chỉ có trên phiếu đó thành chưa dùng (FR-002, FR-031).
  - **Từ chối:** `version` thiếu → 400, cũ → `STALE_DATA`; phiếu đang chuyển, đã nhận, đã trả về, đã hủy → `DOCUMENT_NOT_DRAFT` cho cả ba thao tác (FR-005, FR-026).
  - **Song song:** xuất cùng lúc với sửa, với hủy, với xóa → chỉ một thao tác thành công, tồn khớp kết quả (spec, Edge Cases).
- [ ] T043 [P] [US5] Thêm `PATCH`, `DELETE /api/stock-transfers/{id}` và `POST /api/stock-transfers/{id}/cancel` vào `BT/security/PermissionMatrixTest.java` và bảng của `BT/inventory/TransferScopeTest.java`

### Implementation for User Story 5

- [ ] T044 [US5] `BE/inventory/dto/UpdateTransferRequest.java`; sửa, hủy, xóa trong `BE/inventory/service/TransferService.java`, endpoint trong `BE/inventory/controller/StockTransferController.java`. Làm T042, T043 xanh
- [ ] T045 [US5] Frontend `FE/features/transfers/TransferDetailPage.jsx`: form sửa phiếu nháp dùng chung với trang lập phiếu (tách `TransferForm.jsx`), đang sửa dở mà xác nhận xuất thì lưu trước; nút "Hủy phiếu", "Xóa phiếu" có hỏi lại và nói rõ khác nhau

**Checkpoint**: quickstart #4, #4a, #7, #17 chạy được.

---

## Phase 8: User Story 4 - Theo dõi các phiếu chuyển (Priority: P2)

**Goal**: Tìm, lọc phiếu; thấy phiếu trên đường lâu và phiếu có hao hụt

**Independent Test**: Phiếu nhiều trạng thái giữa 3 kho; mỗi người chỉ thấy phiếu của kho mình, lọc ra đúng (quickstart #18–#21)

### Tests for User Story 4 ⚠️

- [ ] T046 [P] [US4] Test `BT/inventory/TransferListTest.java`:
  - **Lọc:** từng tiêu chí và kết hợp `fromWarehouseId`, `toWarehouseId`, `status`, `from`, `to`, `hasLoss`, `q`; `from` sau `to` → 400; mới nhất trước; chia trang và tổng số đúng; `lossTotal`, `shippedAt` đúng (FR-027, FR-028).
  - **Phạm vi:** người của kho đến không thấy phiếu nháp, đã hủy; lọc theo kho không được phân chỉ ra phiếu được xem, kho không liên quan ra rỗng chứ không lỗi; người thuộc cả hai kho không thấy phiếu lặp (FR-009, SC-005).
  - **Kho cho bộ lọc:** `GET /api/stock-transfers/warehouses` chỉ có kho trên phiếu được xem, có cả kho đã ngừng, không có kho không liên quan (research R7).
- [ ] T047 [P] [US4] Thêm `GET /api/stock-transfers/warehouses` vào `BT/security/PermissionMatrixTest.java` (khách 401, mọi vai trò 200)

### Implementation for User Story 4

- [ ] T048 [US4] Bộ lọc đầy đủ và danh sách kho cho bộ lọc trong `BE/inventory/service/TransferService.java`, endpoint trong `BE/inventory/controller/StockTransferController.java`. Làm T046, T047 xanh
- [ ] T049 [US4] Frontend `FE/features/transfers/TransferListPage.jsx`: ô tìm số phiếu và các bộ lọc giữ trên URL; hiện giờ xuất và tổng hao hụt bằng chữ, không chỉ bằng màu; kết quả rỗng vì bộ lọc có nút bỏ lọc

**Checkpoint**: đủ 6 user story; quickstart #18–#21 đạt.

---

## Phase 9: Polish & Cross-Cutting Concerns

- [ ] T050 Siết `BT/common/OpenApiContractTest.java`: Swagger bằng đúng hợp của bốn contract, contract tính năng 4 có đúng 11 endpoint
- [ ] T051 [P] Test ngẫu nhiên `BT/inventory/RandomTransfersTest.java`: 1.000 thao tác nhập, xuất, chuyển, nhận đủ, nhận thiếu, nhận lại giữa 3 kho, có seed, chạy nhiều luồng; sau đó kiểm bảo toàn tổng và ba bất biến thẻ kho ở data-model.md mục "Bất biến"; in seed khi hỏng (SC-003)
- [ ] T052 [P] Test `BT/inventory/LargeTransferTest.java`: xuất, nhận và nhận lại phiếu 200 dòng, mỗi lần dưới 2 giây (SC-007)
- [ ] T053 [P] Test `BT/inventory/TransferLogsTest.java`: thao tác bị từ chối và lỗi 500 không ghi ghi chú, lý do hay token ra log; `NoSecretsInLogsTest`, `DocumentLogsTest` vẫn xanh
- [ ] T054 [P] Rà frontend: `FE/features/transfers/` không import chéo tính năng khác (trừ `useAuth`); các trang mới dùng được bằng bàn phím và không tràn ngang ở 375px (quickstart #26)
- [ ] T055 [P] Cập nhật `README.md`: tính năng 4 là "Xong", mô tả ngắn, liên kết `specs/004-warehouse-transfers/`
- [ ] T056 Chạy toàn bộ `mvnw test` xanh, `npm run build` thành công; trong môi trường riêng, thực hiện 27 kịch bản và đo SC-001, SC-002, SC-006, SC-007 theo `specs/004-warehouse-transfers/quickstart.md`, rồi ghi kết quả vào file đó

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: không phụ thuộc
- **Foundational (Phase 2)**: sau Setup; CHẶN mọi user story
- **US1 (Phase 3)**: sau Foundational
- **US2 (Phase 4)**: sau US1 (cần phiếu đang chuyển)
- **US3 (Phase 5)**: sau US2 (mở rộng cùng thao tác nhận)
- **US6 (Phase 6)**: sau US2 (test nhận cùng lúc nhận lại cần cả hai)
- **US5 (Phase 7)**: chỉ cần US1; làm sau US6 vì sửa cùng `TransferDetailPage.jsx`, và test từ chối cần phiếu ở đủ trạng thái
- **US4 (Phase 8)**: sau US3, US5 (lọc hao hụt và phiếu đã hủy)
- **Polish (Phase 9)**: sau mọi phase

### Within Each User Story

- Test viết trước, chạy **đỏ**, được duyệt, rồi mới implement; không sửa test đã duyệt (constitution II). Thêm dòng vào bảng của
  `PermissionMatrixTest`, `TransferScopeTest` không phải là sửa test cũ
- DTO, entity → service → controller → frontend

### Parallel Opportunities

- Phase 2: T002–T004 song song; sau T006 thì T007, T008, T009, T011, T012 song song; T010 sau T009
- US1: T013–T019 song song (T013 tạo lớp nền trước); T020, T025, T027 song song
- Mỗi phase sau: các task test song song với nhau
- Polish: T051–T055 song song

---

## Parallel Example: User Story 1

```bash
# Sau khi có TransferTestBase (T013), viết cùng lúc:
Task: "BT/inventory/TransferShipTest.java"
Task: "BT/inventory/TransferShipConcurrencyTest.java"
Task: "BT/inventory/TransferScopeTest.java"
Task: "BT/inventory/TransferClosingAndUsageTest.java"
Task: "BT/inventory/TransferLedgerTest.java"
```

---

## Implementation Strategy

### MVP First

MVP là **US1 + US2** (Phase 1 đến 4): chỉ US1 thì hàng đi rồi không đến đâu. Dừng ở checkpoint Phase 4 để chạy thử luồng đủ hàng.

### Incremental Delivery

1. Phase 1, 2: nền tảng, tính năng 3 vẫn chạy như cũ
2. Phase 3, 4: chuyển và nhận đủ (MVP)
3. Phase 5: nhận thiếu, hao hụt
4. Phase 6: nhận lại hàng
5. Phase 7, 8: sửa nháp, tìm và lọc
6. Phase 9: kiểm chứng toàn bộ

Mỗi phase xong là một commit "Phase N (tính năng 4): …" rồi push ngay. Phase 1 và 2 làm liền nhau, chung một commit.

---

## Notes

- Viết tắt `BE/`, `BT/`, `FE/` xem ở đầu file; mọi đường dẫn khác tính từ gốc repo
- Không sửa `V1` đến `V3`: mọi thay đổi database nằm trong `V4`
- Test ghi vào `stock_ledger` không xóa được bằng lệnh thường: lớp nền dọn dữ liệu theo cách `InventoryTestBase` đang làm
