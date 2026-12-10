---

description: "Task list for 001-auth-rbac"
---

# Tasks: Xác thực và phân quyền

**Input**: Design documents from `/specs/001-auth-rbac/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/auth-api.md, quickstart.md

**Tests**: BẮT BUỘC. Constitution II (Test trước, không thương lượng): trong mỗi phase, task test đứng trước task
implement, phải chạy **đỏ** trước khi implement, và **không được sửa** sau khi đã duyệt.

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (US1…US6 trong spec.md)
- Đường dẫn backend gốc: `backend/src/main/java/com/stockflow/` (viết tắt `BE/`), test:
  `backend/src/test/java/com/stockflow/` (viết tắt `BT/`). Frontend: `frontend/src/` (viết tắt `FE/`).

Thứ tự phase theo phụ thuộc thực tế: US1 (đăng nhập) → US3 (đổi mật khẩu, vì tài khoản mới nào cũng phải đổi
trước khi dùng) → US2 (Admin quản lý tài khoản) → US6 (phân quyền + nhật ký) → US4 (đăng xuất) → US5 (khóa).

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Khởi tạo dự án

- [x] T001 Tạo `docker-compose.yml` ở gốc repo chạy PostgreSQL 16 (database `stockflow`, user/password lấy từ biến môi trường, volume dữ liệu)
- [x] T002 Khởi tạo Maven project Spring Boot 3.5.x, Java 17 trong `backend/pom.xml` với: web, security, oauth2-resource-server, data-jpa, validation, flyway-core, flyway-database-postgresql, postgresql, springdoc-openapi-starter-webmvc-ui; test: spring-boot-starter-test, spring-security-test, testcontainers (junit-jupiter, postgresql)
- [x] T003 [P] Tạo `backend/.env.example` với mọi biến trong quickstart.md (giá trị giả) và thêm `backend/.env` vào `.gitignore`
- [x] T004 [P] Khởi tạo frontend React 18 + Vite + React Router trong `frontend/` (`package.json`, `vite.config.js` proxy `/api` → `http://localhost:8080`)
- [x] T005 [P] Tạo cấu trúc thư mục frontend theo constitution: `FE/features/auth/`, `FE/features/users/`, `FE/shared/api/`, `FE/shared/components/`, `FE/routes/`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Hạ tầng mọi user story đều cần

**⚠️ CRITICAL**: No user story work can begin until this phase is complete

### Tests nền tảng (viết trước, phải đỏ)

- [x] T006 Tạo lớp test nền dùng Testcontainers PostgreSQL + MockMvc trong `BT/support/IntegrationTestBase.java` (một container dùng chung, Flyway chạy thật)
- [x] T007 [P] Test migration trong `BT/support/SchemaConstraintsTest.java`: (a) chèn 2 dòng `role='ADMIN'` thì dòng 2 bị từ chối (data-model.md `app_user.role` chỉ mục duy nhất có điều kiện); (b) chèn 2 email chỉ khác hoa thường đã chuẩn hóa thì bị từ chối (data-model.md `app_user.email`); (c) `UPDATE`/`DELETE` trên `security_event` bị trigger từ chối (data-model.md `security_event`, FR-030)
- [x] T008 [P] Test định dạng lỗi chung trong `BT/common/error/ErrorResponseTest.java`: lỗi validate trả 400 `VALIDATION_FAILED` có `fieldErrors`, đúng khung JSON ở contracts/auth-api.md mục "Định dạng lỗi chung"
- [x] T009 [P] Test khởi động Admin đầu tiên trong `BT/user/BootstrapAdminTest.java`: chưa có Admin → tạo từ biến môi trường với `must_change_password=true`; đã có Admin → bỏ qua; thiếu biến hoặc mật khẩu sai FR-012 → ứng dụng không khởi động; `BOOTSTRAP_ADMIN_RESET=true` → đặt lại mật khẩu, xóa refresh token Admin, ghi `PASSWORD_RESET` detail `bootstrap` (FR-002, FR-031, research R10)
- [x] T010 [P] Test CSRF trong `BT/security/CsrfProtectionTest.java`: `GET /api/auth/csrf` trả mã trong body và đặt cookie `csrf_token`; `POST /api/auth/*` thiếu hoặc sai `X-CSRF-Token` → 403 `CSRF_INVALID`; API ngoài `/api/auth` không bị kiểm CSRF (FR-032, research R15)

