# Research: Kho, phân người vào kho và danh mục (002-warehouse-catalog)

Mỗi mục: **Decision** (chọn gì), **Rationale** (vì sao), **Alternatives** (đã cân nhắc gì khác).

## R1. Kiểm quyền theo kho

- **Decision**: Kiểm quyền theo kho ở tầng service qua một chỗ duy nhất là `WarehouseAccessService`.
  - **Đọc** (`requireReadable(user, warehouseId)`): Admin đọc được mọi kho; Quản lý kho và Nhân viên kho cần có
    dòng `(user_id, warehouse_id)` trong `warehouse_assignment`.
  - **Thao tác** (`requireOperable(user, warehouseId, role)`): dùng ở tính năng 3 trở đi, thêm điều kiện vai trò và
    kho đang hoạt động.
  - Mỗi lần kiểm là một truy vấn tồn tại theo khóa chính ghép, làm mới ở mọi request, không cache.
  - Danh sách kho của người dùng (`GET /api/warehouses`) lọc thẳng trong câu truy vấn theo bảng phân công, không
    lấy hết rồi lọc ở Java.
- **Rationale**: FR-011 đòi gỡ khỏi kho có hiệu lực ngay. Nếu nhét danh sách kho vào JWT thì phải chờ token hết hạn
  (tối đa 15 phút). Một truy vấn theo khóa chính tốn chưa tới 1 ms. Có một cửa duy nhất thì các tính năng sau không
  tự viết lại luật, và test phạm vi kho chỉ cần kiểm một lớp.
- **Alternatives**:
  - Claim `warehouses` trong JWT: nhanh hơn nhưng trễ tới 15 phút, vi phạm FR-011.
  - `@PreAuthorize` với SpEL gọi bean: luật phân tán khắp controller, khó dùng khi kho nằm trong body thay vì đường dẫn.
  - Bộ lọc theo URL: không biết kho của một phiếu khi chỉ có mã phiếu trong đường dẫn (tính năng 3).

## R2. Không lộ việc kho có tồn tại (FR-010)

- **Decision**: Với Quản lý kho và Nhân viên kho, cả "kho không tồn tại" và "kho không được phân" đều trả
  **403 `FORBIDDEN`**, cùng thông báo. Admin gọi kho không tồn tại thì nhận 404 `WAREHOUSE_NOT_FOUND`. Thứ tự kiểm:
  tìm dòng phân công trước, sau đó mới đọc kho.
- **Rationale**: Nếu trả 404 cho kho không có và 403 cho kho có mà không được phân, người dùng dò được những mã kho
  nào tồn tại. Dùng 403 cho cả hai thì khớp với "không có quyền" ở tính năng 1, và frontend xử lý một kiểu lỗi.
- **Alternatives**: Trả 404 cho cả hai, kiểu GitHub giấu repo riêng tư. Cũng an toàn, nhưng 404 cho một kho người
  dùng vừa bị gỡ dễ gây hiểu nhầm là kho đã bị xóa.

## R3. Mã kho, mã SKU duy nhất và chuẩn hóa

- **Decision**: Chuẩn hóa ở DTO (bỏ khoảng trắng hai đầu, `toUpperCase(Locale.ROOT)`), rồi validate theo regex:
  - mã kho: `^[A-Z0-9-]{2,20}$`;
  - mã SKU: `^[A-Z0-9-]{3,40}$`.

  Database có ràng buộc `unique` trên cột mã, và `check (code = upper(code))` để chặn dữ liệu chưa chuẩn hóa.
  Lỗi trùng do vi phạm unique (hai người tạo cùng lúc) được đổi thành 409 `WAREHOUSE_CODE_TAKEN` hoặc
  `SKU_CODE_TAKEN`. Service vẫn kiểm trước để báo lỗi sớm.
- **Rationale**: Ràng buộc ở database là lớp duy nhất chắc chắn chặn được trùng khi chạy song song (SC-005). Lưu chữ
  hoa nên dùng `unique` thường là đủ, không cần `citext` hay index theo `lower()`.
- **Alternatives**: Chỉ kiểm ở service (sai khi hai request song song); index `unique (lower(code))` (chạy được,
  nhưng vẫn phải chuẩn hóa để hiển thị nhất quán).

## R4. Quy tắc "đã có chứng từ" khi chưa có chứng từ

- **Decision**: Định nghĩa hai interface ở tầng service:
  - `SkuUsageCheck.isUsed(skuId)`;
  - `WarehouseClosingCheck.blockers(warehouseId)`, trả danh sách lý do chưa đóng được kho, ví dụ "còn 3 phiếu nháp".

  Service nhận `List<...>` các bean cài interface. Tính năng 2 chưa có bean nào, nên SKU luôn "chưa dùng" và kho
  luôn đóng được. Tính năng 3 (phiếu nhập, xuất, tồn kho) và 4 (chuyển kho) thêm bean riêng, không phải sửa code tính
  năng 2.
