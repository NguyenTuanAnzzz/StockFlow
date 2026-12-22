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

| # | Làm gì | Mong đợi | Spec | Kết quả (2026-12-22) |
|---|---|---|---|---|
| 1 | NV1 lập phiếu chuyển `HN01` → `DN01`, `RUNFAST-DEN-42` × 4 | Ô kho đến có cả kho NV1 không được phân; có số `CK-...`, "Nháp"; thấy tồn 30 ở kho đi; tồn hai kho chưa đổi | US1, FR-011, FR-016 | Đạt: thấy tồn 30 ở kho đi; ô kho đến có cả `SG01`; tồn hai kho chưa đổi |
| 2 | NV1 chọn kho đến là `HN01` | Lỗi ngay dưới ô kho đến | US1, FR-001 | Đạt: 400 ở ô `toWarehouseId`: "Kho đến phải khác kho đi" |
| 3 | NV3 mở danh sách và mở thẳng địa chỉ phiếu nháp ở #1 | Danh sách không có; mở thẳng bị từ chối như phiếu không tồn tại | US4, FR-009, FR-010 | Đạt: danh sách không có; mở thẳng trả 403, mã và câu báo giống hệt phiếu không tồn tại |
| 4 | NV1 sửa kho đến thành `SG01`, lưu, rồi đổi lại `DN01` | Lưu được; tồn không đổi | US5, FR-004 | Đạt: cả hai lần lưu 200; tồn vẫn 30 |
| 4a | Mở phiếu nháp ở hai tab, lưu ở tab này rồi xác nhận xuất ở tab kia | 409 `STALE_DATA`, có nút "Tải lại" | FR-026 | Đạt: 409 `STALE_DATA`; trang có nút "Tải lại", bấm vào thấy số mới |
| 5 | NV1 thêm `RUNFAST-DEN-43` × 3 rồi xác nhận xuất | Bị từ chối, nêu "cần 3, còn 1"; phiếu vẫn nháp; tồn không đổi | US1, FR-014 | Đạt: 409 `INSUFFICIENT_STOCK`, "cần 3, còn 1" ở đúng dòng; phiếu vẫn nháp, tồn vẫn 30 |
| 6 | NV1 bỏ dòng đó, xác nhận xuất | Có hỏi lại; phiếu "Đang chuyển"; `HN01` còn 26; `DN01` chưa đổi; thẻ kho `HN01` có dòng -4 "Chuyển đi" tới `DN01` | US1, FR-013, FR-024, FR-025 | Đạt: `HN01` còn 26, `DN01` vẫn 0; thẻ kho có dòng -4 tới `DN01`; trang hỏi lại trước khi xuất |
| 7 | Gọi thẳng `ship` lần nữa, rồi `PATCH`, `DELETE`, `cancel` | 409 `DOCUMENT_NOT_DRAFT`; `HN01` vẫn 26 | US1, US5, FR-005, FR-022 | Đạt: cả bốn trả 409 `DOCUMENT_NOT_DRAFT`; `HN01` vẫn 26 |
| 8 | NV1 gọi thẳng `receive`; NV3 gọi thẳng `return` | Cả hai 403 | US2, US6, FR-007 | Đạt: cả hai 403 |
| 9 | NV3 mở phiếu, xác nhận nhận đủ | Số thực nhận điền sẵn 4; phiếu "Đã nhận"; `DN01` có 4; thẻ kho `DN01` có dòng +4 "Chuyển đến" từ `HN01` | US2, FR-017, FR-019 | Đạt: `DN01` có 4; thẻ kho có dòng +4 từ `HN01` |
| 10 | Mở phiếu ở hai trình duyệt của NV3 và NV5, cùng bấm nhận | Một người thành công; người kia thấy ai đã nhận, lúc nào; tồn chỉ cộng một lần | US2, FR-022 | Đạt: một 200, một 409; câu báo nêu Nhân viên Năm và giờ nhận; tồn cộng một lần |
| 11 | Chuyển 20, NV3 ghi thực nhận 18 mà không chọn lý do | Lỗi ở đúng dòng; phiếu vẫn "Đang chuyển" | US3, FR-018 | Đạt: 400 ở đúng dòng; phiếu vẫn "Đang chuyển" |
| 12 | Chọn "Lý do khác", để trống ghi chú; rồi ghi thực nhận 21 | Mỗi lần đều có lỗi ở đúng dòng | US3, FR-017, FR-018 | Đạt: cả hai lần 400 ở đúng dòng, một lần ở ghi chú, một lần ở số thực nhận |
| 13 | Chọn "Hư hỏng", ghi chú "Rách thùng", xác nhận | Hỏi lại nêu hao hụt 2; `DN01` tăng 18; phiếu hiện số chuyển 20, nhận 18, hao hụt 2, lý do, ghi chú | US3, FR-021, FR-029 | Đạt: `DN01` tăng 18; phiếu có 20, 18, 2, "Hư hỏng", "Rách thùng"; trang hỏi lại có nêu tổng hao hụt |
| 14 | Chuyển 2, NV3 ghi thực nhận 0, "Thất lạc" | Phiếu "Đã nhận"; tồn và thẻ kho `DN01` không đổi | US3, FR-024 | Đạt: phiếu "Đã nhận"; tồn và số dòng thẻ kho `DN01` không đổi |
| 15 | Chuyển 3, NV1 nhận lại hàng không ghi lý do, rồi ghi lý do | Lần đầu báo lỗi dưới ô lý do; lần sau phiếu "Đã trả về", `HN01` cộng lại 3, thẻ kho có dòng +3 "Hàng trả về" | US6, FR-021a, FR-021b | Đạt: lần đầu 400 ở ô lý do; lần sau "Đã trả về", `HN01` cộng lại 3, thẻ kho có dòng +3 |
| 16 | NV1 mở phiếu "Đã nhận" | Không có nút nhận lại; gọi thẳng `return` trả 409 `TRANSFER_NOT_IN_TRANSIT` | US6, FR-003 | Đạt: phiếu không cho nhận lại; gọi thẳng 409 `TRANSFER_NOT_IN_TRANSIT` |
| 17 | NV1 hủy một phiếu nháp, xóa một phiếu nháp khác | "Đã hủy" vẫn mở xem được; phiếu xóa biến mất, số không dùng lại | US5, FR-002 | Đạt: phiếu hủy còn xem được, phiếu xóa trả 403; số mới lớn hơn số đã xóa |
| 18 | QL2 lọc "Đang chuyển", kho đến `DN01`; rồi lọc "có hao hụt" | Đúng phiếu, có giờ xuất; bộ lọc kho có `HN01` nhưng không có kho không liên quan | US4, FR-027, FR-028 | Đạt: lọc ra đúng phiếu, có giờ xuất và số hao hụt; bộ lọc kho chỉ có `DN01`, `HN01` |
| 19 | QL1, QL2, Admin mở phiếu Đang chuyển | Xem đủ nội dung, không có nút thao tác nào | US4, FR-008 | Đạt: cả ba xem được 200, không được phép thao tác nào |
| 20 | NV4 mở thẳng địa chỉ phiếu `HN01` → `DN01` | Bị từ chối như phiếu không tồn tại | US4, FR-010 | Đạt: 403, mã và câu báo giống hệt phiếu không tồn tại |
| 21 | NV3 mở trang tồn kho và thẻ kho của `HN01` | Vẫn bị từ chối dù xem được phiếu từ `HN01` | FR-012 | Đạt: cả hai 403 |
| 22 | Quản lý kho ngừng `RUNFAST-DEN-42` khi phiếu đang chuyển; NV3 nhận | Nhận được | Edge, FR-020 | Đạt: nhận được, 200 |
| 23 | Admin cho `DN01` ngừng hoạt động khi còn phiếu đang chuyển tới | Từ chối, nêu "phiếu đang chuyển" | FR-030 | Đạt: 409 `WAREHOUSE_NOT_EMPTY`: "còn tồn kho ở 3 SKU; còn 1 phiếu đang chuyển" |
| 24 | Admin cho `SG01` (hết hàng) ngừng khi có phiếu nháp tới đó; NV1 xác nhận xuất phiếu | Kho ngừng được; xác nhận xuất bị từ chối, lỗi ở ô kho đến | Edge, FR-015 | Đạt: kho ngừng được; xuất trả 409 `WAREHOUSE_INACTIVE`, lỗi ở ô `toWarehouseId` |
| 25 | Ở `DN01`, lập phiếu "Tồn ban đầu" cho SKU đã nhận qua chuyển kho | Bị từ chối | Edge, tính năng 3 FR-014a | Đạt: 409 `OPENING_NOT_FIRST` |
| 26 | Xem #1, #9, #13, #18 ở bề ngang 375px và chỉ bằng bàn phím | Không tràn ngang trang; thấy rõ ô đang chọn; nút đủ lớn | DESIGN.md | Đạt: năm trang không tràn ngang ở 375px, nút và ô nhập cao từ 44px; lập, xuất, nhận thiếu làm được bằng phím, ô đang chọn luôn có viền 2px |

