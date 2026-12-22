# Quickstart: kiểm chứng tính năng 004-warehouse-transfers

Hướng dẫn kiểm tra tính năng hoạt động đúng. Không chứa code triển khai.

## Cần có

Như [quickstart tính năng 3](../003-receipts-issues-ledger/quickstart.md). Không có biến môi trường mới. Migration
`V4__warehouse_transfers.sql` tự chạy khi backend khởi động.

Chuẩn bị bằng màn hình đã có:

- ba kho `HN01`, `DN01`, `SG01`;
- NV1 được phân vào `HN01`; NV3 vào `DN01`; NV4 vào `SG01`; NV5 vào cả `HN01` và `DN01`;
- QL1 phụ trách `HN01`, QL2 phụ trách `DN01`;
- ở `HN01`, bằng phiếu nhập: `RUNFAST-DEN-42` có 30, `RUNFAST-DEN-43` có 1.

## Chạy test

- Trong `backend/`: `mvnw test`. Trong `frontend/`: `npm run build`.
- Mong đợi:
  - toàn bộ test xanh, gồm mọi test của tính năng 1, 2, 3 không bị sửa nội dung kiểm;
  - ma trận phân quyền có dòng cho 11 endpoint của [contract](contracts/stock-transfers-api.md);
  - các test chạy song song và test 1.000 thao tác ngẫu nhiên đạt ([research R11](research.md)).

## Kịch bản kiểm tra thủ công

