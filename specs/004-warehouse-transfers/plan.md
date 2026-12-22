# Implementation Plan: Chuyển kho

**Branch**: `004-warehouse-transfers` | **Date**: 2026-12-22 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/004-warehouse-transfers/spec.md`

## Summary

Nhân viên kho đi lập phiếu chuyển rồi xác nhận xuất: tồn kho đi giảm, hàng thành "đang chuyển". Nhân viên kho đến xác nhận nhận: tồn
kho đến tăng đúng số thực nhận, phần thiếu ghi là hao hụt kèm lý do. Hàng chưa tới nơi thì kho đi nhận lại được toàn bộ.

Cách làm:

- **Hai bảng riêng** cho phiếu chuyển và dòng hàng, vì trạng thái và dòng hàng khác hẳn phiếu nhập, xuất (research R1).
- **Hàng đang chuyển và hao hụt là số tính ra** từ phiếu, không lưu thêm ở đâu, nên tổng số hàng không thể lệch (R2).
- **Mỗi bước là một transaction, chỉ khóa tồn của một kho**. Hai phiếu ngược chiều không khóa chéo nhau; hai người cùng bấm thì xếp hàng
  ở dòng phiếu (R3).
- **Dùng lại `StockPostingService`** làm cửa duy nhất ghi tồn kho. Thẻ kho có thêm nguồn là dòng phiếu chuyển (R4).
- **Database là lớp chặn cuối**: mỗi dòng phiếu xuất tối đa một lần, và chỉ được nhận hoặc trả về một lần; trigger chặn chuyển trạng thái
  sai (R5).

Chi tiết lựa chọn: [research.md](research.md).

## Technical Context

**Language/Version**: Java 17 (backend), JavaScript ES2022 (frontend)

**Primary Dependencies**: như tính năng 3 (Spring Boot 3.5, Security, Data JPA, Validation, Flyway, springdoc; React 18, Vite, React
Router). Không thêm thư viện mới.

**Storage**: PostgreSQL 16. Migration `V4__warehouse_transfers.sql` thêm 2 bảng, 1 sequence, 2 cột ở `stock_ledger` và các trigger bảo vệ

**Testing**: JUnit 5, Mockito, MockMvc, Testcontainers; thêm test chạy song song và test 1.000 thao tác ngẫu nhiên giữa 3 kho (R11)

**Target Platform**: như tính năng 1

**Project Type**: Web application (backend REST API + frontend SPA)

**Performance Goals**: Xác nhận xuất và xác nhận nhận phiếu 200 dòng dưới 2 giây (SC-007). Trang thẻ kho giữ mức dưới 1 giây của tính
năng 3 sau khi ghép thêm phiếu chuyển.

**Constraints**: Tồn kho không bao giờ âm. Tổng số hàng được bảo toàn qua mọi bước. Mỗi bước có hiệu lực đúng một lần, toàn bộ hoặc không
gì. Đợi khóa tối đa 5 giây. Không để lộ dữ liệu của kho không được phân, ngoài mã và tên kho.

**Scale/Scope**: Vài chục người, vài chục kho, 200 dòng mỗi phiếu. 11 endpoint mới, 1 endpoint đổi thêm trường. 3 màn hình mới (danh sách,
lập phiếu, chi tiết) và sửa trang thẻ kho.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Nguyên tắc | Kiểm tra | Kết quả |
|---|---|---|
| I. Kiến trúc phân tầng | Controller chỉ nhận request và gọi service. Ba bước chuyển, quyền hai đầu kho nằm ở service. Trigger chỉ từ chối, không tính toán | ✅ Đạt |
| II. Test trước | Test viết trước code cho từng user story, gồm các trường hợp chuyển kho ở `docs/bai-toan.md` mục 7 (R11). Hàm `post` cũ giữ chữ ký nên test đã duyệt không phải sửa; ma trận quyền và test contract chỉ thêm dòng | ✅ Đạt |
| III. Toàn vẹn dữ liệu | Tồn chỉ đổi qua `StockPostingService` trong transaction xác nhận. Tổng số hàng được bảo toàn (R2) và có test ngẫu nhiên. Trạng thái theo sơ đồ phiếu chuyển ở mục 5.6, mục 5.3 dẫn tới đó | ✅ Đạt |
| IV. API nhất quán | REST, định dạng lỗi chung, lỗi theo dòng, Swagger, test đối chiếu contract: [contracts/stock-transfers-api.md](contracts/stock-transfers-api.md) | ✅ Đạt |
| V. Bảo mật xác thực | Ghi chỉ STAFF, chặn ở filter. Quyền theo từng đầu kho kiểm ở server mỗi request. Kho không được phân chỉ lộ mã và tên, đúng ngoại lệ của spec (R7) | ✅ Đạt |
| Ràng buộc công nghệ | Frontend ở `features/transfers/` đã dành sẵn; phần dùng chung ở `shared/`, không import chéo | ✅ Đạt |

**Re-check sau Phase 1**: data model, contract, quickstart không tạo thêm vi phạm nào. Gate: **đạt**.

## Project Structure

### Documentation (this feature)

```text
specs/004-warehouse-transfers/
├── spec.md
├── plan.md                       # File này
├── research.md                   # Phase 0: 12 quyết định kỹ thuật
├── data-model.md                 # Phase 1: 2 bảng mới, thay đổi thẻ kho, trạng thái, bất biến, bảng quyền
├── quickstart.md                 # Phase 1: 27 kịch bản kiểm tra
├── contracts/
│   └── stock-transfers-api.md    # Phase 1: 11 endpoint, mã lỗi
├── checklists/
│   └── requirements.md
└── tasks.md                      # Phase 2 (/speckit-tasks, chưa tạo)
```

### Source Code (repository root)

```text
backend/src/main/java/com/stockflow/
├── inventory/
│   ├── controller/               # mới: StockTransferController
│   ├── service/                  # mới: TransferService (tạo, sửa, hủy, xóa, danh sách), TransferShippingService (xuất),
│   │                             # TransferReceivingService (nhận, nhận lại), TransferAccess, TransferViews,
│   │                             # TransferWarehouseClosingCheck, TransferSkuUsageCheck;
│   │                             # LineSkuLoader tách từ DocumentDraftWriter
│   │                             # sửa: StockPostingService (thêm nguồn dòng thẻ kho), StockQueryService (thẻ kho)
│   ├── repository/               # mới: StockTransferRepository; sửa: StockLedgerRepository, LedgerRow
│   ├── domain/                   # mới: StockTransfer, StockTransferLine, TransferStatus, LossReason, TransferLeg;
│   │                             # sửa: StockLedgerEntry
│   └── dto/                      # request và view của phiếu chuyển; LedgerView thêm trường transfer
├── common/error/ErrorCode        # thêm TRANSFER_NOT_IN_TRANSIT, WAREHOUSE_INACTIVE
├── common/config/OpenApiConfig   # thêm liên kết contract tính năng 4
├── security/SecurityConfig       # ghi /api/stock-transfers và GET destinations chỉ STAFF
└── warehouse/                    # thêm hàm khóa chia sẻ nhiều kho theo id, danh sách kho đang hoạt động