### Implementation nền tảng

- [x] T011 Viết migration `backend/src/main/resources/db/migration/V1__auth_schema.sql`: bảng `app_user`, `refresh_token`, `security_event` theo đúng data-model.md (mọi cột, CHECK, UNIQUE, chỉ mục `app_user.role` WHERE role='ADMIN', chỉ mục của `refresh_token.user_id` và `security_event`), trigger chặn UPDATE/DELETE trên `security_event`
- [x] T012 Cấu hình `backend/src/main/resources/application.yml`: datasource, Flyway, JPA `ddl-auto=validate`, đọc `JWT_SECRET`, `COOKIE_SECURE`, `COOKIE_SAME_SITE`, `CORS_ALLOWED_ORIGIN`, `BOOTSTRAP_ADMIN_*`
- [x] T013 [P] Định dạng lỗi chung: `BE/common/error/ErrorCode.java` (đủ mọi mã trong contracts/auth-api.md), `BE/common/error/ApiException.java`, `BE/common/error/ErrorResponse.java`, `BE/common/error/GlobalExceptionHandler.java`
- [x] T014 [P] Entity và repository người dùng: `BE/user/domain/AppUser.java`, `BE/user/domain/Role.java` (ADMIN, MANAGER, STAFF), `BE/user/domain/UserStatus.java` (ACTIVE, LOCKED), `BE/user/repository/AppUserRepository.java` (tìm theo email đã chuẩn hóa; truy vấn khóa dòng `PESSIMISTIC_WRITE` theo email). Ánh xạ đủ data-model.md `app_user.email`, `app_user.password_hash`, `app_user.full_name`, `app_user.role`, `app_user.status`, `app_user.must_change_password`, `app_user.temp_password_expires_at`, `app_user.failed_login_count`, `app_user.login_blocked_until`, `app_user.created_by`, `app_user.created_at`, `app_user.updated_at`
- [x] T015 [P] Tiện ích chuẩn hóa email `BE/user/domain/EmailNormalizer.java` (trim + chữ thường) cho data-model.md `app_user.email` (research R7)
- [x] T016 [P] Quy tắc mật khẩu `BE/user/domain/PasswordPolicy.java` cho FR-012 (8–64 ký tự, có chữ và số), ném `PASSWORD_POLICY`
- [x] T017 [P] Nhật ký bảo mật: `BE/audit/domain/SecurityEvent.java`, `BE/audit/domain/SecurityEventType.java` (đủ danh sách loại trong data-model.md `security_event.type`); ánh xạ data-model.md `security_event.actor_id`, `security_event.target_user_id`, `security_event.target_email`, `security_event.ip_address`, `security_event.detail`, `security_event.occurred_at`; `BE/audit/repository/SecurityEventRepository.java`, `BE/audit/service/SecurityEventService.java` (chỉ có hàm ghi; ghi `LOGIN_FAILED` bằng transaction riêng `REQUIRES_NEW`; không bao giờ nhận mật khẩu/token — FR-033)
- [x] T018 Phát và kiểm access token: `BE/security/JwtProperties.java`, `BE/security/AccessTokenService.java` (HS256, 15 phút, claim `sub`, `role`, `pwd_change` — research R1), cấu hình `JwtDecoder`/`JwtEncoder`
- [x] T019 Cấu hình Spring Security `BE/security/SecurityConfig.java`: stateless, resource server JWT, chuyển claim `role` thành authority, CORS chỉ `CORS_ALLOWED_ORIGIN` với credentials, `/api/auth/csrf|login|refresh|logout` mở, còn lại cần xác thực, trả lỗi 401/403 theo định dạng chung
- [x] T020 Cookie helper `BE/security/CookieFactory.java`: tạo và xóa cookie `refresh_token`, `csrf_token` với `HttpOnly`, `Path=/api/auth`, `Secure`/`SameSite` từ cấu hình (research R3)
- [x] T021 Chống CSRF: `BE/security/CsrfTokenFilter.java` (so header `X-CSRF-Token` với cookie `csrf_token` cho `POST /api/auth/*`) và endpoint `GET /api/auth/csrf` trong `BE/auth/controller/CsrfController.java` — làm T010 xanh
- [x] T022 Admin đầu tiên `BE/user/service/BootstrapAdminRunner.java` — làm T009 xanh
- [x] T023 [P] Frontend client `FE/shared/api/client.js`: lấy CSRF khi khởi động, gắn `Authorization: Bearer`, gắn `X-CSRF-Token` cho `/api/auth/*`, `credentials: 'include'`, gặp 401 thì gọi refresh **một lần dùng chung** cho mọi request đang chờ rồi gửi lại, refresh lỗi thì phát sự kiện "hết phiên" (research R13)
- [x] T024 [P] Frontend trạng thái đăng nhập `FE/features/auth/AuthContext.jsx`: giữ access token và user **trong bộ nhớ** (không localStorage), khi tải trang thì gọi refresh để khôi phục phiên

