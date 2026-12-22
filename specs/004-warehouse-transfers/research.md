# Research: Chuyển kho (004-warehouse-transfers)

Mỗi mục: **Decision** (chọn gì), **Rationale** (vì sao), **Alternatives** (đã cân nhắc gì khác). "R... tính năng 3" là
[research tính năng 3](../003-receipts-issues-ledger/research.md).

## R1. Bảng riêng cho phiếu chuyển, code nằm trong gói `inventory/`

- **Decision**: Hai bảng mới `stock_transfer`, `stock_transfer_line`. Class đặt trong gói `inventory/` có sẵn, tên bắt đầu bằng
  `Transfer`.
- **Rationale**: Phiếu chuyển có hai kho, năm trạng thái, và dòng hàng có thêm số thực nhận, lý do hao hụt. Nhét vào
  `stock_document` thì phần lớn cột và ràng buộc phải có ngoại lệ. Còn về code: phiếu chuyển gọi cửa ghi tồn kho, trong khi trang
  thẻ kho phải đọc ngược lại phiếu chuyển, nên tách gói sẽ thành phụ thuộc vòng.
- **Alternatives**: Sinh một phiếu xuất và một phiếu nhập cho mỗi lần chuyển: dùng lại được nhiều code, nhưng "đang chuyển" và hao hụt
  không nằm ở đâu cả, và người dùng thấy ba phiếu cho một việc. Gói `transfer/` riêng: vướng phụ thuộc vòng ở trên.

## R2. Hàng đang chuyển và hao hụt là số tính ra, không lưu thêm

- **Decision**: Hàng đang chuyển là tổng `quantity` trên các phiếu `IN_TRANSIT`. Hao hụt của một dòng là
  `quantity - received_quantity`. Không có bảng hay cột tổng riêng.
- **Rationale**: Tổng số hàng được bảo toàn theo cách dựng (FR-023): mỗi con số chỉ nằm ở một chỗ nên không thể lệch nhau. Hao hụt
  không sinh dòng thẻ kho vì hàng đã bị trừ ở kho đi (FR-024).
- **Alternatives**: Một "kho ảo" chứa hàng đang chuyển: kho đó sẽ lọt vào mọi danh sách kho, quyền và báo cáo. Lưu cột hao hụt: có thể
  lệch với hai số kia.

## R3. Mỗi bước là một transaction, chỉ khóa tồn của một kho

- **Decision**: Ba thao tác xác nhận xuất, xác nhận nhận, nhận lại hàng đều theo thứ tự khóa của R3 tính năng 3:

  | Bước | Xác nhận xuất | Xác nhận nhận | Nhận lại hàng |
  |---|---|---|---|
  | 1. Đọc mã hai kho và trạng thái, kiểm quyền (R6) | ✓ | ✓ | ✓ |
  | 2. Khóa chia sẻ dòng `warehouse`, theo `id` tăng dần | kho đi và kho đến | kho đến | kho đi |
  | 3. Khóa dòng phiếu để ghi, kiểm trạng thái | phải là Nháp | phải là Đang chuyển | phải là Đang chuyển |
  | 4. Kiểm nội dung | `version`, có dòng hàng, hai kho và SKU còn dùng | số thực nhận, lý do | lý do |
  | 5. Khóa dòng `stock` theo `sku_id` tăng dần | kho đi | kho đến, tạo dòng còn thiếu | kho đi |
  | 6. Ghi tồn, thẻ kho, phiếu | trừ `quantity` | cộng `received_quantity` | cộng `quantity` |

  - Bước 1 đọc kho đến khi chưa khóa phiếu. Sau bước 3, nếu kho đến trên phiếu khác kho đã khóa thì trả 409 `STALE_DATA`.
  - Dòng có số thực nhận 0 không tạo dòng `stock` và không sinh dòng thẻ kho.
  - Xác nhận nhận và nhận lại hàng không cần `version`: phiếu Đang chuyển không sửa được nên không có "bản cũ".
