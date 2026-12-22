# Feature Specification: Chuyển kho

**Feature Branch**: `004-warehouse-transfers`

**Created**: 2026-12-22

**Status**: Draft

**Input**: User description: "Tính năng 4 trong docs/bai-toan.md: chuyển kho (theo đúng phạm vi và quy tắc nghiệp vụ trong
tài liệu đó; không xử lý tiền)"

## Clarifications

### Session 2026-12-22

- Q: Kho đi đã xác nhận xuất nhưng xe chưa đi, hoặc hàng phải quay về, thì đưa hàng về lại sổ kho đi bằng cách nào? → A: Kho đi
  nhận lại toàn bộ hàng khi phiếu còn đang chuyển, ghi lý do; phiếu thành "Đã trả về".
- Q: Khi kho đến nhận thiếu, Nhân viên ghi lý do hao hụt theo cách nào? → A: Chọn loại (Thất lạc, Hư hỏng, Kho đi giao thiếu, Lý do
  khác) kèm ghi chú; ghi chú bắt buộc với "Lý do khác".
- Q: Kho đến đã xác nhận nhận nhưng ghi sai số thực nhận thì sửa thế nào? → A: Điều chỉnh bằng kiểm kê ở tính năng 6; phiếu đã nhận
  không đổi.
- Q: Kho đến có thấy phiếu chuyển tới kho mình khi phiếu còn là nháp không? → A: Không, chỉ thấy từ lúc đang chuyển.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Kho đi lập phiếu và xác nhận xuất (Priority: P1)

Kho Đà Nẵng sắp hết một mẫu giày mà kho Hà Nội còn nhiều. Nhân viên kho Hà Nội lập phiếu chuyển ghi kho đi, kho đến và danh
sách SKU kèm số lượng. Khi hàng lên xe, Nhân viên xác nhận xuất: tồn kho Hà Nội giảm ngay và phiếu thành "Đang chuyển", nên
ai xem phiếu cũng biết số hàng đó đang trên đường chứ không mất.

**Why this priority**: Đây là bước mở đầu của mọi lần chuyển và là lúc tồn kho bắt đầu thay đổi.

**Independent Test**: SKU còn 10 ở kho A, lập phiếu chuyển 4 sang kho B rồi xác nhận xuất; tồn kho A còn 6, tồn kho B chưa
đổi, phiếu ở trạng thái "Đang chuyển" với 4 cái.

**Acceptance Scenarios**:

1. **Given** Nhân viên được phân vào `HN01`, **When** lập phiếu chuyển từ `HN01` đến `DN01` với `RUNFAST-DEN-42` số lượng 4,
   **Then** phiếu được lưu ở trạng thái "Nháp", có số phiếu, và tồn ở cả hai kho chưa đổi.
2. **Given** phiếu nháp ở trên và `HN01` còn 10, **When** xác nhận xuất, **Then** phiếu thành "Đang chuyển", tồn `HN01` còn
   6, thẻ kho `HN01` có dòng -4, tồn và thẻ kho `DN01` chưa đổi.
3. **Given** phiếu có 3 SKU trong đó 2 SKU không đủ hàng ở kho đi, **When** xác nhận xuất, **Then** bị từ chối, không SKU nào
   bị trừ, phiếu vẫn là nháp, thông báo nêu cả 2 SKU kèm số cần và số còn.
4. **Given** một SKU còn đúng 1 cái, **When** cùng lúc có người xác nhận phiếu xuất 1 cái và người khác xác nhận phiếu chuyển
   1 cái, **Then** đúng một phiếu thành công, tồn kho là 0.
5. **Given** một phiếu chuyển nháp, **When** bấm xác nhận xuất 2 lần liên tiếp, **Then** kho đi chỉ bị trừ một lần.
6. **Given** kho đến trùng kho đi, **When** lưu phiếu, **Then** báo lỗi ngay dưới ô kho đến.
7. **Given** Nhân viên chỉ được phân vào `DN01`, **When** cố lập hoặc xác nhận xuất phiếu có kho đi là `HN01`, **Then** bị từ
   chối.

---

### User Story 2 - Kho đến xác nhận nhận đủ hàng (Priority: P1)

