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

| # | Làm gì | Mong đợi | Spec | Kết quả (2026-12-22) |
|---|---|---|---|---|
| 1 | Admin tạo kho `HN01` "Kho Hà Nội" và `dn01` "Kho Đà Nẵng" | Tạo được; mã thứ hai lưu thành `DN01` | US1, FR-001 | Đạt: 201 / 201, mã thứ hai lưu `DN01` |
| 2 | Admin tạo thêm kho mã `hn01` | Báo mã đã dùng ngay dưới ô mã | FR-001 | Đạt: 409 `WAREHOUSE_CODE_TAKEN`; giao diện báo "Mã kho này đã có kho khác dùng" dưới ô mã |
| 3 | Admin sửa tên kho `HN01`; trên form sửa không có ô mã | Lưu được; mã không đổi | FR-002 | Đạt: 200, mã giữ `HN01`; form sửa chỉ có tên và địa chỉ |
| 4 | Mở cùng một kho ở 2 tab, sửa và lưu ở tab 1, rồi lưu ở tab 2 | Tab 2 báo dữ liệu đã thay đổi, có nút tải lại | FR-028 | Đạt: 409 `STALE_DATA`; tab 2 báo người khác vừa thay đổi, bấm "Tải lại" thấy bản mới |
| 5 | Admin phân NV1 vào `HN01`; phân lại NV1 vào `HN01` lần nữa | Lần hai không báo lỗi; nhật ký có đúng 1 `WAREHOUSE_ASSIGNED` với mã `HN01` | FR-006, FR-008, FR-013 | Đạt: 204 / 204; nhật ký có đúng 1 `WAREHOUSE_ASSIGNED` với `HN01` |
| 6 | NV2 (chưa được phân) đăng nhập, mở "Kho của tôi" | Thấy "Bạn chưa được phân vào kho nào, hãy liên hệ Admin" | US2 | Đạt: hiện đúng câu thông báo |
| 7 | NV1 mở "Kho của tôi" | Chỉ thấy `HN01` kèm danh sách người cùng kho (họ tên, vai trò, không có email) | FR-009, FR-014 | Đạt: API chỉ trả `HN01`; người cùng kho chỉ có `userId`, `fullName`, `role` |
| 8 | NV1 gọi thẳng `GET /api/warehouses/{id của DN01}` và `GET /api/warehouses/999999` | Cả hai trả 403 `FORBIDDEN` với cùng thông báo | FR-010 | Đạt: 403 / 403 `FORBIDDEN`, cùng thông báo |
| 9 | Admin gỡ NV1 khỏi `HN01` trong lúc NV1 đang mở trang kho | Lần tải tiếp theo của NV1 bị từ chối ngay, không chờ 15 phút | FR-011, SC-002 | Đạt: trước khi gỡ 200, ngay sau khi gỡ 403 với cùng access token |
| 10 | Admin thử phân chính mình vào `HN01` | 409 `ADMIN_PROTECTED` | FR-007 | Đạt: 409 `ADMIN_PROTECTED` |
| 11 | Admin cho `DN01` ngừng hoạt động rồi hoạt động lại | Trạng thái đổi đúng; người được phân vẫn thấy kho kèm nhãn "Ngừng hoạt động" | FR-003, US5 | Đạt: `INACTIVE` rồi `ACTIVE`; NV1 vẫn nhận kho với trạng thái ngừng. Nhãn trên giao diện đã kiểm ở Phase 7 bằng dữ liệu giả lập |
| 12 | QL1 (chưa được phân kho nào) tạo sản phẩm "Giày chạy RunFast" và SKU `runfast-den-42`, "Đen, size 42", "đôi" | Tạo được; mã lưu `RUNFAST-DEN-42` | US3, FR-017, clarify Q1 | Đạt: 201 / 201, mã lưu `RUNFAST-DEN-42` |
| 13 | QL2 tạo SKU khác cùng mã `RUNFAST-DEN-42` | 409 `SKU_CODE_TAKEN`, báo dưới ô mã | FR-017 | Đạt: 409 `SKU_CODE_TAKEN`; giao diện báo dưới ô mã |
| 14 | Tìm `giay 42` trong danh mục | Ra SKU `RUNFAST-DEN-42` | FR-023 | Đạt: ra đúng `RUNFAST-DEN-42` |
| 15 | QL1 xóa SKU vừa tạo, rồi tạo lại SKU cùng mã | Xóa được (chưa có chứng từ); tạo lại được | FR-020, clarify Q3 | Đạt: xóa 204, tạo lại 201 |
| 16 | QL1 ngừng sử dụng sản phẩm | Mọi SKU của nó hiện "không dùng được cho chứng từ mới" | FR-021 | Đạt: sản phẩm `INACTIVE`, SKU trả `usable=false` |
| 17 | NV1 mở danh mục, Admin mở danh mục | Cả hai xem được, không có nút thêm, sửa; gọi thẳng `POST /api/products` trả 403 | FR-022 | Đạt: xem 200, `POST` 403 cho cả hai; giao diện không có nút thêm |
| 18 | QL1 tạo nhà cung cấp số điện thoại `0912 abc` | Báo lỗi dưới ô số điện thoại | FR-024 | Đạt: 400 ở ô `phone`; giao diện báo dưới ô số điện thoại |
| 19 | QL1 tạo nhà cung cấp `0912.345.678`, tìm `0912345` | Tìm ra nhà cung cấp đó | FR-026 | Đạt: 201; tìm `0912345` ra đúng nhà cung cấp |
| 20 | Admin mở chi tiết tài khoản NV1 | Thấy các kho của NV1; nhật ký lọc theo NV1 có sự kiện phân và gỡ | FR-012, SC-006 | Đạt: chi tiết hiện `DN01`, `HN01`; nhật ký lọc theo NV1 có đủ lần phân và gỡ, kèm người làm và thời điểm |