- **Rationale**:
  - Khóa dòng phiếu làm hai lần bấm, hoặc kho đến nhận cùng lúc kho đi nhận lại, phải xếp hàng. Người sau thấy trạng thái đã đổi
    (FR-021c, FR-022).
  - Không transaction nào giữ tồn của hai kho, nên hai phiếu ngược chiều không thể khóa chéo nhau.
  - Khóa chia sẻ cả hai kho lúc xuất làm việc cho kho ngừng hoạt động phải đợi, nên không có hàng đang chuyển tới kho đã ngừng.
- **Alternatives**: Trừ kho đi và cộng kho đến trong một transaction: trái mục 5.6, vì hàng có lúc nằm trên đường.

## R4. Dùng lại `StockPostingService`, thêm nguồn cho dòng thẻ kho

- **Decision**:
  - `stock_ledger.document_line_id` thành cột cho phép trống. Thêm `transfer_line_id` và `transfer_leg` (`OUT`, `IN`, `RETURN`). Ràng
    buộc: mỗi dòng có đúng một nguồn.
  - `StockPostingService` có thêm một hàm `post` nhận loại nguồn. Hàm `post` cũ giữ nguyên chữ ký và nghĩa.
  - Mỗi dòng phiếu chuyển có tối đa một dòng `OUT`, và tối đa một dòng trong hai loại `IN`, `RETURN`, chặn bằng unique index.
- **Rationale**: Vẫn chỉ một cửa ghi tồn kho (R2 tính năng 3). Giữ hàm cũ thì test đã duyệt không phải sửa (constitution II). Unique index
  chặn được cộng hàng hai lần kể cả khi code sai.
- **Alternatives**: Một cặp cột chung `source_type`, `source_id`: không đặt khóa ngoại được, nên thẻ kho có thể trỏ vào chỗ không có.

## R5. Database là lớp chặn cuối

- **Decision**: Theo R4 tính năng 3, thêm trigger cho hai bảng mới:
  - `stock_transfer`: chỉ cho các bước chuyển trạng thái của FR-003. Kho đi không bao giờ đổi. Từ Đang chuyển trở đi thì kho, ngày, ghi
    chú và số phiếu không đổi. Chỉ xóa được phiếu nháp.
  - `stock_transfer_line`: thêm, sửa, xóa tự do khi phiếu là Nháp. Khi Đang chuyển chỉ ghi được số thực nhận, lý do và ghi chú hao hụt.
    Các trạng thái khác không ghi được gì.
  - Chuyển sang Đã nhận bị từ chối nếu còn dòng chưa có số thực nhận; chuyển sang Đã trả về bị từ chối nếu có dòng đã ghi số thực nhận.
- **Rationale**: Phiếu Đang chuyển còn phải ghi thêm khi nhận, nên không khóa cứng được như phiếu nhập, xuất. Trigger chỉ từ chối thao
  tác sai, không tính toán (constitution I).
- **Hệ quả khi viết code**: lúc nhận phải ghi các dòng hàng **trước** khi đổi trạng thái phiếu. Hibernate tự sắp thứ tự lệnh khi flush nên
  không dựa vào nó được: các dòng ghi bằng một câu SQL cho cả phiếu (cũng để đạt SC-007), sau đó mới đổi trạng thái, rồi đọc lại phiếu
  để trả về.
- **Alternatives**: Bảng "phiếu nhận" riêng: không phải sửa dòng phiếu chuyển, nhưng thêm hai bảng cho quan hệ luôn là một, một.

## R6. Quyền theo hai đầu kho

