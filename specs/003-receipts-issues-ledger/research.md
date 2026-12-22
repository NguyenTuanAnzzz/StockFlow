# Research: Nhập kho, xuất kho và thẻ kho (003-receipts-issues-ledger)

Mỗi mục: **Decision** (chọn gì), **Rationale** (vì sao), **Alternatives** (đã cân nhắc gì khác).

## R1. Một bảng phiếu cho cả nhập và xuất

- **Decision**: Một bảng `stock_document` có cột `kind` (`RECEIPT`, `ISSUE`) và `reason`, cùng một bảng dòng
  `stock_document_line`. Loại phiếu nhập và lý do xuất là cùng một cột `reason`:
  - `RECEIPT`: `SUPPLIER`, `OPENING`, `COMPENSATION`;
  - `ISSUE`: `CUSTOMER`, `INTERNAL`, `DAMAGED`, `OTHER`, `COMPENSATION`.

  Cặp `kind`–`reason` và việc có hay không có nhà cung cấp được chặn bằng `check` ở database.
- **Rationale**: Hai loại phiếu giống nhau về trạng thái, dòng hàng, quyền và cách xác nhận; chỉ khác chiều cộng trừ và một
  trường. Một bảng thì quy tắc trạng thái và khóa chỉ viết một lần, phiếu bù (nhập trỏ tới xuất và ngược lại) là một khóa
  ngoại bình thường, và kiểm "SKU đã có chứng từ" là một truy vấn.
- **Alternatives**: Hai cặp bảng `receipt`, `issue`: phải viết đôi mọi quy tắc, và phiếu bù cần hai khóa ngoại chéo. Phiếu
  chuyển kho và kiểm kê (tính năng 4, 6) có bảng riêng vì trạng thái và dòng hàng của chúng khác hẳn.

## R2. Tồn kho lưu thành con số, thẻ kho là lịch sử

- **Decision**: Bảng `stock` giữ số hiện tại của mỗi cặp kho–SKU. Bảng `stock_ledger` ghi từng thay đổi kèm
  `balance_after`. Cả hai chỉ được ghi trong `StockPostingService.post(...)`, trong transaction của nơi gọi.
  Dòng `stock` chỉ được tạo khi có biến động đầu tiên, nên "có dòng `stock`" đồng nghĩa "SKU từng có biến động ở kho".
- **Rationale**: Cần một dòng để khóa khi nhiều người xác nhận cùng lúc, và để đọc trang tồn kho nhanh. Có một cửa ghi duy
  nhất thì tính năng 4 và 6 gọi lại, không tự cộng trừ. FR-033 được kiểm bằng cách so tổng thẻ kho với `stock`.
- **Alternatives**: Tính tồn bằng tổng thẻ kho mỗi lần đọc: chậm dần, và không có dòng nào để khóa. Trigger cộng trừ trong
  database: logic nghiệp vụ ra khỏi tầng service (trái constitution I).

## R3. Xác nhận phiếu: khóa dòng theo thứ tự cố định

- **Decision**: Xác nhận chạy trong một transaction mức `READ COMMITTED` (mặc định của PostgreSQL), theo đúng thứ tự:
  1. Đọc riêng mã kho của phiếu, kiểm quyền (R7), khóa chia sẻ dòng `warehouse` và kiểm kho đang hoạt động.
  2. Khóa dòng phiếu để ghi. Kiểm trạng thái là Nháp **trước**, rồi mới so `version`, rồi kiểm có ít nhất một dòng.
  3. Phiếu bù: khóa dòng phiếu gốc để ghi, kiểm tổng bù (R5).
  4. Phiếu thường: kiểm SKU, sản phẩm, nhà cung cấp còn sử dụng.
  5. Phiếu nhập: tạo các dòng `stock` còn thiếu với số 0 bằng `insert ... on conflict do nothing`, theo `sku_id` tăng dần.
  6. Khóa các dòng `stock` để ghi, theo `sku_id` tăng dần.
  7. Kiểm điều kiện "Tồn ban đầu" (R6) hoặc kiểm đủ hàng cho **mọi** dòng rồi mới báo lỗi, để thông báo nêu hết SKU thiếu.
  8. Lấy thời điểm xác nhận **sau khi** đã giữ khóa, ghi `stock`, `stock_ledger`, đổi trạng thái phiếu. `stock` và
     `stock_ledger` mỗi bảng ghi bằng một câu lệnh cho cả phiếu: đo ở T058, ghi từng dòng cần 417 câu SQL và quá 2 giây
     cho phiếu 200 dòng (SC-007).