- **Rationale**: Quy tắc thuộc về tính năng 2 (spec FR-003a, FR-018, FR-020) nhưng dữ liệu để kiểm nằm ở tính năng
  sau. Kiểu "cắm thêm" này giữ gói `catalog` không phụ thuộc vào gói `receipts`, đúng chiều phụ thuộc.
- **Alternatives**: Cột `used` trên SKU được bật khi xác nhận phiếu: dữ liệu trùng lặp, dễ lệch. Sửa thẳng service
  catalog ở mỗi tính năng sau: gói catalog phụ thuộc ngược vào mọi gói phiếu.
- **Test**: test tính năng 2 dùng một bean giả cài interface, để kiểm rằng service từ chối đúng khi `isUsed=true`.

## R5. Tìm kiếm không dấu

- **Decision**:
  - Bật extension `unaccent` và `pg_trgm`, cả hai có sẵn trong image `postgres:16-alpine`.
  - Tạo hàm `immutable_unaccent(text)` (immutable, bọc `unaccent('unaccent', ...)`).
  - Bảng `sku` có cột sinh tự động `search_text = lower(immutable_unaccent(code || ' ' || variant))`; bảng
    `product` có cột tương tự cho tên. Index GIN `gin_trgm_ops` trên các cột này.
  - Chuỗi tìm được tách theo khoảng trắng; mỗi từ phải xuất hiện trong mã, mô tả biến thể hoặc tên sản phẩm
    (`ILIKE '%từ%'` nối bằng AND).
  - Nhà cung cấp tìm theo tên (không dấu) và số điện thoại (bỏ ký tự phân cách rồi so chữ số).
- **Rationale**: `unaccent` đổi "Giày" thành "Giay" và "đ" thành "d", nên gõ không dấu vẫn ra. `pg_trgm` cho
  `ILIKE '%...%'` dùng được index; với 10.000 SKU thì nhanh hơn rất nhiều so với mức 1 giây (SC-004).
  `unaccent` không immutable nên phải bọc mới dùng được trong cột sinh và index.
- **Alternatives**: Full-text search `tsvector` (không khớp được một phần mã như "RUNF"); Elasticsearch (quá lớn
  cho 10.000 dòng); bỏ dấu ở Java rồi lưu cột riêng (phải tự nhớ cập nhật, dễ lệch).

## R6. Hai người cùng sửa (FR-028)

- **Decision**: Optimistic locking bằng cột `version` (`@Version` của JPA) trên `warehouse`, `product`, `sku`,
  `supplier`. Mọi response chi tiết trả `version`, mọi lệnh `PATCH` bắt buộc gửi lại `version` đã đọc. Khác nhau thì
  trả 409 `STALE_DATA` với thông báo "Dữ liệu đã được người khác thay đổi, hãy tải lại".
- **Rationale**: Hai người cùng sửa một sản phẩm là hiếm, nên khóa dòng (pessimistic) là thừa. Gửi `version` trong
  body thay vì header `If-Match` cho frontend đơn giản hơn, và vẫn kiểm được trong test.
- **Alternatives**: "Ai lưu sau thắng" (âm thầm mất thay đổi của người trước, vi phạm FR-028); header
  `If-Match`/ETag (chuẩn HTTP hơn nhưng thêm việc ở cả hai phía mà không thêm lợi ích ở quy mô này).

## R7. Người tạo, người sửa (FR-027)

- **Decision**: Lớp cha `AuditedEntity` (`@MappedSuperclass`) có `createdBy`, `createdAt`, `updatedBy`, `updatedAt`,
  `version`. Service gán người làm từ `CurrentUser` tại chỗ tạo và sửa. Response trả `createdBy` và `updatedBy`
  dạng `{ id, fullName }`.
- **Rationale**: Gán tường minh ở service dễ đọc và dễ test hơn Spring Data Auditing (`AuditorAware` lấy từ
  SecurityContext ngầm). 4 bảng cùng cột thì dùng chung một lớp cha.
- **Alternatives**: Spring Data JPA Auditing (ít code hơn, nhưng thêm một cơ chế ngầm chỉ để đổ 4 cột); bảng lịch
  sử thay đổi đầy đủ (ngoài yêu cầu, spec chỉ đòi người sửa gần nhất).

## R8. Phân công và nhật ký (FR-006 đến FR-013)