- **Decision**: Một class `TransferAccess`, dựa trên `WarehouseAccessService`:
  - Xem được: Admin; người của kho đi ở mọi trạng thái; người của kho đến khi phiếu là Đang chuyển, Đã nhận hoặc Đã trả về.
  - Không xem được hoặc phiếu không tồn tại: 403 `FORBIDDEN` với câu của R7 tính năng 3; Admin nhận 404 `DOCUMENT_NOT_FOUND`.
  - Xem được nhưng sai đầu kho (kho đi bấm nhận, kho đến bấm nhận lại): 403 `FORBIDDEN` với câu mặc định.
  - Ghi chỉ dành cho STAFF, chặn ở tầng filter như `/api/stock-documents`.
  - Danh sách lọc theo cùng điều kiện ngay trong câu truy vấn. Lọc theo kho không được phân không báo lỗi, chỉ trả về những phiếu người đó
    vốn xem được.
- **Rationale**: Người của `DN01` cần lọc "đi từ `HN01`" dù không thuộc `HN01`. Trả 403 ở đây sẽ chặn nhầm việc hợp lệ, và kết quả vẫn không
  lộ gì vì phạm vi luôn được áp.
- **Alternatives**: Hai endpoint danh sách "đi" và "đến": người thuộc cả hai kho phải xem hai nơi.

## R7. Tên các kho không được phân

- **Decision**: Hai endpoint nhỏ, chỉ trả `{ id, code, name }`:
  - `GET /api/stock-transfers/destinations`: mọi kho đang hoạt động, chỉ STAFF gọi được, dùng cho ô chọn kho đến (FR-011).
  - `GET /api/stock-transfers/warehouses`: các kho có mặt trên những phiếu người gọi xem được, dùng cho bộ lọc (FR-027).
- **Rationale**: `GET /api/warehouses` chỉ trả kho được phân và có thêm địa chỉ; mở rộng nó là nới quyền của tính năng 2. Danh sách cho bộ
  lọc lấy từ chính các phiếu nên Quản lý kho không biết thêm kho nào, và kho đã ngừng vẫn lọc được.
- **Alternatives**: Cho mọi vai trò gọi `destinations`: rộng hơn ngoại lệ mà spec cho phép.

## R8. Nối với quy tắc của tính năng 2 và 3

- **Decision**:
  - `TransferWarehouseClosingCheck`: chặn ngừng kho khi là kho đi của phiếu Nháp, hoặc một trong hai đầu của phiếu Đang chuyển (FR-030). Kho
    là kho đến của phiếu nháp thì vẫn ngừng được; lúc xác nhận xuất sẽ bị từ chối.
  - `TransferSkuUsageCheck`: SKU có trên bất kỳ dòng phiếu chuyển nào là đã có chứng từ (FR-031).
  - Phần đọc và khóa chia sẻ SKU của dòng hàng đang nằm riêng trong `DocumentDraftWriter`: tách thành `LineSkuLoader` để cả hai loại phiếu dùng.
  - "Tồn ban đầu" không cần sửa: nó kiểm theo thẻ kho, nên hàng nhận qua phiếu chuyển tự động được tính.
- **Rationale**: Hai interface của tính năng 2 nhận nhiều bean, nên thêm bean mới mà không sửa bean cũ.
- **Alternatives**: Viết thêm vào hai bean đã có: gọn hơn một chút nhưng trộn hai loại chứng từ.

## R9. Số phiếu, dữ liệu nhập, mã lỗi

- **Decision**:
  - Sequence `transfer_number_seq`, số phiếu `CK-000001`, theo R9 tính năng 3.
  - Số lượng và số thực nhận đọc bằng `BigDecimal` rồi kiểm số nguyên; lỗi theo dòng `lines[i].…`, theo R11 tính năng 3.
  - Dùng lại `DOCUMENT_NOT_FOUND`, `DOCUMENT_NOT_DRAFT`, `DOCUMENT_EMPTY`, `CATALOG_INACTIVE`, `INSUFFICIENT_STOCK`, `STALE_DATA`,
    `RESOURCE_BUSY`. Thêm hai mã: `TRANSFER_NOT_IN_TRANSIT` và `WAREHOUSE_INACTIVE`.
  - Yêu cầu nhận hàng phải gửi đủ mọi SKU trên phiếu, mỗi SKU một lần. Thiếu dòng thì báo lỗi, không tự hiểu là nhận đủ.
