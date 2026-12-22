# DESIGN.md: StockFlow

Hướng giao diện do chủ dự án chọn ngày 2026-12-10. Lấy cảm hứng (không sao chép) từ shot Dribbble
"Inventix - SaaS Warehouse Dashboard".

## Bản sắc

- Ứng dụng nội bộ quản lý kho, người dùng (Admin, Quản lý kho, Nhân viên kho) mở cả ngày.
- Cảm giác: điềm tĩnh, chuyên nghiệp, dễ đọc lâu.
- Dial: ENERGY 2 / RHYTHM 2 / MOTION 1.

## Màu

| Token | Giá trị | Dùng cho |
|---|---|---|
| `--color-bg` | `#F4F6FA` | Nền trang |
| `--color-surface` | `#FFFFFF` | Thẻ, form |
| `--color-text` | `#111827` | Chữ chính |
| `--color-text-muted` | `#4B5563` | Chữ phụ |
| `--color-accent` | `#1D4ED8` | Màu nhấn duy nhất: nút chính, mục đang chọn |
| `--color-accent-soft` | `#E8EEFB` | Nền nhạt của vùng nhấn |
| `--color-line` | `#D7DDE8` | Viền, đường kẻ |

Một màu nhấn xanh dương đậm; còn lại là trung tính.

## Bố cục

- Từ 900px: sidebar dọc 256px bên trái, đứng yên khi cuộn; menu ở trên, tài khoản và đăng xuất ở dưới cùng.
- Dưới 900px: menu nằm trên đầu trang, chiếm riêng một hàng.
- Nội dung nằm giữa phần còn lại: trang có bảng rộng tối đa 1200px, trang chỉ có form và thông tin 720px.
- Các khối hẹp nằm dưới một bảng rộng xếp hai cột từ 1200px.

## Hình khối

- Thẻ trắng bo góc vừa (12px); nút và ô nhập bo nhỏ hơn (8px); mục đang chọn ở sidebar dạng viên thuốc.
- Đổ bóng chỉ cho lớp nổi lên trên trang (menu, hộp thoại), không cho mọi thẻ.

## 3D

- Một cảnh kho nhỏ (three.js) ở nửa trái trang đăng nhập, là điểm nhấn duy nhất của trang.
- Đứng yên theo mặc định; chuyển động nếu có phải chậm và tắt khi `prefers-reduced-motion`.
