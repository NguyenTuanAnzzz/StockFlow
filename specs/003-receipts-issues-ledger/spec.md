# Feature Specification: Nhập kho, xuất kho và thẻ kho

**Feature Branch**: `003-receipts-issues-ledger`

**Created**: 2026-12-22

**Status**: Draft

**Input**: User description: "Tính năng 3 trong docs/bai-toan.md: nhập kho, xuất kho, thẻ kho (theo đúng phạm vi và quy
tắc nghiệp vụ trong tài liệu đó; không xử lý tiền)"

## Clarifications

### Session 2026-12-22

- Q: Hàng đã có sẵn trong kho trước khi dùng hệ thống thì ghi vào bằng cách nào? → A: Phiếu nhập có thêm loại "Tồn ban
  đầu", không cần chọn nhà cung cấp.
- Q: Nhân viên có được sửa và xác nhận phiếu nháp do Nhân viên khác cùng kho tạo không? → A: Được; phiếu ghi rõ ai tạo, ai
  sửa gần nhất, ai xác nhận.
- Q: Phiếu nháp không cần nữa thì xử lý thế nào? → A: Có cả hai: hủy thì phiếu còn lưu để tra cứu, xóa thì bỏ hẳn.
- Q: SKU đã ngừng sử dụng nhưng trong kho còn hàng thì xuất hết bằng cách nào? → A: Quản lý kho cho SKU sử dụng lại trước
  rồi Nhân viên mới xuất; SKU ngừng sử dụng không nhập, xuất mới được.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Nhân viên nhập hàng vào kho (Priority: P1)

Hàng từ nhà cung cấp về tới kho. Nhân viên kho tạo phiếu nhập ghi kho, nhà cung cấp, ngày và danh sách SKU kèm số
lượng. Trong lúc đếm hàng, phiếu ở trạng thái nháp và sửa được. Đếm xong, Nhân viên xác nhận phiếu; lúc đó tồn kho mới
tăng và thẻ kho có dòng mới.

**Why this priority**: Không có hàng nhập thì không có tồn kho để xuất hay theo dõi. Đây là nguồn của mọi con số tồn.

**Independent Test**: Nhân viên được phân vào kho A tạo phiếu nhập 2 SKU, xác nhận; tồn kho của 2 SKU ở kho A tăng đúng
số lượng, mỗi SKU có một dòng thẻ kho.

**Acceptance Scenarios**:

1. **Given** Nhân viên được phân vào kho `HN01`, **When** tạo phiếu nhập cho `HN01` với nhà cung cấp và SKU
   `RUNFAST-DEN-42` số lượng 20, **Then** phiếu được lưu ở trạng thái "Nháp", có số phiếu, và tồn kho chưa đổi.
2. **Given** phiếu nháp ở trên và tồn kho hiện tại của SKU là 5, **When** Nhân viên xác nhận, **Then** phiếu thành "Đã
   xác nhận", tồn kho thành 25, thẻ kho có một dòng +20 với tồn sau thay đổi là 25.
3. **Given** phiếu đã xác nhận, **When** ai đó cố sửa, xóa hoặc hủy, **Then** bị từ chối.
4. **Given** phiếu nháp chưa có dòng hàng nào, **When** xác nhận, **Then** bị từ chối và phiếu vẫn là nháp.
5. **Given** Quản lý kho hoặc Admin, **When** cố tạo hoặc xác nhận phiếu nhập, **Then** bị từ chối; cả hai vẫn xem được
   phiếu trong phạm vi của mình.
6. **Given** kho đã có sẵn 30 cái của một SKU trước khi dùng hệ thống và SKU chưa có biến động nào ở kho, **When** Nhân viên
   lập phiếu nhập loại "Tồn ban đầu" 30 cái và xác nhận, **Then** tồn kho là 30 mà không phải chọn nhà cung cấp, và thẻ kho
   cho biết dòng đó là tồn ban đầu.
7. **Given** phiếu nháp do Nhân viên khác cùng kho tạo, **When** Nhân viên sửa rồi xác nhận, **Then** được phép, và phiếu hiện
   đúng người tạo, người sửa gần nhất, người xác nhận.

---

### User Story 2 - Nhân viên xuất hàng khỏi kho (Priority: P1)

