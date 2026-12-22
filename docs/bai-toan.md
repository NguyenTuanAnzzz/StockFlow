# StockFlow: mô tả bài toán

> Tài liệu này mô tả **làm gì và vì sao**, không nói công nghệ (công nghệ nằm trong constitution).
> Các con số đánh dấu **[Đề xuất]** là giá trị mặc định để bạn quyết định giữ hay sửa.
> Hệ thống **không xử lý tiền**: không giá, không hóa đơn, không công nợ, không hoàn tiền.

## 1. Bối cảnh

Một công ty có nhiều kho hàng (ví dụ kho Hà Nội, kho Đà Nẵng, kho TP.HCM). Hiện tại:

- Mỗi kho ghi chép nhập, xuất bằng sổ hoặc Excel riêng; muốn biết tổng tồn kho phải gọi điện hỏi từng kho.
- Không biết ai đã nhập, xuất, sửa số liệu lúc nào; số liệu lệch thì không truy được nguyên nhân.
- Quản lý phải tự để ý hàng sắp hết để đặt thêm; hay để hết hàng làm chậm việc giao hàng.
- Chuyển hàng giữa các kho dễ bị "mất" trên sổ: kho đi đã trừ nhưng kho đến chưa cộng.

## 2. Mục tiêu

1. Biết chính xác tồn kho từng mặt hàng ở từng kho, theo thời gian thực.
2. Mọi thay đổi tồn kho đều có chứng từ và truy được ai làm, lúc nào, ở kho nào.
3. Hàng xuống dưới mức tối thiểu thì **hệ thống tự tạo đề xuất nhập hàng**.
4. Chuyển kho không bao giờ làm lệch tổng số hàng.
5. Có báo cáo để lên kế hoạch nhập hàng.

## 3. Vai trò

| Vai trò | Làm được gì |
|---|---|
| **Admin** | Tạo, khóa tài khoản; tạo kho; phân Quản lý và Nhân viên vào kho; xem mọi kho |
| **Quản lý kho** | Quản lý danh mục sản phẩm, nhà cung cấp; cài mức tối thiểu; duyệt đề xuất nhập hàng; duyệt kiểm kê; xem báo cáo **các kho mình phụ trách** |
| **Nhân viên kho** | Tạo và xác nhận phiếu nhập, phiếu xuất, phiếu chuyển kho; nhập số kiểm kê **ở kho được phân** |

- Một người có thể được phân vào nhiều kho. Quản lý và Nhân viên chỉ thấy dữ liệu của kho được phân.
- Danh mục sản phẩm và nhà cung cấp dùng chung cho mọi kho.

## 4. Khái niệm quan trọng

- **Sản phẩm**: một mặt hàng, ví dụ "Giày chạy RunFast".
- **SKU**: một biến thể cụ thể có mã riêng, ví dụ `RUNFAST-DEN-42` (màu đen, size 42).
  Mọi con số tồn kho, nhập, xuất đều tính theo **SKU**.
- **Kho**: một địa điểm chứa hàng, có mã và địa chỉ.
- **Tồn kho**: số lượng của một SKU ở một kho.
- **Chứng từ (phiếu)**: phiếu nhập, phiếu xuất, phiếu chuyển kho, phiếu kiểm kê.
  **Tồn kho chỉ thay đổi thông qua chứng từ đã xác nhận**, không ai sửa trực tiếp con số tồn kho.
- **Thẻ kho** (lịch sử biến động): mỗi lần tồn kho thay đổi sinh ra một dòng ghi: SKU, kho, số lượng
  tăng/giảm, tồn sau thay đổi, chứng từ gốc, người làm, thời điểm.

## 5. Quy tắc nghiệp vụ

### 5.1 Tài khoản

- Không có đăng ký tự do. Hệ thống có **đúng một Admin**, được tạo sẵn khi cài hệ thống.
- Admin tạo tài khoản Quản lý kho và Nhân viên kho với mật khẩu tạm; người dùng phải đổi ở lần đăng nhập đầu.
- Quên mật khẩu: Admin đặt lại mật khẩu tạm mới (hệ thống không gửi email).

