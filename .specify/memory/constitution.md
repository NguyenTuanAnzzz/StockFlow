<!--
Sync Impact Report
- Version change: 1.0.0 → 1.1.0 (MINOR: thêm quy tắc cấu trúc thư mục frontend)
- Modified sections: Ràng buộc công nghệ (thêm folder by feature cho frontend)
- Previous (1.0.0): first ratification
- Added principles:
  - I. Kiến trúc phân tầng
  - II. Test trước (KHÔNG THƯƠNG LƯỢNG)
  - III. Toàn vẹn dữ liệu
  - IV. API nhất quán
  - V. Bảo mật xác thực
- Added sections: Ràng buộc công nghệ, Quy trình phát triển, Governance
- Removed sections: none
- Templates requiring updates: none (templates read the constitution at runtime)
- Follow-up TODOs: none
-->

# LibraFlow Constitution

LibraFlow là hệ thống thư viện: quản lý sách, mượn, trả, tính tiền phạt và đặt trước có hàng chờ.

## Core Principles

### I. Kiến trúc phân tầng

- Backend MUST chia 3 tầng: Controller → Service → Repository.
- Controller MUST NOT gọi thẳng Repository; Controller chỉ nhận request, validate, gọi Service
  và trả response.
- Logic nghiệp vụ (mượn, trả, tính phạt, hàng chờ, phân quyền theo nghiệp vụ) MUST nằm ở tầng
  Service.

**Lý do**: tách trách nhiệm rõ ràng, giúp test Service độc lập bằng mock Repository.

### II. Test trước (KHÔNG THƯƠNG LƯỢNG)

- Test MUST được viết trước code implement (JUnit 5 + Mockito).
- Khi implement, test đã được duyệt MUST NOT bị sửa để code dễ qua. Nếu test sai, phải dừng lại,
  sửa spec/test qua bước duyệt riêng rồi mới implement tiếp.
- Logic mượn, trả, tính phạt và hàng chờ MUST có test đầy đủ, gồm cả các trường hợp biên.

**Lý do**: test là định nghĩa "thế nào là đúng"; khóa test ngăn việc chỉnh test cho khớp code sai.

### III. Toàn vẹn dữ liệu

- Các thao tác mượn, trả, đặt trước MUST chạy trong transaction.
- Số bản sách còn lại MUST NOT bao giờ bị âm, kể cả khi nhiều người thao tác cùng lúc.

**Lý do**: tránh mượn trùng bản sách cuối cùng và dữ liệu lệch khi có lỗi giữa chừng.

### IV. API nhất quán

- API MUST theo phong cách REST.
- Mọi lỗi MUST trả về JSON thống nhất gồm mã lỗi và thông báo.
- Mọi input từ client MUST được validate.
- API MUST có tài liệu Swagger (OpenAPI).

**Lý do**: frontend và người dùng API xử lý lỗi theo một cách duy nhất, dễ tích hợp và kiểm thử.

### V. Bảo mật xác thực

- Xác thực bằng JWT gồm access token (~15 phút) và refresh token (~7 ngày).
- Refresh token MUST gửi qua httpOnly cookie, cookie chỉ gửi tới đường dẫn `/api/auth/refresh`.
- Thuộc tính `Secure` và `SameSite` của cookie MUST cấu hình qua biến môi trường
  (local: `Lax`; deploy khác domain: `None` + `Secure`).
- Refresh token MUST được lưu trong database dưới dạng mã băm (SHA-256), MUST NOT lưu nguyên token.
- Khi refresh, server MUST kiểm tra token còn tồn tại trong database.
- Đăng xuất MUST xóa token khỏi database; MUST hỗ trợ "đăng xuất khỏi mọi thiết bị" bằng cách xóa
  mọi refresh token của người dùng.
- Frontend MUST giữ access token trong bộ nhớ, MUST NOT lưu vào localStorage.
- Phân quyền 3 vai trò: Admin, Thủ thư, Bạn đọc.
- Mật khẩu MUST mã hóa bằng BCrypt.
- CORS MUST chỉ cho phép domain của frontend.
- Secret (khóa JWT, mật khẩu database...) MUST NOT được đưa lên GitHub.

**Lý do**: thu hồi được phiên đăng nhập, giảm thiệt hại khi lộ token hoặc lộ database.

## Ràng buộc công nghệ

- Backend: Java 17, Spring Boot 3, PostgreSQL, build bằng Maven.
- Môi trường phát triển: dùng Docker để chạy database.
- Frontend: React (Vite), gọi API backend qua REST.
- Frontend MUST tự động refresh token khi access token hết hạn.
- Cấu trúc repo: 2 thư mục `backend/` và `frontend/`.
- Frontend MUST tổ chức thư mục theo tính năng (folder by feature):

  ```text
  frontend/src/
  ├── features/          # mỗi tính năng một thư mục, chứa đủ components, hooks, api, pages của nó
  │   ├── auth/          # đăng nhập, đăng ký, refresh token
  │   ├── books/         # danh sách, tìm kiếm, chi tiết sách
  │   ├── loans/         # mượn, trả, lịch sử mượn
  │   ├── reservations/  # đặt trước, hàng chờ
  │   ├── fines/         # tiền phạt
  │   └── admin/         # quản lý sách, người dùng (Admin, Thủ thư)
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
- Mọi plan MUST đối chiếu với constitution này trước khi chia task.

## Governance

- Constitution này ưu tiên cao hơn mọi quy ước khác trong dự án.
- Sửa đổi constitution MUST được ghi lại, tăng version theo semantic versioning
  (MAJOR: bỏ hoặc định nghĩa lại nguyên tắc; MINOR: thêm nguyên tắc hoặc mở rộng đáng kể;
  PATCH: sửa câu chữ).
- Mỗi lần review code MUST kiểm tra tuân thủ các nguyên tắc trên; mọi ngoại lệ MUST được giải thích.

**Version**: 1.1.0 | **Ratified**: 2026-12-10 | **Last Amended**: 2026-12-10