Nhân viên kho tạo phiếu xuất ghi kho, lý do (giao khách, dùng nội bộ, hàng hỏng, lý do khác), ngày và danh sách SKU kèm
số lượng. Khi xác nhận, tồn kho giảm. Không đủ hàng thì phiếu không được xác nhận, nên tồn kho không bao giờ âm.

**Why this priority**: Cùng với nhập kho, đây là việc hằng ngày của kho và là nơi dễ sai số nhất khi nhiều người cùng làm.

**Independent Test**: Với SKU còn 10 ở kho A, xuất 4 thì tồn còn 6; xuất tiếp 7 thì bị từ chối và tồn vẫn là 6.

**Acceptance Scenarios**:

1. **Given** tồn kho của SKU là 10, **When** xác nhận phiếu xuất 4, **Then** tồn kho còn 6 và thẻ kho có dòng -4 với tồn
   sau thay đổi là 6.
2. **Given** phiếu xuất nháp tạo lúc còn đủ hàng, **When** xác nhận lúc hàng không còn đủ, **Then** bị từ chối, phiếu
   vẫn là nháp, và thông báo nêu từng SKU thiếu kèm số cần xuất và số còn lại.
3. **Given** phiếu xuất có 3 SKU trong đó 1 SKU không đủ hàng, **When** xác nhận, **Then** không SKU nào bị trừ.
4. **Given** một SKU còn đúng 1 cái, **When** hai Nhân viên cùng lúc xác nhận hai phiếu xuất khác nhau, mỗi phiếu 1 cái,
   **Then** đúng một phiếu được xác nhận, phiếu kia bị từ chối vì không đủ hàng, tồn kho là 0.
5. **Given** một phiếu xuất nháp, **When** bấm xác nhận 2 lần liên tiếp, **Then** tồn kho chỉ bị trừ một lần.
6. **Given** lý do là "Lý do khác", **When** lưu mà không ghi chú, **Then** báo lỗi ngay dưới ô ghi chú.

---

### User Story 3 - Xem tồn kho hiện tại (Priority: P1)

Mọi người mở trang tồn kho để biết mỗi SKU còn bao nhiêu ở mỗi kho mình được xem, không cần gọi điện hỏi từng kho.

**Why this priority**: Đây là câu hỏi đầu tiên hệ thống phải trả lời. Nhân viên cũng cần con số này khi lập phiếu xuất.

**Independent Test**: Sau vài phiếu nhập và xuất đã xác nhận ở 2 kho, người được phân vào một kho chỉ thấy tồn của kho đó,
Admin thấy tồn của cả hai kho; các con số khớp với phiếu.

**Acceptance Scenarios**:

1. **Given** Quản lý kho được phân kho A và B, **When** mở trang tồn kho, **Then** thấy tồn từng SKU ở kho A và kho B,
   không thấy kho C.
2. **Given** Admin, **When** mở trang tồn kho, **Then** xem được tồn ở mọi kho.
3. **Given** danh sách tồn kho, **When** tìm "runfast 42" hoặc lọc theo kho, **Then** chỉ còn các dòng phù hợp.
4. **Given** bất kỳ ai, **When** xem tồn kho, **Then** không có cách nào sửa trực tiếp con số.

---

### User Story 4 - Tra thẻ kho của một SKU (Priority: P1)

Khi số liệu có gì lạ, Quản lý kho mở thẻ kho của một SKU ở một kho để xem từng lần tăng giảm: bao nhiêu, còn lại bao
nhiêu, theo phiếu nào, ai xác nhận, lúc nào.

**Why this priority**: Truy được nguyên nhân mỗi thay đổi là một trong các mục tiêu chính của dự án. Không có thẻ kho thì
con số tồn kho không giải thích được.

**Independent Test**: Sau 3 phiếu nhập và xuất của cùng một SKU, thẻ kho có đúng 3 dòng, tồn sau mỗi dòng nối tiếp nhau,
và dòng cuối bằng tồn kho hiện tại.

**Acceptance Scenarios**:

1. **Given** một SKU đã có nhập 20, xuất 4, xuất 6, **When** mở thẻ kho, **Then** thấy 3 dòng với tồn sau thay đổi lần
   lượt 20, 16, 10, mỗi dòng có số phiếu, người xác nhận và thời điểm.