### 5.2 Danh mục

- Quản lý kho thêm, sửa sản phẩm, SKU, nhà cung cấp (tên, số điện thoại, địa chỉ).
- Mã SKU là duy nhất, không sửa được sau khi đã có chứng từ.
- Không xóa SKU đã có chứng từ; chỉ **ngừng sử dụng** (không nhập, xuất mới được nữa).

### 5.3 Trạng thái chứng từ

```text
Nháp → Đã xác nhận
  ↓
Đã hủy
```

- Phiếu `Nháp` sửa, xóa thoải mái, **chưa** ảnh hưởng tồn kho.
- Chỉ khi **xác nhận** thì tồn kho mới thay đổi và thẻ kho mới ghi dòng mới.
- Phiếu `Đã xác nhận` **không sửa, không xóa được**. Làm sai thì tạo phiếu ngược lại để bù.
- Riêng phiếu chuyển kho có hai bước xác nhận, theo sơ đồ ở mục 5.6.

### 5.4 Nhập kho

- Phiếu nhập gồm: kho, nhà cung cấp, ngày, danh sách (SKU, số lượng).
- Phiếu nhập có thể gắn với một đơn mua hàng đã duyệt (mục 5.7).
- Xác nhận phiếu nhập → tồn kho tăng.

### 5.5 Xuất kho

- Phiếu xuất gồm: kho, lý do (giao khách, dùng nội bộ, hàng hỏng…), ngày, danh sách (SKU, số lượng).
- Tồn kho **không bao giờ được âm**: xác nhận phiếu xuất bị từ chối nếu không đủ hàng ở thời điểm xác nhận.
- Xác nhận phiếu xuất → tồn kho giảm.

### 5.6 Chuyển kho

- Phiếu chuyển gồm: kho đi, kho đến (khác nhau), danh sách (SKU, số lượng).
- Hai bước:
  1. Nhân viên kho đi **xác nhận xuất** → kho đi giảm, hàng ở trạng thái `Đang chuyển`.
  2. Nhân viên kho đến **xác nhận nhận** → kho đến tăng.
- Kho đến nhận thiếu thì ghi số thực nhận; phần chênh lệch được ghi lại là **hao hụt khi chuyển** kèm lý do.
- Hàng chưa tới nơi mà phải quay về thì kho đi **nhận lại toàn bộ**, ghi lý do → kho đi tăng lại.
- Tổng hàng (kho đi + đang chuyển + kho đến + hao hụt) luôn bằng trước khi chuyển.

```text
Nháp → Đang chuyển → Đã nhận
  ↓          ↓
Đã hủy   Đã trả về
```

### 5.7 Mức tối thiểu và đề xuất nhập hàng tự động

Quản lý kho cài cho từng SKU ở từng kho:
- **Mức tối thiểu**, ví dụ 10;
- **Số lượng đề xuất nhập**, ví dụ 50;
- **Nhà cung cấp mặc định**.

Khi tồn kho **xuống dưới mức tối thiểu**, hệ thống tự tạo **đề xuất nhập hàng**.
Không tạo đề xuất mới nếu SKU đó ở kho đó **đang có đề xuất hoặc đơn chưa hoàn tất**, để tránh đặt trùng.

```text
Đề xuất → Đã duyệt (thành đơn mua hàng) → Đã nhận hàng
   ↓            ↓
Từ chối      Đã hủy
```

- Quản lý kho duyệt (được sửa số lượng) hoặc từ chối (ghi lý do).
- Đơn đã duyệt được gửi cho nhà cung cấp **ngoài hệ thống** (điện thoại, email riêng).
- Khi hàng về, nhân viên tạo phiếu nhập gắn với đơn; xác nhận phiếu nhập thì đơn chuyển `Đã nhận hàng`.
- Quản lý kho cũng tạo được đơn mua hàng thủ công.

### 5.8 Kiểm kê

