# Feature Specification: Xác thực và phân quyền

**Feature Branch**: `001-auth-rbac`

**Created**: 2026-12-10

**Status**: Draft

**Input**: User description: "Xác thực và phân quyền cho StockFlow (tính năng 1 trong docs/bai-toan.md mục 9).
Không có đăng ký tự do. Admin đầu tiên được tạo sẵn khi cài hệ thống. Admin tạo, khóa, mở khóa tài khoản
Quản lý kho và Nhân viên kho. Đăng nhập bằng email và mật khẩu; phiên giữ khoảng 7 ngày. Đổi mật khẩu; tài
khoản mới phải đổi mật khẩu ở lần đăng nhập đầu. Quên mật khẩu thì Admin đặt lại mật khẩu tạm. Đăng xuất và
đăng xuất khỏi mọi thiết bị. Tài khoản bị khóa không đăng nhập được và phiên đang mở bị vô hiệu. 3 vai trò
Admin, Quản lý kho, Nhân viên kho; mỗi vai trò chỉ dùng được chức năng của mình."

## Clarifications

### Session 2026-12-10

- Q: Hệ thống không gửi email, người quên mật khẩu lấy lại bằng cách nào? → A: Admin đặt lại một mật khẩu
  tạm mới; người dùng phải đổi ở lần đăng nhập sau.
- Q: Mỗi đại lý có mấy tài khoản? → A: Không còn áp dụng; đề tài thu hẹp thành quản lý kho, vai trò đổi
  thành Admin / Quản lý kho / Nhân viên kho.
- Q: Một người có được giữ nhiều vai trò, và Quản lý kho có được tạo, xác nhận phiếu không? → A: Mỗi người
  đúng một vai trò; Quản lý kho không được tạo hay xác nhận phiếu (tách bạch người làm và người duyệt).
- Q: Admin có được xóa hẳn tài khoản không? → A: Không xóa được, chỉ khóa; email của tài khoản bị khóa vẫn
  bị giữ, không dùng lại cho người khác.
- Q: Admin có được duyệt (đề xuất nhập hàng, kiểm kê) như Quản lý kho không? → A: Không; Admin chỉ quản trị
  (tài khoản, kho, phân người vào kho) và xem dữ liệu mọi kho, không duyệt và không tạo phiếu.
- Q: Nhật ký bảo mật có cần màn hình xem không? → A: Có; Admin xem trên màn hình, lọc theo người dùng, loại sự
  kiện, khoảng thời gian; không ai sửa hay xóa được.

### Session 2026-12-10 (duyệt checklist bảo mật)

- Q: Chống CSRF thế nào cho các endpoint dùng cookie khi deploy khác domain? (CHK001) → A: Dùng CSRF token.
- Q: Email không tồn tại không bao giờ bị tạm chặn, kẻ dò có thể suy ra email có thật? (CHK014) → A: Chấp nhận
  rủi ro; ghi vào Assumptions.
- Q: Admin có được thao tác lên Admin khác không? (CHK013) → A: Hệ thống chỉ có đúng một Admin; không tạo thêm,
  không đổi ai thành Admin.
- Q: Độ dài tối đa của mật khẩu? (CHK002) → A: 64 ký tự. FR-024 bổ sung 2 loại sự kiện còn thiếu (CHK017).
- Q: Mật khẩu tạm có hết hạn không? (CHK004) → A: Hết hạn sau 7 ngày nếu chưa đổi.
- Q: Nhật ký bảo mật giữ bao lâu? (CHK008) → A: Giữ vĩnh viễn, không tự xóa.
- Q: Bốn rủi ro password spraying, cố tình chặn người khác, refresh token bị đánh cắp, hạ quyền chậm ≤ 15 phút?
  (CHK022, 023, 025, 026) → A: Chấp nhận cả bốn, ghi trong Assumptions.
- Các mục làm rõ câu chữ còn lại của checklist bảo mật được áp dụng theo đề xuất.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Đăng nhập và giữ phiên (Priority: P1)

Người dùng đã có tài khoản nhập email và mật khẩu để vào hệ thống. Sau khi đăng nhập, họ dùng hệ thống
liên tục trong khoảng 7 ngày mà không phải nhập lại mật khẩu, kể cả khi đóng rồi mở lại trình duyệt.

**Why this priority**: Không đăng nhập được thì không dùng được bất kỳ tính năng nào khác.