**Checkpoint**: T006–T010 xanh; ứng dụng khởi động, tạo Admin đầu tiên

---

## Phase 3: User Story 1 - Đăng nhập và giữ phiên (Priority: P1) 🎯 MVP

**Goal**: Đăng nhập bằng email/mật khẩu, giữ phiên 7 ngày qua refresh token trong cookie, tạm chặn sau 5 lần sai

**Independent Test**: Đăng nhập Admin đầu tiên, đóng trình duyệt, mở lại vẫn đăng nhập (quickstart #11)

### Tests for User Story 1 ⚠️ (viết trước, phải đỏ)

- [ ] T025 [P] [US1] Test API đăng nhập trong `BT/auth/LoginApiTest.java`: đúng → 200 `TokenResponse` + cookie `refresh_token` HttpOnly Path `/api/auth`; sai mật khẩu và email không tồn tại → cùng 401 `INVALID_CREDENTIALS` cùng message; tài khoản `LOCKED` đúng mật khẩu → 403 `ACCOUNT_LOCKED`; mật khẩu tạm quá hạn → 403 `TEMP_PASSWORD_EXPIRED` (US1.1, US1.2, FR-005a, FR-008)
- [ ] T026 [P] [US1] Test tạm chặn trong `BT/auth/LoginThrottleTest.java`: sai 5 lần → lần 6 đúng mật khẩu vẫn 403 `LOGIN_BLOCKED` kèm `retryAfterSeconds`; hết 15 phút đăng nhập được; đúng mật khẩu ở giữa thì bộ đếm về 0; thử lúc bị chặn không tăng bộ đếm; 2 request sai song song đếm đúng (FR-010, research R6, data-model.md `app_user.failed_login_count`, `app_user.login_blocked_until`)
- [ ] T027 [P] [US1] Test refresh trong `BT/auth/RefreshApiTest.java`: cookie hợp lệ → access token mới; token không có trong database, hết hạn 7 ngày, hoặc sai → 401 `REFRESH_INVALID`; database chỉ lưu SHA-256 (data-model.md `refresh_token.token_hash`, `refresh_token.expires_at`; US1.3, US1.4)
- [ ] T028 [P] [US1] Unit test `BT/auth/LoginServiceTest.java` (Mockito): email không tồn tại vẫn chạy so mật khẩu với hash giả (FR-008); thứ tự kiểm tra đúng contract (chặn → mật khẩu → khóa → hết hạn); ghi đúng sự kiện `LOGIN_SUCCESS`, `LOGIN_FAILED`, `LOGIN_BLOCKED`, `LOGIN_REJECTED_LOCKED`

### Implementation for User Story 1

- [ ] T029 [P] [US1] Entity refresh token `BE/auth/domain/RefreshToken.java` và `BE/auth/repository/RefreshTokenRepository.java` (tìm theo hash, xóa theo user) cho data-model.md `refresh_token.user_id`, `refresh_token.token_hash`, `refresh_token.created_at`, `refresh_token.expires_at`, `refresh_token.user_agent`
- [ ] T030 [P] [US1] `BE/auth/service/RefreshTokenService.java`: sinh chuỗi ngẫu nhiên 256 bit (SecureRandom, Base64URL), băm SHA-256, lưu, kiểm tra, xóa một / xóa tất cả của user (research R2)
- [ ] T031 [US1] `BE/auth/service/LoginService.java`: chuẩn hóa email, khóa dòng user, kiểm theo thứ tự contract, cập nhật bộ đếm và tạm chặn, so BCrypt (kể cả hash giả), cấp access + refresh token, ghi sự kiện — làm T025, T026, T028 xanh
- [ ] T032 [US1] `BE/auth/service/SessionRefreshService.java`: kiểm refresh token trong database, kiểm user còn `ACTIVE`, đọc vai trò hiện tại từ database, cấp access token mới — làm T027 xanh
- [ ] T033 [US1] DTO `BE/auth/dto/LoginRequest.java` (validate email, mật khẩu không rỗng), `BE/auth/dto/TokenResponse.java`, `BE/user/dto/UserView.java` theo contracts/auth-api.md
- [ ] T034 [US1] `BE/auth/controller/AuthController.java`: `POST /api/auth/login`, `POST /api/auth/refresh` (đặt cookie qua `CookieFactory`)
- [ ] T035 [P] [US1] Trang đăng nhập `FE/features/auth/LoginPage.jsx` + `FE/features/auth/authApi.js`: hiển thị đúng thông báo cho `INVALID_CREDENTIALS`, `LOGIN_BLOCKED` (kèm thời gian còn lại), `ACCOUNT_LOCKED`, `TEMP_PASSWORD_EXPIRED`
- [ ] T036 [US1] Định tuyến `FE/routes/AppRoutes.jsx` + `FE/routes/RequireAuth.jsx`: chưa đăng nhập → `/login`; đăng nhập xong vào trang chính theo vai trò

**Checkpoint**: US1 chạy độc lập; quickstart #11, #13, #14 đạt

---

## Phase 4: User Story 3 - Đổi mật khẩu, bắt buộc đổi ở lần đầu (Priority: P1)

**Goal**: Tài khoản "phải đổi mật khẩu" chỉ dùng được màn hình đổi mật khẩu; ai cũng tự đổi được

**Independent Test**: Admin đầu tiên đăng nhập → chỉ vào được màn hình đổi mật khẩu → đổi xong vào trang chính (quickstart #1, #2)

### Tests for User Story 3 ⚠️

- [ ] T037 [P] [US3] Test `BT/auth/PasswordChangeRequiredTest.java`: token có `pwd_change=true` chỉ gọi được `GET /api/me`, `POST /api/me/password`, `POST /api/auth/logout`; endpoint khác → 403 `PASSWORD_CHANGE_REQUIRED` (FR-011, research R5, data-model.md `app_user.must_change_password`)
- [ ] T038 [P] [US3] Test `BT/auth/ChangePasswordApiTest.java`: sai mật khẩu hiện tại → `CURRENT_PASSWORD_WRONG`; trùng cũ → `PASSWORD_REUSED`; yếu hoặc > 64 ký tự → `PASSWORD_POLICY`; thành công → `TokenResponse` mới `mustChangePassword=false`, mọi refresh token cũ bị xóa, ghi `PASSWORD_CHANGED`, `temp_password_expires_at` về NULL; mật khẩu tạm hết hạn → 403 `TEMP_PASSWORD_EXPIRED` (US3, FR-013, FR-014, data-model.md `app_user.temp_password_expires_at`)

### Implementation for User Story 3

- [ ] T039 [US3] Bộ lọc `BE/security/PasswordChangeRequiredFilter.java` đọc claim `pwd_change` — làm T037 xanh
- [ ] T040 [US3] `BE/auth/service/PasswordChangeService.java`: kiểm mật khẩu hiện tại, `PasswordPolicy`, khác cũ, BCrypt, bỏ cờ và hạn mật khẩu tạm, xóa mọi refresh token, cấp phiên mới, ghi sự kiện — làm T038 xanh
- [ ] T041 [US3] `BE/auth/controller/MeController.java` + `BE/auth/dto/ChangePasswordRequest.java`: `GET /api/me`, `POST /api/me/password`
- [ ] T042 [P] [US3] Trang `FE/features/auth/ChangePasswordPage.jsx`: nhập mật khẩu hiện tại và mới (2 lần), hiển thị lỗi theo mã
- [ ] T043 [US3] `FE/routes/RequireAuth.jsx`: `mustChangePassword=true` hoặc gặp `PASSWORD_CHANGE_REQUIRED` → chuyển `/change-password`

**Checkpoint**: US1 + US3: Admin đầu tiên vào được hệ thống

---

## Phase 5: User Story 2 - Admin tạo và quản lý tài khoản (Priority: P1)

**Goal**: Admin tạo Quản lý kho / Nhân viên kho, đổi vai trò giữa hai vai trò này, đặt lại mật khẩu tạm

**Independent Test**: Admin tạo một Nhân viên kho; người đó đăng nhập được bằng mật khẩu tạm (quickstart #3, #4, #6)

### Tests for User Story 2 ⚠️

- [ ] T044 [P] [US2] Test `BT/user/AdminCreateUserApiTest.java`: tạo `MANAGER`/`STAFF` → 201, `mustChangePassword=true`, hạn mật khẩu tạm = +7 ngày; `role=ADMIN` → 400; email trùng khác hoa thường, kể cả của tài khoản `LOCKED` → 409 `EMAIL_TAKEN`; 2 request tạo cùng email song song → đúng 1 thành công; ghi `USER_CREATED`; response và log không chứa mật khẩu tạm (US2.1, US2.2, US2.6, FR-003, FR-003a, FR-004, FR-005a, FR-027, FR-033, FR-034)
- [ ] T045 [P] [US2] Test `BT/user/AdminRoleAndResetApiTest.java`: đổi vai trò MANAGER ⇄ STAFF → 200, ghi `ROLE_CHANGED` detail "STAFF → MANAGER"; đổi sang ADMIN → 400; nhắm vào Admin → 409 `ADMIN_PROTECTED`; đặt lại mật khẩu → xóa refresh token, bỏ tạm chặn, `mustChangePassword=true`, hạn mới +7 ngày, ghi `PASSWORD_RESET` (US2.3, US2.5, FR-006, FR-016, FR-020)
- [ ] T046 [P] [US2] Test `BT/user/AdminListUsersApiTest.java`: lọc `q`, `role`, `status`, phân trang

### Implementation for User Story 2

- [ ] T047 [US2] DTO `BE/user/dto/CreateUserRequest.java` (email, fullName ≤ 100, role chỉ MANAGER/STAFF, temporaryPassword), `BE/user/dto/ChangeRoleRequest.java`, `BE/user/dto/ResetPasswordRequest.java` theo data-model.md `app_user.full_name`, `app_user.role`
- [ ] T048 [US2] `BE/user/service/UserAdminService.java`: tạo (chuẩn hóa email, bắt vi phạm UNIQUE → `EMAIL_TAKEN`), đổi vai trò, đặt lại mật khẩu, liệt kê; chặn mọi thao tác lên Admin (`ADMIN_PROTECTED`, research R8); ghi sự kiện — làm T044–T046 xanh
- [ ] T049 [US2] `BE/user/controller/AdminUserController.java`: `GET/POST /api/admin/users`, `PATCH /{id}/role`, `POST /{id}/reset-password`
- [ ] T050 [P] [US2] Trang `FE/features/users/UserListPage.jsx` + `FE/features/users/usersApi.js`: bảng người dùng, ô tìm, lọc vai trò/trạng thái
- [ ] T051 [P] [US2] Trang `FE/features/users/CreateUserPage.jsx`: chọn vai trò chỉ Quản lý kho / Nhân viên kho; xóa mật khẩu tạm khỏi state ngay sau khi gửi (FR-034)
- [ ] T052 [US2] Trang `FE/features/users/UserDetailPage.jsx`: đổi vai trò, đặt lại mật khẩu; ẩn các thao tác với tài khoản Admin

**Checkpoint**: Admin tạo được người dùng, người dùng mới đăng nhập và đổi mật khẩu được

---

## Phase 6: User Story 6 - Phân quyền theo vai trò và nhật ký bảo mật (Priority: P1)

**Goal**: Mỗi vai trò chỉ dùng chức năng của mình (kiểm ở server); Admin xem nhật ký bảo mật

**Independent Test**: Nhân viên kho gọi thẳng `POST /api/admin/users` → 403 (quickstart #8); Admin lọc nhật ký (quickstart #12)

### Tests for User Story 6 ⚠️

- [ ] T053 [P] [US6] Test ma trận quyền `BT/security/PermissionMatrixTest.java` (parameterized, dữ liệu dạng bảng để story sau thêm dòng): mọi endpoint **đã có đến hết Phase 6** trong contracts/auth-api.md × {chưa đăng nhập, ADMIN, MANAGER, STAFF} → mã trả về mong đợi theo data-model.md mục "Quyền theo vai trò"; có dòng chứng minh không tồn tại endpoint tự đăng ký (SC-002, FR-001, FR-021, FR-023). Endpoint của US4, US5 do T059, T062 thêm vào
- [ ] T054 [P] [US6] Test `BT/audit/SecurityEventApiTest.java`: Admin lọc theo `userId`, `type`, `from`/`to`, mới nhất trước; MANAGER/STAFF → 403; không có endpoint sửa/xóa (FR-029, FR-030, FR-035, US6.6, US6.7)

### Implementation for User Story 6

- [ ] T055 [US6] Bật method security và gắn `@PreAuthorize("hasRole('ADMIN')")` cho `BE/user/controller/AdminUserController.java` và `BE/audit/controller/AdminSecurityEventController.java` — làm T053 xanh
- [ ] T056 [US6] `BE/audit/service/SecurityEventQueryService.java` + `BE/audit/dto/SecurityEventView.java` + `BE/audit/controller/AdminSecurityEventController.java` (`GET /api/admin/security-events`) — làm T054 xanh
- [ ] T057 [P] [US6] Khung trang theo vai trò `FE/shared/components/AppLayout.jsx`: menu chỉ hiện chức năng của vai trò (FR-022); `FE/routes/RequireRole.jsx` chặn route sai vai trò
- [ ] T058 [P] [US6] Trang `FE/features/users/SecurityLogPage.jsx`: bảng sự kiện, lọc người dùng / loại / khoảng ngày, phân trang

**Checkpoint**: Mọi tính năng P1 hoàn tất (MVP)

---

## Phase 7: User Story 4 - Đăng xuất và đăng xuất khỏi mọi thiết bị (Priority: P2)

**Goal**: Đăng xuất thu hồi đúng refresh token; đăng xuất mọi thiết bị thu hồi tất cả

**Independent Test**: Đăng nhập 2 trình duyệt, đăng xuất mọi thiết bị ở trình duyệt 1, trình duyệt 2 mất phiên ≤ 15 phút (quickstart #7)

### Tests for User Story 4 ⚠️

- [ ] T059 [P] [US4] Test `BT/auth/LogoutApiTest.java`: `POST /api/auth/logout` xóa đúng token của cookie khỏi database, cookie hết hạn, không cookie vẫn 204; `POST /api/auth/logout-all` xóa mọi token của user kể cả thiết bị hiện tại, ghi `LOGOUT_ALL`; refresh bằng token đã thu hồi → 401 (US4, FR-017, research R3). Thêm dòng `logout`, `logout-all` vào bảng của `BT/security/PermissionMatrixTest.java`

### Implementation for User Story 4

- [ ] T060 [US4] Thêm `logout`, `logout-all` vào `BE/auth/controller/AuthController.java` dùng `RefreshTokenService` — làm T059 xanh
- [ ] T061 [P] [US4] Nút "Đăng xuất" và "Đăng xuất khỏi mọi thiết bị" (có hộp xác nhận) trong `FE/shared/components/AppLayout.jsx`; xóa token trong bộ nhớ và về `/login`

---

## Phase 8: User Story 5 - Khóa tài khoản (Priority: P2)

**Goal**: Admin khóa/mở khóa Quản lý kho và Nhân viên kho; khóa thì cắt phiên

**Independent Test**: Khóa Nhân viên kho đang đăng nhập → bị đưa ra ngoài ≤ 15 phút, đăng nhập lại báo bị khóa (quickstart #9, #10)

### Tests for User Story 5 ⚠️

- [ ] T062 [P] [US5] Test `BT/user/AdminLockApiTest.java`: khóa → `status=LOCKED`, mọi refresh token bị xóa, ghi `USER_LOCKED`; refresh sau khi khóa → 401; mở khóa → `ACTIVE`, ghi `USER_UNLOCKED`, phiên cũ vẫn không dùng lại được; khóa Admin → 409 `ADMIN_PROTECTED`; đổi mật khẩu khi đã bị khóa → bị từ chối (US5, FR-018, FR-019, FR-020, data-model.md `app_user.status`). Thêm dòng `lock`, `unlock` vào bảng của `BT/security/PermissionMatrixTest.java`

### Implementation for User Story 5

- [ ] T063 [US5] Thêm khóa/mở khóa vào `BE/user/service/UserAdminService.java` và `POST /{id}/lock`, `POST /{id}/unlock` vào `BE/user/controller/AdminUserController.java` — làm T062 xanh
- [ ] T064 [P] [US5] Nút khóa / mở khóa (có xác nhận) và nhãn trạng thái trong `FE/features/users/UserDetailPage.jsx` và `FE/features/users/UserListPage.jsx`

---

## Phase 9: Polish & Cross-Cutting Concerns

- [ ] T065 [P] Test `BT/security/NoSecretsInLogsTest.java`: chạy luồng đăng nhập, đổi, đặt lại mật khẩu với log được bắt lại; không dòng log hay `security_event.detail` nào chứa mật khẩu, refresh token, access token, mã CSRF (FR-033)
- [ ] T066 [P] Cấu hình Swagger `BE/common/config/OpenApiConfig.java` (bearer auth, mô tả mã lỗi); đối chiếu `/v3/api-docs` khớp contracts/auth-api.md (constitution IV)
- [ ] T067 [P] Cập nhật `README.md` ở gốc repo: giới thiệu StockFlow, cách chạy theo quickstart.md, liên kết spec/plan
- [ ] T068 Triển khai qua HTTPS (sau T067, cùng sửa `README.md`) (FR-036): thêm mục "Triển khai" vào `README.md` (bắt buộc HTTPS, `COOKIE_SECURE=true`, `COOKIE_SAME_SITE=None` khi khác domain) và bật header HSTS khi `COOKIE_SECURE=true` trong `BE/security/SecurityConfig.java`
- [ ] T069 Chạy toàn bộ `mvnw test` xanh và thực hiện 17 kịch bản trong quickstart.md, đo thêm thời gian từ lúc bấm đăng nhập đến khi có phản hồi phải dưới 2 giây (SC-001); ghi kết quả vào `specs/001-auth-rbac/quickstart.md` (cột ghi chú)

---

## Hoãn sang tính năng sau

- FR-026 và phần kho của FR-028 (quyền tạo/xác nhận/duyệt chứng từ kho, phân người vào kho) chưa có endpoint
  trong tính năng 1. Các tính năng 2–6 MUST thêm dòng tương ứng vào `BT/security/PermissionMatrixTest.java`.
- Frontend chưa có task test tự động; giao diện được kiểm bằng kịch bản thủ công trong quickstart.md.

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: không phụ thuộc
- **Foundational (Phase 2)**: sau Setup — CHẶN mọi user story
- **US1 (Phase 3)**: sau Foundational
- **US3 (Phase 4)**: sau US1 (cần đăng nhập để có token `pwd_change`)
- **US2 (Phase 5)**: sau US3 (người dùng mới phải đổi mật khẩu được mới dùng được)
- **US6 (Phase 6)**: sau US2 (ma trận quyền cần có đủ endpoint quản trị)
- **US4 (Phase 7)**: sau US1; độc lập với US2, US3, US6
- **US5 (Phase 8)**: sau US2 (dùng chung `UserAdminService`, `AdminUserController`)
- **Polish (Phase 9)**: sau mọi phase

### Within Each User Story

- Test viết trước, chạy **đỏ**, được duyệt, rồi mới implement; không sửa test đã duyệt (constitution II)
- Entity → service → controller → frontend

### Parallel Opportunities

- Phase 1: T003, T004, T005
- Phase 2: test T007–T010 song song; implement T013–T017 song song; T023, T024 song song với backend
- Mỗi story: các task test [P] song song; frontend [P] song song với backend sau khi contract cố định
- US4 có thể làm song song với US3/US2 sau khi xong US1

---

## Parallel Example: User Story 1

```text
# Viết test song song:
Task: "T025 LoginApiTest in backend/src/test/java/com/stockflow/auth/LoginApiTest.java"
Task: "T026 LoginThrottleTest in backend/src/test/java/com/stockflow/auth/LoginThrottleTest.java"
Task: "T027 RefreshApiTest in backend/src/test/java/com/stockflow/auth/RefreshApiTest.java"
Task: "T028 LoginServiceTest in backend/src/test/java/com/stockflow/auth/LoginServiceTest.java"

# Rồi entity và service token song song:
Task: "T029 RefreshToken entity + repository"
Task: "T030 RefreshTokenService"
```

---

## Implementation Strategy

### MVP

1. Phase 1 + 2 → nền tảng
2. Phase 3 (US1) → đăng nhập được
3. Phase 4 (US3) → Admin đầu tiên vào được hệ thống — **điểm dừng demo đầu tiên**
4. Phase 5, 6 → đủ P1: tạo người dùng, phân quyền, nhật ký — **MVP hoàn chỉnh**

### Incremental Delivery

- Sau mỗi phase: chạy test, commit, push (lịch sử commit là bằng chứng quy trình cho CV)
- P2 (US4, US5) thêm sau MVP

---

## Notes

- [P] = khác file, không phụ thuộc task chưa xong
- Mọi ràng buộc trường dữ liệu lấy theo data-model.md, không chép lại trong task
- Commit sau mỗi task hoặc nhóm task hợp lý
- Dừng ở mỗi checkpoint để kiểm chứng story độc lập
