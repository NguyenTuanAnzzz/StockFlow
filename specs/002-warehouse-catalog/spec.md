# Feature Specification: Kho, phân người vào kho và danh mục

**Feature Branch**: `002-warehouse-catalog`

**Created**: 2026-12-21

**Status**: Draft

**Input**: User description: "Tính năng 2 của StockFlow theo docs/bai-toan.md mục 9: Kho, phân người vào kho, danh
mục sản phẩm, SKU, nhà cung cấp. Admin tạo kho và phân Quản lý kho, Nhân viên kho vào kho; một người có thể ở nhiều
kho; Quản lý và Nhân viên chỉ thấy dữ liệu của kho được phân. Quản lý kho thêm, sửa sản phẩm, SKU, nhà cung cấp;
danh mục dùng chung cho mọi kho. Mã SKU duy nhất, không sửa được sau khi đã có chứng từ; SKU đã có chứng từ không
xóa được, chỉ ngừng sử dụng."

## Clarifications

### Session 2026-12-21

- Q: Quản lý kho nào được thêm, sửa danh mục sản phẩm, SKU, nhà cung cấp? → A: Mọi Quản lý kho, kể cả chưa được
  phân vào kho nào; danh mục dùng chung cho mọi kho.
- Q: Có cho kho ngừng hoạt động khi còn hàng tồn hoặc phiếu chưa xử lý xong không? → A: Không; chỉ cho ngừng khi
  tồn kho mọi SKU bằng 0, không còn phiếu nháp và không còn hàng đang chuyển đến hoặc đi.
- Q: SKU chưa dùng trên phiếu nào có được xóa hẳn không? → A: Có; xóa xong mã SKU được dùng lại. SKU đã có phiếu
  chỉ ngừng sử dụng.
- Q: Biến thể của SKU (màu, size...) lưu thành trường riêng hay mô tả tự do? → A: Một ô mô tả tự do; không có thuộc
  tính có cấu trúc ở phiên bản này.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Admin tạo và quản lý kho (Priority: P1)

Admin tạo các kho của công ty (ví dụ kho Hà Nội, kho Đà Nẵng), mỗi kho có mã, tên và địa chỉ. Khi một kho đóng
cửa, Admin cho kho ngừng hoạt động; kho không bị xóa để lịch sử vẫn còn.

**Why this priority**: Mọi tồn kho và chứng từ ở các tính năng sau đều gắn với một kho. Không có kho thì không làm
được gì khác.

**Independent Test**: Admin tạo kho, sửa tên và địa chỉ, cho ngừng hoạt động rồi hoạt động lại; danh sách kho hiện
đúng trạng thái.

**Acceptance Scenarios**:

1. **Given** Admin đã đăng nhập, **When** tạo kho với mã `HN01`, tên "Kho Hà Nội", địa chỉ, **Then** kho xuất hiện
   trong danh sách với trạng thái "Đang hoạt động".
2. **Given** đã có kho mã `HN01`, **When** tạo kho khác với mã `hn01`, **Then** bị từ chối vì mã đã dùng.
3. **Given** một kho đang hoạt động, **When** Admin cho ngừng hoạt động, **Then** kho hiện "Ngừng hoạt động", vẫn
   xem được thông tin và người được phân.
4. **Given** Quản lý kho hoặc Nhân viên kho, **When** cố tạo hoặc sửa kho, **Then** bị từ chối.

---

### User Story 2 - Admin phân người vào kho (Priority: P1)

Admin phân Quản lý kho và Nhân viên kho vào một hoặc nhiều kho, và gỡ họ khỏi kho khi chuyển công tác. Quản lý và
Nhân viên chỉ thấy và thao tác dữ liệu của các kho mình được phân.

**Why this priority**: Đây là ranh giới bảo mật chính của hệ thống: người ở kho này không được thấy hay thao tác
trên kho khác. Các tính năng nhập, xuất, chuyển kho đều dựa vào nó.

**Independent Test**: Phân một Nhân viên vào kho A; người đó thấy kho A, không thấy kho B, và mọi yêu cầu xem kho B
bị từ chối. Gỡ khỏi kho A thì mất quyền ngay.

**Acceptance Scenarios**:

1. **Given** Nhân viên kho chưa được phân vào kho nào, **When** đăng nhập, **Then** thấy thông báo chưa được phân
   vào kho nào, hãy liên hệ Admin.