**Independent Test**: Dùng tài khoản Admin có sẵn để đăng nhập, đóng trình duyệt, mở lại và vẫn ở trạng thái
đã đăng nhập.

**Acceptance Scenarios**:

1. **Given** tài khoản đang hoạt động, **When** nhập đúng email và mật khẩu, **Then** vào được trang chính
   theo vai trò của mình.
2. **Given** tài khoản đang hoạt động, **When** nhập sai mật khẩu, **Then** thấy thông báo chung
   "Email hoặc mật khẩu không đúng" (không tiết lộ email có tồn tại hay không).
3. **Given** đã đăng nhập 3 ngày trước và không đăng xuất, **When** mở lại hệ thống, **Then** vẫn ở trạng thái
   đã đăng nhập.
4. **Given** đã đăng nhập hơn 7 ngày trước, **When** mở lại hệ thống, **Then** phải đăng nhập lại.
5. **Given** nhập sai mật khẩu 5 lần liên tiếp, **When** thử lần thứ 6, **Then** tài khoản bị tạm chặn
   đăng nhập trong 15 phút.

---

### User Story 2 - Admin tạo và quản lý tài khoản (Priority: P1)

Admin tạo tài khoản Quản lý kho và Nhân viên kho với một mật khẩu tạm, rồi đưa mật khẩu đó cho người dùng
(ngoài hệ thống). Admin có thể khóa, mở khóa tài khoản và đặt lại mật khẩu tạm khi người dùng quên mật khẩu.

**Why this priority**: Không có đăng ký tự do, nên đây là cách duy nhất để có người dùng mới.

**Independent Test**: Admin tạo một Nhân viên kho; người đó đăng nhập được bằng mật khẩu tạm.

**Acceptance Scenarios**:

1. **Given** Admin đã đăng nhập, **When** tạo tài khoản với email chưa dùng và chọn vai trò, **Then** tài khoản
   được tạo ở trạng thái "phải đổi mật khẩu".
2. **Given** tạo tài khoản với email đã tồn tại, **When** lưu, **Then** bị từ chối với thông báo email đã dùng.
3. **Given** người dùng quên mật khẩu, **When** Admin đặt lại mật khẩu tạm, **Then** mọi phiên cũ của người đó bị
   vô hiệu và tài khoản chuyển sang trạng thái "phải đổi mật khẩu".
4. **Given** Quản lý kho hoặc Nhân viên kho, **When** cố tạo tài khoản hoặc đặt lại mật khẩu người khác,
   **Then** bị từ chối.
5. **Given** Admin, **When** đổi vai trò một người dùng giữa Quản lý kho và Nhân viên kho, **Then** quyền mới có
   hiệu lực từ lần làm mới phiên kế tiếp, tối đa 15 phút.
6. **Given** Admin, **When** cố tạo tài khoản vai trò Admin hoặc đổi ai đó thành Admin, **Then** bị từ chối.

---

### User Story 3 - Đổi mật khẩu, bắt buộc đổi ở lần đầu (Priority: P1)

Người dùng đăng nhập bằng mật khẩu tạm thì bắt buộc đặt mật khẩu mới trước khi làm bất cứ việc gì.
Người dùng bất kỳ có thể tự đổi mật khẩu khi cần.

**Why this priority**: Mật khẩu tạm do Admin biết; nếu không bắt đổi thì Admin vẫn đăng nhập được thay chủ
tài khoản.

**Independent Test**: Đăng nhập tài khoản mới tạo, thử vào trang khác thì bị chuyển về màn hình đổi mật khẩu.

**Acceptance Scenarios**:

1. **Given** tài khoản ở trạng thái "phải đổi mật khẩu", **When** đăng nhập, **Then** chỉ được vào màn hình
   đổi mật khẩu, mọi thao tác khác bị từ chối.
2. **Given** đang đổi mật khẩu, **When** nhập mật khẩu mới trùng mật khẩu cũ, **Then** bị từ chối.
3. **Given** đổi mật khẩu thành công, **When** xong, **Then** mọi phiên đăng nhập khác của tài khoản đó bị
   vô hiệu.
4. **Given** đang đổi mật khẩu, **When** nhập sai mật khẩu hiện tại, **Then** bị từ chối.

---

### User Story 4 - Đăng xuất và đăng xuất khỏi mọi thiết bị (Priority: P2)

