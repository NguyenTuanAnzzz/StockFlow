# Research: Xác thực và phân quyền (001-auth-rbac)

Mỗi mục: **Decision** (chọn gì), **Rationale** (vì sao), **Alternatives** (đã cân nhắc gì khác).

## R1. Kiểm tra access token

- **Decision**: Access token là JWT ký HMAC-SHA256 (HS256), sống 15 phút, xác thực bằng
  Spring Security OAuth2 Resource Server (`spring-boot-starter-oauth2-resource-server`, Nimbus JOSE).
  Claim: `sub` (user id), `role`, `pwd_change` (true/false), `iat`, `exp`.
- **Rationale**: Không phải tự viết filter kiểm chữ ký, hạn dùng; thư viện chuẩn của Spring, ít chỗ sai.
  Server không truy vấn database cho mỗi request → nhanh.
- **Alternatives**: Tự viết `OncePerRequestFilter` với thư viện jjwt (nhiều tutorial dùng, nhưng tự xử lý
  lỗi dễ sót); session trên server (mất tính stateless, khó khi deploy nhiều máy).

## R2. Dạng refresh token (đã duyệt, constitution 3.0.1)

- **Decision**: Refresh token là **chuỗi ngẫu nhiên 256 bit** (opaque, mã hóa Base64URL), **không phải JWT**.
  Database lưu SHA-256 của chuỗi này.
- **Rationale**: Refresh token đã được kiểm tra bằng cách tra database (mức 2), nên chữ ký và claim của JWT
  là thừa. Chuỗi ngẫu nhiên ngắn hơn, không chứa thông tin người dùng nếu bị lộ, và băm SHA-256 là đủ an toàn
  vì độ ngẫu nhiên 256 bit (khác mật khẩu người dùng đặt, không cần BCrypt).
- **Alternatives**: Refresh token dạng JWT như `prj-7` (đúng câu chữ constitution, nhưng phải vừa kiểm chữ ký
  vừa tra database, hai lớp làm cùng một việc).
- **Hệ quả**: constitution V đã sửa lên 3.0.1: "access token là JWT; refresh token là chuỗi ngẫu nhiên".

## R3. Đường dẫn cookie refresh token (đã duyệt, constitution 3.0.1)

- **Decision**: Cookie `refresh_token` có `Path=/api/auth` (thay vì `/api/auth/refresh`).
- **Rationale**: Đăng xuất cần biết **đúng refresh token nào** để xóa khỏi database. Nếu cookie chỉ gửi tới
  `/api/auth/refresh` thì `/api/auth/logout` không nhận được cookie, server chỉ xóa được cookie ở trình duyệt
  mà không thu hồi token — đúng điểm yếu đã thấy ở `prj-7`. `/api/auth` chỉ gồm login, refresh, logout nên
  phạm vi gửi cookie vẫn rất hẹp.
- **Alternatives**: Giữ `/api/auth/refresh` và cho logout gửi kèm token trong body (phải để JavaScript đọc
  được token → mất ý nghĩa httpOnly); đặt endpoint logout dưới `/api/auth/refresh/logout` (đường dẫn khó hiểu).
- **Hệ quả**: constitution V đã sửa lên 3.0.1: cookie gửi tới các đường dẫn dưới `/api/auth`.

## R4. Vô hiệu phiên trong tối đa 15 phút

- **Decision**: Khóa tài khoản, đặt lại mật khẩu, đổi mật khẩu, đăng xuất khỏi mọi thiết bị → **xóa mọi refresh
  token** của người dùng. Access token đang có vẫn dùng được tới khi hết hạn (≤ 15 phút). Đổi vai trò cũng
  có hiệu lực ở lần làm mới kế tiếp.
- **Rationale**: Đúng giới hạn "tối đa 15 phút" trong spec (FR-019, SC-003) mà không cần tra database ở mọi
  request.
- **Alternatives**: Danh sách đen access token hoặc cột `token_version` kiểm ở mọi request (cắt ngay lập tức
  nhưng mất ưu điểm stateless; spec không đòi hỏi).

## R5. Bắt buộc đổi mật khẩu

- **Decision**: Access token mang claim `pwd_change=true`. Một bộ lọc phân quyền chỉ cho phép
  `GET /api/me`, `POST /api/me/password`, `POST /api/auth/logout` khi claim này true; còn lại trả 403
  `PASSWORD_CHANGE_REQUIRED`. Đổi mật khẩu xong cấp access token mới với `pwd_change=false`.
