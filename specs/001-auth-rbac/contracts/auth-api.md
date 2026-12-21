# API Contract: Xác thực và phân quyền (001-auth-rbac)

Mọi đường dẫn bắt đầu bằng `/api`. Body là JSON. Endpoint có ký hiệu 🔒 cần header
`Authorization: Bearer <access token>`.

## Định dạng lỗi chung (constitution IV)

```json
{
  "code": "EMAIL_TAKEN",
  "message": "Email đã được sử dụng",
  "fieldErrors": [{ "field": "email", "message": "..." }],
  "timestamp": "2026-12-10T08:00:00Z",
  "path": "/api/admin/users"
}
```

`fieldErrors` chỉ có khi lỗi validate (400).

| HTTP | `code` | Khi nào |
|---|---|---|
| 400 | `VALIDATION_FAILED` | Dữ liệu gửi lên không hợp lệ |
| 400 | `PASSWORD_POLICY` | Mật khẩu không đủ mạnh (FR-012) |
| 400 | `PASSWORD_REUSED` | Mật khẩu mới trùng mật khẩu cũ (FR-013) |
| 400 | `CURRENT_PASSWORD_WRONG` | Nhập sai mật khẩu hiện tại khi đổi |
| 401 | `INVALID_CREDENTIALS` | Sai email hoặc mật khẩu (không nói rõ cái nào — FR-008) |
| 401 | `UNAUTHENTICATED` | Thiếu hoặc hết hạn access token |
| 401 | `REFRESH_INVALID` | Refresh token không có, hết hạn, hoặc đã bị thu hồi |
| 403 | `ACCOUNT_LOCKED` | Tài khoản bị khóa |
| 403 | `LOGIN_BLOCKED` | Đang bị tạm chặn do sai 5 lần; kèm `retryAfterSeconds` |
| 403 | `PASSWORD_CHANGE_REQUIRED` | Phải đổi mật khẩu trước (FR-011) |
| 403 | `FORBIDDEN` | Vai trò không được phép (FR-021) |
| 404 | `USER_NOT_FOUND` | Không có người dùng |
| 409 | `EMAIL_TAKEN` | Email đã dùng, kể cả tài khoản bị khóa (FR-004, FR-027) |
| 403 | `TEMP_PASSWORD_EXPIRED` | Mật khẩu tạm quá 7 ngày chưa đổi; chỉ trả sau khi đúng mật khẩu (FR-005a) |
| 403 | `CSRF_INVALID` | Thiếu hoặc sai header `X-CSRF-Token` ở endpoint `/api/auth/*` (FR-032) |
| 409 | `ADMIN_PROTECTED` | Khóa, đổi vai trò, đặt lại mật khẩu tài khoản Admin (FR-020) |

## Cookie refresh token

```text
Set-Cookie: refresh_token=<chuỗi ngẫu nhiên>; HttpOnly; Path=/api/auth; Max-Age=604800;
            SameSite=<COOKIE_SAME_SITE>; Secure=<COOKIE_SECURE>
```

Xem research R2, R3.

## Đối tượng dùng chung

**UserView**

```json
{ "id": 7, "email": "an@kho.vn", "fullName": "Nguyễn An", "role": "STAFF",
  "status": "ACTIVE", "mustChangePassword": false, "createdAt": "2026-12-10T08:00:00Z" }
```

**TokenResponse**

```json
{ "accessToken": "eyJ...", "expiresIn": 900, "user": { "...": "UserView" } }
```

## Xác thực

Mọi `POST /api/auth/*` cần header `X-CSRF-Token` lấy từ `GET /api/auth/csrf`; thiếu hoặc sai → 403
`CSRF_INVALID` (research R15).

| Method | Path | Body | Thành công | Lỗi thường gặp |
|---|---|---|---|---|
| GET | `/api/auth/csrf` | — | 200 `{ csrfToken }` + Set-Cookie `csrf_token` (HttpOnly, `Path=/api/auth`) | — |
| POST | `/api/auth/login` | `{ email, password }` | 200 `TokenResponse` + Set-Cookie | 401 `INVALID_CREDENTIALS`, 403 `ACCOUNT_LOCKED`, 403 `LOGIN_BLOCKED` |
| POST | `/api/auth/refresh` | (cookie) | 200 `TokenResponse` | 401 `REFRESH_INVALID`, 403 `ACCOUNT_LOCKED` |
| POST | `/api/auth/logout` | (cookie) | 204, xóa token khỏi database, cookie hết hạn | luôn 204 kể cả không có cookie |
| POST | `/api/auth/logout-all` 🔒 | — (cần cả Bearer và `X-CSRF-Token`) | 204, xóa mọi refresh token của mình, cookie hết hạn | 401 |