- **Rationale**:
  - Khóa dòng làm hai phiếu cùng SKU xếp hàng, nên lần kiểm đủ hàng luôn đọc số mới nhất (FR-022, SC-002).
  - Cùng một thứ tự khóa ở mọi nơi thì hai phiếu cùng SKU nhưng khác thứ tự dòng không khóa chéo nhau.
  - Kiểm trạng thái trước `version` để người bấm sau nhận "phiếu đã được ai xác nhận" thay vì "dữ liệu đã cũ".
  - Lấy thời điểm sau khi khóa thì thứ tự thời gian trên thẻ kho của một SKU khớp thứ tự thực tế.
- **Alternatives**: Optimistic locking trên `stock` rồi thử lại: 50 phiếu tranh một SKU sẽ thử lại rất nhiều lần. Mức
  `SERIALIZABLE`: đúng nhưng cũng phải viết vòng thử lại. `update ... where quantity >= ?` từng dòng: chặn được số âm nhưng
  không nêu được đủ danh sách SKU thiếu.

## R4. Lớp chặn cuối ở database

- **Decision**:
  - `check (quantity >= 0)` trên `stock`, `check (balance_after >= 0)` trên `stock_ledger`.
  - `unique (document_line_id)` trên `stock_ledger`: một dòng phiếu không thể sinh hai dòng thẻ kho.
  - Trigger chặn `update`, `delete`, `truncate` trên `stock_ledger`, cùng kiểu với `security_event` ở tính năng 1.
  - Trigger chặn sửa, xóa `stock_document` khi trạng thái cũ khác `DRAFT`, và chặn thêm, sửa, xóa dòng của phiếu đó.
  - Đợi khóa quá 5 giây (`set local lock_timeout`) hoặc bị phát hiện khóa chéo thì trả 409 `RESOURCE_BUSY`, phiếu vẫn là
    nháp.
- **Rationale**: Constitution III cấm tuyệt đối số âm và sửa chứng từ đã xác nhận. Nếu code ở tính năng sau có lỗi, database
  vẫn từ chối. Có giới hạn đợi thì người dùng nhận câu trả lời rõ ràng thay vì bị treo. Hiện tại PostgreSQL đặt
  `lock_timeout = 0`, tức là đợi vô hạn.
- **Alternatives**: Chỉ kiểm ở service (một chỗ quên là hỏng dữ liệu vĩnh viễn).

## R5. Phiếu bù

- **Decision**: Phiếu bù là một `stock_document` bình thường, có `reason = COMPENSATION` và `compensates_id` trỏ tới phiếu
  gốc; `kind` ngược với phiếu gốc. Tạo bằng `POST /api/stock-documents/{id}/compensations`, sau đó sửa, xác nhận, hủy, xóa
  bằng các endpoint chung (FR-027). Lúc xác nhận, khóa dòng phiếu gốc rồi so: tổng số lượng của các phiếu bù **đã xác nhận** cộng
  phiếu này không vượt số lượng gốc của từng SKU.
- **Rationale**: Khóa phiếu gốc làm hai phiếu bù của cùng một phiếu xếp hàng (FR-026). Không thể khóa chéo, vì phiếu gốc
  không bao giờ là phiếu bù (FR-028). Phiếu bù nháp được lưu với số vượt, vì nháp không ảnh hưởng gì; giao diện hiện số còn
  bù được để người dùng thấy trước.
