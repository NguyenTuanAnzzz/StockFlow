/** Đổi bộ lọc trên URL. Giá trị rỗng hoặc trang 0 thì bỏ khỏi URL cho gọn. */
export function withChanges(params, changes) {
  const next = new URLSearchParams(params);
  for (const [key, value] of Object.entries(changes)) {
    if (value === '' || value === 0) next.delete(key);
    else next.set(key, String(value));
  }
  return next;
}