Ghi chú:
- Login so mật khẩu **cả khi email không tồn tại** (so với một hash giả) để thời gian phản hồi như nhau,
  tránh dò email qua độ trễ (FR-008).
- Thứ tự kiểm tra khi login: đang bị tạm chặn → sai mật khẩu → bị khóa → mật khẩu tạm hết hạn → thành công.
  Kiểm tra bị khóa và hết hạn **sau** mật khẩu để người lạ không dò được trạng thái tài khoản.
- Không ghi mật khẩu, token, mã CSRF vào log (FR-033).

## Tài khoản của tôi

| Method | Path | Body | Thành công | Lỗi |
|---|---|---|---|---|
| GET | `/api/me` 🔒 | — | 200 `UserView` | 401 |
| POST | `/api/me/password` 🔒 | `{ currentPassword, newPassword }` | 200 `TokenResponse` + Set-Cookie mới; mọi refresh token cũ bị xóa (FR-014) | 400 `CURRENT_PASSWORD_WRONG`, `PASSWORD_POLICY`, `PASSWORD_REUSED`; 403 `TEMP_PASSWORD_EXPIRED` |

Khi `mustChangePassword = true`, chỉ 3 endpoint được phép: `GET /api/me`, `POST /api/me/password`,
`POST /api/auth/logout`. Còn lại trả 403 `PASSWORD_CHANGE_REQUIRED`.

## Quản trị (chỉ ADMIN)

| Method | Path | Body / Query | Thành công | Lỗi |
|---|---|---|---|---|
| GET | `/api/admin/users` 🔒 | `?q=&role=&status=&page=0&size=20` | 200 trang `UserView` | 403 |
| GET | `/api/admin/users/{id}` 🔒 | — | 200 `UserView` | 403, 404 `USER_NOT_FOUND` |
| POST | `/api/admin/users` 🔒 | `{ email, fullName, role, temporaryPassword }` (`role`: `MANAGER` hoặc `STAFF`) | 201 `UserView` | 400, 409 `EMAIL_TAKEN` |
| PATCH | `/api/admin/users/{id}/role` 🔒 | `{ role }` (`MANAGER` hoặc `STAFF`) | 200 `UserView` | 400, 404, 409 `ADMIN_PROTECTED` |
| POST | `/api/admin/users/{id}/lock` 🔒 | — | 200 `UserView`, xóa mọi refresh token người đó; khóa lại tài khoản đã khóa không ghi thêm sự kiện | 404, 409 `ADMIN_PROTECTED` |
| POST | `/api/admin/users/{id}/unlock` 🔒 | — | 200 `UserView`; phiên cũ không dùng lại được | 404, 409 `ADMIN_PROTECTED` |
| POST | `/api/admin/users/{id}/reset-password` 🔒 | `{ temporaryPassword }` | 200 `UserView`; xóa refresh token, bỏ tạm chặn, `mustChangePassword=true` (FR-016) | 400 `PASSWORD_POLICY`, 404, 409 `ADMIN_PROTECTED` |
| GET | `/api/admin/security-events` 🔒 | `?userId=&type=&from=&to=&page=0&size=50` | 200 trang `SecurityEventView`, mới nhất trước (FR-029) | 400 `VALIDATION_FAILED` (`type` lạ, `from`/`to` sai định dạng, `to` không sau `from`), 403 |

**Trang kết quả** (`size` tối đa 100, sắp xếp mới tạo trước):

```json
{ "content": [ { "...": "UserView" } ], "page": 0, "size": 20, "totalElements": 42, "totalPages": 3 }
```
Không có `DELETE` cho người dùng (FR-027) và không có sửa/xóa sự kiện (FR-030).

Lọc nhật ký: `userId` khớp cả người thực hiện (`actor`) lẫn người bị tác động (`targetUser`); `from`, `to` là thời
điểm ISO-8601, lấy sự kiện trong khoảng `[from, to)`; `size` mặc định 50, tối đa 100. `actor` là `null` khi không có
người thực hiện (ví dụ đăng nhập sai). Mọi `/api/admin/**` bị chặn ở tầng filter cho người không phải ADMIN, nên
họ luôn nhận 403 trước khi body được kiểm.
**SecurityEventView**

```json
{ "id": 120, "type": "LOGIN_FAILED", "actor": null,
  "targetUser": { "id": 7, "email": "an@kho.vn" }, "targetEmail": "an@kho.vn",
  "ipAddress": "203.0.113.5", "detail": null, "occurredAt": "2026-12-10T02:00:00Z" }
```

## Tài liệu sống

Khi chạy backend, Swagger UI ở `/swagger-ui.html`, OpenAPI JSON ở `/v3/api-docs` (constitution IV).
File này là hợp đồng gốc; Swagger phải khớp với nó.