Người dùng đăng xuất trên thiết bị đang dùng. Khi nghi bị lộ tài khoản (quên đăng xuất ở máy lạ), họ đăng
xuất khỏi mọi thiết bị cùng lúc.

**Why this priority**: Quan trọng cho bảo mật nhưng hệ thống vẫn dùng được khi chưa có.

**Independent Test**: Đăng nhập trên 2 trình duyệt, bấm "đăng xuất khỏi mọi thiết bị" ở trình duyệt 1, trình
duyệt 2 bị đưa về màn hình đăng nhập chậm nhất sau 15 phút.

**Acceptance Scenarios**:

1. **Given** đã đăng nhập, **When** đăng xuất, **Then** phiên trên thiết bị đó không dùng lại được.
2. **Given** đăng nhập trên 2 thiết bị, **When** đăng xuất khỏi mọi thiết bị, **Then** cả 2 phiên đều bị vô
   hiệu trong vòng tối đa 15 phút.

---

### User Story 5 - Khóa tài khoản (Priority: P2)

Admin khóa tài khoản khi nhân viên nghỉ việc. Tài khoản bị khóa không đăng nhập được, phiên đang mở bị cắt.
Mở khóa thì đăng nhập lại bình thường.

**Why this priority**: Cần cho vận hành thật nhưng không chặn các tính năng khác.

**Independent Test**: Khóa một Nhân viên kho đang đăng nhập; người đó bị đưa ra ngoài và không đăng nhập lại được.

**Acceptance Scenarios**:

1. **Given** tài khoản bị khóa, **When** đăng nhập đúng mật khẩu, **Then** thấy thông báo tài khoản đã bị khóa.
2. **Given** Nhân viên kho đang đăng nhập, **When** bị khóa, **Then** mọi phiên bị vô hiệu trong vòng tối đa
   15 phút.
3. **Given** Admin, **When** cố khóa, đổi vai trò hoặc đặt lại mật khẩu tài khoản Admin, **Then** bị từ chối.
4. **Given** tài khoản bị khóa rồi mở khóa, **When** dùng phiên cũ, **Then** phiên cũ không dùng được, phải đăng
   nhập lại.

---

### User Story 6 - Phân quyền theo vai trò (Priority: P1)

Mỗi vai trò chỉ thấy và dùng được chức năng của mình. Giao diện chỉ hiện menu đúng vai trò, và máy chủ từ chối
mọi yêu cầu vượt quyền kể cả khi gửi thẳng không qua giao diện.

**Why this priority**: Nền tảng cho mọi tính năng sau; tính năng 2 sẽ bổ sung giới hạn theo kho được phân.

**Independent Test**: Đăng nhập Nhân viên kho, gửi thẳng yêu cầu tạo tài khoản, bị từ chối.

**Acceptance Scenarios**:

1. **Given** Nhân viên kho, **When** truy cập chức năng quản lý tài khoản, **Then** bị từ chối.
2. **Given** chưa đăng nhập, **When** truy cập bất kỳ chức năng nào ngoài đăng nhập, **Then** bị từ chối.
3. **Given** Quản lý kho, **When** mở ứng dụng, **Then** chỉ thấy menu của Quản lý kho.
4. **Given** Quản lý kho, **When** gửi yêu cầu tạo hoặc xác nhận một phiếu kho, **Then** bị từ chối.
5. **Given** Admin, **When** gửi yêu cầu duyệt một đề xuất nhập hàng hoặc tạo phiếu kho, **Then** bị từ chối.
6. **Given** Admin, **When** mở nhật ký bảo mật và lọc theo một người dùng, **Then** chỉ thấy sự kiện của người
   đó, mới nhất lên đầu.
7. **Given** Quản lý kho hoặc Nhân viên kho, **When** truy cập nhật ký bảo mật, **Then** bị từ chối.

---

### Edge Cases

- Hai lần tạo tài khoản cùng một email cùng lúc: chỉ một tài khoản được tạo.
- Email nhập khác chữ hoa/thường (`An@Mail.com` và `an@mail.com`) được coi là cùng một email.
- Tạo tài khoản mới với email của một tài khoản đang bị khóa: bị từ chối như email đã dùng.
- Tài khoản bị khóa đúng lúc đang đổi mật khẩu: thao tác đổi mật khẩu bị từ chối.
- Người dùng đổi mật khẩu đúng lúc thiết bị khác đang làm mới phiên: làm mới nào xảy ra sau khi đổi mật khẩu
  MUST thất bại; làm mới xảy ra trước đó chỉ cấp access token sống tối đa 15 phút.
