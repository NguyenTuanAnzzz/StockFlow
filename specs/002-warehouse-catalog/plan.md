# Implementation Plan: Kho, phân người vào kho và danh mục

**Branch**: `002-warehouse-catalog` | **Date**: 2026-12-22 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/002-warehouse-catalog/spec.md`

## Summary

Admin tạo kho (mã không đổi, ngừng hoạt động thay vì xóa) và phân Quản lý kho, Nhân viên kho vào một hoặc nhiều
kho. Quản lý và Nhân viên chỉ thấy kho của mình. Quản lý kho quản lý danh mục dùng chung: sản phẩm, SKU (mã duy nhất,
viết hoa), nhà cung cấp. Danh mục tìm được theo chữ không dấu.

Cách làm:

- **Quyền theo kho** kiểm ở tầng service, mỗi request tra bảng phân công trong database (research R1). Không đưa
  danh sách kho vào JWT, nên gỡ người khỏi kho có hiệu lực ngay ở request tiếp theo (FR-011).
- **Vào kho không được phân**: luôn trả cùng lỗi 403 dù kho có tồn tại hay không (FR-010).
- **Quy tắc "đã có chứng từ"** (FR-003a, FR-018, FR-020) đi qua các interface kiểm tra. Ở tính năng này chưa có
  implementation nào nên mọi kiểm tra đều trả "chưa dùng"; tính năng 3, 4 cắm thêm (research R4).
- **Tìm kiếm không dấu**: dùng extension `unaccent` và index `pg_trgm` của PostgreSQL (research R5).
- **Hai người cùng sửa**: optimistic locking bằng cột `version` (research R6).

Chi tiết lựa chọn: [research.md](research.md).

## Technical Context

**Language/Version**: Java 17 (backend), JavaScript ES2022 (frontend)

**Primary Dependencies**: như tính năng 1 (Spring Boot 3.5, Security, Data JPA, Validation, Flyway, springdoc;
React 18, Vite, React Router). Không thêm thư viện mới.

**Storage**: PostgreSQL 16. Migration `V2__warehouse_catalog.sql` thêm 5 bảng và 2 extension (`unaccent`, `pg_trgm`)

**Testing**: JUnit 5, Mockito, MockMvc, Testcontainers. Ma trận phân quyền mở rộng thêm mọi endpoint mới, và có
thêm bảng test "phạm vi kho" (người được phân / không được phân / kho không tồn tại).

**Target Platform**: như tính năng 1

**Project Type**: Web application (backend REST API + frontend SPA)

**Performance Goals**: Tìm kiếm danh mục dưới 1 giây với 10.000 SKU (SC-004). Kiểm quyền theo kho tốn một truy vấn
theo khóa chính ghép, không đáng kể.

**Constraints**: Gỡ khỏi kho có hiệu lực ngay (không chờ 15 phút). Không lộ việc một kho có tồn tại. Mã kho và mã
SKU không trùng, kể cả khi hai người tạo cùng lúc.

**Scale/Scope**: Vài kho đến vài chục kho, vài chục người, tới 10.000 SKU. 7 màn hình frontend mới: danh sách kho,
chi tiết kho (Admin), kho của tôi, danh sách sản phẩm, chi tiết sản phẩm kèm SKU, danh sách nhà cung cấp, chi tiết
nhà cung cấp.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Nguyên tắc | Kiểm tra | Kết quả |
|---|---|---|
| I. Kiến trúc phân tầng | Gói `warehouse/` và `catalog/` đều chia `controller → service → repository`. Kiểm quyền theo kho nằm ở `WarehouseAccessService` (tầng service), controller không tự kiểm | ✅ Đạt |
| II. Test trước | Ma trận quyền và test phạm vi kho viết trước code; mỗi FR có test tích hợp (research R10). Phân quyền theo kho, một mục constitution bắt buộc test đầy đủ, có test riêng cho trường hợp biên "Nhân viên kho A thao tác kho B" | ✅ Đạt |
| III. Toàn vẹn dữ liệu | Chưa có tồn kho hay chứng từ. Áp dụng phần liên quan: ràng buộc duy nhất ở database cho mã kho và mã SKU; điều kiện FR-003a định nghĩa sẵn qua interface để tính năng 3, 4 kiểm khi đóng kho; không có endpoint sửa tồn kho | ✅ Đạt (phần liên quan) |
| IV. API nhất quán | REST, định dạng lỗi chung của tính năng 1, validate mọi input, Swagger, test đối chiếu contract — [contracts/warehouse-catalog-api.md](contracts/warehouse-catalog-api.md) | ✅ Đạt |
| V. Bảo mật xác thực | Quản lý kho và Nhân viên kho chỉ đọc, thao tác dữ liệu kho được phân; kiểm ở server mỗi request, không dựa vào frontend hay claim trong token | ✅ Đạt |
| Ràng buộc công nghệ | Frontend thêm `features/warehouses/` và `features/catalog/`, đúng danh sách trong constitution; không import chéo, thứ dùng chung đưa vào `shared/` | ✅ Đạt |

**Re-check sau Phase 1**: data model, contract, quickstart không tạo thêm vi phạm nào. Gate: **đạt**.

## Project Structure

### Documentation (this feature)

```text
specs/002-warehouse-catalog/
├── spec.md
├── plan.md                       # File này
├── research.md                   # Phase 0: 11 quyết định kỹ thuật
├── data-model.md                 # Phase 1: 5 bảng, trạng thái, bảng quyền
├── quickstart.md                 # Phase 1: kịch bản kiểm tra
├── contracts/
│   └── warehouse-catalog-api.md  # Phase 1: endpoint, mã lỗi
├── checklists/
│   └── requirements.md
└── tasks.md                      # Phase 2 (/speckit-tasks, chưa tạo)
```

### Source Code (repository root)

```text
backend/src/main/java/com/stockflow/
├── common/
│   ├── error/                    # thêm mã lỗi mới vào ErrorCode
│   └── persistence/              # lớp cha có người tạo, người sửa, version (mới)
├── security/                     # thêm luật: ghi danh mục chỉ MANAGER (tầng filter)
├── audit/domain/                 # thêm WAREHOUSE_ASSIGNED, WAREHOUSE_UNASSIGNED
├── warehouse/                    # mới
│   ├── controller/               # /api/warehouses, /api/admin/warehouses
│   ├── service/                  # WarehouseService, WarehouseAssignmentService,
│   │                             # WarehouseAccessService (kiểm quyền theo kho, dùng lại ở tính năng sau),
│   │                             # WarehouseClosingCheck (interface cho FR-003a)
│   ├── repository/
│   ├── domain/
│   └── dto/
└── catalog/                      # mới
    ├── controller/               # /api/products, /api/skus, /api/suppliers
    ├── service/                  # ProductService, SkuService, SupplierService, SkuUsageCheck (interface)
    ├── repository/
    ├── domain/
    └── dto/