2. **Given** Admin phân Nhân viên vào kho A và kho B, **When** Nhân viên mở danh sách kho của mình, **Then** thấy
   đúng kho A và kho B.
3. **Given** Nhân viên được phân vào kho A, **When** gọi thẳng yêu cầu xem kho C (không được phân), **Then** bị từ
   chối, kể cả khi đoán đúng mã kho.
4. **Given** Nhân viên đang mở kho A, **When** Admin gỡ người đó khỏi kho A, **Then** yêu cầu tiếp theo của người
   đó vào kho A bị từ chối.
5. **Given** Admin, **When** cố phân một tài khoản Admin vào kho, **Then** bị từ chối (Admin đã xem được mọi kho).
6. **Given** Admin phân hoặc gỡ một người, **When** mở Nhật ký bảo mật, **Then** thấy sự kiện tương ứng với người
   làm, người bị tác động, kho và thời điểm.

---

### User Story 3 - Quản lý kho quản lý sản phẩm và SKU (Priority: P1)

Quản lý kho thêm sản phẩm (ví dụ "Giày chạy RunFast") và các SKU của nó (ví dụ `RUNFAST-DEN-42`: màu đen, size 42,
đơn vị "đôi"). Mọi con số tồn kho ở các tính năng sau đều tính theo SKU. Danh mục dùng chung cho mọi kho.

**Why this priority**: Không có SKU thì không tạo được phiếu nhập, xuất. Cùng với kho, đây là dữ liệu nền.

**Independent Test**: Quản lý kho tạo sản phẩm với 2 SKU, sửa tên SKU, ngừng sử dụng một SKU; tìm kiếm theo mã và
tên ra đúng kết quả; Nhân viên kho xem được nhưng không sửa được.

**Acceptance Scenarios**:

1. **Given** Quản lý kho đã đăng nhập, **When** tạo sản phẩm "Giày chạy RunFast", **Then** sản phẩm xuất hiện trong
   danh mục và chưa có SKU nào.
2. **Given** sản phẩm đã có, **When** thêm SKU mã `runfast-den-42`, mô tả biến thể "Đen, size 42", đơn vị "đôi",
   **Then** SKU được lưu với mã viết hoa `RUNFAST-DEN-42`.
3. **Given** đã có SKU `RUNFAST-DEN-42` (ở bất kỳ sản phẩm nào), **When** tạo SKU khác cùng mã, **Then** bị từ chối.
4. **Given** một SKU đang sử dụng, **When** Quản lý kho ngừng sử dụng nó, **Then** SKU hiện "Ngừng sử dụng", vẫn
   xem được, và có thể sử dụng lại.
5. **Given** Nhân viên kho, **When** xem danh mục, **Then** thấy sản phẩm và SKU nhưng không có thao tác thêm, sửa,
   và mọi yêu cầu thêm, sửa đều bị từ chối.
6. **Given** danh mục có nhiều SKU, **When** tìm "runfast 42", **Then** thấy các SKU có mã hoặc tên sản phẩm chứa
   các từ đó.

---

### User Story 4 - Quản lý kho quản lý nhà cung cấp (Priority: P2)

Quản lý kho lưu danh sách nhà cung cấp (tên, số điện thoại, địa chỉ) để dùng khi nhập hàng và đặt hàng ở các tính
năng sau. Nhà cung cấp không hợp tác nữa thì ngừng sử dụng, không xóa.

**Why this priority**: Phiếu nhập và đơn mua hàng cần nhà cung cấp, nhưng các tính năng đó làm sau; kho và SKU cần
có trước.

**Independent Test**: Quản lý kho tạo, sửa, ngừng sử dụng một nhà cung cấp; tìm theo tên hoặc số điện thoại.

**Acceptance Scenarios**:

1. **Given** Quản lý kho, **When** tạo nhà cung cấp với tên, số điện thoại, địa chỉ, **Then** nhà cung cấp xuất hiện
   trong danh sách.
2. **Given** số điện thoại có chữ cái, **When** lưu, **Then** báo lỗi ngay dưới ô số điện thoại.
3. **Given** một nhà cung cấp, **When** Quản lý kho ngừng sử dụng, **Then** nhà cung cấp hiện "Ngừng sử dụng" và
   vẫn xem được.
4. **Given** Admin hoặc Nhân viên kho, **When** cố thêm hoặc sửa nhà cung cấp, **Then** bị từ chối; cả hai vẫn xem
   được danh sách.

---

### User Story 5 - Quản lý và Nhân viên xem kho của mình (Priority: P2)

