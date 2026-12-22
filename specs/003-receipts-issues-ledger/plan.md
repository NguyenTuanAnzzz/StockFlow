# Implementation Plan: Nhập kho, xuất kho và thẻ kho

**Branch**: `003-receipts-issues-ledger` | **Date**: 2026-12-22 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/003-receipts-issues-ledger/spec.md`

## Summary

Nhân viên kho lập phiếu nhập, phiếu xuất ở kho được phân. Phiếu nháp sửa được và chưa đổi tồn kho; xác nhận thì tồn kho đổi
và thẻ kho ghi một dòng cho mỗi SKU. Ghi sai thì lập phiếu bù. Quản lý kho và Admin xem phiếu, tồn kho, thẻ kho.

Cách làm:

- **Một bảng phiếu** cho cả nhập, xuất và phiếu bù, để quy tắc trạng thái và khóa chỉ viết một lần (research R1).
- **Xác nhận** chạy trong một transaction, khóa các dòng tồn kho theo thứ tự cố định rồi mới kiểm đủ hàng. Nhiều người xác nhận
  cùng lúc thì xếp hàng, tồn kho không âm và không khóa chéo (R3).
- **Database là lớp chặn cuối**: ràng buộc không âm, mỗi dòng phiếu tối đa một dòng thẻ kho, trigger cấm sửa phiếu đã xác nhận và
  thẻ kho (R4).
- **Một cửa ghi tồn kho** là `StockPostingService`, để tính năng 4 và 6 dùng lại (R2).
- **Quy tắc của tính năng 2** (đóng kho, SKU đã có chứng từ) nối vào bằng hai bean đã định sẵn, kèm sửa nhỏ để khép khe hở khi có
  thao tác song song (R8).

Chi tiết lựa chọn: [research.md](research.md).

## Technical Context

**Language/Version**: Java 17 (backend), JavaScript ES2022 (frontend)

**Primary Dependencies**: như tính năng 2 (Spring Boot 3.5, Security, Data JPA, Validation, Flyway, springdoc; React 18, Vite,
React Router). Không thêm thư viện mới.

**Storage**: PostgreSQL 16. Migration `V3__receipts_issues_ledger.sql` thêm 4 bảng, 2 sequence và các trigger bảo vệ

**Testing**: JUnit 5, Mockito, MockMvc, Testcontainers. Thêm test chạy song song và test 1.000 thao tác ngẫu nhiên trên PostgreSQL
thật (R13).

**Target Platform**: như tính năng 1

**Project Type**: Web application (backend REST API + frontend SPA)

**Performance Goals**: Trang tồn kho và thẻ kho dưới 1 giây với 10.000 SKU và 100.000 dòng thẻ kho (SC-006). Xác nhận phiếu 200
dòng dưới 2 giây (SC-007).

**Constraints**: Tồn kho không bao giờ âm. Xác nhận có hiệu lực đúng một lần, toàn bộ hoặc không gì. Đợi khóa tối đa 5 giây.
Ngày tính theo giờ Việt Nam. Không có đường nào sửa trực tiếp tồn kho.

**Scale/Scope**: Vài chục người, vài chục kho, tới 10.000 SKU, 200 dòng mỗi phiếu. 10 endpoint mới. 8 màn hình frontend mới: danh
sách, tạo và chi tiết cho phiếu nhập và phiếu xuất (6), tồn kho, thẻ kho.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Nguyên tắc | Kiểm tra | Kết quả |
|---|---|---|
| I. Kiến trúc phân tầng | Gói `inventory/` chia `controller → service → repository`. Xác nhận, bù, kiểm quyền nằm ở service. Trigger chỉ từ chối thao tác cấm, không tính toán nghiệp vụ | ✅ Đạt |
| II. Test trước | Test viết trước code cho từng user story. Mọi trường hợp biên về nhập, xuất ở `docs/bai-toan.md` mục 7 có test (R13). Test đã có của tính năng 1, 2 không bị sửa để cho qua; ma trận quyền và test contract chỉ thêm dòng mới | ✅ Đạt |
| III. Toàn vẹn dữ liệu | Tồn kho chỉ đổi qua `StockPostingService` trong transaction xác nhận. Khóa dòng, `check >= 0`, `unique (document_line_id)`, trigger chống sửa xóa. Trạng thái theo đúng sơ đồ mục 5.3 | ✅ Đạt |
| IV. API nhất quán | REST, định dạng lỗi chung, lỗi theo từng dòng hàng, Swagger, test đối chiếu contract: [contracts/stock-documents-api.md](contracts/stock-documents-api.md) | ✅ Đạt |
| V. Bảo mật xác thực | Ghi chỉ STAFF, chặn ở tầng filter. Mọi truy cập theo kho qua `WarehouseAccessService`, kiểm mỗi request. Không lộ phiếu của kho khác có tồn tại hay không | ✅ Đạt |
| Ràng buộc công nghệ | Frontend thêm `features/inventory/`, `receipts/`, `issues/` đúng danh sách; phần dùng chung ở `shared/`, không import chéo | ✅ Đạt |

**Re-check sau Phase 1**: data model, contract, quickstart không tạo thêm vi phạm nào. Gate: **đạt**.

## Project Structure

### Documentation (this feature)

```text
specs/003-receipts-issues-ledger/
├── spec.md
├── plan.md                       # File này
├── research.md                   # Phase 0: 14 quyết định kỹ thuật
├── data-model.md                 # Phase 1: 4 bảng, trạng thái, bất biến, bảng quyền
├── quickstart.md                 # Phase 1: kịch bản kiểm tra
├── contracts/
│   └── stock-documents-api.md    # Phase 1: endpoint, mã lỗi
├── checklists/
│   └── requirements.md
└── tasks.md                      # Phase 2 (/speckit-tasks, chưa tạo)
```

### Source Code (repository root)

```text
backend/src/main/java/com/stockflow/
├── inventory/                    # mới
│   ├── controller/               # StockDocumentController, StockController (tồn kho, thẻ kho)
│   ├── service/                  # StockDocumentService (tạo, sửa, hủy, xóa, danh sách),
│   │                             # DocumentConfirmationService (xác nhận), CompensationService,
│   │                             # StockPostingService (cửa duy nhất ghi tồn kho và thẻ kho),
│   │                             # StockQueryService, StockWarehouseClosingCheck, DocumentSkuUsageCheck
│   ├── repository/
│   ├── domain/                   # StockDocument, StockDocumentLine, Stock, StockLedgerEntry
│   └── dto/
├── common/error/                 # thêm mã lỗi; lỗi JSON trả đủ đường dẫn trường; đợi khóa quá lâu → 409
├── common/config/OpenApiConfig   # thêm liên kết contract tính năng 3
├── security/SecurityConfig       # thêm luật: ghi /api/stock-documents chỉ STAFF
├── warehouse/service/            # WarehouseAccessService.lockOperable; deactivate khóa dòng kho trước khi kiểm
└── catalog/service/              # SkuService khóa dòng SKU trước khi kiểm; CatalogSearch thành public