## Tiêu chí đo được

Cách chạy lần kiểm 2026-12-22 (T056): môi trường riêng (PostgreSQL mới ở cổng 5434, backend cổng 8081), không đụng
database phát triển. Các kịch bản 1 đến 25 chạy bằng script gọi API thật; 4a, 5, 6, 9, 18 kiểm thêm trên trình duyệt với
backend thật, 26 chỉ kiểm trên trình duyệt. Toàn bộ `mvnw test`: 69 lớp, 800 test, 0 lỗi; `npm run build` thành công.
Thời gian đo trên máy phát triển, không phải máy chủ thật.

Nhịp giả định khi đo trên trình duyệt: 0,2 giây mỗi ký tự, nghỉ 1,5 giây trước mỗi ô, 3 giây xem lại trước khi xác nhận
hoặc khi đọc một phiếu. Chưa bấm giờ với người thật.

| Tiêu chí | Cách đo | Kết quả |
|---|---|---|
| SC-001, dưới 2 phút | Script điền form thật theo nhịp giả định: lập, lưu và xác nhận xuất phiếu 5 SKU | Đạt: 38,5 giây |
| SC-002, dưới 1 phút | Cùng nhịp: từ trang chính tìm ra phiếu, đối chiếu 5 dòng, xác nhận nhận đủ | Đạt: 16,7 giây |
| SC-003, không mất hàng | `RandomTransfersTest`: 1.000 thao tác từ 5 luồng giữa 3 kho, 5 SKU | Đạt với seed mặc định và 3 seed khác |
| SC-004, đúng 10 trên 50 | Test tự động: 50 phiếu xuất và phiếu chuyển tranh 10 món, lặp 20 lần | Đạt |
| SC-005, từ chối 100% | Ma trận phân quyền và test phạm vi hai đầu kho | Đạt |
| SC-006, dưới 1 phút | Cùng nhịp: lọc "Có hao hụt" trong tháng rồi mở từng phiếu xem ai nhận và lý do | Đạt: 38,6 giây cho 7 phiếu. Danh sách không ghi lý do nên phải mở từng phiếu, thời gian tăng theo số phiếu |
| SC-007, dưới 2 giây | `LargeTransferTest`, và phiếu 200 dòng qua API: 10 lần xuất, 5 lần nhận, 5 lần nhận lại | Đạt: chậm nhất 139 ms khi xuất, 145 ms khi nhận, 390 ms khi nhận lại |