- **Decision**:
  - Bảng `warehouse_assignment (warehouse_id, user_id)` với khóa chính ghép.
  - `PUT /api/admin/warehouses/{id}/members/{userId}` để phân, `DELETE` cùng đường dẫn để gỡ. Cả hai idempotent:
    phân lại hoặc gỡ người không có đều trả 204 và không ghi nhật ký (FR-008).
  - Phân Admin trả 409 `ADMIN_PROTECTED` (FR-007).
  - Ghi nhật ký `WAREHOUSE_ASSIGNED` và `WAREHOUSE_UNASSIGNED` vào `security_event` có sẵn, với `detail` là mã kho.
  - Tài khoản bị khóa vẫn phân được (spec, Edge Cases).
- **Rationale**: Phân công là quan hệ nhiều–nhiều không có thuộc tính riêng ngoài người phân và thời điểm, nên
  `PUT`/`DELETE` lên tài nguyên con là REST tự nhiên và vốn idempotent. Dùng lại `security_event` thì Admin lọc theo
  người dùng trên màn hình nhật ký đã có (FR-013, SC-006).
- **Alternatives**: `POST .../members` với body (không idempotent theo ngữ nghĩa HTTP); bảng nhật ký phân công riêng
  (thêm một màn hình mà màn hình nhật ký bảo mật đã làm được).

## R9. Trạng thái và khả năng dùng cho chứng từ

- **Decision**:
  - Kho có `status ∈ {ACTIVE, INACTIVE}`; sản phẩm, SKU, nhà cung cấp có `status ∈ {ACTIVE, INACTIVE}`.
  - "SKU dùng được cho chứng từ mới" = SKU `ACTIVE` **và** sản phẩm `ACTIVE`, tính khi đọc, không lưu thành cột.
  - Response SKU trả thêm `usable`.
  - Đổi trạng thái qua `POST .../deactivate` và `POST .../activate`, không qua `PATCH`.
- **Rationale**: Không lưu `usable` thì không bao giờ lệch khi đổi trạng thái sản phẩm. Lệnh riêng cho đổi trạng
  thái để nhật ký người sửa rõ nghĩa, và có chỗ cho kiểm FR-003a khi đóng kho.
- **Alternatives**: Cột trạng thái 3 giá trị trên SKU, cập nhật hàng loạt khi ngừng sản phẩm (dễ lệch khi mở lại).

## R10. Kiểm thử

- **Decision**:
  - `PermissionMatrixTest`: thêm một dòng cho mỗi endpoint mới × 4 người gọi (khách, Admin, Quản lý kho, Nhân viên
    kho).
  - `WarehouseScopeTest`: dạng bảng, gồm người được phân, người không được phân, kho không tồn tại, người vừa bị gỡ.
    Kiểm cả danh sách lẫn chi tiết, và kiểm câu trả lời của "kho không tồn tại" giống hệt "không được phân".
  - Test ràng buộc duy nhất chạy song song (2 luồng tạo cùng mã).
  - Test `STALE_DATA`.
  - Test tìm kiếm không dấu ("giay" tìm ra "Giày").
  - Test hiệu năng tìm kiếm với 10.000 SKU sinh bằng SQL.
  - Test interface R4 với bean giả.
- **Rationale**: Phân quyền theo kho là mục constitution II bắt buộc test đầy đủ, và là trường hợp biên "Nhân viên
  kho A thao tác kho B" trong `docs/bai-toan.md` mục 7.
- **Alternatives**: Chỉ test service bằng mock (không bắt được lỗi ở câu truy vấn lọc theo kho).

## R11. Frontend

- **Decision**:
  - `features/warehouses/`: danh sách kho và chi tiết kho có phân công, cho Admin; trang "Kho của tôi" cho Quản lý
    và Nhân viên.
  - `features/catalog/`: sản phẩm kèm SKU, nhà cung cấp.
  - Menu theo vai trò: Admin thấy Kho; Quản lý thấy Kho của tôi, Sản phẩm, Nhà cung cấp; Nhân viên thấy Kho của tôi,
    Sản phẩm (chỉ xem), Nhà cung cấp (chỉ xem).
  - Kiểu bảng, form, nhãn trạng thái chuyển từ `features/users/Users.css` sang `shared/styles/`, vì 3 tính năng cùng
    dùng.
  - Lỗi `STALE_DATA` hiện thông báo kèm nút "Tải lại".
  - Ô tìm kiếm chờ 300 ms sau lần gõ cuối mới gọi API.
- **Rationale**: Đúng cấu trúc thư mục trong constitution. Chuyển kiểu dùng chung vào `shared/` để không import chéo
  giữa các tính năng.
- **Alternatives**: Mỗi tính năng tự chép CSS (lệch giao diện theo thời gian).