Xe tới kho Đà Nẵng. Nhân viên kho đến mở phiếu đang chuyển tới kho mình, đếm hàng, thấy đủ và xác nhận nhận. Tồn kho Đà Nẵng
tăng đúng số đã chuyển, phiếu thành "Đã nhận".

**Why this priority**: Không có bước này thì hàng đi rồi không bao giờ đến trên sổ, đúng vấn đề mà dự án cần giải quyết.

**Independent Test**: Từ một phiếu đang chuyển 4 cái sang kho B, Nhân viên kho B nhận đủ; tồn kho B tăng 4, thẻ kho B có dòng
+4, phiếu ghi đúng người và thời điểm nhận.

**Acceptance Scenarios**:

1. **Given** phiếu đang chuyển 4 cái tới `DN01` và tồn `DN01` là 1, **When** Nhân viên `DN01` xác nhận nhận đủ, **Then** phiếu
   thành "Đã nhận", tồn `DN01` là 5, thẻ kho `DN01` có dòng +4 dẫn về phiếu chuyển.
2. **Given** phiếu đang chuyển, **When** mở form nhận hàng, **Then** số thực nhận của mỗi dòng đã điền sẵn bằng số đã chuyển.
3. **Given** phiếu đang chuyển, **When** hai Nhân viên kho đến cùng xác nhận nhận, **Then** kho đến chỉ được cộng một lần;
   người sau thấy phiếu đã được ai nhận.
4. **Given** Nhân viên chỉ thuộc kho đi, **When** cố xác nhận nhận, **Then** bị từ chối.
5. **Given** SKU chưa từng có ở kho đến, **When** nhận hàng, **Then** kho đến có tồn của SKU đó bằng số thực nhận.
6. **Given** phiếu còn là nháp, **When** cố xác nhận nhận, **Then** bị từ chối.

---

### User Story 3 - Kho đến nhận thiếu và ghi hao hụt (Priority: P1)

Kho đi chuyển 20 nhưng kho đến chỉ đếm được 18. Nhân viên kho đến ghi số thực nhận là 18 và chọn lý do thiếu. Kho đến tăng 18, còn 2
cái được ghi trên phiếu là hao hụt khi chuyển, nên tổng số hàng vẫn giải thích được.

**Why this priority**: Thiếu hàng dọc đường là lý do chính khiến sổ hai kho lệch nhau. Nếu chỉ nhận được đủ thì Nhân viên phải
ghi sai sự thật.

**Independent Test**: Chuyển 20, nhận 18 kèm lý do; kho đi giảm 20, kho đến tăng 18, phiếu ghi hao hụt 2 với lý do và người ghi.

**Acceptance Scenarios**:

1. **Given** phiếu đang chuyển 20 cái, **When** ghi thực nhận 18, chọn "Hư hỏng", ghi chú "Rách thùng, ướt 2 đôi" và xác nhận,
   **Then** kho đến tăng 18, dòng hàng ghi hao hụt 2 với đúng lý do và ghi chú.
2. **Given** thực nhận ít hơn số chuyển mà chưa chọn lý do, hoặc chọn "Lý do khác" mà không ghi chú, **When** xác nhận nhận,
   **Then** báo lỗi ở đúng dòng đó, phiếu vẫn là "Đang chuyển".
3. **Given** một dòng chuyển 20, **When** ghi thực nhận 21, **Then** báo lỗi ở đúng dòng đó.
4. **Given** cả xe bị mất, **When** ghi thực nhận 0 ở mọi dòng kèm lý do, **Then** phiếu thành "Đã nhận", kho đến không đổi, hao
   hụt bằng toàn bộ số đã chuyển.
5. **Given** có thiếu hàng, **When** bấm xác nhận nhận, **Then** giao diện hỏi lại và nêu tổng số hao hụt trước khi ghi.

---

### User Story 4 - Theo dõi các phiếu chuyển (Priority: P2)

Nhân viên kho đến xem hàng nào đang tới kho mình. Quản lý kho xem phiếu nào còn trên đường quá lâu, phiếu nào bị hao hụt, để hỏi
lại hai bên. Admin xem được mọi phiếu.

**Why this priority**: Cần để không phiếu nào bị bỏ quên trên đường, nhưng chuyển và nhận vẫn chạy được khi chưa có bộ lọc.