2. **Given** một dòng thẻ kho, **When** bấm vào số phiếu, **Then** mở đúng phiếu gốc.
3. **Given** thẻ kho có nhiều tháng dữ liệu, **When** chọn khoảng ngày, **Then** chỉ thấy các dòng trong khoảng đó kèm tồn
   đầu kỳ và tồn cuối kỳ của khoảng.
4. **Given** người không được phân vào kho đó, **When** yêu cầu xem thẻ kho, **Then** bị từ chối.
5. **Given** bất kỳ ai, **When** cố sửa hoặc xóa một dòng thẻ kho, **Then** không thực hiện được.

---

### User Story 5 - Sửa sai bằng phiếu bù (Priority: P2)

Nhân viên phát hiện phiếu đã xác nhận bị ghi sai, ví dụ nhập 20 nhưng thực tế chỉ có 18. Phiếu cũ không sửa được. Từ phiếu
đó, Nhân viên tạo phiếu bù theo chiều ngược lại, chọn SKU và số lượng cần bù rồi xác nhận. Cả hai phiếu trỏ tới nhau.

**Why this priority**: Sai sót chắc chắn xảy ra, nhưng quy trình này chỉ có ý nghĩa khi nhập và xuất đã chạy.

**Independent Test**: Xác nhận phiếu nhập 20, tạo phiếu bù 2, xác nhận; tồn còn 18, thẻ kho có dòng +20 và dòng -2, phiếu
nhập ban đầu không đổi.

**Acceptance Scenarios**:

1. **Given** phiếu nhập đã xác nhận với 20 cái, **When** tạo phiếu bù 2 cái và xác nhận, **Then** tồn kho giảm 2 và phiếu
   nhập gốc hiện liên kết tới phiếu bù.
2. **Given** phiếu xuất đã xác nhận với 5 cái, **When** tạo phiếu bù 1 cái và xác nhận, **Then** tồn kho tăng 1 mà không
   phải chọn nhà cung cấp.
3. **Given** phiếu nhập 20 đã được bù 2, **When** tạo phiếu bù thêm 19, **Then** xác nhận bị từ chối vì tổng bù vượt số
   lượng gốc.
4. **Given** hàng của phiếu nhập đã xuất gần hết, **When** xác nhận phiếu bù làm tồn kho âm, **Then** bị từ chối vì không
   đủ hàng.

---

### User Story 6 - Tìm và theo dõi phiếu (Priority: P2)

Nhân viên tìm lại phiếu nháp để làm tiếp hoặc bỏ đi; Quản lý kho và Admin xem các phiếu đã nhập, xuất ở kho trong phạm vi
của mình.

**Why this priority**: Cần cho việc hằng ngày khi số phiếu tăng, nhưng nhập và xuất vẫn chạy được khi chưa có bộ lọc.

**Independent Test**: Có 30 phiếu ở nhiều trạng thái; lọc theo kho, trạng thái, khoảng ngày và tìm theo số phiếu ra đúng
kết quả.

**Acceptance Scenarios**:

1. **Given** nhiều phiếu, **When** lọc trạng thái "Nháp" ở kho `HN01`, **Then** chỉ thấy phiếu nháp của `HN01`.
2. **Given** một phiếu nháp không cần nữa, **When** Nhân viên hủy, **Then** phiếu thành "Đã hủy", vẫn xem được, không sửa
   hay xác nhận được nữa, tồn kho không đổi.
3. **Given** một phiếu nháp tạo nhầm, **When** Nhân viên xóa, **Then** phiếu biến mất khỏi danh sách, tồn kho không đổi.
4. **Given** Nhân viên kho A, **When** mở hoặc xác nhận phiếu của kho B, **Then** bị từ chối.

---

### Edge Cases

- Hai Nhân viên cùng xác nhận một phiếu: chỉ một lần có hiệu lực; người thứ hai thấy phiếu đã được xác nhận bởi ai.
- Người thứ nhất đang xem phiếu nháp, người thứ hai sửa số lượng, rồi người thứ nhất xác nhận: bị từ chối và được báo tải
  lại, để không ai xác nhận nội dung mình chưa thấy.
