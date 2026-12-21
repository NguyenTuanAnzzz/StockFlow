# Quickstart: kiểm chứng tính năng 001-auth-rbac

Hướng dẫn chạy và kiểm tra tính năng hoạt động đúng. Không chứa code triển khai.

## Cần có

- Java 17, Maven 3.9+ (hoặc `mvnw` trong `backend/`)
- Node 20+
- Docker Desktop đang chạy (database và Testcontainers đều cần)

## Biến môi trường (file `backend/.env`, không commit)

| Biến | Ví dụ local | Ghi chú |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5433/stockflow` | Cổng 5433 để không đụng PostgreSQL cài sẵn trên máy |
| `DB_USER` / `DB_PASSWORD` | `stockflow` / `stockflow` | |
| `JWT_SECRET` | chuỗi ngẫu nhiên ≥ 32 byte | Khóa ký access token |
| `BOOTSTRAP_ADMIN_EMAIL` | `admin@stockflow.local` | Admin đầu tiên (research R10) |
| `BOOTSTRAP_ADMIN_PASSWORD` | mật khẩu tạm đủ mạnh | Phải đổi ở lần đăng nhập đầu |
| `BOOTSTRAP_ADMIN_RESET` | `false` | Đặt `true` một lần để đặt lại mật khẩu Admin khi Admin quên (FR-031) |
| `COOKIE_SECURE` | `false` | `true` khi deploy HTTPS |
| `COOKIE_SAME_SITE` | `Lax` | `None` khi frontend khác domain |
| `CORS_ALLOWED_ORIGIN` | `http://localhost:5173` | |

Repo chỉ commit `backend/.env.example` với giá trị giả.

## Chạy

1. `docker compose up -d` (PostgreSQL 16, cổng 5433 trên máy). Xem bằng pgAdmin/DBeaver: host `localhost`, port `5433`.
2. Backend: trong `backend/`, chạy `mvnw spring-boot:run` → Flyway tạo bảng, tạo Admin đầu tiên.
3. Frontend: trong `frontend/`, chạy `npm install` rồi `npm run dev` → mở `http://localhost:5173`.
4. Swagger: `http://localhost:8080/swagger-ui.html`.

## Chạy test

- Trong `backend/`: `mvnw test` (cần Docker cho Testcontainers).
- Mong đợi: toàn bộ test xanh, gồm bộ test phân quyền dạng bảng (SC-002).

## Kịch bản kiểm tra thủ công