backend/src/main/resources/db/migration/V2__warehouse_catalog.sql

backend/src/test/java/com/stockflow/
├── warehouse/                    # quản lý kho, phân công, phạm vi kho
├── catalog/                      # sản phẩm, SKU, nhà cung cấp, tìm kiếm, sửa đồng thời
└── security/PermissionMatrixTest # thêm dòng cho mọi endpoint mới

frontend/src/
├── features/
│   ├── warehouses/               # danh sách kho, chi tiết kho và phân công (Admin), kho của tôi
│   └── catalog/                  # sản phẩm và SKU, nhà cung cấp
├── shared/styles/                # chuyển kiểu bảng, form, nhãn trạng thái, nút từ users/Users.css sang
│                                 # đây vì 3 tính năng cùng dùng (constitution: dùng chung từ 2 tính năng)
└── routes/                       # thêm route và mục menu theo vai trò
```

**Structure Decision**: Giữ cách tổ chức của tính năng 1: backend chia gói theo tính năng, bên trong chia 3 tầng.
`WarehouseAccessService` đặt ở gói `warehouse` và là cửa duy nhất để kiểm quyền theo kho. Từ tính năng 3 trở đi,
mọi service gắn với kho gọi qua nó, nên không có chỗ nào tự viết lại luật này.

## Complexity Tracking

Không có vi phạm cần giải trình.
