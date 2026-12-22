import { useState } from 'react';
import { MAX_NOTE, MAX_QUANTITY, reasonNeedsNote } from '../../api/documentsApi.js';
import { formatNumber, todayInVietnam } from './format.js';

const QUANTITY_ERROR = `Số lượng là số nguyên từ 1 đến ${formatNumber(MAX_QUANTITY)}`;

const toLines = (lines) => lines.map((line) => ({ ...line, quantity: String(line.quantity), error: '' }));

const toContent = (values, lines) => ({
  reason: values.reason,
  supplierId: values.supplierId ? Number(values.supplierId) : null,
  documentDate: values.documentDate,
  note: values.note.trim() || null,
  lines: lines.map((line) => ({ skuId: line.skuId, quantity: Number(line.quantity) })),
});

export const emptyValues = (reason) => ({ reason, supplierId: '', documentDate: todayInVietnam(), note: '' });

export const valuesOf = (document) => ({
  reason: document.reason,
  supplierId: document.supplier ? String(document.supplier.id) : '',
  documentDate: document.documentDate,
  note: document.note ?? '',
});

/**
 * Nội dung đang nhập của một phiếu, dùng cho cả tạo và sửa.
 * validateFields (có thể bỏ trống): kiểm phần riêng của loại phiếu, trả về { tên ô: câu lỗi }.
 */
export function useDocumentForm(initialValues, initialLines, validateFields) {
  const [values, setValues] = useState(initialValues);
  const [lines, setLines] = useState(() => toLines(initialLines));
  const [errors, setErrors] = useState({});
  // Tăng mỗi lần có lỗi mới, để form đưa con trỏ tới ô lỗi đầu tiên
  const [errorRound, setErrorRound] = useState(0);
  const [saved, setSaved] = useState(() => JSON.stringify(toContent(initialValues, toLines(initialLines))));

  function change(patch) {
    setValues((prev) => ({ ...prev, ...patch }));
    setErrors((prev) => {
      const next = { ...prev };
      Object.keys(patch).forEach((field) => delete next[field]);
      // Đổi lý do có thể làm ghi chú hết bắt buộc
      if ('reason' in patch) delete next.note;
      return next;
    });
  }

  function clearError(field) {
    setErrors((prev) => ({ ...prev, [field]: undefined }));
  }

  /** Hiện lỗi server trả về. Vị trí dòng đúng vì form bị khóa trong lúc gửi. */
  function showErrors({ fieldErrors, lineErrors }) {
    setErrors(fieldErrors);
    setLines((prev) => prev.map((line, index) => ({ ...line, error: lineErrors[index] ?? '' })));
    setErrorRound((round) => round + 1);
  }

  function validate() {
    const fieldErrors = { ...validateFields?.(values) };
    if (reasonNeedsNote(values.reason) && !values.note.trim()) fieldErrors.note = 'Vui lòng ghi rõ lý do';
    if (!values.documentDate) fieldErrors.documentDate = 'Vui lòng chọn ngày';
    else if (values.documentDate > todayInVietnam()) fieldErrors.documentDate = 'Ngày trên phiếu không được ở tương lai';
    if (values.note.trim().length > MAX_NOTE) fieldErrors.note = `Ghi chú tối đa ${MAX_NOTE} ký tự`;

    const lineErrors = {};
    lines.forEach((line, index) => {
      const quantity = line.quantity.trim();
      if (!/^\d+$/.test(quantity) || Number(quantity) < 1 || Number(quantity) > MAX_QUANTITY) {
        lineErrors[index] = QUANTITY_ERROR;
      }
    });
    showErrors({ fieldErrors, lineErrors });
    return Object.keys(fieldErrors).length === 0 && Object.keys(lineErrors).length === 0;
  }

  /** Nhận bản server vừa lưu làm mốc mới. */
  function accept(document) {
    const nextValues = valuesOf(document);
    const nextLines = toLines(document.lines);
    setValues(nextValues);
    setLines(nextLines);
    setErrors({});
    setSaved(JSON.stringify(toContent(nextValues, nextLines)));
  }

  const content = toContent(values, lines);
  return {
    values,
    lines,
    errors,
    errorRound,
    content,
    dirty: JSON.stringify(content) !== saved,
    change,
    clearError,
    setLines,
    validate,
    showErrors,
    accept,
  };
}
