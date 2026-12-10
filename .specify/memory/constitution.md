# StockFlow Constitution

StockFlow là hệ thống quản lý nhiều kho hàng: sản phẩm theo SKU, tồn kho từng kho, phiếu nhập, phiếu xuất,
chuyển kho, đề xuất nhập hàng tự động khi dưới mức tối thiểu, kiểm kê, thẻ kho và báo cáo.
Hệ thống không xử lý tiền.
Mô tả nghiệp vụ chi tiết nằm ở `docs/bai-toan.md`.

## Core Principles

### I. Kiến trúc phân tầng

- Backend MUST chia 3 tầng: Controller → Service → Repository.
- Controller MUST NOT gọi thẳng Repository; Controller chỉ nhận request, validate, gọi Service
  và trả response.
- Logic nghiệp vụ (xác nhận chứng từ, chuyển kho, đề xuất nhập hàng, kiểm kê, phân quyền theo kho) MUST
  nằm ở tầng Service.

**Lý do**: tách trách nhiệm rõ ràng, giúp test Service độc lập bằng mock Repository.

### II. Test trước (KHÔNG THƯƠNG LƯỢNG)

- Test MUST được viết trước code implement (JUnit 5 + Mockito).
- Khi implement, test đã được duyệt MUST NOT bị sửa để code dễ qua. Nếu test sai, phải dừng lại,
  sửa spec/test qua bước duyệt riêng rồi mới implement tiếp.
- Logic xác nhận chứng từ, chuyển kho, đề xuất nhập hàng tự động, kiểm kê và phân quyền theo kho MUST có
  test đầy đủ,
  gồm cả các trường hợp biên trong `docs/bai-toan.md` mục 7.

**Lý do**: test là định nghĩa "thế nào là đúng"; khóa test ngăn việc chỉnh test cho khớp code sai.

### III. Toàn vẹn dữ liệu

- Tồn kho MUST chỉ thay đổi khi xác nhận chứng từ (nhập, xuất, chuyển, kiểm kê); MUST NOT có chức năng
  sửa trực tiếp con số tồn kho.
- Xác nhận chứng từ và tạo đề xuất nhập hàng tự động MUST chạy trong transaction.
- Tồn kho MUST NOT bao giờ bị âm, kể cả khi nhiều người xác nhận phiếu cùng lúc.
- Xác nhận cùng một chứng từ nhiều lần MUST chỉ có hiệu lực một lần.
- Chuyển kho MUST bảo toàn tổng số hàng: kho đi + đang chuyển + kho đến + hao hụt luôn bằng trước khi chuyển.
- Đề xuất nhập hàng tự động MUST NOT bị tạo trùng cho cùng SKU và kho khi đã có đề xuất hoặc đơn chưa hoàn tất.
- Chứng từ đã xác nhận và thẻ kho MUST NOT bị sửa hoặc xóa; sửa sai bằng chứng từ bù.
- Chuyển trạng thái chứng từ và đơn mua hàng MUST theo đúng sơ đồ trong `docs/bai-toan.md` mục 5.3 và 5.7;
  chuyển sai thứ tự MUST bị từ chối.

**Lý do**: con số tồn kho phải luôn giải thích được bằng chuỗi chứng từ; sai một lần là mất niềm tin.

### IV. API nhất quán

- API MUST theo phong cách REST.
- Mọi lỗi MUST trả về JSON thống nhất gồm mã lỗi và thông báo.
- Mọi input từ client MUST được validate.
- API MUST có tài liệu Swagger (OpenAPI).

**Lý do**: frontend và người dùng API xử lý lỗi theo một cách duy nhất, dễ tích hợp và kiểm thử.

### V. Bảo mật xác thực

- Xác thực bằng access token là JWT (~15 phút) và refresh token là chuỗi ngẫu nhiên ≥ 256 bit (~7 ngày).
- Refresh token MUST gửi qua httpOnly cookie, cookie chỉ gửi tới các đường dẫn dưới `/api/auth`
  (login, refresh, logout) để đăng xuất thu hồi được đúng token.
- Thuộc tính `Secure` và `SameSite` của cookie MUST cấu hình qua biến môi trường
  (local: `Lax`; deploy khác domain: `None` + `Secure`).
