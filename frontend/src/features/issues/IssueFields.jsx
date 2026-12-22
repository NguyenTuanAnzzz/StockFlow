import { REASON_LABELS } from '../../shared/api/documentsApi.js';

// Phần riêng của phiếu xuất: lý do xuất (FR-016). Ghi chú bắt buộc của "Lý do khác" kiểm ở form chung.
const HINTS = {
  CUSTOMER: 'Hàng giao cho khách.',
  INTERNAL: 'Hàng lấy ra để công ty tự dùng.',
  DAMAGED: 'Hàng hỏng, bỏ ra khỏi kho.',
  OTHER: 'Ghi rõ lý do ở ô ghi chú.',
};

export default function IssueFields({ values, errors, onChange, disabled }) {
  return (
    <div className="field">
      <label htmlFor="issue-reason">Lý do xuất</label>
      <select
        id="issue-reason"
        value={values.reason}
        disabled={disabled}
        aria-invalid={errors.reason ? 'true' : undefined}
        aria-describedby={errors.reason ? 'issue-reason-error' : 'issue-reason-hint'}
        onChange={(event) => onChange({ reason: event.target.value })}
      >
        {Object.keys(HINTS).map((reason) => (
          <option key={reason} value={reason}>
            {REASON_LABELS[reason]}
          </option>
        ))}
      </select>
      <p id="issue-reason-hint" className="field__hint">
        {HINTS[values.reason]}
      </p>
      {errors.reason && (
        <p id="issue-reason-error" className="field__error" role="alert">
          {errors.reason}
        </p>
      )}
    </div>
  );
}