- **Alternatives**: Cột "đã bù" trên dòng phiếu gốc: phải sửa phiếu đã xác nhận, trái FR-007.

## R6. "Tồn ban đầu" chỉ là biến động đầu tiên (FR-014a)

- **Decision**: Sau khi đã khóa các dòng `stock`, tìm các SKU trên phiếu đã có dòng `stock_ledger` ở kho đó. Có thì trả
  409 `OPENING_NOT_FIRST` kèm danh sách SKU.
- **Rationale**: Hai phiếu cùng lúc cho một SKU mới sẽ đụng nhau ở bước tạo dòng `stock` (R3 bước 5): phiếu sau phải đợi, rồi
  thấy thẻ kho đã có dòng. Kiểm trước khi khóa thì cả hai đều qua.
- **Alternatives**: Unique một phần trên thẻ kho theo lý do "tồn ban đầu": chặn được hai phiếu tồn ban đầu, nhưng không chặn
  được trường hợp SKU đã có phiếu nhập thường.

## R7. Quyền trên phiếu, tồn kho, thẻ kho

- **Decision**:
  - Ghi (`POST`, `PATCH`, `DELETE` dưới `/api/stock-documents`): chỉ STAFF, chặn ở tầng filter như danh mục ở tính năng 2.
  - Mọi truy cập theo kho đi qua `WarehouseAccessService`. Danh sách lọc theo kho được phân ngay trong câu truy vấn.
  - Phiếu không tồn tại và phiếu của kho không được phân: MANAGER, STAFF đều nhận 403 `FORBIDDEN` với cùng thông báo
    "Phiếu không tồn tại hoặc bạn không có quyền với phiếu này". Admin nhận 404 `DOCUMENT_NOT_FOUND`.
  - Service đọc mã kho của phiếu trước bằng một truy vấn chỉ lấy cột đó, không nạp phiếu vào bộ nhớ của Hibernate. Nhờ vậy
    lần đọc có khóa ngay sau đó luôn lấy dữ liệu mới.
- **Rationale**: Theo đúng quy tắc của tính năng 2 (research R1, R2 ở đó), không thêm luật mới.
- **Alternatives**: Trả 404 cho cả hai: cũng không lộ thông tin nhưng khác cách tính năng 2 đã làm với kho.

## R8. Khép các khe hở với tính năng 2

Quy tắc "cho kho ngừng" và "SKU đã có chứng từ" của tính năng 2 là kiểm rồi mới ghi. Khi có phiếu thật, một request khác có thể
chen vào giữa hai bước.

- **Decision**: Thêm hai bean `StockWarehouseClosingCheck` và `DocumentSkuUsageCheck` như đã định ở tính năng 2, và sửa nhỏ
  code tính năng 2:
  - `WarehouseService.deactivate`: khóa dòng kho để ghi trước khi hỏi các `WarehouseClosingCheck`. Tạo phiếu giữ khóa chia sẻ
    trên cùng dòng, qua hàm mới `WarehouseAccessService.lockOperable`. Hai việc này vì thế loại trừ nhau.
  - `SkuService.update` và `delete`: khóa dòng SKU để ghi trước khi hỏi `SkuUsageCheck`. Lưu dòng phiếu giữ khóa chia sẻ trên
    các SKU, theo `id` tăng dần.
  - `CatalogSearch`: đổi thành `public` để trang tồn kho tìm cùng cách (FR-035).
- **Rationale**: Không có khóa này thì vẫn lọt một phiếu nháp vào kho vừa ngừng, hoặc một SKU đổi mã ngay sau khi lên phiếu.
  Hành vi đã có test của tính năng 2 không đổi, và không test nào phải sửa.
