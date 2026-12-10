# Implementation Plan: Xác thực và phân quyền

**Branch**: `001-auth-rbac` | **Date**: 2026-12-10 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/001-auth-rbac/spec.md`

## Summary

Đăng nhập bằng email và mật khẩu, giữ phiên 7 ngày, 3 vai trò Admin / Quản lý kho / Nhân viên kho, chỉ Admin
quản lý tài khoản, bắt buộc đổi mật khẩu lần đầu, tạm chặn sau 5 lần sai, đăng xuất mọi thiết bị, khóa thay vì
xóa, nhật ký bảo mật chỉ ghi thêm có màn hình xem.

Sau duyệt checklist bảo mật: đúng một Admin (chỉ mục duy nhất ở database), mật khẩu 8–64 ký tự, CSRF token
cho các endpoint dùng cookie (research R15).

Cách làm: access token JWT 15 phút kiểm bằng Spring Security Resource Server (không tra database mỗi request);
refresh token là chuỗi ngẫu nhiên trong httpOnly cookie, lưu SHA-256 trong database để thu hồi được (mức 2,
không rotation). Mọi thao tác "cắt phiên" chỉ cần xóa refresh token; access token cũ tự hết hạn trong ≤ 15 phút.
Chi tiết lựa chọn: [research.md](research.md).

## Technical Context

**Language/Version**: Java 17 (backend), JavaScript ES2022 (frontend)

**Primary Dependencies**: Spring Boot 3.5.x (Web, Security, OAuth2 Resource Server, Data JPA, Validation),
Flyway, springdoc-openapi; React 18, Vite, React Router

**Storage**: PostgreSQL 16 (chạy bằng Docker khi phát triển)

**Testing**: JUnit 5, Mockito, Spring Boot Test + MockMvc, Testcontainers (PostgreSQL); frontend chưa bắt buộc
test ở tính năng này

**Target Platform**: Backend chạy trên máy chủ Linux hoặc Docker; frontend chạy trên trình duyệt desktop hiện đại

**Project Type**: Web application (backend REST API + frontend SPA)

**Performance Goals**: Đăng nhập phản hồi < 1 giây (BCrypt là phần tốn nhất); request thường không tra database
cho việc xác thực

**Constraints**: Phiên cũ hết hiệu lực ≤ 15 phút sau khi khóa / đặt lại mật khẩu / đăng xuất mọi thiết bị;
không lưu token ở localStorage; không secret trong Git

**Scale/Scope**: Vài chục người dùng, vài kho; 6 màn hình frontend (đăng nhập, đổi mật khẩu, danh sách người
dùng, tạo người dùng, chi tiết người dùng, nhật ký bảo mật)

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Nguyên tắc | Kiểm tra | Kết quả |
|---|---|---|
| I. Kiến trúc phân tầng | Mỗi gói tính năng có `controller` → `service` → `repository`; controller không gọi repository; logic tạm chặn, bảo vệ Admin, đổi mật khẩu, kiểm CSRF nằm ở service/security | ✅ Đạt |
| II. Test trước | Kế hoạch test ở research R12; tasks sẽ đặt test trước implement; test phân quyền dạng bảng | ✅ Đạt |
| III. Toàn vẹn dữ liệu | Không có chứng từ kho ở tính năng này. Áp dụng tinh thần: nhật ký chỉ ghi thêm (trigger), khóa dòng khi đếm Admin và đếm lần sai | ✅ Đạt (phần liên quan) |
| IV. API nhất quán | REST, định dạng lỗi chung, validate mọi input, Swagger — [contracts/auth-api.md](contracts/auth-api.md) | ✅ Đạt |
| V. Bảo mật xác thực | Access token JWT 15 phút; refresh token chuỗi ngẫu nhiên 256 bit trong httpOnly cookie `Path=/api/auth`; Secure/SameSite qua biến môi trường; lưu SHA-256; kiểm tra database khi refresh; xóa khi đăng xuất; đăng xuất mọi thiết bị; access token trong bộ nhớ; BCrypt; CORS hẹp; không secret trong Git | ✅ Đạt (theo constitution 3.0.1) |
| Ràng buộc công nghệ | Java 17, Spring Boot 3, PostgreSQL, Maven, Docker, React Vite, `backend/` + `frontend/`, frontend theo tính năng | ✅ Đạt |

**Đã duyệt 2026-12-10** (Tech lead): constitution sửa lên **3.0.1** — refresh token là chuỗi ngẫu nhiên thay
vì JWT (research R2), cookie gửi tới `/api/auth` thay vì chỉ `/api/auth/refresh` (research R3).

**Re-check sau Phase 1**: data model, contract, quickstart không tạo thêm vi phạm nào. Gate: **đạt**.

## Project Structure

### Documentation (this feature)

```text
specs/001-auth-rbac/
├── spec.md
├── plan.md              # File này
├── research.md          # Phase 0: 14 quyết định kỹ thuật
├── data-model.md        # Phase 1: 3 bảng, trạng thái, bảng quyền
├── quickstart.md        # Phase 1: cách chạy và 14 kịch bản kiểm tra
├── contracts/
│   └── auth-api.md      # Phase 1: endpoint, mã lỗi, cookie
├── checklists/
│   └── requirements.md
└── tasks.md             # Phase 2 (/speckit-tasks, chưa tạo)
```

### Source Code (repository root)

```text
docker-compose.yml                    # PostgreSQL 16 cho môi trường phát triển