**Independent Test**: Có phiếu ở nhiều trạng thái giữa 3 kho; người của một kho chỉ thấy phiếu đi từ hoặc đến kho mình; lọc theo
kho đi, kho đến, trạng thái và "có hao hụt" ra đúng kết quả.

**Acceptance Scenarios**:

1. **Given** phiếu giữa `HN01` và `DN01`, **When** người của `DN01` mở danh sách, **Then** thấy phiếu từ lúc "Đang chuyển"; khi
   phiếu còn là nháp thì chưa thấy.
2. **Given** nhiều phiếu, **When** lọc trạng thái "Đang chuyển" và kho đến `DN01`, **Then** chỉ thấy phiếu đang tới `DN01`, mỗi
   phiếu có ngày giờ xuất.
3. **Given** nhiều phiếu đã nhận, **When** lọc "có hao hụt", **Then** chỉ thấy phiếu có ít nhất một dòng nhận thiếu.
4. **Given** người không thuộc kho đi lẫn kho đến, **When** mở phiếu, **Then** bị từ chối như phiếu không tồn tại.
5. **Given** Quản lý kho hoặc Admin, **When** mở phiếu, **Then** xem được đủ nội dung nhưng không có thao tác nào.

---

### User Story 5 - Sửa hoặc bỏ phiếu chuyển nháp (Priority: P2)

Trước khi xe chạy, kế hoạch thay đổi: đổi kho đến, thêm bớt SKU, hoặc không chuyển nữa. Nhân viên kho đi sửa, hủy hoặc xóa phiếu
nháp như với phiếu nhập, phiếu xuất.

**Why this priority**: Giống cách làm đã quen ở phiếu nhập và xuất; không có thì vẫn lập được phiếu khác thay thế.

**Independent Test**: Sửa kho đến và số lượng của phiếu nháp rồi lưu; hủy một phiếu, xóa một phiếu khác; tồn ở mọi kho không đổi.

**Acceptance Scenarios**:

1. **Given** phiếu nháp đến `DN01`, **When** đổi kho đến thành `SG01` và lưu, **Then** phiếu ghi kho đến mới, tồn không đổi.
2. **Given** phiếu nháp, **When** hủy, **Then** phiếu thành "Đã hủy", người của kho đi vẫn xem được, không thao tác được nữa.
3. **Given** phiếu nháp tạo nhầm, **When** xóa, **Then** phiếu biến mất khỏi danh sách và số phiếu không dùng lại.
4. **Given** phiếu "Đang chuyển" hoặc "Đã nhận", **When** cố sửa, hủy hoặc xóa, **Then** bị từ chối.

---

### User Story 6 - Kho đi nhận lại hàng chưa tới nơi (Priority: P2)

Nhân viên kho Hà Nội đã xác nhận xuất nhưng xe hỏng, hoặc hàng tới nơi phải chở về. Kho đến chưa nhận gì. Nhân viên kho đi mở phiếu
đang chuyển, bấm nhận lại hàng và ghi lý do. Tồn kho Hà Nội cộng lại đúng số đã trừ, phiếu thành "Đã trả về".

**Why this priority**: Ít xảy ra, nhưng thiếu nó thì kho đến phải xác nhận đã nhận số hàng chưa từng tới.

**Independent Test**: Chuyển 4 từ kho đang có 10, nhận lại; kho đi về 10, kho đến không đổi, thẻ kho đi có dòng -4 và dòng +4.

**Acceptance Scenarios**:

1. **Given** phiếu đang chuyển 4 cái và `HN01` còn 6, **When** Nhân viên `HN01` nhận lại kèm lý do, **Then** tồn `HN01` là 10, phiếu
   thành "Đã trả về", thẻ kho `HN01` có dòng +4 dẫn về phiếu, `DN01` không đổi.
2. **Given** phiếu đang chuyển, **When** nhận lại mà không ghi lý do, **Then** báo lỗi dưới ô lý do, phiếu vẫn "Đang chuyển".
3. **Given** phiếu đang chuyển, **When** cùng lúc kho đến xác nhận nhận và kho đi nhận lại, **Then** đúng một bên thành công, bên kia
   thấy phiếu đã được ai xử lý.