Quản lý kho và Nhân viên kho mở trang "Kho của tôi" để biết mình phụ trách những kho nào và ai cùng làm ở kho đó.

**Why this priority**: Giúp người dùng biết phạm vi của mình; các màn hình nhập, xuất sau này sẽ dùng danh sách kho
này để chọn kho.

**Independent Test**: Nhân viên được phân 2 kho thấy đúng 2 kho kèm danh sách người cùng kho; không thấy kho khác.

**Acceptance Scenarios**:

1. **Given** Quản lý kho được phân kho A, **When** mở "Kho của tôi", **Then** thấy kho A với mã, tên, địa chỉ,
   trạng thái và danh sách người được phân (họ tên, vai trò).
2. **Given** người được phân vào một kho đã ngừng hoạt động, **When** mở "Kho của tôi", **Then** vẫn thấy kho đó,
   có nhãn "Ngừng hoạt động".

---

### Edge Cases

- Admin phân cùng một người vào cùng một kho hai lần: lần hai không tạo thêm bản ghi và không báo lỗi.
- Gỡ một người khỏi kho mà người đó không được phân: không thay đổi gì.
- Phân một tài khoản đang bị khóa vào kho: được phép (chuẩn bị trước khi mở khóa); người đó vẫn không đăng nhập được.
- Đổi vai trò của một người từ Quản lý kho sang Nhân viên kho (tính năng 1): các kho đã phân giữ nguyên.
- Kho ngừng hoạt động: không nhận chứng từ mới ở các tính năng sau; người được phân vẫn xem được dữ liệu cũ.
- Admin cho ngừng một kho còn hàng hoặc còn phiếu chưa xong: bị từ chối, thông báo nói rõ còn gì cần xử lý trước.
- Hai Quản lý kho cùng lúc tạo SKU trùng mã: chỉ một người thành công, người kia nhận lỗi mã đã dùng.
- Hai Quản lý kho cùng sửa một sản phẩm: lần lưu sau bị từ chối nếu dữ liệu đã đổi kể từ lúc mở, và được báo tải
  lại để xem bản mới.
- Mã SKU và mã kho nhập có khoảng trắng hai đầu hoặc chữ thường: được bỏ khoảng trắng và đổi thành chữ hoa trước khi
  kiểm tra trùng.
- SKU thuộc sản phẩm đã ngừng sử dụng: cả SKU cũng coi như ngừng sử dụng cho chứng từ mới.
- Quản lý kho chưa được phân vào kho nào vẫn quản lý được danh mục (danh mục dùng chung).
- Danh mục có hàng nghìn SKU: danh sách chia trang và tìm kiếm vẫn nhanh.

## Requirements *(mandatory)*

### Functional Requirements

**Kho**

- **FR-001**: Admin MUST tạo được kho với mã, tên, địa chỉ. Mã kho MUST duy nhất không phân biệt hoa thường, được
  lưu dạng chữ hoa, chỉ gồm chữ cái không dấu, chữ số và dấu gạch ngang, dài 2 đến 20 ký tự.
- **FR-002**: Mã kho MUST NOT sửa được sau khi tạo. Tên (1 đến 100 ký tự) và địa chỉ (1 đến 255 ký tự) MUST sửa
  được.
- **FR-003**: Admin MUST cho được kho ngừng hoạt động và hoạt động lại. Kho MUST NOT xóa được.
- **FR-003a**: Cho kho ngừng hoạt động MUST bị từ chối, kèm lý do, khi kho còn tồn kho khác 0 ở bất kỳ SKU nào,
  còn phiếu ở trạng thái nháp, hoặc còn phiếu chuyển kho đang chuyển đến hay đi khỏi kho. Trong tính năng này chưa
  có tồn kho và phiếu nên mọi kho đều cho ngừng được; các tính năng 3 và 4 bổ sung các điều kiện kiểm tra.
- **FR-004**: Kho ngừng hoạt động MUST NOT nhận chứng từ mới ở các tính năng sau; dữ liệu cũ và người được phân giữ
  nguyên.
- **FR-005**: Chỉ Admin MUST tạo, sửa, đổi trạng thái kho.

**Phân người vào kho**

- **FR-006**: Admin MUST phân được tài khoản Quản lý kho hoặc Nhân viên kho vào một hoặc nhiều kho, và gỡ khỏi kho.
- **FR-007**: Tài khoản Admin MUST NOT được phân vào kho.
- **FR-008**: Phân lại một người đã được phân, hoặc gỡ một người không được phân, MUST không thay đổi gì và không
  báo lỗi.
