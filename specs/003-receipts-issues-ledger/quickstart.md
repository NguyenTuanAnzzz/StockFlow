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

| # | Làm gì | Mong đợi | Spec |
|---|---|---|---|
| 1 | NV1 tạo phiếu nhập `HN01`, chọn nhà cung cấp, `RUNFAST-DEN-42` × 20 | Có số `PN-...`, trạng thái "Nháp"; tồn kho chưa có SKU này | US1, FR-004, FR-006 |
| 2 | NV2 sửa số lượng rồi xác nhận phiếu đó | Hỏi lại trước khi xác nhận; phiếu hiện đúng người tạo NV1, người xác nhận NV2; tồn tăng | US1, FR-001, FR-012, FR-015, FR-024 |
| 3 | Gọi thẳng `PATCH`, `DELETE`, `cancel` vào phiếu đã xác nhận | 409 `DOCUMENT_NOT_DRAFT`; giao diện không có nút sửa | FR-007 |
| 4 | NV1 xác nhận phiếu nhập chưa có dòng nào | Bị từ chối, phiếu vẫn là nháp | FR-020 |
| 5 | NV1 lập phiếu "Tồn ban đầu" 30 cái cho `RUNFAST-DEN-43`, xác nhận; lập phiếu thứ hai cùng loại, cùng SKU | Phiếu đầu được, không hỏi nhà cung cấp; phiếu sau bị từ chối, nêu mã SKU | FR-014, FR-014a |
| 6 | QL1 và Admin mở phiếu của `HN01`, rồi gọi thẳng `POST /api/stock-documents` | Xem được, không có nút thao tác; gọi thẳng trả 403 | FR-002 |
| 7 | NV1 xuất 4 cái, xác nhận | Form hiện tồn hiện tại; tồn giảm 4; thẻ kho có dòng -4 | US2, FR-018, FR-019 |
| 8 | NV1 xuất quá tồn của 2 trong 3 SKU | Lưu nháp được; xác nhận bị từ chối, nêu cả 2 SKU với số cần và số còn; không SKU nào bị trừ | FR-018, FR-020 |
| 9 | Chọn "Lý do khác", để trống ghi chú, lưu | Báo lỗi dưới ô ghi chú | FR-017 |
| 10 | Nhập số lượng 0, -1, 1,5 và 1.000.001 ở 4 dòng; thêm một SKU hai lần | Lỗi hiện ở đúng từng dòng | FR-008, FR-039 |
| 11 | Mở cùng phiếu nháp ở 2 tab; tab 1 đổi số lượng và lưu; tab 2 xác nhận | Tab 2 báo dữ liệu đã thay đổi, có nút tải lại; tồn kho không đổi | FR-023 |
| 12 | Bấm xác nhận 2 lần liên tiếp | Tồn chỉ đổi một lần | FR-021 |
| 13 | QL1 mở trang tồn kho; Admin mở trang tồn kho | QL1 chỉ thấy `HN01`; Admin thấy mọi kho; không có ô sửa số | US3, FR-034 |
| 14 | Tìm `runfast 42` trên trang tồn kho | Chỉ còn `RUNFAST-DEN-42` | FR-035 |
| 15 | QL1 mở thẻ kho của `RUNFAST-DEN-42`, chọn khoảng ngày, bấm vào một số phiếu | Các dòng nối tiếp nhau, tồn đầu và cuối kỳ đúng; mở đúng phiếu | US4, FR-036 |
| 16 | NV3 gọi thẳng một phiếu của `HN01`, một id phiếu không có, và thẻ kho ở `HN01` | Đều 403; hai câu trả lời về phiếu giống hệt nhau | FR-003, SC-004 |
| 17 | Từ phiếu nhập 20, tạo phiếu bù 2, xác nhận; tạo tiếp phiếu bù 19 | Tồn giảm 2, hai phiếu liên kết nhau; lần sau bị từ chối vì vượt | US5, FR-026, FR-028 |
| 18 | Mở phiếu bù đã xác nhận | Không có nút tạo phiếu bù; gọi thẳng trả 409 `COMPENSATION_NOT_ALLOWED` | FR-028 |
| 19 | QL1 ngừng sử dụng một SKU đang có trên phiếu nháp; NV1 xác nhận | Bị từ chối, nêu SKU; cho dùng lại thì xác nhận được | FR-011 |
| 20 | NV1 hủy một phiếu nháp, xóa một phiếu nháp khác, tạo phiếu mới | Phiếu hủy vẫn xem được; phiếu xóa biến mất; số phiếu đã xóa không dùng lại | US6, FR-004 |
| 21 | Lọc phiếu theo kho, trạng thái, khoảng ngày; tìm theo số phiếu | Ra đúng kết quả | FR-013 |
| 22 | Admin cho `HN01` ngừng hoạt động | Bị từ chối, nêu số SKU còn tồn và số phiếu nháp | FR-037 |
| 23 | QL1 sửa mã và xóa SKU đã có trên phiếu | Bị từ chối | FR-038 |

## Tiêu chí đo được

| Tiêu chí | Cách đo |
|---|---|
| SC-001, dưới 2 phút | Lập và xác nhận phiếu nhập 5 SKU trên trình duyệt |
| SC-002, đúng 10 trên 50 | Test tự động: 50 xác nhận song song, lặp 20 lần |
| SC-003, sổ khớp | Test tự động: 1.000 thao tác ngẫu nhiên, so tổng thẻ kho với tồn |
| SC-004, từ chối 100% | Ma trận phân quyền và test phạm vi kho |
| SC-005, dưới 1 phút | Từ trang tồn kho, tìm ra người và phiếu làm thay đổi một con số |
| SC-006, dưới 1 giây | 10.000 dòng tồn, 100.000 dòng thẻ kho sinh bằng SQL; đo API và trang |
| SC-007, dưới 2 giây | Xác nhận phiếu 200 dòng |

Chạy trong môi trường riêng, không dùng database phát triển.