backend/src/main/resources/db/migration/V3__receipts_issues_ledger.sql

backend/src/test/java/com/stockflow/
├── inventory/                    # phiếu, xác nhận, phiếu bù, tồn kho, thẻ kho, chạy song song, ngẫu nhiên, hiệu năng
├── support/                      # test ràng buộc và trigger của V3
├── security/PermissionMatrixTest # thêm dòng cho 10 endpoint mới
└── common/OpenApiContractTest    # đọc thêm contract tính năng 3

frontend/src/
├── features/
│   ├── receipts/                 # danh sách, tạo, chi tiết phiếu nhập
│   ├── issues/                   # danh sách, tạo, chi tiết phiếu xuất
│   └── inventory/                # trang tồn kho, thẻ kho
├── shared/
│   ├── api/                      # gọi API phiếu; tra kho, SKU, nhà cung cấp cho form
│   └── components/documents/     # danh sách phiếu, bảng dòng hàng, khung chi tiết (nhập và xuất cùng dùng)
└── routes/                       # thêm route; menu "Nhập kho", "Xuất kho", "Tồn kho" ở AppLayout
```

**Structure Decision**: Backend gom phiếu, tồn kho và thẻ kho vào một gói `inventory/`, vì thẻ kho cần biết phiếu gốc và xác nhận
phiếu cần ghi tồn kho; tách hai gói sẽ phụ thuộc vòng. `inventory` gọi tới `warehouse` và `catalog`; chiều ngược lại chỉ đi qua
hai interface có sẵn. Frontend theo đúng danh sách thư mục của constitution.

## Complexity Tracking

Không có vi phạm cần giải trình.