- Người dùng bị hạ từ Quản lý kho xuống Nhân viên kho vẫn giữ quyền Quản lý tối đa 15 phút (rủi ro chấp nhận).
- Mật khẩu tạm hết hạn đúng lúc người dùng đang ở màn hình đổi mật khẩu: thao tác đổi mật khẩu bị từ chối,
  phải xin Admin đặt lại.
- Admin quên mật khẩu: không ai trong hệ thống đặt lại được; người vận hành đặt lại qua cấu hình môi trường
  khi khởi động (FR-031).
- Đang bị tạm chặn do sai mật khẩu 5 lần, nhập đúng mật khẩu vẫn bị chặn tới hết 15 phút.
- Admin đặt lại mật khẩu cho một tài khoản đang bị tạm chặn: bỏ tạm chặn, người dùng đăng nhập được bằng
  mật khẩu tạm mới.

## Requirements *(mandatory)*

### Functional Requirements

**Tài khoản**

- **FR-001**: Hệ thống MUST NOT cho phép tự đăng ký tài khoản.
- **FR-002**: Hệ thống MUST có sẵn một tài khoản Admin khi cài đặt lần đầu; thông tin đăng nhập ban đầu lấy từ
  cấu hình môi trường, không nằm trong mã nguồn. Admin này ở trạng thái "phải đổi mật khẩu". Nếu chưa có Admin
  mà cấu hình bị thiếu hoặc mật khẩu không đạt FR-012, hệ thống MUST từ chối khởi động và báo rõ lý do.
- **FR-003**: Chỉ Admin MUST tạo được tài khoản, với vai trò Quản lý kho hoặc Nhân viên kho.
- **FR-003a**: Hệ thống MUST có đúng một tài khoản Admin; MUST NOT tạo thêm Admin hay đổi người dùng khác
  thành Admin.
- **FR-004**: Email MUST là duy nhất trong toàn hệ thống, không phân biệt chữ hoa/thường.
- **FR-005**: Tài khoản mới MUST ở trạng thái "phải đổi mật khẩu".
- **FR-005a**: Mật khẩu tạm của Quản lý kho và Nhân viên kho (khi tạo hoặc khi Admin đặt lại) MUST hết hạn sau
  7 ngày nếu chưa được đổi. Đăng nhập đúng mật khẩu tạm đã hết hạn MUST bị từ chối với thông báo "mật khẩu tạm
  đã hết hạn, liên hệ Admin"; Admin đặt lại để cấp mật khẩu tạm mới.
- **FR-006**: Admin MUST đổi được vai trò của người dùng giữa Quản lý kho và Nhân viên kho.

**Đăng nhập và phiên**

- **FR-007**: Người dùng MUST đăng nhập được bằng email và mật khẩu.
- **FR-008**: Thông báo đăng nhập thất bại MUST NOT tiết lộ email có tồn tại hay không: cùng nội dung thông báo,
  và thời gian phản hồi giữa email có và không có tài khoản MUST tương đương (người dùng không phân biệt được).
- **FR-009**: Phiên đăng nhập MUST duy trì tối đa 7 ngày kể từ lần đăng nhập, không cần nhập lại mật khẩu.
- **FR-010**: Sai mật khẩu 5 lần liên tiếp MUST tạm chặn đăng nhập tài khoản đó 15 phút. Bộ đếm MUST về 0 khi
  đăng nhập đúng, khi bắt đầu tạm chặn, và khi Admin đặt lại mật khẩu; lần thử trong lúc đang bị chặn không
  được tính thêm.
- **FR-011**: Tài khoản ở trạng thái "phải đổi mật khẩu" MUST chỉ được dùng chức năng đổi mật khẩu.

**Mật khẩu**

- **FR-012**: Mật khẩu (kể cả mật khẩu tạm) MUST dài từ 8 đến 64 ký tự, có cả chữ và số.
- **FR-013**: Đổi mật khẩu MUST yêu cầu nhập đúng mật khẩu hiện tại; mật khẩu mới MUST khác mật khẩu cũ.
- **FR-014**: Đổi mật khẩu thành công MUST vô hiệu mọi phiên khác của tài khoản đó.
- **FR-015**: Mật khẩu MUST NOT được lưu ở dạng đọc được.
- **FR-016**: Admin MUST đặt lại được mật khẩu tạm cho người dùng khác; việc này MUST vô hiệu mọi phiên của
  người đó, bỏ tạm chặn đăng nhập và chuyển tài khoản sang "phải đổi mật khẩu".