backend/src/main/resources/db/migration/V4__warehouse_transfers.sql

backend/src/test/java/com/stockflow/
├── inventory/                    # phiếu nháp, xuất, nhận, nhận lại, phạm vi, danh sách, thẻ kho, chạy song song,
│                                 # ngẫu nhiên, phiếu 200 dòng
├── support/                      # test ràng buộc và trigger của V4
├── security/PermissionMatrixTest # thêm dòng cho 11 endpoint mới
└── common/OpenApiContractTest    # đọc thêm contract tính năng 4

frontend/src/
├── features/
│   ├── transfers/                # TransferListPage, TransferCreatePage, TransferDetailPage, form nhận hàng,
│   │                             # form nhận lại hàng, transfersApi.js
│   └── inventory/LedgerPage.jsx  # hiện dòng chuyển đi, chuyển đến, hàng trả về
├── shared/                       # dùng lại LineEditor, SkuPicker, format, useWarehouseStock; menu "Chuyển kho" ở AppLayout
└── routes/AppRoutes.jsx          # thêm 3 route
```

**Structure Decision**: Phiếu chuyển nằm trong gói `inventory/` có sẵn, vì nó ghi qua `StockPostingService` còn thẻ kho đọc ngược lại phiếu
chuyển; tách gói sẽ phụ thuộc vòng (R1). `inventory` gọi tới `warehouse` và `catalog`; chiều ngược lại chỉ đi qua hai interface có sẵn.

## Complexity Tracking

Không có vi phạm cần giải trình.