- **FR-009**: Quản lý kho và Nhân viên kho MUST chỉ đọc và thao tác được dữ liệu gắn với kho của các kho mình được
  phân; quyền này MUST kiểm tra ở server cho mọi yêu cầu, không dựa vào giao diện.
- **FR-010**: Yêu cầu vào một kho không được phân MUST bị từ chối với cùng một thông báo, dù kho đó có tồn tại hay
  không, để người dùng không dò được mã kho khác.
- **FR-011**: Gỡ một người khỏi kho MUST có hiệu lực ngay từ yêu cầu tiếp theo của người đó, không phải chờ phiên
  đăng nhập hết hạn.
- **FR-012**: Admin MUST xem được mọi kho và người được phân vào từng kho; MUST xem được các kho của một người từ
  trang chi tiết tài khoản.
- **FR-013**: Hệ thống MUST ghi vào Nhật ký bảo mật (tính năng 1) mỗi lần phân và gỡ người khỏi kho: người làm,
  người bị tác động, kho, thời điểm. Admin lọc được các sự kiện này theo người dùng.
- **FR-014**: Quản lý kho và Nhân viên kho MUST xem được danh sách kho của mình, gồm người được phân ở từng kho (họ
  tên, vai trò); MUST NOT thấy email hay thông tin khác của người cùng kho.

**Sản phẩm và SKU**

- **FR-015**: Quản lý kho MUST thêm, sửa được sản phẩm: tên (1 đến 150 ký tự, bắt buộc), mô tả (tối đa 1000 ký tự,
  không bắt buộc).
- **FR-016**: Quản lý kho MUST thêm được SKU cho một sản phẩm: mã SKU, mô tả biến thể (1 đến 100 ký tự, ví dụ
  "Đen, size 42"), đơn vị tính (1 đến 20 ký tự, ví dụ "đôi", "cái", "thùng").
- **FR-017**: Mã SKU MUST duy nhất trên toàn hệ thống không phân biệt hoa thường, lưu dạng chữ hoa, chỉ gồm chữ cái
  không dấu, chữ số và dấu gạch ngang, dài 3 đến 40 ký tự.
- **FR-018**: Mã SKU MUST sửa được khi SKU chưa xuất hiện trên chứng từ nào, và MUST NOT sửa được khi đã có chứng từ.
  Đơn vị tính tuân theo cùng quy tắc. Mô tả biến thể luôn sửa được.
- **FR-019**: SKU MUST NOT chuyển sang sản phẩm khác sau khi tạo.
- **FR-020**: SKU chưa xuất hiện trên chứng từ nào MUST xóa được; SKU đã có chứng từ MUST NOT xóa được, chỉ ngừng sử
  dụng. Sau khi xóa, mã SKU MUST dùng lại được cho SKU mới. Sản phẩm MUST xóa được khi chưa có SKU nào.
- **FR-021**: Quản lý kho MUST ngừng sử dụng và sử dụng lại được sản phẩm và SKU. Ngừng sử dụng sản phẩm MUST làm mọi
  SKU của nó không dùng được cho chứng từ mới. SKU hoặc sản phẩm ngừng sử dụng MUST vẫn hiện trong lịch sử và báo cáo.
- **FR-022**: Mọi vai trò MUST xem được danh mục sản phẩm và SKU; chỉ Quản lý kho MUST thêm, sửa, xóa, đổi trạng thái.
  Quyền này không phụ thuộc việc Quản lý kho được phân vào kho nào.
- **FR-023**: Danh mục MUST tìm được theo mã SKU, tên sản phẩm và mô tả biến thể (không phân biệt hoa thường, không
  dấu tiếng Việt), lọc được theo trạng thái, và chia trang.

**Nhà cung cấp**

- **FR-024**: Quản lý kho MUST thêm, sửa được nhà cung cấp: tên (1 đến 150 ký tự, bắt buộc), số điện thoại (bắt
  buộc, 8 đến 15 chữ số, cho phép dấu `+` ở đầu, khoảng trắng, dấu chấm và gạch ngang để phân cách), địa chỉ (tối đa
  255 ký tự, không bắt buộc).
- **FR-025**: Nhà cung cấp MUST NOT xóa được; Quản lý kho MUST ngừng sử dụng và sử dụng lại được. Nhà cung cấp ngừng
  sử dụng MUST NOT chọn được cho chứng từ và đơn mua hàng mới.