**Đăng xuất và khóa**

- **FR-017**: Người dùng MUST đăng xuất được trên thiết bị hiện tại và đăng xuất khỏi mọi thiết bị; "mọi thiết
  bị" bao gồm cả thiết bị đang thao tác.
- **FR-018**: Admin MUST khóa và mở khóa được tài khoản khác.
- **FR-027**: Hệ thống MUST NOT có chức năng xóa tài khoản; tài khoản không dùng nữa được khóa để lịch sử
  vẫn hiển thị đúng người thực hiện. Email của tài khoản bị khóa vẫn tính là đã dùng (FR-004).
- **FR-019**: Tài khoản bị khóa MUST NOT đăng nhập được; mọi phiên của nó MUST bị vô hiệu trong tối đa 15 phút.
- **FR-020**: Tài khoản Admin MUST NOT bị khóa, đổi vai trò, hay đặt lại mật khẩu qua giao diện.
- **FR-031**: Người vận hành MUST đặt lại được mật khẩu Admin bằng cấu hình môi trường khi khởi động hệ thống;
  sau đó Admin ở trạng thái "phải đổi mật khẩu" và mọi phiên cũ của Admin bị vô hiệu.

**Chống giả mạo yêu cầu (CSRF)**

- **FR-032**: Mọi yêu cầu dựa vào cookie phiên (đăng nhập, làm mới phiên, đăng xuất) MUST kèm một mã chống giả
  mạo mà trang web của bên thứ ba không lấy được; thiếu hoặc sai mã MUST bị từ chối.

**Phân quyền**

- **FR-021**: Mỗi chức năng MUST chỉ dùng được bởi vai trò được phép; kiểm tra MUST làm ở phía máy chủ.
- **FR-022**: Giao diện MUST chỉ hiển thị chức năng thuộc vai trò của người dùng.
- **FR-023**: Yêu cầu từ người chưa đăng nhập MUST bị từ chối, trừ chức năng đăng nhập.
- **FR-025**: Mỗi người dùng MUST có đúng một vai trò tại một thời điểm.
- **FR-026**: Vai trò MUST NOT kế thừa quyền của nhau: Quản lý kho MUST NOT tạo hoặc xác nhận chứng từ kho
  (phiếu nhập, xuất, chuyển, số đếm kiểm kê); việc đó chỉ dành cho Nhân viên kho. Quản lý kho chỉ duyệt
  và xem.
- **FR-028**: Admin MUST chỉ có quyền quản trị (tài khoản, kho, phân người vào kho) và quyền xem dữ liệu mọi
  kho; Admin MUST NOT duyệt đề xuất nhập hàng, duyệt kiểm kê, hay tạo/xác nhận chứng từ kho.

**Ghi nhận**

- **FR-024**: Hệ thống MUST ghi lại các sự kiện: đăng nhập thành công/thất bại, bị tạm chặn đăng nhập, đăng nhập
  vào tài khoản bị khóa, đổi mật khẩu, đặt lại mật khẩu (kể cả đặt lại mật khẩu Admin khi khởi động), tạo tài
  khoản, đổi vai trò, khóa/mở khóa, đăng xuất khỏi mọi thiết bị (ai, lúc nào, tài khoản nào).
- **FR-029**: Admin MUST xem được nhật ký bảo mật trên giao diện, lọc theo người dùng, loại sự kiện và khoảng
  thời gian, mới nhất lên đầu. Vai trò khác MUST NOT xem được.
- **FR-030**: Nhật ký bảo mật MUST NOT sửa hoặc xóa được bởi bất kỳ ai, kể cả Admin, và MUST được giữ vĩnh viễn.
- **FR-033**: Nhật ký bảo mật và log ứng dụng MUST NOT chứa mật khẩu (kể cả mật khẩu tạm), refresh token, access
  token hay mã chống giả mạo.
- **FR-034**: Sau khi tạo tài khoản hoặc đặt lại mật khẩu, hệ thống MUST NOT hiển thị lại hay lưu mật khẩu tạm ở
  dạng đọc được.
- **FR-035**: Địa chỉ IP trong nhật ký bảo mật chỉ dùng để điều tra sự cố bảo mật và chỉ Admin xem được.

**Triển khai**