- Nhân viên kho nhập **số đếm thực tế** cho các SKU ở kho.
- Hệ thống tính chênh lệch so với số trên hệ thống.
- Quản lý kho duyệt → tồn kho được điều chỉnh bằng chênh lệch, ghi vào thẻ kho với lý do "kiểm kê".

### 5.9 Báo cáo

- Tồn kho hiện tại theo kho, theo SKU; danh sách SKU dưới mức tối thiểu.
- Tổng nhập, tổng xuất theo ngày, theo tháng.
- Thẻ kho: lịch sử biến động của một SKU ở một kho trong khoảng thời gian.
- **Gợi ý nhu cầu tháng tới** = trung bình số lượng xuất của **3 tháng gần nhất**. **[Đề xuất]**

### 5.10 Cập nhật thời gian thực

| Ai | Thấy gì ngay, không cần tải lại trang |
|---|---|
| Quản lý kho | Đề xuất nhập hàng mới, cảnh báo SKU dưới mức tối thiểu |
| Nhân viên kho đến | Phiếu chuyển kho đang tới kho mình |
| Mọi người trong kho | Con số tồn kho thay đổi khi có phiếu vừa xác nhận |

## 6. Luồng chính

1. **Nhập hàng**: Nhân viên tạo phiếu nhập → xác nhận → tồn kho tăng → thẻ kho ghi dòng mới.
2. **Xuất hàng**: Nhân viên tạo phiếu xuất → xác nhận → tồn kho giảm → nếu dưới mức tối thiểu thì
   tự tạo đề xuất → Quản lý thấy ngay.
3. **Đặt hàng**: Quản lý duyệt đề xuất → gửi nhà cung cấp → hàng về → phiếu nhập gắn đơn → đơn hoàn tất.
4. **Chuyển kho**: Kho đi xác nhận xuất → hàng đang chuyển → kho đến xác nhận nhận.

## 7. Trường hợp biên cần chú ý (dùng để viết test)

- Hai nhân viên cùng xác nhận phiếu xuất **món cuối cùng** của một SKU ở cùng kho.
- Phiếu xuất tạo lúc còn đủ hàng, nhưng lúc xác nhận thì không còn đủ.
- Xác nhận phiếu xuất làm tồn kho từ 11 xuống 9 (dưới mức 10) → tạo đúng **một** đề xuất.
- Xuất tiếp xuống 8, 7 khi đề xuất chưa xử lý → **không** tạo thêm đề xuất.
- Chuyển kho: lỗi xảy ra giữa lúc trừ kho đi → không được mất hàng.
- Kho đến nhận thiếu so với số chuyển.
- Bấm xác nhận một phiếu 2 lần liên tiếp → chỉ ghi nhận một lần.
- Kiểm kê trong lúc có phiếu xuất đang được xác nhận.
- Nhân viên kho A cố xác nhận phiếu của kho B.

## 8. Ngoài phạm vi (không làm ở phiên bản này)

- Mọi thứ liên quan đến tiền: giá, hóa đơn, công nợ, thanh toán, hoàn tiền, giá trị tồn kho.
- Quản lý lô, hạn sử dụng, số serial.
- Vị trí chi tiết trong kho (kệ, ô).
- Quét mã vạch bằng thiết bị.
- Vận chuyển, theo dõi xe.
- Dự báo nhu cầu bằng AI/học máy.
- Email, SMS (thông báo chỉ trong ứng dụng).

## 9. Thứ tự làm (mỗi mục là một lần `/speckit-specify`)

1. Xác thực và phân quyền (Admin, Quản lý kho, Nhân viên kho)
2. Kho, phân người vào kho, danh mục sản phẩm, SKU, nhà cung cấp
3. Nhập kho, xuất kho, thẻ kho
4. Chuyển kho
5. Mức tối thiểu, đề xuất nhập hàng tự động, đơn mua hàng
6. Kiểm kê
7. Báo cáo
8. Cập nhật thời gian thực (WebSocket)

Làm 1 → 3 là hệ thống đã dùng được (có kho, có hàng, nhập xuất được). Làm thêm 4 → 5 là có đủ
"phần khó" để kể khi phỏng vấn.