4. **Given** Nhân viên chỉ thuộc kho đến, **When** cố nhận lại, **Then** bị từ chối.
5. **Given** phiếu đã nhận, **When** kho đi cố nhận lại, **Then** bị từ chối.

---

### Edge Cases

- Lỗi xảy ra giữa lúc xác nhận xuất: kho đi không bị trừ và phiếu vẫn là nháp. Lỗi giữa lúc xác nhận nhận: kho đến không được
  cộng và phiếu vẫn "Đang chuyển". Nhận lại hàng cũng vậy.
- Hai phiếu ngược chiều (A sang B và B sang A) có cùng SKU được xác nhận cùng lúc: cả hai hoàn tất hoặc bị từ chối rõ ràng, không
  bị treo.
- Người thứ nhất đang xem phiếu nháp, người thứ hai sửa, rồi người thứ nhất xác nhận xuất: bị từ chối và được báo tải lại.
- Vừa xác nhận xuất vừa có người hủy, xóa hoặc sửa cùng phiếu: chỉ một thao tác thành công.
- SKU hoặc sản phẩm bị ngừng sử dụng khi phiếu còn nháp: xác nhận xuất bị từ chối, nêu SKU nào. Bị ngừng khi hàng đang trên
  đường: kho đến vẫn nhận được và kho đi vẫn nhận lại được, vì hàng đã rời kho đi.
- Kho đến ngừng hoạt động khi phiếu còn nháp: xác nhận xuất bị từ chối; Nhân viên đổi kho đến hoặc hủy phiếu.
- Admin cho kho ngừng hoạt động đúng lúc có phiếu đang được xác nhận xuất tới kho đó: không thể có hàng đang chuyển tới kho đã
  ngừng.
- Nhân viên được phân vào cả hai kho: được làm cả hai bước; phiếu vẫn ghi riêng người xuất và người nhận.
- Nhân viên bị gỡ khỏi kho: mất quyền ngay với phiếu của kho đó, trừ khi còn thuộc kho ở đầu kia.
- Kho đến không còn Nhân viên nào: phiếu vẫn "Đang chuyển" tới khi Admin phân người mới, hoặc kho đi nhận lại hàng.
- Kho đến chưa nhận hàng mà lập phiếu xuất cho số hàng đó: bị từ chối vì hàng đang chuyển chưa tính vào tồn của kho nào.
- SKU đã nhận qua phiếu chuyển thì đã có biến động ở kho đến, nên không nhập "Tồn ban đầu" được nữa (tính năng 3, FR-014a).
- Cùng một SKU được thêm hai lần, số lượng bằng 0, âm, lẻ hoặc quá lớn: báo lỗi ở đúng dòng.

## Requirements *(mandatory)*

### Functional Requirements

**Phiếu chuyển**

- **FR-001**: Phiếu chuyển MUST có số phiếu, kho đi, kho đến, ngày, ghi chú không bắt buộc và danh sách dòng hàng. Kho đi và kho
  đến MUST khác nhau.
- **FR-002**: Số phiếu, dòng hàng, ngày và ghi chú MUST theo cùng quy tắc với phiếu nhập, phiếu xuất (tính năng 3, FR-004, FR-008,
  FR-009, FR-010). Số phiếu chuyển MUST phân biệt được với phiếu nhập và phiếu xuất.
- **FR-003**: Phiếu MUST có đúng một trong năm trạng thái: Nháp, Đang chuyển, Đã nhận, Đã trả về, Đã hủy. Chỉ cho phép Nháp sang
  Đang chuyển, Nháp sang Đã hủy, Đang chuyển sang Đã nhận, Đang chuyển sang Đã trả về; mọi chuyển đổi khác MUST bị từ chối.
- **FR-004**: Phiếu Nháp MUST sửa, hủy và xóa được, và MUST NOT ảnh hưởng tồn kho hay giữ chỗ hàng. Kho đi MUST NOT đổi được sau
  khi tạo; kho đến đổi được khi còn nháp.
- **FR-005**: Phiếu Đang chuyển, Đã nhận, Đã trả về và Đã hủy MUST NOT sửa hoặc xóa được. Phiếu Đang chuyển chỉ có hai thao tác: kho
  đến xác nhận nhận, hoặc kho đi nhận lại hàng.