- Vừa xác nhận vừa có người hủy hoặc xóa cùng phiếu: chỉ một thao tác thành công.
- Hai phiếu có cùng các SKU nhưng khác thứ tự dòng được xác nhận cùng lúc: cả hai hoàn tất hoặc bị từ chối rõ ràng, không
  bị treo.
- Lỗi xảy ra giữa lúc xác nhận: không dòng nào có hiệu lực, phiếu vẫn là nháp.
- SKU hoặc sản phẩm bị ngừng sử dụng sau khi tạo phiếu nháp: xác nhận bị từ chối, nêu SKU nào. Nhà cung cấp bị ngừng sử
  dụng sau khi tạo phiếu nhập nháp: cũng bị từ chối.
- SKU ngừng sử dụng khi còn tồn: tồn kho và thẻ kho vẫn xem được; muốn xuất hết thì Quản lý kho cho sử dụng lại trước.
- Hai phiếu "Tồn ban đầu" cho cùng SKU ở cùng kho được xác nhận cùng lúc: chỉ một phiếu thành công.
- Phiếu "Tồn ban đầu" nháp có SKU mà phiếu khác vừa làm phát sinh biến động: xác nhận bị từ chối, nêu SKU nào.
- Phiếu bù cho SKU hoặc nhà cung cấp đã ngừng sử dụng: vẫn được phép, để sửa được sai sót cũ.
- Nhân viên bị gỡ khỏi kho khi còn phiếu nháp: mất quyền ngay với phiếu đó; Nhân viên khác của kho làm tiếp được. Kho
  không còn Nhân viên nào thì phiếu nháp chờ tới khi Admin phân người mới.
- Admin cho kho ngừng hoạt động khi còn tồn hoặc còn phiếu nháp: bị từ chối và nêu lý do (ví dụ "còn 3 phiếu nháp"). Tạo
  phiếu đúng lúc kho đang được cho ngừng: không thể có phiếu nháp mới ở kho đã ngừng.
- Ngày trên phiếu là ngày cũ: thẻ kho vẫn xếp theo thời điểm xác nhận, nên tồn sau thay đổi của các dòng trước không đổi.
- Cùng một SKU được thêm hai lần vào một phiếu: bị từ chối, báo ở dòng trùng.
- Số lượng bằng 0, âm, lẻ thập phân hoặc quá lớn: báo lỗi ở đúng dòng.

## Requirements *(mandatory)*

### Functional Requirements

**Phiếu nói chung**

- **FR-001**: Nhân viên kho MUST tạo, sửa, xác nhận, hủy và xóa được phiếu nhập, phiếu xuất ở các kho mình được phân. Mọi
  Nhân viên của kho MUST làm tiếp được phiếu nháp do Nhân viên khác cùng kho tạo.
- **FR-002**: Quản lý kho và Admin MUST NOT tạo, sửa, xác nhận, hủy hay xóa phiếu. Quản lý kho MUST xem được phiếu của các
  kho mình được phân; Admin MUST xem được phiếu của mọi kho.
- **FR-003**: Quyền theo kho MUST kiểm tra ở server cho mọi yêu cầu, theo cùng quy tắc với tính năng 2 (FR-009 đến
  FR-011). Yêu cầu vào phiếu của kho không được phân MUST bị từ chối với cùng một thông báo, dù phiếu có tồn tại hay không.
- **FR-004**: Mỗi phiếu MUST có một số phiếu do hệ thống sinh, duy nhất, không đổi và phân biệt được phiếu nhập với phiếu
  xuất. Số phiếu của phiếu đã xóa MUST NOT dùng lại.
- **FR-005**: Phiếu MUST có đúng một trong ba trạng thái: Nháp, Đã xác nhận, Đã hủy. Chỉ cho phép chuyển từ Nháp sang Đã
  xác nhận hoặc từ Nháp sang Đã hủy; mọi chuyển đổi khác MUST bị từ chối.
- **FR-006**: Phiếu Nháp MUST sửa và xóa được, và MUST NOT ảnh hưởng tồn kho. Kho của phiếu MUST NOT đổi được sau khi tạo.
- **FR-007**: Phiếu Đã xác nhận và Đã hủy MUST NOT sửa hoặc xóa được.
- **FR-008**: Mỗi dòng phiếu gồm một SKU và số lượng là số nguyên từ 1 đến 1.000.000. Một SKU MUST NOT xuất hiện hai lần
  trong cùng phiếu. Phiếu có tối đa 200 dòng; phiếu nháp được phép chưa có dòng nào.
