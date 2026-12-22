# Quickstart: kiểm chứng tính năng 003-receipts-issues-ledger

Hướng dẫn kiểm tra tính năng hoạt động đúng. Không chứa code triển khai.

## Cần có

Như [quickstart tính năng 2](../002-warehouse-catalog/quickstart.md). Không có biến môi trường mới. Migration
`V3__receipts_issues_ledger.sql` tự chạy khi backend khởi động.

Chuẩn bị bằng màn hình đã có:

- kho `HN01`, `DN01`;
- QL1 và NV1, NV2 được phân vào `HN01`; NV3 được phân vào `DN01`;
- một nhà cung cấp;
- 5 SKU, trong đó có `RUNFAST-DEN-42` và `RUNFAST-DEN-43`.

## Chạy test

- Trong `backend/`: `mvnw test`. Trong `frontend/`: `npm run build`.
- Mong đợi:
  - toàn bộ test xanh, gồm mọi test của tính năng 1 và 2;
  - ma trận phân quyền có dòng cho 10 endpoint của [contract](contracts/stock-documents-api.md);
  - các test chạy song song và test 1.000 thao tác ngẫu nhiên đạt ([research R13](research.md)).

## Kịch bản kiểm tra thủ công

| # | Làm gì | Mong đợi | Spec | Kết quả (2026-12-22) |
|---|---|---|---|---|
| 1 | NV1 tạo phiếu nhập `HN01`, chọn nhà cung cấp, `RUNFAST-DEN-42` × 20 | Có số `PN-...`, trạng thái "Nháp"; tồn kho chưa có SKU này | US1, FR-004, FR-006 | Đạt: `PN-000001`, "Nháp"; tồn kho chưa có SKU này |
| 2 | NV2 sửa số lượng rồi xác nhận phiếu đó | Hỏi lại trước khi xác nhận; phiếu hiện đúng người tạo NV1, người xác nhận NV2; tồn tăng | US1, FR-001, FR-012, FR-015, FR-024 | Đạt: trang hỏi lại trước khi xác nhận; người tạo NV1, người xác nhận NV2; tồn 20 |
| 3 | Gọi thẳng `PATCH`, `DELETE`, `cancel` vào phiếu đã xác nhận | 409 `DOCUMENT_NOT_DRAFT`; giao diện không có nút sửa | FR-007 | Đạt: cả ba trả 409 `DOCUMENT_NOT_DRAFT`; trang phiếu chỉ còn nút "Tạo phiếu bù" |
| 4 | NV1 xác nhận phiếu nhập chưa có dòng nào | Bị từ chối, phiếu vẫn là nháp | FR-020 | Đạt: 409 `DOCUMENT_EMPTY`, phiếu vẫn là nháp |
| 5 | NV1 lập phiếu "Tồn ban đầu" 30 cái cho `RUNFAST-DEN-43`, xác nhận; lập phiếu thứ hai cùng loại, cùng SKU | Phiếu đầu được, không hỏi nhà cung cấp; phiếu sau bị từ chối, nêu mã SKU | FR-014, FR-014a | Đạt: phiếu đầu 200 không cần nhà cung cấp; phiếu sau 409 `OPENING_NOT_FIRST`, nêu `RUNFAST-DEN-43` |
| 6 | QL1 và Admin mở phiếu của `HN01`, rồi gọi thẳng `POST /api/stock-documents` | Xem được, không có nút thao tác; gọi thẳng trả 403 | FR-002 | Đạt: cả hai xem được 200, trang không có nút thao tác; `POST` 403 |
| 7 | NV1 xuất 4 cái, xác nhận | Form hiện tồn hiện tại; tồn giảm 4; thẻ kho có dòng -4 | US2, FR-018, FR-019 | Đạt: tồn 20 còn 16; dòng cuối thẻ kho là -4 |
| 8 | NV1 xuất quá tồn của 2 trong 3 SKU | Lưu nháp được; xác nhận bị từ chối, nêu cả 2 SKU với số cần và số còn; không SKU nào bị trừ | FR-018, FR-020 | Đạt: 409 `INSUFFICIENT_STOCK`, nêu đúng 2 SKU ("cần 17, còn 16", "cần 4, còn 3") ở từng dòng; tồn cả 3 SKU giữ nguyên |
| 9 | Chọn "Lý do khác", để trống ghi chú, lưu | Báo lỗi dưới ô ghi chú | FR-017 | Đạt: 400 ở ô `note` |
| 10 | Nhập số lượng 0, -1, 1,5 và 1.000.001 ở 4 dòng; thêm một SKU hai lần | Lỗi hiện ở đúng từng dòng | FR-008, FR-039 | Đạt: 400 ở đúng từng dòng hàng, cả SKU trùng |
| 11 | Mở cùng phiếu nháp ở 2 tab; tab 1 đổi số lượng và lưu; tab 2 xác nhận | Tab 2 báo dữ liệu đã thay đổi, có nút tải lại; tồn kho không đổi | FR-023 | Đạt: 409 `STALE_DATA`; tab 2 báo người khác vừa thay đổi, bấm "Tải lại" thấy số mới; tồn không đổi |
| 12 | Bấm xác nhận 2 lần liên tiếp | Tồn chỉ đổi một lần | FR-021 | Đạt: 2 yêu cầu song song: một 200, một 409; bấm đúp trên trang chỉ đổi tồn một lần |
| 13 | QL1 mở trang tồn kho; Admin mở trang tồn kho | QL1 chỉ thấy `HN01`; Admin thấy mọi kho; không có ô sửa số | US3, FR-034 | Đạt: QL1 chỉ thấy `HN01`, Admin thấy cả `HN01` và `DN01`; không có ô sửa số |
| 14 | Tìm `runfast 42` trên trang tồn kho | Chỉ còn `RUNFAST-DEN-42` | FR-035 | Đạt: chỉ còn `RUNFAST-DEN-42` |
| 15 | QL1 mở thẻ kho của `RUNFAST-DEN-42`, chọn khoảng ngày, bấm vào một số phiếu | Các dòng nối tiếp nhau, tồn đầu và cuối kỳ đúng; mở đúng phiếu | US4, FR-036 | Đạt: các dòng nối tiếp nhau, tồn cuối kỳ bằng tồn hiện tại; mở đúng `PN-000001` |
| 16 | NV3 gọi thẳng một phiếu của `HN01`, một id phiếu không có, và thẻ kho ở `HN01` | Đều 403; hai câu trả lời về phiếu giống hệt nhau | FR-003, SC-004 | Đạt: cả ba 403; hai câu trả lời về phiếu giống nhau |
| 17 | Từ phiếu nhập 20, tạo phiếu bù 2, xác nhận; tạo tiếp phiếu bù 19 | Tồn giảm 2, hai phiếu liên kết nhau; lần sau bị từ chối vì vượt | US5, FR-026, FR-028 | Đạt: tồn 25 còn 23, hai phiếu liên kết nhau; lần sau 409 `COMPENSATION_EXCEEDED` |
| 18 | Mở phiếu bù đã xác nhận | Không có nút tạo phiếu bù; gọi thẳng trả 409 `COMPENSATION_NOT_ALLOWED` | FR-028 | Đạt: trang không có nút tạo phiếu bù; gọi thẳng 409 `COMPENSATION_NOT_ALLOWED` |
| 19 | QL1 ngừng sử dụng một SKU đang có trên phiếu nháp; NV1 xác nhận | Bị từ chối, nêu SKU; cho dùng lại thì xác nhận được | FR-011 | Đạt: 409 `CATALOG_INACTIVE`, nêu `AOTHUN-XL`; cho dùng lại thì xác nhận được |
| 20 | NV1 hủy một phiếu nháp, xóa một phiếu nháp khác, tạo phiếu mới | Phiếu hủy vẫn xem được; phiếu xóa biến mất; số phiếu đã xóa không dùng lại | US6, FR-004 | Đạt: phiếu hủy còn xem được, phiếu xóa trả 403 như phiếu không có; số mới lớn hơn số đã xóa |
| 21 | Lọc phiếu theo kho, trạng thái, khoảng ngày; tìm theo số phiếu | Ra đúng kết quả | FR-013 | Đạt: lọc theo kho, trạng thái, ngày và tìm số phiếu đều ra đúng |
| 22 | Admin cho `HN01` ngừng hoạt động | Bị từ chối, nêu số SKU còn tồn và số phiếu nháp | FR-037 | Đạt: 409 `WAREHOUSE_NOT_EMPTY`: "còn tồn kho ở 4 SKU; còn 5 phiếu nháp" |
| 23 | QL1 sửa mã và xóa SKU đã có trên phiếu | Bị từ chối | FR-038 | Đạt: cả hai 409 `SKU_IN_USE` |