- **FR-006**: Mỗi phiếu MUST ghi người và thời điểm của từng việc: tạo, sửa gần nhất, xác nhận xuất, xác nhận nhận, nhận lại hàng,
  hủy.

**Quyền**

- **FR-007**: Nhân viên của kho đi MUST tạo, sửa, hủy, xóa, xác nhận xuất phiếu và nhận lại hàng được. Nhân viên của kho đến MUST
  xác nhận nhận được phiếu. Người chỉ thuộc một đầu MUST NOT làm được việc của đầu kia.
- **FR-008**: Quản lý kho và Admin MUST NOT thực hiện thao tác nào trên phiếu chuyển.
- **FR-009**: Phiếu Nháp và Đã hủy MUST chỉ người của kho đi và Admin xem được. Phiếu Đang chuyển, Đã nhận và Đã trả về MUST xem
  được bởi Nhân viên, Quản lý của kho đi, của kho đến và Admin.
- **FR-010**: Quyền theo kho MUST kiểm tra ở server cho mọi yêu cầu. Yêu cầu vào phiếu không được xem MUST bị từ chối với cùng một
  thông báo, dù phiếu có tồn tại hay không (tính năng 3, FR-003).
- **FR-011**: Khi lập phiếu, Nhân viên MUST chọn được kho đến trong mọi kho đang hoạt động, kể cả kho mình không được phân. Với kho
  không được phân, hệ thống MUST chỉ cho biết mã và tên kho, MUST NOT để lộ tồn kho, thẻ kho, chứng từ hay danh sách người.
- **FR-012**: Quyền xem một phiếu chuyển MUST NOT cho thêm quyền xem tồn kho hoặc thẻ kho của kho ở đầu kia.

**Xác nhận xuất**

- **FR-013**: Xác nhận xuất MUST làm tồn kho đi giảm đúng số lượng từng dòng và chuyển phiếu sang Đang chuyển. Phiếu MUST có ít nhất
  một dòng.
- **FR-014**: Xác nhận xuất MUST bị từ chối nếu có SKU không đủ hàng ở kho đi tại thời điểm xác nhận. Thông báo MUST nêu mọi SKU
  thiếu, số cần và số còn.
- **FR-015**: Kho đi, kho đến, SKU và sản phẩm MUST đang hoạt động hoặc đang sử dụng khi lưu và khi xác nhận xuất.
- **FR-016**: Khi lập phiếu, giao diện MUST hiện tồn hiện tại của từng SKU ở kho đi để tham khảo.

**Xác nhận nhận và hao hụt**

- **FR-017**: Khi nhận, mỗi dòng MUST có số thực nhận là số nguyên từ 0 đến số đã chuyển, mặc định bằng số đã chuyển.
- **FR-018**: Dòng nhận thiếu MUST có lý do là một trong: Thất lạc, Hư hỏng, Kho đi giao thiếu, Lý do khác. Ghi chú của dòng tối
  đa 200 ký tự, không bắt buộc, trừ khi chọn "Lý do khác". Dòng nhận đủ MUST NOT có lý do. Phần chênh lệch MUST được ghi trên dòng
  đó là hao hụt khi chuyển.
- **FR-019**: Xác nhận nhận MUST làm tồn kho đến tăng đúng số thực nhận từng dòng và chuyển phiếu sang Đã nhận. Mỗi phiếu chỉ nhận
  một lần cho toàn bộ các dòng.
- **FR-020**: Việc nhận hàng MUST NOT bị chặn vì SKU hoặc sản phẩm đã ngừng sử dụng sau khi hàng rời kho đi.
- **FR-021**: Trước khi xác nhận xuất, xác nhận nhận và nhận lại hàng, giao diện MUST hỏi lại và nói rõ không hoàn tác được. Khi
  nhận thiếu, câu hỏi MUST nêu tổng số hao hụt.

**Nhận lại hàng**

- **FR-021a**: Nhận lại hàng MUST áp dụng cho toàn bộ số đã chuyển trên phiếu, làm tồn kho đi tăng đúng số đó và chuyển phiếu sang Đã
  trả về. MUST NOT nhận lại từng phần.