- **FR-009**: Ngày trên phiếu MUST mặc định là hôm nay, được chọn ngày trong quá khứ và MUST NOT là ngày trong tương lai.
- **FR-010**: Phiếu MUST có ô ghi chú không bắt buộc, tối đa 500 ký tự, trừ các trường hợp bắt buộc ở FR-017 và
  FR-029.
- **FR-011**: Phiếu mới MUST NOT tạo được cho kho ngừng hoạt động, SKU hoặc sản phẩm ngừng sử dụng, nhà cung cấp ngừng sử
  dụng. Các điều kiện này MUST được kiểm lại lúc xác nhận. Phiếu bù được miễn điều kiện về SKU, sản phẩm và nhà cung cấp.
- **FR-012**: Mỗi phiếu MUST ghi người tạo, người sửa gần nhất, người xác nhận hoặc người hủy, và thời điểm của từng việc.
- **FR-013**: Mọi người có quyền xem MUST tìm được phiếu theo số phiếu, lọc theo loại phiếu, kho, trạng thái và khoảng ngày
  trên phiếu; danh sách chia trang, mới nhất trước.

**Phiếu nhập**

- **FR-014**: Phiếu nhập MUST có loại, kho, ngày và danh sách dòng hàng. Loại do Nhân viên chọn là "Nhập từ nhà cung cấp"
  (mặc định) hoặc "Tồn ban đầu"; phiếu bù cho phiếu xuất mang loại do hệ thống đặt (FR-025). Nhà cung cấp MUST bắt buộc với
  loại "Nhập từ nhà cung cấp", và MUST NOT có ở hai loại còn lại.
- **FR-014a**: Phiếu "Tồn ban đầu" MUST chỉ xác nhận được khi mọi SKU trên phiếu chưa có dòng thẻ kho nào ở kho đó. Nếu
  không, MUST bị từ chối và nêu các SKU đã có biến động.
- **FR-015**: Xác nhận phiếu nhập MUST làm tồn kho của từng SKU ở kho đó tăng đúng số lượng trên phiếu.

**Phiếu xuất**

- **FR-016**: Phiếu xuất MUST có kho, lý do, ngày và danh sách dòng hàng. Lý do do Nhân viên chọn là một trong: Giao khách, Dùng
  nội bộ, Hàng hỏng, Lý do khác. Riêng phiếu bù mang lý do do hệ thống đặt (FR-025).
- **FR-017**: Khi lý do là "Lý do khác", ghi chú MUST bắt buộc.
- **FR-018**: Xác nhận phiếu xuất MUST làm tồn kho của từng SKU ở kho đó giảm đúng số lượng trên phiếu, và MUST bị từ chối
  nếu có SKU không đủ hàng tại thời điểm xác nhận. Thông báo MUST nêu mọi SKU thiếu, số cần xuất và số còn lại.
- **FR-019**: Khi lập phiếu xuất, giao diện MUST hiện tồn hiện tại của từng SKU ở kho đó để tham khảo. Phiếu nháp MUST NOT
  giữ chỗ hàng, và được lưu với số lượng lớn hơn tồn hiện tại.

**Xác nhận phiếu**

- **FR-020**: Xác nhận MUST có hiệu lực với toàn bộ phiếu hoặc không có hiệu lực gì. Phiếu MUST có ít nhất một dòng.
- **FR-021**: Xác nhận cùng một phiếu nhiều lần, kể cả cùng lúc, MUST chỉ thay đổi tồn kho một lần.
- **FR-022**: Tồn kho MUST NOT âm trong mọi trường hợp, kể cả khi nhiều người xác nhận cùng lúc.
- **FR-023**: Sửa hoặc xác nhận một phiếu nháp dựa trên bản đã cũ MUST bị từ chối và người dùng được báo tải lại.
- **FR-024**: Trước khi xác nhận, giao diện MUST hỏi lại và nói rõ phiếu đã xác nhận thì không sửa được.

**Phiếu bù**