| # | Làm gì | Mong đợi | Spec |
|---|---|---|---|
| 1 | NV1 lập phiếu chuyển `HN01` → `DN01`, `RUNFAST-DEN-42` × 4 | Ô kho đến có cả kho NV1 không được phân; có số `CK-...`, "Nháp"; thấy tồn 30 ở kho đi; tồn hai kho chưa đổi | US1, FR-011, FR-016 |
| 2 | NV1 chọn kho đến là `HN01` | Lỗi ngay dưới ô kho đến | US1, FR-001 |
| 3 | NV3 mở danh sách và mở thẳng địa chỉ phiếu nháp ở #1 | Danh sách không có; mở thẳng bị từ chối như phiếu không tồn tại | US4, FR-009, FR-010 |
| 4 | NV1 sửa kho đến thành `SG01`, lưu, rồi đổi lại `DN01` | Lưu được; tồn không đổi | US5, FR-004 |
| 4a | Mở phiếu nháp ở hai tab, lưu ở tab này rồi xác nhận xuất ở tab kia | 409 `STALE_DATA`, có nút "Tải lại" | FR-026 |
| 5 | NV1 thêm `RUNFAST-DEN-43` × 3 rồi xác nhận xuất | Bị từ chối, nêu "cần 3, còn 1"; phiếu vẫn nháp; tồn không đổi | US1, FR-014 |
| 6 | NV1 bỏ dòng đó, xác nhận xuất | Có hỏi lại; phiếu "Đang chuyển"; `HN01` còn 26; `DN01` chưa đổi; thẻ kho `HN01` có dòng -4 "Chuyển đi" tới `DN01` | US1, FR-013, FR-024, FR-025 |
| 7 | Gọi thẳng `ship` lần nữa, rồi `PATCH`, `DELETE`, `cancel` | 409 `DOCUMENT_NOT_DRAFT`; `HN01` vẫn 26 | US1, US5, FR-005, FR-022 |
| 8 | NV1 gọi thẳng `receive`; NV3 gọi thẳng `return` | Cả hai 403 | US2, US6, FR-007 |
| 9 | NV3 mở phiếu, xác nhận nhận đủ | Số thực nhận điền sẵn 4; phiếu "Đã nhận"; `DN01` có 4; thẻ kho `DN01` có dòng +4 "Chuyển đến" từ `HN01` | US2, FR-017, FR-019 |
| 10 | Mở phiếu ở hai trình duyệt của NV3 và NV5, cùng bấm nhận | Một người thành công; người kia thấy ai đã nhận, lúc nào; tồn chỉ cộng một lần | US2, FR-022 |
| 11 | Chuyển 20, NV3 ghi thực nhận 18 mà không chọn lý do | Lỗi ở đúng dòng; phiếu vẫn "Đang chuyển" | US3, FR-018 |
| 12 | Chọn "Lý do khác", để trống ghi chú; rồi ghi thực nhận 21 | Mỗi lần đều có lỗi ở đúng dòng | US3, FR-017, FR-018 |
| 13 | Chọn "Hư hỏng", ghi chú "Rách thùng", xác nhận | Hỏi lại nêu hao hụt 2; `DN01` tăng 18; phiếu hiện số chuyển 20, nhận 18, hao hụt 2, lý do, ghi chú | US3, FR-021, FR-029 |
| 14 | Chuyển 2, NV3 ghi thực nhận 0, "Thất lạc" | Phiếu "Đã nhận"; tồn và thẻ kho `DN01` không đổi | US3, FR-024 |
| 15 | Chuyển 3, NV1 nhận lại hàng không ghi lý do, rồi ghi lý do | Lần đầu báo lỗi dưới ô lý do; lần sau phiếu "Đã trả về", `HN01` cộng lại 3, thẻ kho có dòng +3 "Hàng trả về" | US6, FR-021a, FR-021b |
| 16 | NV1 mở phiếu "Đã nhận" | Không có nút nhận lại; gọi thẳng `return` trả 409 `TRANSFER_NOT_IN_TRANSIT` | US6, FR-003 |
| 17 | NV1 hủy một phiếu nháp, xóa một phiếu nháp khác | "Đã hủy" vẫn mở xem được; phiếu xóa biến mất, số không dùng lại | US5, FR-002 |
| 18 | QL2 lọc "Đang chuyển", kho đến `DN01`; rồi lọc "có hao hụt" | Đúng phiếu, có giờ xuất; bộ lọc kho có `HN01` nhưng không có kho không liên quan | US4, FR-027, FR-028 |
| 19 | QL1, QL2, Admin mở phiếu Đang chuyển | Xem đủ nội dung, không có nút thao tác nào | US4, FR-008 |
| 20 | NV4 mở thẳng địa chỉ phiếu `HN01` → `DN01` | Bị từ chối như phiếu không tồn tại | US4, FR-010 |
| 21 | NV3 mở trang tồn kho và thẻ kho của `HN01` | Vẫn bị từ chối dù xem được phiếu từ `HN01` | FR-012 |
| 22 | Quản lý kho ngừng `RUNFAST-DEN-42` khi phiếu đang chuyển; NV3 nhận | Nhận được | Edge, FR-020 |
| 23 | Admin cho `DN01` ngừng hoạt động khi còn phiếu đang chuyển tới | Từ chối, nêu "phiếu đang chuyển" | FR-030 |
| 24 | Admin cho `SG01` (hết hàng) ngừng khi có phiếu nháp tới đó; NV1 xác nhận xuất phiếu | Kho ngừng được; xác nhận xuất bị từ chối, lỗi ở ô kho đến | Edge, FR-015 |
| 25 | Ở `DN01`, lập phiếu "Tồn ban đầu" cho SKU đã nhận qua chuyển kho | Bị từ chối | Edge, tính năng 3 FR-014a |
| 26 | Xem #1, #9, #13, #18 ở bề ngang 375px và chỉ bằng bàn phím | Không tràn ngang trang; thấy rõ ô đang chọn; nút đủ lớn | DESIGN.md |

## Tiêu chí đo được

| Tiêu chí | Cách kiểm |
|---|---|
| SC-001, SC-002 | Bấm giờ khi lập, xác nhận xuất rồi nhận một phiếu 5 SKU |
| SC-003 | Test 1.000 thao tác ngẫu nhiên giữa 3 kho |
| SC-004 | Test 50 phiếu xuất và phiếu chuyển tranh 10 món, lặp 20 lần |
| SC-005 | Ma trận phân quyền và test phạm vi hai đầu kho |
| SC-006 | Kịch bản #18, bấm giờ |
| SC-007 | Test phiếu 200 dòng cho xác nhận xuất và xác nhận nhận |