- **FR-021b**: Nhận lại hàng MUST có lý do, tối đa 500 ký tự, hiện trên trang phiếu.
- **FR-021c**: Khi kho đến xác nhận nhận và kho đi nhận lại cùng lúc, đúng một thao tác MUST có hiệu lực. Việc nhận lại MUST NOT bị
  chặn vì SKU hoặc sản phẩm đã ngừng sử dụng.

**Toàn vẹn số liệu**

- **FR-022**: Mỗi lần xác nhận xuất, xác nhận nhận hoặc nhận lại hàng MUST có hiệu lực với toàn bộ phiếu hoặc không có hiệu lực
  gì, và lặp lại nhiều lần, kể cả cùng lúc, MUST chỉ thay đổi tồn kho một lần.
- **FR-023**: Với mỗi dòng của phiếu Đã nhận, số đã chuyển MUST bằng số thực nhận cộng hao hụt. Với mỗi SKU, tổng của tồn kho đi,
  hàng đang chuyển, tồn kho đến và hao hụt MUST không đổi qua các bước của phiếu chuyển.
- **FR-024**: Xác nhận xuất MUST sinh một dòng thẻ kho ở kho đi cho mỗi dòng phiếu. Xác nhận nhận MUST sinh một dòng thẻ kho ở kho
  đến cho mỗi dòng có số thực nhận lớn hơn 0. Nhận lại hàng MUST sinh một dòng thẻ kho ở kho đi cho mỗi dòng phiếu. Hao hụt MUST
  NOT sinh dòng thẻ kho, vì hàng đã được trừ ở kho đi.
- **FR-025**: Dòng thẻ kho từ phiếu chuyển MUST cho biết là chuyển đi, chuyển đến hay hàng trả về, kho ở đầu kia, và mở được phiếu
  chuyển. Các quy tắc về thẻ kho và tồn kho không âm của tính năng 3 (FR-022, FR-030 đến FR-033) MUST vẫn đúng.
- **FR-026**: Sửa hoặc xác nhận xuất dựa trên bản nháp đã cũ MUST bị từ chối và người dùng được báo tải lại.

**Tìm và theo dõi**

- **FR-027**: Người có quyền xem MUST tìm được phiếu theo số phiếu, lọc theo kho đi, kho đến, trạng thái, khoảng ngày trên phiếu và
  "có hao hụt"; danh sách chia trang, mới nhất trước.
- **FR-028**: Danh sách và trang phiếu MUST hiện thời điểm xác nhận xuất, để thấy phiếu nào đã ở trên đường lâu.
- **FR-029**: Trang phiếu Đã nhận MUST hiện số chuyển, số thực nhận, hao hụt, lý do và ghi chú của từng dòng.

**Áp dụng quy tắc đã định nghĩa trước**

- **FR-030**: Cho kho ngừng hoạt động MUST bị từ chối, kèm lý do, khi kho là kho đi của phiếu chuyển nháp, hoặc là kho đi hay kho đến
  của phiếu Đang chuyển. Điều này thêm vào các điều kiện ở tính năng 3, FR-037.
- **FR-031**: SKU có trên bất kỳ phiếu chuyển nào còn tồn tại MUST được coi là đã có chứng từ (tính năng 3, FR-038).
- **FR-032**: Mọi lỗi nhập liệu MUST báo ở đúng ô hoặc đúng dòng bị sai, bằng tiếng Việt.

### Key Entities

- **Phiếu chuyển**: số phiếu, kho đi, kho đến, ngày, ghi chú, trạng thái, các dòng hàng, người và thời điểm của từng bước.
- **Dòng phiếu chuyển**: một SKU, số đã chuyển; sau khi nhận có thêm số thực nhận, hao hụt, lý do và ghi chú hao hụt.
- **Hàng đang chuyển**: tổng số trên các phiếu Đang chuyển; không thuộc tồn của kho nào.
- **Hao hụt khi chuyển**: phần chênh giữa số đã chuyển và số thực nhận của một dòng, kèm lý do.
- **Dòng thẻ kho** (tính năng 3): nay có thể đến từ phiếu chuyển, ở kho đi (lúc xuất và lúc nhận lại) hoặc ở kho đến.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Nhân viên kho đi lập và xác nhận xuất một phiếu chuyển 5 SKU trong dưới 2 phút.
- **SC-002**: Nhân viên kho đến tìm ra phiếu đang tới kho mình và xác nhận nhận đủ 5 SKU trong dưới 1 phút.
- **SC-003**: Sau 1.000 thao tác nhập, xuất, chuyển, nhận và nhận lại ngẫu nhiên giữa 3 kho, 100% SKU có tổng tồn các kho cộng
  hàng đang chuyển cộng hao hụt bằng tổng nhập trừ tổng xuất, thẻ kho khớp tồn kho và không có số âm.