- **FR-025**: Từ một phiếu nhập đã xác nhận, Nhân viên của kho MUST tạo được phiếu bù dạng phiếu xuất; từ một phiếu xuất đã
  xác nhận, tạo được phiếu bù dạng phiếu nhập. Phiếu bù cùng kho với phiếu gốc và mang lý do "Bù phiếu sai" do hệ thống đặt.
- **FR-026**: Phiếu bù MUST chỉ chứa SKU có trên phiếu gốc. Với mỗi SKU, tổng số lượng của các phiếu bù đã xác nhận MUST
  NOT vượt số lượng trên phiếu gốc, kể cả khi nhiều phiếu bù được xác nhận cùng lúc.
- **FR-027**: Phiếu bù MUST theo mọi quy tắc khác của phiếu: nháp trước, xác nhận mới có hiệu lực, không làm tồn kho âm.
- **FR-028**: Phiếu gốc và phiếu bù MUST hiện liên kết tới nhau. Phiếu bù MUST NOT dùng làm phiếu gốc cho phiếu bù khác.
- **FR-029**: Phiếu bù MUST có ghi chú nêu lý do sai.

**Tồn kho và thẻ kho**

- **FR-030**: Tồn kho MUST tính theo từng SKU ở từng kho, và MUST chỉ thay đổi khi một phiếu được xác nhận. Hệ thống MUST
  NOT có chức năng sửa trực tiếp tồn kho.
- **FR-031**: Mỗi dòng của phiếu được xác nhận MUST sinh đúng một dòng thẻ kho gồm: SKU, kho, số lượng tăng hoặc giảm, tồn
  sau thay đổi, phiếu gốc, người xác nhận, thời điểm xác nhận. Khi xem thẻ kho, mỗi dòng MUST cho biết loại phiếu nhập hoặc
  lý do xuất.
- **FR-032**: Dòng thẻ kho MUST NOT sửa hoặc xóa được.
- **FR-033**: Với mỗi SKU ở mỗi kho, tổng các dòng thẻ kho MUST luôn bằng tồn kho hiện tại, và tồn sau thay đổi của mỗi
  dòng MUST bằng tồn sau thay đổi của dòng trước cộng số lượng của dòng đó.
- **FR-034**: Quản lý kho và Nhân viên kho MUST xem được tồn kho và thẻ kho của các kho mình được phân; Admin MUST xem được
  của mọi kho.
- **FR-035**: Trang tồn kho MUST hiện mã SKU, tên sản phẩm, mô tả biến thể, đơn vị tính, kho và số tồn; tìm theo cùng cách
  với danh mục (tính năng 2, FR-023), lọc theo kho, chia trang. SKU từng có biến động mà nay tồn bằng 0 MUST vẫn hiện.
- **FR-036**: Thẻ kho MUST xếp theo thời điểm xác nhận, lọc được theo khoảng ngày xác nhận, hiện tồn đầu kỳ và tồn cuối kỳ
  của khoảng đã chọn, và mở được phiếu gốc từ mỗi dòng.

**Áp dụng quy tắc đã định nghĩa ở tính năng 2**

- **FR-037**: Cho kho ngừng hoạt động MUST bị từ chối, kèm lý do, khi kho còn tồn khác 0 ở bất kỳ SKU nào hoặc còn phiếu
  nháp (tính năng 2, FR-003a).
- **FR-038**: SKU có trên bất kỳ phiếu nào còn tồn tại, kể cả phiếu nháp và phiếu đã hủy, MUST được coi là đã có chứng từ:
  không xóa được, không sửa được mã và đơn vị tính (tính năng 2, FR-018 và FR-020).

**Chung**

- **FR-039**: Mọi lỗi nhập liệu MUST báo ở đúng ô hoặc đúng dòng bị sai, bằng tiếng Việt.

### Key Entities

- **Phiếu nhập**: số phiếu, loại (từ nhà cung cấp, tồn ban đầu, bù phiếu xuất), kho, nhà cung cấp nếu có, ngày, ghi chú,
  trạng thái, các dòng hàng, người và thời điểm của từng bước;
  có thể là phiếu bù của một phiếu xuất.
