# Data Model: Xác thực và phân quyền (001-auth-rbac)

## Bảng `app_user`

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | bigint | PK, tự tăng | |
| `email` | varchar(254) | NOT NULL, UNIQUE | Lưu dạng đã chuẩn hóa (trim + chữ thường) — FR-004 |
| `password_hash` | varchar(100) | NOT NULL | BCrypt — FR-015 |
| `full_name` | varchar(100) | NOT NULL | |
| `role` | varchar(20) | NOT NULL, CHECK in (`ADMIN`, `MANAGER`, `STAFF`) | Đúng một vai trò — FR-025. Chỉ mục duy nhất có điều kiện `WHERE role = 'ADMIN'`: tối đa một Admin — FR-003a |
| `status` | varchar(20) | NOT NULL, CHECK in (`ACTIVE`, `LOCKED`) | Không có xóa — FR-027 |
| `must_change_password` | boolean | NOT NULL, mặc định true | FR-005, FR-011 |
| `temp_password_expires_at` | timestamptz | NULL | Đặt = thời điểm tạo/đặt lại + 7 ngày; NULL khi đã đổi mật khẩu, và với Admin — FR-005a |
| `failed_login_count` | int | NOT NULL, mặc định 0, ≥ 0 | FR-010 |
| `login_blocked_until` | timestamptz | NULL | Tạm chặn 15 phút |
| `created_by` | bigint | FK → `app_user.id`, NULL | NULL với Admin đầu tiên |
| `created_at` | timestamptz | NOT NULL | |
| `updated_at` | timestamptz | NOT NULL | |

Tên `app_user` thay vì `user` vì `user` là từ khóa trong PostgreSQL.

**Quy tắc kiểm tra**

- Email đúng định dạng, tối đa 254 ký tự.
- Mật khẩu (khi tạo, đổi, đặt lại): 8–64 ký tự, có ít nhất một chữ cái và một chữ số — FR-012.
- Tài khoản Admin: không khóa, không đổi vai trò, không đặt lại mật khẩu qua API — FR-020.
- Họ tên không rỗng, tối đa 100 ký tự.

**Trạng thái tài khoản**

```text
ACTIVE ⇄ LOCKED        (chỉ Admin đổi, chỉ cho MANAGER/STAFF; không có trạng thái "đã xóa")
```

Cờ `must_change_password`:

```text
true  --(người dùng đổi mật khẩu)--> false            (temp_password_expires_at = NULL)
false --(Admin tạo mới / Admin đặt lại mật khẩu)--> true  (temp_password_expires_at = now + 7 ngày)
```

## Bảng `refresh_token`

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | bigint | PK | |
| `user_id` | bigint | NOT NULL, FK → `app_user.id` | |
| `token_hash` | char(64) | NOT NULL, UNIQUE | SHA-256 dạng hex của token — research R2 |
| `created_at` | timestamptz | NOT NULL | |
| `expires_at` | timestamptz | NOT NULL | `created_at` + 7 ngày — FR-009 |
| `user_agent` | varchar(255) | NULL | Hiển thị "thiết bị" nếu sau này cần |

Chỉ mục: `user_id` (để xóa mọi token của một người).

**Vòng đời**: tạo khi đăng nhập hoặc đổi mật khẩu; **xóa** khi đăng xuất (một dòng), đăng xuất khỏi mọi thiết bị,
đổi mật khẩu, Admin đặt lại mật khẩu, Admin khóa tài khoản (mọi dòng của người đó). Dòng hết hạn có thể dọn
định kỳ.

## Bảng `security_event` (chỉ ghi thêm)

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `id` | bigint | PK | |
| `type` | varchar(40) | NOT NULL | Xem danh sách bên dưới |
| `actor_id` | bigint | FK → `app_user.id`, NULL | Người thực hiện; NULL nếu chưa đăng nhập |
| `target_user_id` | bigint | FK → `app_user.id`, NULL | Tài khoản bị tác động |
| `target_email` | varchar(254) | NULL | Email đã nhập khi đăng nhập thất bại (có thể không tồn tại) |
| `ip_address` | varchar(45) | NULL | |
| `detail` | varchar(255) | NULL | Ví dụ: "STAFF → MANAGER" |
| `occurred_at` | timestamptz | NOT NULL | |

Chỉ mục: (`target_user_id`, `occurred_at` giảm dần), (`type`, `occurred_at` giảm dần) — phục vụ lọc ở FR-029.

Trigger: từ chối mọi `UPDATE` và `DELETE` — FR-030, research R9.

**Loại sự kiện** (FR-024):

| `type` | Khi nào |
|---|---|
| `LOGIN_SUCCESS` | Đăng nhập thành công |
| `LOGIN_FAILED` | Sai email hoặc mật khẩu |
| `LOGIN_BLOCKED` | Bị tạm chặn (lần sai thứ 5, hoặc thử khi đang bị chặn) |
| `LOGIN_REJECTED_LOCKED` | Đăng nhập vào tài khoản bị khóa |
| `PASSWORD_CHANGED` | Người dùng tự đổi mật khẩu |
| `PASSWORD_RESET` | Admin đặt lại mật khẩu; hoặc đặt lại mật khẩu Admin khi khởi động (`detail = bootstrap`) |
| `USER_CREATED` | Admin tạo tài khoản |
| `ROLE_CHANGED` | Admin đổi vai trò |
| `USER_LOCKED` / `USER_UNLOCKED` | Admin khóa / mở khóa |
| `LOGOUT_ALL` | Đăng xuất khỏi mọi thiết bị |

## Quan hệ

```text
app_user 1 ──< refresh_token
app_user 1 ──< security_event (actor_id)
app_user 1 ──< security_event (target_user_id)
app_user 1 ──< app_user (created_by)
```

## Quyền theo vai trò (phạm vi tính năng 1)

| Chức năng | ADMIN | MANAGER | STAFF |
|---|---|---|---|
| Đăng nhập, đăng xuất, đổi mật khẩu của mình | ✓ | ✓ | ✓ |
| Tạo, khóa, mở khóa, đổi vai trò, đặt lại mật khẩu Quản lý kho / Nhân viên kho | ✓ | ✗ | ✗ |
| Xem nhật ký bảo mật | ✓ | ✗ | ✗ |
| Duyệt đề xuất, kiểm kê (tính năng 5, 6) | ✗ | ✓ | ✗ |
| Tạo, xác nhận chứng từ kho (tính năng 3, 4, 6) | ✗ | ✗ | ✓ |

Hai dòng cuối được ghi để các tính năng sau tuân theo (FR-026, FR-028); tính năng 1 chưa có các endpoint đó.