- **Alternatives**: Để bean kiểm tự khóa dòng kho: không phải sửa tính năng 2, nhưng một hàm tên "kiểm" mà lại khóa thì người
  đọc sau dễ hiểu nhầm.

## R9. Số phiếu

- **Decision**: Hai sequence `receipt_number_seq` và `issue_number_seq`. Số phiếu là `PN-000001` cho phiếu nhập, `PX-000001`
  cho phiếu xuất, đệm tới 6 chữ số và dài thêm khi vượt. Cấp ngay lúc tạo nháp.
- **Rationale**: Sequence không cấp lại số đã dùng, kể cả khi phiếu bị xóa (FR-004), và không bị nghẽn khi tạo cùng lúc. Số có
  thể bị nhảy cách; spec không đòi liên tục.
- **Alternatives**: `max(số) + 1`: dùng lại số của phiếu cuối bị xóa, và trùng khi chạy song song. Đánh số lại theo năm hoặc
  theo kho: chưa có nhu cầu.

## R10. Lưu dòng phiếu và phát hiện bản cũ

- **Decision**: `PATCH` gửi toàn bộ phần sửa được của phiếu, kèm `version`. Service ghép dòng theo SKU: có rồi thì cập nhật,
  thiếu thì thêm, thừa thì xóa. Mỗi lần lưu đều gọi `markUpdated`, và buộc tăng `version` kể cả khi chỉ đổi dòng hàng. Xác
  nhận, hủy và xóa cũng phải gửi `version`.
- **Rationale**: Hibernate chạy lệnh thêm trước lệnh xóa, nên xóa hết rồi thêm lại sẽ vi phạm `unique (document_id, sku_id)`.
  Đổi dòng con không tự làm tăng `version` của phiếu, nên phải buộc tăng; nếu không FR-023 không bắt được. Hủy và xóa cũng cần
  `version` để không ai bỏ mất phần đồng nghiệp vừa nhập.
- **Alternatives**: Endpoint riêng cho từng dòng: nhiều request, và khó báo lỗi trùng SKU trên cả phiếu.

## R11. Kiểm dữ liệu nhập

- **Decision**:
  - `quantity` trong DTO là `BigDecimal`, kiểm "số nguyên từ 1 đến 1.000.000", rồi mới đổi sang `int`.
  - Lỗi theo dòng dùng tên trường `lines[2].quantity`, `lines[2].skuId`; chỉ số tính từ 0, theo thứ tự gửi lên.
  - Khi JSON sai kiểu, `GlobalExceptionHandler` trả đủ đường dẫn thay vì chỉ tên trường cuối.
  - Lỗi lúc xác nhận (thiếu hàng, SKU ngừng, tồn ban đầu, bù vượt) cũng trả `fieldErrors` theo dòng. Mỗi thông báo có mã SKU,
    ví dụ "RUNFAST-DEN-42: cần 7, còn 6".
  - "Hôm nay" tính theo `Asia/Ho_Chi_Minh`, từ bean `Clock` đã có.
- **Rationale**: Jackson mặc định cắt `1.5` thành `1` khi đọc vào kiểu số nguyên, nên phiếu sẽ lưu sai mà không báo lỗi. Dùng lại
  khung lỗi có sẵn thì frontend không phải xử lý thêm một định dạng.
- **Alternatives**: Tắt `ACCEPT_FLOAT_AS_INT` cho cả ứng dụng: lỗi xảy ra lúc đọc JSON nên chỉ báo được dòng đầu tiên bị sai.

## R12. Đọc tồn kho và thẻ kho