| # | Làm gì | Mong đợi | Spec | Kết quả (2026-12-21) |
|---|---|---|---|---|
| 1 | Đăng nhập bằng Admin đầu tiên | Bị đưa vào màn hình đổi mật khẩu, không vào được trang khác | US3, FR-011 | Đạt: đăng nhập 200, `mustChangePassword=true`, gọi API khác 403 `PASSWORD_CHANGE_REQUIRED` |
| 2 | Đổi mật khẩu | Vào trang quản trị | US3 | Đạt: đổi 200, danh sách tài khoản 200 |
| 3 | Tạo 1 Quản lý kho, 1 Nhân viên kho | Tạo được, trạng thái "phải đổi mật khẩu" | US2 | Đạt: 201 / 201, cả hai `mustChangePassword=true` |
| 4 | Tạo thêm tài khoản trùng email nhưng viết hoa | Báo email đã dùng | FR-004 | Đạt: 409 `EMAIL_TAKEN` |
| 5 | Đăng nhập Nhân viên kho, sai mật khẩu 5 lần, rồi nhập đúng | Lần sai thứ 5 đã báo tạm chặn 15 phút; lần 6 nhập đúng vẫn bị chặn | FR-010 | Đạt: 401 ×4, lần 5 403 `LOGIN_BLOCKED` (`retryAfterSeconds=900`), lần 6 đúng mật khẩu vẫn 403 |
| 6 | Admin đặt lại mật khẩu cho Nhân viên đó | Đăng nhập được ngay bằng mật khẩu tạm mới | FR-016 | Đạt: đặt lại 200, đăng nhập bằng mật khẩu tạm mới 200 |
| 7 | Nhân viên đăng nhập trên 2 trình duyệt, bấm "đăng xuất mọi thiết bị" ở trình duyệt 1 | Trình duyệt 2 bị đưa về đăng nhập trong ≤ 15 phút | US4, SC-003 | Đạt: logout-all 204; trình duyệt 2 còn dùng access token tới khi hết hạn, refresh 401 |
| 8 | Nhân viên gọi thẳng `POST /api/admin/users` (Swagger hoặc curl) | 403 `FORBIDDEN` | US6, FR-021 | Đạt: 403 `FORBIDDEN` |
| 9 | Admin khóa Nhân viên đang đăng nhập | Nhân viên bị đưa ra ngoài trong ≤ 15 phút, đăng nhập lại báo bị khóa | US5 | Đạt: khóa 200, refresh 401, đăng nhập lại 403 `ACCOUNT_LOCKED` |
| 10 | Admin thử khóa chính mình, hoặc tạo tài khoản vai trò `ADMIN` | 409 `ADMIN_PROTECTED` / 400 | FR-003a, FR-020 | Đạt: khóa chính mình 409 `ADMIN_PROTECTED`; tạo `ADMIN` 400 `VALIDATION_FAILED` |
| 11 | Đóng trình duyệt, mở lại sau vài phút | Vẫn đăng nhập (refresh từ cookie) | US1, SC-004 | Đạt: tải lại trang (mất bộ nhớ trang) vẫn đăng nhập nhờ refresh từ cookie |
| 12 | Admin mở Nhật ký bảo mật, lọc theo Nhân viên ở bước 5 | Thấy 5 `LOGIN_FAILED` và 2 `LOGIN_BLOCKED` (lần sai thứ 5 và lần thử khi đang bị chặn, data-model.md), mới nhất trên cùng | FR-029, SC-006 | Đạt: 5 `LOGIN_FAILED`, 2 `LOGIN_BLOCKED`, sắp mới nhất trước |
| 13 | Trong DevTools → Application → Local Storage | Không có token nào | Constitution V | Đạt: localStorage, sessionStorage trống; JS không đọc được cookie nào |
| 14 | Trong DevTools → Cookies | `refresh_token` có cờ HttpOnly, Path `/api/auth` | Research R3 | Đạt: `HttpOnly; Path=/api/auth; Max-Age=604800; SameSite=Lax` |
| 15 | Gọi `POST /api/auth/refresh` bằng curl kèm cookie nhưng không có header `X-CSRF-Token` | 403 `CSRF_INVALID` | FR-032, research R15 | Đạt: 403 `CSRF_INVALID` |
| 16 | Đặt `BOOTSTRAP_ADMIN_RESET=true`, khởi động lại | Admin đăng nhập bằng mật khẩu trong cấu hình, bị bắt đổi mật khẩu; nhật ký có `PASSWORD_RESET` (bootstrap) | FR-031 | Đạt: đăng nhập bằng mật khẩu cấu hình, bị bắt đổi mật khẩu; nhật ký `PASSWORD_RESET` detail `bootstrap`; log có cảnh báo đặt lại biến |
| 17 | Tạo Nhân viên kho, sửa `temp_password_expires_at` trong database về quá khứ, đăng nhập bằng mật khẩu tạm | 403 `TEMP_PASSWORD_EXPIRED` | FR-005a | Đạt: 403 `TEMP_PASSWORD_EXPIRED` |

Cách chạy lần kiểm 2026-12-21 (T069): môi trường riêng (PostgreSQL mới ở cổng 5434, backend cổng 8081, frontend
cổng 5174, Admin đầu tiên tạo từ cấu hình), không đụng database phát triển. Kịch bản 1–10, 12, 15–17 chạy bằng
script gọi API thật; 11, 13, 14 kiểm trên trình duyệt. Toàn bộ `mvnw test`: 110 test, 0 lỗi.

**Thời gian đăng nhập (SC-001, dưới 2 giây):** 20 lần `POST /api/auth/login` trên máy local: trung vị 111 ms,
p95 123 ms, chậm nhất 132 ms. Đạt.

Chi tiết endpoint và mã lỗi: xem [contracts/auth-api.md](contracts/auth-api.md).
Chi tiết bảng và trạng thái: xem [data-model.md](data-model.md).