- **FR-036**: Môi trường triển khai (ngoài máy phát triển) MUST chỉ phục vụ qua HTTPS.

### Key Entities

- **Người dùng**: email (duy nhất), mật khẩu đã mã hóa, họ tên, vai trò, trạng thái (đang hoạt động / bị khóa),
  cờ "phải đổi mật khẩu", hạn của mật khẩu tạm, số lần đăng nhập sai liên tiếp, thời điểm hết tạm chặn.
- **Vai trò**: Admin, Quản lý kho, Nhân viên kho. Mỗi người dùng có đúng một vai trò; các vai trò không
  kế thừa quyền của nhau.
- **Phiên đăng nhập**: thuộc một người dùng, thời điểm tạo, thời điểm hết hạn (7 ngày), thiết bị (chuỗi nhận diện
  trình duyệt do trình duyệt gửi lên, chỉ để hiển thị; không dùng để xác thực);
  bị xóa khi đăng xuất, đổi mật khẩu, đặt lại mật khẩu hoặc bị khóa.
- **Nhật ký bảo mật**: loại sự kiện, người thực hiện, tài khoản bị tác động, thời điểm.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Sau khi người dùng bấm đăng nhập, hệ thống phản hồi (vào trang chính hoặc báo lỗi) trong dưới
  2 giây trên mạng văn phòng thông thường.
- **SC-002**: 100% các yêu cầu vượt quyền vai trò bị từ chối, đo trên toàn bộ ma trận chức năng × vai trò trong
  `data-model.md` (mục "Quyền theo vai trò") và mọi endpoint trong `contracts/auth-api.md`.
- **SC-003**: Sau khi khóa tài khoản, đặt lại mật khẩu hoặc đăng xuất khỏi mọi thiết bị, không phiên cũ nào
  dùng được quá 15 phút.
- **SC-004**: Người dùng không phải đăng nhập lại trong 7 ngày nếu không đăng xuất.
- **SC-005**: Admin tạo xong một tài khoản mới trong dưới 1 phút.
- **SC-006**: Mọi sự kiện bảo mật ở FR-024 đều tra cứu được trên màn hình nhật ký; Admin tìm ra mọi lần đăng
  nhập thất bại của một người trong một ngày bất kỳ trong dưới 1 phút.

## Assumptions

- Mật khẩu tạm được Admin đưa cho người dùng qua kênh ngoài hệ thống (gặp trực tiếp, điện thoại).
- Hệ thống không gửi email (ngoài phạm vi, theo `docs/bai-toan.md` mục 8).
- "Tối đa 15 phút" ở FR-019 và SC-003 là thời gian sống của phiên ngắn hạn; thao tác cần làm mới phiên sẽ bị
  từ chối ngay.
- Việc phân Quản lý kho và Nhân viên kho vào từng kho, và giới hạn dữ liệu theo kho, thuộc tính năng 2
  (kho và danh mục); tính năng này chỉ phân quyền theo vai trò.
- Không có đăng nhập bằng Google/Facebook, không có xác thực hai lớp ở phiên bản này.
- **Rủi ro chấp nhận (CHK014)**: email không tồn tại không bao giờ bị tạm chặn, nên người dò có thể suy ra một
  email có tài khoản sau 6 lần thử. Chấp nhận vì hệ thống nội bộ, mọi tài khoản do Admin tạo; FR-008 chỉ đảm bảo
  nội dung thông báo và thời gian phản hồi như nhau.
- **Rủi ro chấp nhận (CHK022)**: không chặn việc thử một mật khẩu trên nhiều tài khoản khác nhau (password
  spraying); giảm nhẹ bằng quy tắc mật khẩu FR-012 và nhật ký bảo mật.
- **Rủi ro chấp nhận (CHK023)**: kẻ xấu biết email có thể cố tình nhập sai để chặn người đó 15 phút; giảm nhẹ
  bằng việc Admin đặt lại mật khẩu (bỏ tạm chặn) và nhật ký bảo mật.
- **Rủi ro chấp nhận (CHK025)**: không có rotation, nên refresh token bị đánh cắp dùng được song song với chủ thật
  tới khi hết hạn; giảm nhẹ bằng httpOnly cookie, đăng xuất khỏi mọi thiết bị, và Admin khóa tài khoản.
- **Rủi ro chấp nhận (CHK026)**: bị hạ quyền vẫn giữ quyền cũ tối đa 15 phút (thời gian sống của phiên ngắn hạn).