- **Decision**:
  - Trang tồn kho: truy vấn `stock` ghép SKU, sản phẩm, kho; tìm bằng `CatalogSearch`; sắp theo mã SKU rồi mã kho.
  - Thẻ kho: sắp theo `id` tăng dần, vì `id` được cấp khi đang giữ khóa dòng `stock` nên khớp thứ tự xác nhận của cặp đó.
  - Tồn đầu kỳ là `balance_after` của dòng cuối cùng trước khoảng, không có thì 0. Tồn cuối kỳ là `balance_after` của dòng
    cuối cùng trước khi khoảng kết thúc. Khoảng ngày đổi sang thời điểm theo giờ Việt Nam.
  - Index: `(warehouse_id, sku_id, id)` và `(warehouse_id, sku_id, confirmed_at)`.
- **Rationale**: Nhờ `balance_after`, hai con số đầu kỳ và cuối kỳ chỉ cần đọc một dòng, không phải cộng cả lịch sử. Đủ cho
  100.000 dòng dưới 1 giây (SC-006).
- **Alternatives**: Cộng dồn khi đọc: chậm dần theo dữ liệu.

## R13. Kiểm thử

- **Decision**:
  - `PermissionMatrixTest`: thêm dòng cho 10 endpoint mới. Thêm test phạm vi kho cho phiếu, tồn kho, thẻ kho.
  - Test tích hợp cho từng trường hợp biên trong spec, gồm các trường hợp nhập, xuất ở `docs/bai-toan.md` mục 7.
  - Test chạy song song với PostgreSQL thật: 50 phiếu tranh 10 món, lặp 20 lần (SC-002); xác nhận một phiếu hai lần; xác nhận
    cùng lúc với hủy; hai phiếu ngược thứ tự dòng; hai phiếu bù; hai phiếu tồn ban đầu; tạo phiếu cùng lúc cho kho ngừng; lưu
    dòng cùng lúc sửa mã SKU.
  - Test 1.000 thao tác ngẫu nhiên với seed cố định, in ra seed khi hỏng, rồi so tổng thẻ kho với `stock` (SC-003).
  - Test lỗi giữa chừng: làm hỏng bước ghi thẻ kho, kiểm `stock` và phiếu không đổi (FR-020).
  - Test database từ chối sửa, xóa thẻ kho và phiếu đã xác nhận (R4).
  - Test hiệu năng: 10.000 dòng tồn và 100.000 dòng thẻ kho sinh bằng SQL (SC-006); phiếu 200 dòng (SC-007).
- **Rationale**: Xác nhận chứng từ là mục constitution II bắt buộc test đầy đủ. Lỗi tranh chấp không lộ ra khi test bằng mock.
- **Alternatives**: Chỉ unit test service (không thấy được khóa và ràng buộc của database).

## R14. Frontend

- **Decision**:
  - Route: `/receipts`, `/issues` (danh sách), `/receipts/new`, `/issues/new`, `/receipts/:id`, `/issues/:id`, `/stock`,
    `/stock/:warehouseId/:skuId` (thẻ kho). Trang tạo phiếu chỉ cho STAFF, các trang khác mọi vai trò xem được.
  - `features/receipts/` và `features/issues/` chỉ giữ phần riêng (nhà cung cấp, loại nhập, lý do xuất). Danh sách phiếu, bảng
    dòng hàng, trang chi tiết dùng chung nằm ở `shared/components/documents/`; phần gọi API ở `shared/api/`.
  - Menu: thêm "Nhập kho", "Xuất kho", "Tồn kho" cho cả ba vai trò.
  - Phiếu đang sửa dở mà bấm xác nhận: hỏi lại một lần, lưu trước, rồi xác nhận bằng `version` vừa nhận. Nếu xác nhận bị từ
    chối, phần đã lưu vẫn còn ở phiếu nháp.
  - Hộp hỏi lại dùng `window.confirm` như các trang đã có. Thẻ kho mặc định mở 30 ngày gần nhất.
- **Rationale**: Constitution cấm tính năng này import file của tính năng khác, và quy định thứ dùng chung nằm ở `shared/`.
- **Alternatives**: Một thư mục `features/documents/`: gọn hơn nhưng khác danh sách thư mục trong constitution.