- **Rationale**: Chặn ở server (FR-011), frontend chỉ dựa vào mã lỗi để chuyển màn hình.
- **Alternatives**: Chỉ chặn ở frontend (vi phạm constitution V: kiểm tra phải ở server).

## R6. Tạm chặn sau 5 lần sai

- **Decision**: Cột `failed_login_count`, `login_blocked_until` trên bảng người dùng. Sai lần thứ 5 → đặt
  `login_blocked_until = now + 15 phút`, đếm về 0. Đúng mật khẩu → đếm về 0. Đặt lại mật khẩu → bỏ chặn.
  Cập nhật trong transaction với khóa dòng (`SELECT ... FOR UPDATE`) để hai lần thử song song không đếm sai.
- **Rationale**: Đơn giản, không cần thêm hạ tầng.
- **Alternatives**: Đếm theo IP bằng Redis / Bucket4j (chống dò nhiều tài khoản tốt hơn, nhưng thêm hạ tầng;
  để sau).
- **Rủi ro đã biết**: kẻ xấu có thể cố tình nhập sai để chặn một người 15 phút. Chấp nhận ở phiên bản này
  (đã ghi trong spec Assumptions, CHK023).
- Lần thử trong lúc đang bị chặn không tăng bộ đếm (spec FR-010).

## R7. Email duy nhất không phân biệt hoa thường

- **Decision**: Chuẩn hóa email (`trim` + chữ thường) trước khi lưu và trước khi tìm; database có ràng buộc
  `UNIQUE` trên cột email. Hai lần tạo song song: lần sau vi phạm ràng buộc → trả 409 `EMAIL_TAKEN`.
- **Rationale**: Ràng buộc ở database là lớp bảo vệ cuối cùng cho trường hợp đồng thời; kiểm tra trước trong
  code chỉ để trả thông báo đẹp.
- **Alternatives**: Kiểu `citext` của PostgreSQL (cần bật extension); chỉ kiểm tra trong code (thua khi đồng thời).

## R8. Đúng một Admin (cập nhật sau duyệt checklist CHK013)

- **Decision**: Hệ thống chỉ có một Admin. API tạo người dùng và đổi vai trò chỉ nhận `MANAGER`, `STAFF`.
  Database có **chỉ mục duy nhất có điều kiện** `UNIQUE (role) WHERE role = 'ADMIN'` nên không thể có dòng
  Admin thứ hai, kể cả do lỗi code. Mọi thao tác khóa / đổi vai trò / đặt lại mật khẩu nhắm vào Admin trả 409
  `ADMIN_PROTECTED`.
- **Rationale**: Đơn giản hơn nhiều so với luật "Admin cuối cùng" (không cần khóa dòng và đếm); ràng buộc ở
  database là lớp bảo vệ cuối.
- **Alternatives**: Nhiều Admin + luật Admin cuối cùng (phương án cũ, phức tạp hơn mà dự án không cần).

## R9. Nhật ký bảo mật chỉ ghi thêm

- **Decision**: Bảng `security_event`; ứng dụng không có hàm sửa/xóa; thêm **trigger PostgreSQL** từ chối mọi
  `UPDATE`/`DELETE` trên bảng này. Ghi sự kiện trong cùng transaction với thao tác gốc (riêng đăng nhập thất
  bại ghi trong transaction riêng để không bị rollback theo).
- **Rationale**: FR-030 "kể cả Admin không sửa được" → chặn cả ở tầng database, không chỉ ở code.
- **Alternatives**: Chỉ không viết API sửa/xóa (người có quyền database vẫn sửa được).

## R10. Admin đầu tiên

- **Decision**: Khi khởi động, nếu chưa có Admin nào thì tạo Admin từ biến môi trường `BOOTSTRAP_ADMIN_EMAIL`,
  `BOOTSTRAP_ADMIN_PASSWORD`, trạng thái "phải đổi mật khẩu". Đã có Admin thì bỏ qua.
- **Đặt lại mật khẩu Admin (FR-031)**: nếu `BOOTSTRAP_ADMIN_RESET=true` khi khởi động, hệ thống đặt mật khẩu
  Admin bằng `BOOTSTRAP_ADMIN_PASSWORD`, bật "phải đổi mật khẩu", xóa mọi refresh token của Admin, ghi sự kiện
  `PASSWORD_RESET` với detail `bootstrap`. Người vận hành tắt biến này sau khi dùng.