**Hiệu năng (SC-004):** sinh 10.000 SKU bằng script SQL trong database phát triển, rồi tìm một từ có trong khoảng
100 SKU. Kết quả phải hiện dưới 1 giây.

Cách chạy lần kiểm 2026-12-22 (T059): môi trường riêng (PostgreSQL mới ở cổng 5434, backend cổng 8081), không đụng
database phát triển. Cả 20 kịch bản chạy bằng script gọi API thật; 2, 3, 4, 6, 7, 13, 17, 18, 20 kiểm thêm trên trình
duyệt với backend thật. Toàn bộ `mvnw test`: 241 test, 0 lỗi; `npm run build` thành công.

| Tiêu chí | Cách đo | Kết quả |
|---|---|---|
| SC-003, dưới 2 phút | Script điền form thật trên trình duyệt với nhịp giả định của người dùng: 0,2 giây mỗi ký tự, nghỉ 1,5 giây trước mỗi ô và mỗi nút | Đạt: 38 giây cho 1 sản phẩm và 3 SKU. Chưa bấm giờ với người thật |
| SC-004, dưới 1 giây | 10.005 SKU, từ khóa khớp 100 SKU, 30 lần gọi API sau lần đầu | Đạt: trung vị 37 ms, p95 49 ms, chậm nhất 54 ms; trên trang Sản phẩm, từ lúc gõ tới lúc hiện kết quả 381 ms |
| SC-005, không trùng mã | 10 yêu cầu song song tạo cùng mã SKU, 10 yêu cầu song song tạo cùng mã kho | Đạt: mỗi loại 1 tạo được, 9 trả 409 |
| SC-006, dưới 1 phút | Từ danh sách tài khoản: mở chi tiết NV1, bấm "Xem nhật ký bảo mật" | Đạt: 2 lần bấm, các trang tải xong trong 0,24 giây tổng cộng. Chưa bấm giờ với người thật |

Chi tiết endpoint và mã lỗi: xem [contracts/warehouse-catalog-api.md](contracts/warehouse-catalog-api.md).
Chi tiết bảng và quyền: xem [data-model.md](data-model.md).
