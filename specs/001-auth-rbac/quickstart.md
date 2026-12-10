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

| # | Làm gì | Mong đợi | Spec |
|---|---|---|---|
| 1 | Đăng nhập bằng Admin đầu tiên | Bị đưa vào màn hình đổi mật khẩu, không vào được trang khác | US3, FR-011 |
| 2 | Đổi mật khẩu | Vào trang quản trị | US3 |
| 3 | Tạo 1 Quản lý kho, 1 Nhân viên kho | Tạo được, trạng thái "phải đổi mật khẩu" | US2 |
| 4 | Tạo thêm tài khoản trùng email nhưng viết hoa | Báo email đã dùng | FR-004 |
| 5 | Đăng nhập Nhân viên kho, sai mật khẩu 5 lần | Lần 6 báo tạm chặn 15 phút, kể cả nhập đúng | FR-010 |
| 6 | Admin đặt lại mật khẩu cho Nhân viên đó | Đăng nhập được ngay bằng mật khẩu tạm mới | FR-016 |
| 7 | Nhân viên đăng nhập trên 2 trình duyệt, bấm "đăng xuất mọi thiết bị" ở trình duyệt 1 | Trình duyệt 2 bị đưa về đăng nhập trong ≤ 15 phút | US4, SC-003 |
| 8 | Nhân viên gọi thẳng `POST /api/admin/users` (Swagger hoặc curl) | 403 `FORBIDDEN` | US6, FR-021 |
| 9 | Admin khóa Nhân viên đang đăng nhập | Nhân viên bị đưa ra ngoài trong ≤ 15 phút, đăng nhập lại báo bị khóa | US5 |
| 10 | Admin thử khóa chính mình, hoặc tạo tài khoản vai trò `ADMIN` | 409 `ADMIN_PROTECTED` / 400 | FR-003a, FR-020 |
| 11 | Đóng trình duyệt, mở lại sau vài phút | Vẫn đăng nhập (refresh từ cookie) | US1, SC-004 |
| 12 | Admin mở Nhật ký bảo mật, lọc theo Nhân viên ở bước 5 | Thấy 5 `LOGIN_FAILED`, 1 `LOGIN_BLOCKED`, mới nhất trên cùng | FR-029, SC-006 |
| 13 | Trong DevTools → Application → Local Storage | Không có token nào | Constitution V |
| 14 | Trong DevTools → Cookies | `refresh_token` có cờ HttpOnly, Path `/api/auth` | Research R3 |
| 15 | Gọi `POST /api/auth/refresh` bằng curl kèm cookie nhưng không có header `X-CSRF-Token` | 403 `CSRF_INVALID` | FR-032, research R15 |
| 16 | Đặt `BOOTSTRAP_ADMIN_RESET=true`, khởi động lại | Admin đăng nhập bằng mật khẩu trong cấu hình, bị bắt đổi mật khẩu; nhật ký có `PASSWORD_RESET` (bootstrap) | FR-031 |
| 17 | Tạo Nhân viên kho, sửa `temp_password_expires_at` trong database về quá khứ, đăng nhập bằng mật khẩu tạm | 403 `TEMP_PASSWORD_EXPIRED` | FR-005a |

Chi tiết endpoint và mã lỗi: xem [contracts/auth-api.md](contracts/auth-api.md).
Chi tiết bảng và trạng thái: xem [data-model.md](data-model.md).