- **Thiếu cấu hình**: chưa có Admin mà thiếu biến môi trường, hoặc mật khẩu không đạt FR-012 → ứng dụng
  **dừng khởi động** với thông báo rõ ràng (không chạy khi không ai đăng nhập được).
- **Rationale**: FR-002, không có mật khẩu trong mã nguồn (constitution V).
- **Alternatives**: Chèn sẵn trong migration (mật khẩu nằm trong Git).

## R11. Migration database

- **Decision**: Flyway, file SQL trong `backend/src/main/resources/db/migration`.
- **Rationale**: Lịch sử thay đổi schema nằm trong Git, chạy được lại trên máy khác và trong test.
- **Alternatives**: `ddl-auto=update` của Hibernate (không kiểm soát, không tạo được trigger).

## R12. Kiểm thử

- **Decision**:
  - Unit test Service: JUnit 5 + Mockito (logic tạm chặn, bảo vệ Admin, đổi mật khẩu).
  - Integration / API test: Spring Boot Test + MockMvc + **Testcontainers PostgreSQL** (database thật trong
    Docker, có trigger và ràng buộc thật).
  - Test phân quyền dạng bảng: mỗi endpoint × mỗi vai trò → mã trả về mong đợi (SC-002).
- **Rationale**: Ràng buộc UNIQUE, khóa dòng, trigger chỉ kiểm được trên PostgreSQL thật, không kiểm được bằng
  H2 hay mock.
- **Alternatives**: H2 in-memory (nhanh nhưng khác hành vi PostgreSQL).

## R13. Frontend gọi API và tự refresh

- **Decision**: `shared/api/client.js` bọc `fetch`: gắn `Authorization: Bearer <access token>` từ bộ nhớ, gặp
  401 thì gọi `/api/auth/refresh` (credentials `include`) **một lần dùng chung** cho mọi request đang chờ, rồi
  gửi lại. Refresh thất bại → về màn hình đăng nhập. Khi tải trang, gọi refresh để lấy lại access token
  (access token không lưu localStorage).
- **Rationale**: Constitution V và mục frontend; "một lần dùng chung" tránh 5 request cùng hết hạn gọi refresh
  5 lần.
- **Alternatives**: axios interceptor (thêm thư viện, cùng ý tưởng).

## R15. Chống CSRF cho endpoint dùng cookie (sau duyệt checklist CHK001)

- **Decision**: Mẫu "double-submit" có máy chủ phát mã:
  1. Frontend gọi `GET /api/auth/csrf` (kèm cookie). Server tạo mã ngẫu nhiên, trả trong **body** và đặt cookie
     httpOnly `csrf_token` (`Path=/api/auth`, cùng `Secure`/`SameSite` với refresh token).
  2. Mọi `POST /api/auth/login|refresh|logout` phải gửi header `X-CSRF-Token` bằng đúng mã đó. Server so header
     với cookie; thiếu hoặc khác → 403 `CSRF_INVALID`.
  3. Frontend giữ mã trong bộ nhớ; tải lại trang thì gọi lại bước 1.
- **Rationale**: Trang lạ có thể khiến trình duyệt **gửi** cookie, nhưng **không đọc được** body của
  `GET /api/auth/csrf` vì CORS chỉ cho domain frontend. Không có mã thì không tạo được header đúng. Cách này chạy
  được cả khi frontend và backend khác domain (frontend không đọc được cookie của domain backend, nên mã phải
  nằm trong body).
- **Alternatives**: Kiểm tra header `Origin` (đơn giản hơn, bạn đã chọn CSRF token để chắc hơn); `CsrfFilter` mặc
  định của Spring với cookie đọc được bằng JavaScript (không chạy khi khác domain).
- **Phạm vi**: Chỉ các endpoint dưới `/api/auth`. Các API khác dùng header `Authorization: Bearer`, trình duyệt
  không tự gửi, nên không bị CSRF.

## R14. Phiên bản

- **Decision**: Java 17, Spring Boot 3.5.x, PostgreSQL 16, Node 20+, React 18 + Vite, React Router.
- **Rationale**: Theo constitution; Spring Boot 3.5 là nhánh 3.x mới nhất còn hỗ trợ Java 17.
