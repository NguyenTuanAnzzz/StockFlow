import TextField from '../../shared/components/TextField.jsx';

// Phần dùng chung của form tạo và form sửa nhà cung cấp (FR-024).

/** Kiểm nhanh ở trình duyệt để báo lỗi ngay dưới ô (FR-029); server vẫn kiểm lại. */
export function validateSupplier({ name, phone, address }) {
  const errors = {};
  if (!name.trim()) errors.name = 'Vui lòng nhập tên nhà cung cấp.';
  else if (name.trim().length > 150) errors.name = 'Tên nhà cung cấp tối đa 150 ký tự.';

  const number = phone.trim();
  const digits = number.replace(/[^0-9]/g, '').length;
  if (!number) errors.phone = 'Vui lòng nhập số điện thoại.';
  else if (!/^\+?[0-9 .-]+$/.test(number)) {
    errors.phone = 'Chỉ dùng chữ số, khoảng trắng, dấu chấm, gạch ngang và dấu + ở đầu.';
  } else if (digits < 8 || digits > 15) errors.phone = `Số điện thoại cần 8 đến 15 chữ số, đang có ${digits}.`;
  else if (number.length > 30) errors.phone = 'Số điện thoại tối đa 30 ký tự, kể cả dấu phân cách.';

  if (address.trim().length > 255) errors.address = 'Địa chỉ tối đa 255 ký tự.';
  return errors;
}

/** Giá trị ô nhập → body gửi API; địa chỉ để trống thì gửi null. */
export function toSupplierBody({ name, phone, address }) {
  return { name: name.trim(), phone: phone.trim(), address: address.trim() || null };
}

export default function SupplierFields({ idPrefix, values, errors, onChange, nameRef }) {
  return (
    <>
      <TextField
        id={`${idPrefix}-name`}
        label="Tên nhà cung cấp"
        inputRef={nameRef}
        value={values.name}
        onChange={(v) => onChange('name', v)}
        error={errors.name}
        autoComplete="off"
      />
      <TextField
        id={`${idPrefix}-phone`}
        label="Số điện thoại"
        type="tel"
        hint="8 đến 15 chữ số, ví dụ 0912.345.678 hoặc +84 912 345 678"
        value={values.phone}
        onChange={(v) => onChange('phone', v)}
        error={errors.phone}
        autoComplete="off"
      />
      <TextField
        id={`${idPrefix}-address`}
        label="Địa chỉ (không bắt buộc)"
        value={values.address}
        onChange={(v) => onChange('address', v)}
        error={errors.address}
        autoComplete="off"
      />
    </>
  );
}
