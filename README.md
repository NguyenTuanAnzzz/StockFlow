# StockFlow

Hệ thống quản lý tồn kho cho công ty có nhiều kho. Mục tiêu là biết chính xác tồn kho từng mặt hàng ở từng kho,
và mọi thay đổi tồn kho đều truy được ai làm, lúc nào, ở kho nào. Hệ thống không xử lý tiền: không giá, không hóa
đơn, không công nợ.

Dự án làm theo Spec-Driven Development với [GitHub Spec Kit](https://github.com/github/spec-kit): mỗi tính năng có
spec, plan và danh sách task trước khi viết code, test viết trước code.

## Trạng thái

| # | Tính năng | Trạng thái |
|---|---|---|
| 1 | Xác thực và phân quyền (Admin, Quản lý kho, Nhân viên kho) | Xong |
| 2 | Kho, phân người vào kho, danh mục sản phẩm, SKU, nhà cung cấp | Xong |
| 3 | Nhập kho, xuất kho, thẻ kho | Xong |
| 4 | Chuyển kho | Xong |
| 5 | Mức tối thiểu, đề xuất nhập hàng tự động, đơn mua hàng | Chưa làm |
| 6 | Kiểm kê | Chưa làm |
| 7 | Báo cáo | Chưa làm |
| 8 | Cập nhật thời gian thực (WebSocket) | Chưa làm |

Tính năng 1 gồm:

- Đăng nhập bằng email và mật khẩu; tạm chặn 15 phút sau 5 lần sai liên tiếp.
- Admin tạo tài khoản với mật khẩu tạm; người dùng bắt buộc đổi mật khẩu ở lần đăng nhập đầu.
- Đổi mật khẩu, Admin đặt lại mật khẩu, khóa và mở khóa tài khoản.
- Đăng xuất trên thiết bị này hoặc trên mọi thiết bị.
- Phân quyền theo vai trò, kiểm ở server; bảng test phân quyền phủ mọi endpoint cho từng vai trò.
- Nhật ký bảo mật: đăng nhập, sai mật khẩu, đổi vai trò, khóa tài khoản..., lọc theo người, loại và thời gian.

Tính năng 2 gồm:

- Admin tạo, sửa, ngừng và mở lại kho; phân Quản lý kho, Nhân viên kho vào một hoặc nhiều kho, mỗi lần phân và gỡ
  đều ghi nhật ký.
- Quản lý kho và Nhân viên kho chỉ thấy kho được phân, kiểm ở server. Gỡ khỏi kho thì mất quyền ngay ở yêu cầu kế tiếp.
- Danh mục dùng chung cho mọi kho: sản phẩm, SKU (mã duy nhất, kể cả khi hai người tạo cùng lúc) và nhà cung cấp.
  Quản lý kho sửa, vai trò khác chỉ xem.
- Tìm kiếm không cần gõ dấu; nhà cung cấp tìm được theo số điện thoại dù viết kiểu nào.
- Hai người cùng sửa một bản ghi: người lưu sau được báo tải lại, không ghi đè.

Tính năng 3 gồm:

- Phiếu nhập (từ nhà cung cấp hoặc tồn ban đầu) và phiếu xuất. Phiếu ở trạng thái nháp thì sửa, hủy, xóa được; chỉ khi
  xác nhận thì tồn kho mới đổi, và sau đó phiếu không sửa được nữa.
- Không bao giờ xuất quá tồn: 50 phiếu cùng tranh 10 món cuối thì đúng 10 phiếu thành công. Thiếu hàng thì báo đủ mọi
  SKU thiếu kèm số còn lại.
- Ghi sai thì lập phiếu bù liên kết với phiếu gốc, không sửa lịch sử.
- Xem tồn hiện tại theo kho và thẻ kho của từng SKU: mỗi dòng cho biết ai, lúc nào, phiếu nào, tồn sau đó còn bao nhiêu.
  Database chặn sửa và xóa thẻ kho.
- Tìm phiếu theo số, lọc theo kho, trạng thái và khoảng ngày.

Tính năng 4 gồm:

- Chuyển hàng qua hai bước: kho đi xác nhận xuất thì trừ tồn, kho đến xác nhận nhận thì mới cộng tồn. Giữa hai bước, hàng
  ở trạng thái "Đang chuyển", không tính vào kho nào.
- Nhận thiếu thì mỗi dòng thiếu phải có lý do, phần thiếu được ghi là hao hụt. Hàng không tới được thì kho đi nhận lại.
- Mỗi phiếu chỉ kết thúc một lần, kể cả khi hai người cùng bấm nhận, hoặc kho đến nhận đúng lúc kho đi nhận lại.
- Nhân viên chỉ làm được việc của đầu kho mình; người của kho đến thấy phiếu từ lúc hàng rời kho đi.
- Lọc phiếu theo kho đi, kho đến, trạng thái, khoảng ngày và "có hao hụt". Thẻ kho ghi cả hàng chuyển đi, chuyển đến và
  trả về.

## Công nghệ

- **Backend:** Java 17, Spring Boot 3.5, Spring Security (OAuth2 Resource Server, JWT), Spring Data JPA, Flyway,
  PostgreSQL 16. Test bằng JUnit 5, MockMvc, Testcontainers.
- **Frontend:** React 18, React Router, Vite.

Thiết kế phiên đăng nhập:

- Access token là JWT sống 15 phút, chỉ giữ trong bộ nhớ của trang, không lưu vào localStorage.
- Refresh token sống 7 ngày, nằm trong cookie httpOnly với Path `/api/auth`; database chỉ lưu mã băm SHA-256, nên
  lộ database cũng không dùng được token. Đăng xuất, đổi mật khẩu, khóa tài khoản đều xóa token khỏi database.
- Mọi `POST /api/auth/*` cần header `X-CSRF-Token` trùng với cookie `csrf_token` (double-submit).

## Chạy trên máy

Cần có Java 17 trở lên, Node 20 trở lên và Docker Desktop đang chạy.

1. Tạo database (PostgreSQL ở cổng 5433):

   ```
   docker compose up -d
   ```

2. Sao chép `backend/.env.example` thành `backend/.env` rồi điền giá trị. File `.env` không được commit.
   `JWT_SECRET` phải là chuỗi ngẫu nhiên dài ít nhất 32 byte. Admin đầu tiên được tạo từ `BOOTSTRAP_ADMIN_EMAIL`
   và `BOOTSTRAP_ADMIN_PASSWORD`, và phải đổi mật khẩu ở lần đăng nhập đầu.

3. Chạy backend (cổng 8080):

   ```
   cd backend
   ./mvnw spring-boot:run
   ```

   Trên Windows dùng `mvnw.cmd spring-boot:run`.

4. Chạy frontend (cổng 5173, tự chuyển `/api` sang backend):

   ```
   cd frontend
   npm install
   npm run dev
   ```

5. Mở http://localhost:5173 và đăng nhập bằng Admin đầu tiên. Tài liệu API ở
   http://localhost:8080/swagger-ui.html.

Chạy test backend (cần Docker vì Testcontainers tự bật PostgreSQL riêng):

```
cd backend
./mvnw test
```

Các kịch bản kiểm tra bằng tay nằm trong quickstart của [tính năng 1](specs/001-auth-rbac/quickstart.md),
[tính năng 2](specs/002-warehouse-catalog/quickstart.md), [tính năng 3](specs/003-receipts-issues-ledger/quickstart.md) và
[tính năng 4](specs/004-warehouse-transfers/quickstart.md).

## Triển khai

Khi đưa lên server thật, ứng dụng **bắt buộc chạy qua HTTPS** (FR-036): access token, refresh token và mật khẩu đi
trong request, nên HTTP thường để lộ chúng trên đường truyền.

| Biến | Giá trị khi triển khai | Vì sao |
|---|---|---|
| `COOKIE_SECURE` | `true` | Cookie chỉ gửi qua HTTPS. Đồng thời backend gửi header HSTS (`max-age` 1 năm, gồm subdomain) để trình duyệt luôn dùng HTTPS. |
| `COOKIE_SAME_SITE` | `Lax` nếu frontend và backend cùng domain; `None` nếu khác domain | Khác domain thì trình duyệt chỉ gửi cookie khi SameSite là `None`. `None` bắt buộc đi với `COOKIE_SECURE=true`, sai thì backend không khởi động. |
| `CORS_ALLOWED_ORIGIN` | Địa chỉ HTTPS của frontend, ví dụ `https://stockflow.example.com` | Chỉ trang này được gọi API kèm cookie. |
| `JWT_SECRET` | Chuỗi ngẫu nhiên mới, khác với máy local | Ai có khóa này thì tự ký được token Admin. |
| `BOOTSTRAP_ADMIN_RESET` | `false` | Chỉ đặt `true` một lần khi Admin quên mật khẩu. |
| `VITE_API_BASE_URL` (frontend, lúc build) | Để trống nếu cùng domain; địa chỉ backend nếu khác domain | Frontend gọi API theo địa chỉ này. |

HSTS được gửi cho mọi phản hồi khi `COOKIE_SECURE=true`, kể cả khi HTTPS kết thúc ở reverse proxy (Nginx, load
balancer) và backend chỉ nhận HTTP. Khi chạy local (`COOKIE_SECURE=false`) thì không gửi, để trình duyệt không nhớ ép
HTTPS cho `localhost`.

## Tài liệu

- [Mô tả bài toán](docs/bai-toan.md): bối cảnh, vai trò, quy tắc nghiệp vụ, thứ tự làm.
- Tính năng 1, xác thực và phân quyền:
  - [spec.md](specs/001-auth-rbac/spec.md): user story, yêu cầu chức năng, tiêu chí thành công
  - [plan.md](specs/001-auth-rbac/plan.md): kiến trúc và cấu trúc thư mục
  - [research.md](specs/001-auth-rbac/research.md): các quyết định kỹ thuật và lý do
  - [data-model.md](specs/001-auth-rbac/data-model.md): bảng và trạng thái
  - [contracts/auth-api.md](specs/001-auth-rbac/contracts/auth-api.md): endpoint và mã lỗi
  - [tasks.md](specs/001-auth-rbac/tasks.md): danh sách task theo phase
  - [quickstart.md](specs/001-auth-rbac/quickstart.md): cách chạy và kịch bản kiểm tra
- Tính năng 2, kho và danh mục:
  - [spec.md](specs/002-warehouse-catalog/spec.md): user story, yêu cầu chức năng, tiêu chí thành công
  - [plan.md](specs/002-warehouse-catalog/plan.md): kiến trúc và cấu trúc thư mục
  - [research.md](specs/002-warehouse-catalog/research.md): các quyết định kỹ thuật và lý do
  - [data-model.md](specs/002-warehouse-catalog/data-model.md): bảng, ràng buộc và quyền
  - [contracts/warehouse-catalog-api.md](specs/002-warehouse-catalog/contracts/warehouse-catalog-api.md): endpoint và mã lỗi
  - [tasks.md](specs/002-warehouse-catalog/tasks.md): danh sách task theo phase
  - [quickstart.md](specs/002-warehouse-catalog/quickstart.md): kịch bản kiểm tra và kết quả
- Tính năng 3, nhập kho, xuất kho và thẻ kho:
  - [spec.md](specs/003-receipts-issues-ledger/spec.md): user story, yêu cầu chức năng, tiêu chí thành công
  - [plan.md](specs/003-receipts-issues-ledger/plan.md): kiến trúc và cấu trúc thư mục
  - [research.md](specs/003-receipts-issues-ledger/research.md): các quyết định kỹ thuật và lý do
  - [data-model.md](specs/003-receipts-issues-ledger/data-model.md): bảng, bất biến và trigger bảo vệ
  - [contracts/stock-documents-api.md](specs/003-receipts-issues-ledger/contracts/stock-documents-api.md): endpoint và mã lỗi
  - [tasks.md](specs/003-receipts-issues-ledger/tasks.md): danh sách task theo phase
  - [quickstart.md](specs/003-receipts-issues-ledger/quickstart.md): kịch bản kiểm tra và kết quả
- Tính năng 4, chuyển kho:
  - [spec.md](specs/004-warehouse-transfers/spec.md): user story, yêu cầu chức năng, tiêu chí thành công
  - [plan.md](specs/004-warehouse-transfers/plan.md): kiến trúc và cấu trúc thư mục
  - [research.md](specs/004-warehouse-transfers/research.md): các quyết định kỹ thuật và lý do
  - [data-model.md](specs/004-warehouse-transfers/data-model.md): bảng, bất biến và trigger bảo vệ
  - [contracts/stock-transfers-api.md](specs/004-warehouse-transfers/contracts/stock-transfers-api.md): endpoint và mã lỗi
  - [tasks.md](specs/004-warehouse-transfers/tasks.md): danh sách task theo phase
  - [quickstart.md](specs/004-warehouse-transfers/quickstart.md): kịch bản kiểm tra và kết quả
