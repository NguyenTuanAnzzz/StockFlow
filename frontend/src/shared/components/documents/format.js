const dateTimeFormat = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'short', timeStyle: 'short' });
const numberFormat = new Intl.NumberFormat('vi-VN');
const isoDayInVietnam = new Intl.DateTimeFormat('en-CA', {
  timeZone: 'Asia/Ho_Chi_Minh',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
});

export const formatNumber = (value) => numberFormat.format(value);

/** Số tăng giảm luôn có dấu, để không phải nhìn màu mới biết là nhập hay xuất. */
export const formatChange = (value) => (value > 0 ? `+${formatNumber(value)}` : formatNumber(value));

export const formatDateTime = (iso) => (iso ? dateTimeFormat.format(new Date(iso)) : '');

/** Ngày trên phiếu là ngày thuần "2026-12-22": đổi chữ, không qua Date để khỏi lệch múi giờ. */
export function formatDay(day) {
  const [year, month, date] = day.split('-');
  return `${date}/${month}/${year}`;
}

/** Hôm nay theo giờ Việt Nam, dạng yyyy-MM-dd, cùng cách tính với server (FR-009). */
export const todayInVietnam = () => isoDayInVietnam.format(new Date());

export const personName = (ref) => ref?.fullName ?? (ref?.id ? `Người dùng #${ref.id}` : '');