## Tiêu chí đo được

Cách chạy lần kiểm 2026-12-22 (T064): môi trường riêng (PostgreSQL mới ở cổng 5434, backend cổng 8081), không đụng
database phát triển. Cả 23 kịch bản chạy bằng script gọi API thật; 2, 3, 6, 8, 11, 12, 13, 14, 15, 17, 18 kiểm thêm trên
trình duyệt với backend thật. Toàn bộ `mvnw test`: 518 test, 0 lỗi; `npm run build` thành công.

Dữ liệu lớn sinh bằng SQL: một kho có 10.000 SKU còn tồn và 100.000 dòng thẻ kho (mỗi SKU 10 dòng). Thời gian đo trên máy
phát triển, không phải máy chủ thật.

| Tiêu chí | Cách đo | Kết quả |
|---|---|---|
| SC-001, dưới 2 phút | Script điền form thật trên trình duyệt với nhịp giả định: 0,2 giây mỗi ký tự, nghỉ 1,5 giây trước mỗi ô, 3 giây xem lại trước khi xác nhận | Đạt: 38 giây cho phiếu 5 SKU. Chưa bấm giờ với người thật |
| SC-002, đúng 10 trên 50 | Test tự động: 50 xác nhận song song, lặp 20 lần | Đạt |
| SC-003, sổ khớp | `RandomOperationsTest`: 1.000 thao tác từ 5 luồng ở 2 kho, 6 SKU; so thẻ kho, tồn kho và tổng các phiếu đã xác nhận | Đạt với seed mặc định và 3 seed khác |
| SC-004, từ chối 100% | Ma trận phân quyền và test phạm vi kho | Đạt |
| SC-005, dưới 1 phút | Trên trình duyệt, cùng nhịp giả định: tìm SKU ở trang tồn kho, mở thẻ kho, mở phiếu | Đạt: 7 giây, 2 lần bấm; thẻ kho đã ghi sẵn ai và lúc nào. Chưa bấm giờ với người thật |
| SC-006, dưới 1 giây | 20 lần gọi mỗi API; mở mới mỗi trang 5 lần, tính cả tải ứng dụng | Đạt: API tồn kho chậm nhất 66 ms, thẻ kho 35 ms; trang tồn kho chậm nhất 174 ms, thẻ kho 209 ms; tìm kiếm 385 ms, gồm 300 ms chờ gõ xong |
| SC-007, dưới 2 giây | Xác nhận 5 phiếu nhập và 5 phiếu xuất 200 dòng qua API, 1 phiếu trên trình duyệt | Đạt: chậm nhất 252 ms qua API, 204 ms trên trang |

Lần kiểm này tìm ra và sửa hai lỗi:

- Xác nhận phiếu 200 dòng mất 2,04 giây ở lần đầu vì ghi từng dòng, 417 câu SQL. Giờ mỗi bảng ghi bằng một câu, còn 19 câu
  cho phiếu dài bất kỳ ([research R3](research.md)).
- Khi database từ chối một dòng, log có nguyên dòng đó, gồm cả ghi chú người dùng nhập. Đã tắt phần chi tiết này
  (`logServerErrorDetail` trong `application.yml`), có `DocumentLogsTest` giữ.