- **FR-026**: Mọi vai trò MUST xem và tìm được nhà cung cấp theo tên hoặc số điện thoại; chỉ Quản lý kho MUST thêm,
  sửa, đổi trạng thái.

**Chung**

- **FR-027**: Mỗi kho, sản phẩm, SKU, nhà cung cấp MUST ghi người tạo, thời điểm tạo, người sửa gần nhất và thời
  điểm sửa gần nhất; các thông tin này xem được trên trang chi tiết.
- **FR-028**: Khi hai người cùng sửa một bản ghi, lần lưu dựa trên dữ liệu cũ MUST bị từ chối và người dùng được báo
  tải lại.
- **FR-029**: Mọi lỗi nhập liệu MUST báo ở đúng ô bị sai, bằng tiếng Việt.

### Key Entities

- **Kho**: mã (duy nhất, không đổi), tên, địa chỉ, trạng thái (đang hoạt động / ngừng hoạt động), người tạo, người
  sửa và thời điểm.
- **Phân công kho**: một người dùng (Quản lý kho hoặc Nhân viên kho) gắn với một kho; mỗi cặp người–kho có tối đa một
  bản ghi; thời điểm phân, người phân.
- **Sản phẩm**: tên, mô tả, trạng thái (đang sử dụng / ngừng sử dụng); có nhiều SKU.
- **SKU**: mã (duy nhất), thuộc đúng một sản phẩm, mô tả biến thể, đơn vị tính, trạng thái; là đơn vị tính tồn kho
  ở mọi tính năng sau.
- **Nhà cung cấp**: tên, số điện thoại, địa chỉ, trạng thái.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% yêu cầu của Quản lý kho và Nhân viên kho vào kho không được phân bị từ chối, đo trên mọi chức năng
  gắn với kho của tính năng này và kiểm lại ở mỗi tính năng sau.
- **SC-002**: Sau khi Admin gỡ một người khỏi kho, yêu cầu tiếp theo của người đó vào kho đó bị từ chối (không có độ
  trễ).
- **SC-003**: Quản lý kho thêm xong một sản phẩm kèm 3 SKU trong dưới 2 phút.
- **SC-004**: Với 10.000 SKU trong danh mục, tìm kiếm trả kết quả trong dưới 1 giây.
- **SC-005**: Không thể có hai SKU, hai kho trùng mã, kể cả khi hai người tạo cùng lúc.
- **SC-006**: Admin trả lời được câu hỏi "người này đang ở những kho nào, ai đã phân và lúc nào" trong dưới 1 phút.

## Assumptions

- Danh mục sản phẩm, SKU và nhà cung cấp dùng chung cho mọi kho (`docs/bai-toan.md` mục 3); bất kỳ Quản lý kho nào
  cũng sửa được toàn bộ danh mục, kể cả khi chưa được phân vào kho nào.
- Admin chỉ xem danh mục, không sửa (tính năng 1, FR-028: Admin chỉ quản trị tài khoản, kho, phân người vào kho).
- Chứng từ chưa tồn tại trong tính năng này; các quy tắc "đã có chứng từ" ở FR-018, FR-020 được định nghĩa ở đây và
  được các tính năng 3 trở đi kiểm. Trong tính năng này mọi SKU đều coi như chưa có chứng từ.
- Số lượng hàng luôn là số nguyên; đơn vị tính chỉ để hiển thị, không quy đổi giữa các đơn vị.
- Không có giá, mã vạch, lô, hạn sử dụng, vị trí trong kho, hình ảnh sản phẩm (`docs/bai-toan.md` mục 8).
- Không có nhóm hay ngành hàng cho sản phẩm ở phiên bản này; tìm kiếm theo tên và mã là đủ.
- Biến thể SKU là mô tả tự do; báo cáo không lọc được theo từng thuộc tính như màu hay size, chỉ tìm theo chữ.
- Tên nhà cung cấp và số điện thoại không bắt buộc duy nhất (một nhà cung cấp có thể có nhiều chi nhánh dùng chung
  tổng đài); hệ thống không chặn trùng.
- Mức tối thiểu, số lượng đề xuất nhập và nhà cung cấp mặc định của từng SKU ở từng kho thuộc tính năng 5.
- Từ chối khi vào kho không được phân dùng cùng mã lỗi "không có quyền" như tính năng 1.