- Refresh token MUST được lưu trong database dưới dạng mã băm (SHA-256), MUST NOT lưu nguyên token.
- Khi refresh, server MUST kiểm tra token còn tồn tại trong database.
- Đăng xuất MUST xóa token khỏi database; MUST hỗ trợ "đăng xuất khỏi mọi thiết bị" bằng cách xóa
  mọi refresh token của người dùng.
- Frontend MUST giữ access token trong bộ nhớ, MUST NOT lưu vào localStorage.
- Phân quyền 3 vai trò: Admin, Quản lý kho, Nhân viên kho. Không có đăng ký tự do.
- Quản lý kho và Nhân viên kho MUST chỉ đọc và thao tác được dữ liệu của các kho được phân;
  kiểm tra quyền theo kho MUST thực hiện ở server, không dựa vào frontend.
- Mật khẩu MUST mã hóa bằng BCrypt.
- CORS MUST chỉ cho phép domain của frontend.
- Secret (khóa JWT, mật khẩu database...) MUST NOT được đưa lên GitHub.

**Lý do**: thu hồi được phiên đăng nhập; người ở kho này không thao tác được trên kho khác.

## Ràng buộc công nghệ

- Backend: Java 17, Spring Boot 3, PostgreSQL, build bằng Maven.
- Môi trường phát triển: dùng Docker để chạy database.
- Frontend: React (Vite), gọi API backend qua REST.
- Frontend MUST tự động refresh token khi access token hết hạn.
- Cập nhật thời gian thực: WebSocket (Spring WebSocket + STOMP). Kết nối MUST xác thực bằng access token;
  người dùng chỉ nhận kênh của mình. Client MUST tự kết nối lại và tải lại dữ liệu khi kết nối lại.
- Cấu trúc repo: 2 thư mục `backend/` và `frontend/`.
- Frontend MUST tổ chức thư mục theo tính năng (folder by feature):

  ```text
  frontend/src/
  ├── features/          # mỗi tính năng một thư mục, chứa đủ components, hooks, api, pages của nó
  │   ├── auth/          # đăng nhập, refresh token, quản lý tài khoản
  │   ├── warehouses/    # kho, phân người vào kho
  │   ├── catalog/       # sản phẩm, SKU, nhà cung cấp
  │   ├── inventory/     # tồn kho, thẻ kho
  │   ├── receipts/      # phiếu nhập
  │   ├── issues/        # phiếu xuất
  │   ├── transfers/     # chuyển kho
  │   ├── purchasing/    # mức tối thiểu, đề xuất nhập hàng, đơn mua hàng
  │   ├── stocktakes/    # kiểm kê
  │   └── reports/       # báo cáo nhập xuất tồn, gợi ý nhu cầu
  ├── shared/            # chỉ chứa thứ dùng chung từ 2 tính năng trở lên
  │   ├── components/    # Button, Modal, Table...
  │   ├── api/           # client gọi API, tự gắn access token và refresh khi hết hạn
  │   └── hooks/
  ├── routes/            # khai báo route, chặn route theo vai trò
  └── App.jsx
  ```

- Một tính năng MUST NOT import file nội bộ của tính năng khác; thứ cần dùng chung MUST chuyển
  vào `shared/`.

## Quy trình phát triển

- Mỗi tính năng đi theo quy trình Spec Kit: specify → clarify → plan → checklist → tasks →
  analyze → implement → converge.
- Thứ tự tính năng theo `docs/bai-toan.md` mục 9.
- Mọi plan MUST đối chiếu với constitution này trước khi chia task.

## Governance

- Constitution này ưu tiên cao hơn mọi quy ước khác trong dự án.
- Sửa đổi constitution MUST được ghi lại, tăng version theo semantic versioning
  (MAJOR: bỏ hoặc định nghĩa lại nguyên tắc; MINOR: thêm nguyên tắc hoặc mở rộng đáng kể;
  PATCH: sửa câu chữ).
- Mỗi lần review code MUST kiểm tra tuân thủ các nguyên tắc trên; mọi ngoại lệ MUST được giải thích.

**Version**: 3.0.1 | **Ratified**: 2026-12-10 | **Last Amended**: 2026-12-10