- **SC-004**: Khi 50 phiếu gồm cả phiếu xuất và phiếu chuyển cùng tranh 10 món cuối cùng của một SKU, mỗi phiếu 1 món, có đúng 10
  phiếu được xác nhận; lặp lại 20 lần đều đúng.
- **SC-005**: 100% yêu cầu xem phiếu của người không thuộc hai kho bị từ chối; 100% thao tác của sai đầu kho, của Quản lý kho và của
  Admin bị từ chối.
- **SC-006**: Quản lý kho tìm ra mọi phiếu có hao hụt trong tháng, kèm ai nhận và lý do, trong dưới 1 phút.
- **SC-007**: Người dùng thấy kết quả xác nhận xuất hoặc xác nhận nhận một phiếu 200 dòng trong dưới 2 giây.

## Assumptions

- Kho đi là bên lập phiếu. Kho đến muốn xin hàng thì liên hệ ngoài hệ thống; không có phiếu yêu cầu chuyển.
- "Đã trả về" khác "Đã hủy": phiếu trả về đã từng làm đổi tồn kho nên có hai dòng thẻ kho, phiếu hủy thì chưa.
- Nhận lại hàng luôn đủ số đã chuyển. Hàng quay về bị thiếu thì kho đi nhận lại rồi lập phiếu xuất "Hàng hỏng" hoặc "Lý do khác" cho
  phần thiếu.
- Phiếu chuyển không có phiếu bù như phiếu nhập, phiếu xuất. Ghi sai số thực nhận thì điều chỉnh bằng kiểm kê ở tính năng 6.
- Kho đến không ghi được nhiều hơn số đã chuyển. Hàng thực tế thừa nghĩa là kho đi đếm sai, điều chỉnh bằng kiểm kê ở tính năng 6.
- Mỗi phiếu nhận một lần. Hàng đi nhiều chuyến thì lập nhiều phiếu.
- "Kho đi giao thiếu" vẫn tính là hao hụt của phiếu. Hàng còn nằm ở kho đi thì kho đi điều chỉnh bằng kiểm kê ở tính năng 6.
- Tính năng 2 (FR-009, FR-010) không cho xem kho mình không được phân. Danh sách chọn kho đến ở FR-011 là ngoại lệ duy nhất, chỉ
  gồm mã và tên, vì không biết tên kho thì không lập được phiếu.
- Không cần Quản lý kho duyệt chuyển hay duyệt hao hụt, giống phiếu nhập và phiếu xuất; Quản lý xem lại bằng bộ lọc "có hao hụt".
- Phiếu Đã hủy vẫn chỉ kho đi thấy, vì hàng chưa từng rời kho.
- Tài liệu bài toán mục 5.3 nêu ba trạng thái chung cho chứng từ; mục 5.6 tách bước xác nhận của phiếu chuyển thành hai, nên "Đang
  chuyển" và "Đã nhận" thay cho "Đã xác nhận". "Đã trả về" thêm theo clarify và đã ghi vào mục 5.6.
- Kho đến thấy phiếu mới khi mở hoặc tải lại trang; hiện ngay không cần tải lại thuộc tính năng 8.
- Ngày và khoảng lọc tính theo giờ Việt Nam.
- Ngoài phạm vi: theo dõi xe và vận chuyển; mức tối thiểu và đề xuất nhập hàng (tính năng 5); kiểm kê (tính năng 6); báo cáo tổng hợp
  hao hụt (tính năng 7); in phiếu; mọi thứ liên quan đến tiền (`docs/bai-toan.md` mục 8).
- Phụ thuộc: tài khoản và vai trò (tính năng 1); kho, phân công kho, SKU (tính năng 2); tồn kho và thẻ kho (tính năng 3).