backend/
├── pom.xml
├── .env.example
└── src/
    ├── main/
    │   ├── java/com/stockflow/
    │   │   ├── StockFlowApplication.java
    │   │   ├── common/
    │   │   │   ├── error/            # định dạng lỗi chung, xử lý ngoại lệ toàn cục
    │   │   │   └── config/           # CORS, OpenAPI
    │   │   ├── security/             # cấu hình Spring Security, phát và kiểm JWT, cookie,
    │   │   │                         # bộ lọc "phải đổi mật khẩu"
    │   │   ├── auth/                 # đăng nhập, refresh, đăng xuất, đổi mật khẩu của tôi
    │   │   │   ├── controller/
    │   │   │   ├── service/
    │   │   │   ├── repository/       # refresh_token
    │   │   │   └── dto/
    │   │   ├── user/                 # quản trị người dùng (Admin), Admin đầu tiên
    │   │   │   ├── controller/
    │   │   │   ├── service/
    │   │   │   ├── repository/       # app_user
    │   │   │   ├── domain/
    │   │   │   └── dto/
    │   │   └── audit/                # nhật ký bảo mật
    │   │       ├── controller/
    │   │       ├── service/
    │   │       ├── repository/       # security_event
    │   │       └── dto/
    │   └── resources/
    │       ├── application.yml
    │       └── db/migration/         # Flyway: bảng, ràng buộc, trigger chỉ ghi thêm
    └── test/java/com/stockflow/
        ├── auth/                     # unit + integration
        ├── user/
        ├── audit/
        └── security/                 # test phân quyền dạng bảng (mọi endpoint × mọi vai trò)

frontend/
├── package.json
├── vite.config.js                    # proxy /api → backend khi phát triển
└── src/
    ├── features/
    │   ├── auth/                     # màn hình đăng nhập, đổi mật khẩu, trạng thái đăng nhập
    │   └── users/                    # danh sách, tạo, chi tiết người dùng; nhật ký bảo mật (Admin)
    ├── shared/
    │   ├── api/                      # client gọi API, gắn token, refresh một lần dùng chung
    │   └── components/
    ├── routes/                       # chặn route theo đăng nhập, vai trò, "phải đổi mật khẩu"
    └── App.jsx
```

**Structure Decision**: Web application, hai thư mục `backend/` và `frontend/` theo constitution. Backend chia
gói **theo tính năng**, bên trong mỗi gói chia 3 tầng (constitution I) — cùng cách tổ chức với frontend.
Frontend dùng `features/users/` cho phần quản trị người dùng (constitution liệt kê `auth/` cho "quản lý tài
khoản"; tách riêng `users/` vì đây là màn hình của Admin, khác hẳn màn hình đăng nhập của mọi người).

## Complexity Tracking

| Violation | Why Needed | Simpler Alternative Rejected Because |
|-----------|------------|-------------------------------------|
| Thêm `features/users/` ở frontend ngoài danh sách constitution | Màn hình quản trị người dùng của Admin khác màn hình đăng nhập | Gộp vào `auth/`: thư mục ôm hai nhóm người dùng khác nhau |