- **Phiếu xuất**: như phiếu nhập nhưng có lý do thay cho nhà cung cấp; có thể là phiếu bù của một phiếu nhập.
- **Dòng phiếu**: thuộc một phiếu, gồm một SKU và số lượng.
- **Tồn kho**: số lượng hiện tại của một SKU ở một kho; mỗi cặp SKU và kho có tối đa một con số, không âm.
- **Dòng thẻ kho**: một lần tồn kho thay đổi; gắn với SKU, kho, phiếu gốc, người xác nhận và thời điểm; không đổi sau khi
  ghi.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Nhân viên lập và xác nhận xong một phiếu nhập 5 SKU trong dưới 2 phút.
- **SC-002**: Khi 50 phiếu xuất cùng tranh 10 món cuối cùng của một SKU, mỗi phiếu 1 món, có đúng 10 phiếu được xác nhận và
  tồn kho bằng 0; lặp lại 20 lần đều đúng.
- **SC-003**: Sau 1.000 thao tác nhập, xuất, bù và hủy ngẫu nhiên, 100% cặp SKU và kho có tổng thẻ kho bằng tồn kho hiện tại
  và không có số âm.
- **SC-004**: 100% yêu cầu vào phiếu, tồn kho, thẻ kho của kho không được phân bị từ chối; 100% yêu cầu tạo hoặc xác nhận
  phiếu của Quản lý kho và Admin bị từ chối.
- **SC-005**: Quản lý kho tìm ra ai, lúc nào và phiếu nào làm một con số tồn kho thay đổi trong dưới 1 phút.
- **SC-006**: Với 10.000 SKU có tồn và 100.000 dòng thẻ kho, trang tồn kho và thẻ kho hiện kết quả trong dưới 1 giây.
- **SC-007**: Người dùng thấy kết quả xác nhận một phiếu 200 dòng trong dưới 2 giây.

## Assumptions

- Quản lý kho không tạo hay xác nhận phiếu, theo quyết định ở tính năng 1 (FR-026): tách người làm và người duyệt. Phiếu
  nhập, xuất không cần bước duyệt; Nhân viên tạo phiếu được tự xác nhận phiếu đó.
- "Hủy" giữ phiếu lại để tra cứu, "Xóa" bỏ hẳn phiếu tạo nhầm; cả hai chỉ dùng cho phiếu nháp. Tài liệu bài toán mục 5.3
  nhắc cả hai nên tính năng này có cả hai. Hủy không bắt buộc ghi lý do.
- Tài liệu bài toán (mục 5.4) yêu cầu phiếu nhập có nhà cung cấp. Có đúng hai ngoại lệ, vì hàng không đến từ nhà cung cấp
  nào: phiếu "Tồn ban đầu" và phiếu bù cho phiếu xuất.
- Bù sai một phiếu bù thì điều chỉnh bằng kiểm kê ở tính năng 6.
- "Tồn ban đầu" chỉ dùng làm biến động đầu tiên của một SKU ở một kho, để không thành đường tăng tồn kho tùy ý. Ghi thừa thì
  dùng phiếu bù; ghi thiếu thì điều chỉnh bằng kiểm kê ở tính năng 6.
- Phiếu nháp không giữ chỗ hàng: ai xác nhận trước thì được hàng trước.
- Tồn kho trên giao diện là số tại lúc tải trang; cập nhật tức thì không cần tải lại thuộc tính năng 8.
- Ngày và khoảng lọc tính theo giờ Việt Nam.
- Phiếu xuất không lưu thông tin khách hàng thành trường riêng; cần thì ghi vào ghi chú.
- Nhật ký bảo mật không ghi việc xác nhận phiếu, vì phiếu và thẻ kho đã lưu người làm và thời điểm.
- Ngoài phạm vi: chuyển kho (tính năng 4); mức tối thiểu, đề xuất nhập hàng, gắn phiếu nhập với đơn mua hàng (tính năng 5);
  kiểm kê (tính năng 6); tổng nhập, tổng xuất theo ngày, tháng (tính năng 7); in phiếu, xuất hoặc nhập file; giá và mọi thứ
  liên quan đến tiền; lô, hạn sử dụng, vị trí trong kho (`docs/bai-toan.md` mục 8).
- Phụ thuộc: tài khoản và vai trò (tính năng 1); kho, phân công kho, SKU, nhà cung cấp (tính năng 2).
