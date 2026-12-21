# Quickstart: kiểm chứng tính năng 002-warehouse-catalog

Hướng dẫn kiểm tra tính năng hoạt động đúng. Không chứa code triển khai.

## Cần có

Như [quickstart tính năng 1](../001-auth-rbac/quickstart.md): Java 17, Node 20, Docker. Không có biến môi trường
mới. Migration `V2__warehouse_catalog.sql` tự chạy khi backend khởi động.

Chuẩn bị tài khoản (làm bằng màn hình tính năng 1): Admin, 2 Quản lý kho (QL1, QL2), 2 Nhân viên kho (NV1, NV2), tất
cả đã đổi mật khẩu lần đầu.

## Chạy test

- Trong `backend/`: `mvnw test`.
- Mong đợi:
  - toàn bộ test xanh;
  - ma trận phân quyền có dòng cho mọi endpoint của [contract](contracts/warehouse-catalog-api.md);
  - `WarehouseScopeTest` có đủ 4 trường hợp: được phân, không được phân, kho không tồn tại, vừa bị gỡ;
  - `OpenApiContractTest` đối chiếu Swagger với cả hai file contract.

## Kịch bản kiểm tra thủ công

| # | Làm gì | Mong đợi | Spec |
|---|---|---|---|
| 1 | Admin tạo kho `HN01` "Kho Hà Nội" và `dn01` "Kho Đà Nẵng" | Tạo được; mã thứ hai lưu thành `DN01` | US1, FR-001 |
| 2 | Admin tạo thêm kho mã `hn01` | Báo mã đã dùng ngay dưới ô mã | FR-001 |
| 3 | Admin sửa tên kho `HN01`; trên form sửa không có ô mã | Lưu được; mã không đổi | FR-002 |
| 4 | Mở cùng một kho ở 2 tab, sửa và lưu ở tab 1, rồi lưu ở tab 2 | Tab 2 báo dữ liệu đã thay đổi, có nút tải lại | FR-028 |
| 5 | Admin phân NV1 vào `HN01`; phân lại NV1 vào `HN01` lần nữa | Lần hai không báo lỗi; nhật ký có đúng 1 `WAREHOUSE_ASSIGNED` với mã `HN01` | FR-006, FR-008, FR-013 |
| 6 | NV2 (chưa được phân) đăng nhập, mở "Kho của tôi" | Thấy "Bạn chưa được phân vào kho nào, hãy liên hệ Admin" | US2 |
| 7 | NV1 mở "Kho của tôi" | Chỉ thấy `HN01` kèm danh sách người cùng kho (họ tên, vai trò, không có email) | FR-009, FR-014 |
| 8 | NV1 gọi thẳng `GET /api/warehouses/{id của DN01}` và `GET /api/warehouses/999999` | Cả hai trả 403 `FORBIDDEN` với cùng thông báo | FR-010 |
| 9 | Admin gỡ NV1 khỏi `HN01` trong lúc NV1 đang mở trang kho | Lần tải tiếp theo của NV1 bị từ chối ngay, không chờ 15 phút | FR-011, SC-002 |
| 10 | Admin thử phân chính mình vào `HN01` | 409 `ADMIN_PROTECTED` | FR-007 |
| 11 | Admin cho `DN01` ngừng hoạt động rồi hoạt động lại | Trạng thái đổi đúng; người được phân vẫn thấy kho kèm nhãn "Ngừng hoạt động" | FR-003, US5 |
| 12 | QL1 (chưa được phân kho nào) tạo sản phẩm "Giày chạy RunFast" và SKU `runfast-den-42`, "Đen, size 42", "đôi" | Tạo được; mã lưu `RUNFAST-DEN-42` | US3, FR-017, clarify Q1 |
| 13 | QL2 tạo SKU khác cùng mã `RUNFAST-DEN-42` | 409 `SKU_CODE_TAKEN`, báo dưới ô mã | FR-017 |
| 14 | Tìm `giay 42` trong danh mục | Ra SKU `RUNFAST-DEN-42` | FR-023 |
| 15 | QL1 xóa SKU vừa tạo, rồi tạo lại SKU cùng mã | Xóa được (chưa có chứng từ); tạo lại được | FR-020, clarify Q3 |
| 16 | QL1 ngừng sử dụng sản phẩm | Mọi SKU của nó hiện "không dùng được cho chứng từ mới" | FR-021 |
| 17 | NV1 mở danh mục, Admin mở danh mục | Cả hai xem được, không có nút thêm, sửa; gọi thẳng `POST /api/products` trả 403 | FR-022 |
| 18 | QL1 tạo nhà cung cấp số điện thoại `0912 abc` | Báo lỗi dưới ô số điện thoại | FR-024 |
| 19 | QL1 tạo nhà cung cấp `0912.345.678`, tìm `0912345` | Tìm ra nhà cung cấp đó | FR-026 |
| 20 | Admin mở chi tiết tài khoản NV1 | Thấy các kho của NV1; nhật ký lọc theo NV1 có sự kiện phân và gỡ | FR-012, SC-006 |

**Hiệu năng (SC-004):** sinh 10.000 SKU bằng script SQL trong database phát triển, rồi tìm một từ có trong khoảng
100 SKU. Kết quả phải hiện dưới 1 giây.

Chi tiết endpoint và mã lỗi: xem [contracts/warehouse-catalog-api.md](contracts/warehouse-catalog-api.md).
Chi tiết bảng và quyền: xem [data-model.md](data-model.md).