- **Rationale**: Bỏ sót một dòng mà hệ thống tự coi là nhận đủ sẽ che mất hàng thiếu. Giao diện đã điền sẵn số nên không thêm việc cho
  người dùng (FR-017).
- **Alternatives**: Chỉ gửi các dòng nhận thiếu: ngắn hơn, nhưng gửi nhầm danh sách rỗng là nhận đủ cả phiếu.

## R10. Thẻ kho hiện dòng chuyển kho

- **Decision**: `LedgerView.entries[]` thêm trường `transfer` gồm phiếu, chiều và kho đầu kia. Với dòng từ phiếu chuyển thì `document` và
  `reason` là null; dòng cũ thì `transfer` là null. Truy vấn đổi từ join sang left join với cả hai loại phiếu.
- **Rationale**: Dòng cũ giữ nguyên định dạng nên phần đã chạy không hỏng. Kho đầu kia chỉ lộ mã và tên (FR-012, FR-025).
- **Alternatives**: Thêm `TRANSFER` vào `kind` của `DocumentRef`: `kind` đang là loại của `stock_document`, lẫn vào sẽ sinh liên kết sai.

## R11. Kiểm thử

- **Decision**:
  - `PermissionMatrixTest`: thêm dòng cho 11 endpoint. Test phạm vi cho từng tổ hợp vai trò, đầu kho và trạng thái.
  - Test tích hợp cho mọi trường hợp biên của spec, gồm các trường hợp chuyển kho ở `docs/bai-toan.md` mục 7.
  - Test chạy song song trên PostgreSQL thật:
    - 50 phiếu gồm phiếu xuất và phiếu chuyển tranh 10 món, lặp 20 lần (SC-004);
    - xác nhận xuất hai lần; xác nhận nhận hai lần; kho đến nhận cùng lúc kho đi nhận lại;
    - xác nhận xuất cùng lúc với sửa, hủy, và với cho kho đến ngừng hoạt động;
    - hai phiếu ngược chiều cùng SKU.
  - Test 1.000 thao tác ngẫu nhiên giữa 3 kho, có seed, kiểm bảo toàn tổng và ba bất biến của thẻ kho (SC-003).
  - Test lỗi giữa chừng cho cả ba thao tác: làm hỏng bước ghi thẻ kho, kiểm phiếu và tồn không đổi.
  - Test trigger và ràng buộc của V4. Test phiếu 200 dòng cho xuất và nhận (SC-007).
- **Rationale**: Constitution II bắt buộc test đầy đủ cho chuyển kho. Test cũ không sửa, chỉ thêm.
- **Alternatives**: Mở rộng test ngẫu nhiên của tính năng 3: phải sửa test đã duyệt.

## R12. Frontend

- **Decision**:
  - `features/transfers/`: danh sách, lập phiếu, chi tiết (form sửa nháp, form nhận hàng, form nhận lại hàng), và `transfersApi.js`.
  - Route: `/transfers`, `/transfers/new` (chỉ STAFF), `/transfers/:id`. Menu thêm "Chuyển kho" cho cả ba vai trò.
  - Dùng lại từ `shared/`: bảng nhập dòng hàng, ô chọn SKU, tồn theo kho, định dạng số và ngày.
  - Form nhận hàng điền sẵn số đã chuyển. Ô lý do và ghi chú chỉ hiện ở dòng nhận thiếu. Trước khi ghi, hộp hỏi lại nêu tổng hao hụt.
  - Trang chi tiết không dùng lại `DocumentDetail.jsx`: nó gắn với nhà cung cấp, lý do và phiếu bù, những thứ phiếu chuyển không có.
- **Rationale**: Constitution đã dành sẵn thư mục `transfers/` và cấm import chéo.
- **Alternatives**: Tham số hóa thêm `DocumentDetail.jsx` (549 dòng): thêm nhiều nhánh rẽ vào file đã dài.
