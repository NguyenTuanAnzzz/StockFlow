import { formatNumber } from '../../shared/components/documents/format.js';
import { LOSS_REASON_LABELS, MAX_LOSS_NOTE } from './transfersApi.js';

/** Lý do và ghi chú của phần nhận thiếu ở một dòng (FR-018). error: { field, message } của dòng, nếu có. */
export default function LossFields({ line, missing, reason, note, error, disabled, onChange, reasonRef, noteRef }) {
  const id = `loss-${line.skuId}`;
  const reasonError = error?.field === 'reason' ? error.message : '';
  const noteError = error?.field === 'note' ? error.message : '';
  return (
    <div className="line-loss" role="group" aria-label={`Hao hụt của ${line.skuCode}`}>
      <p className="line-loss__amount">
        Thiếu {formatNumber(missing)} {line.unit}
      </p>
      <div className="field line-loss__reason">
        <label htmlFor={`${id}-reason`}>Lý do thiếu</label>
        <select
          ref={reasonRef}
          id={`${id}-reason`}
          value={reason}
          disabled={disabled}
          aria-invalid={reasonError ? 'true' : undefined}
          aria-describedby={reasonError ? `${id}-reason-error` : undefined}
          onChange={(event) => onChange({ reason: event.target.value })}
        >
          <option value="">Chọn lý do</option>
          {Object.entries(LOSS_REASON_LABELS).map(([value, label]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </select>
        {reasonError && (
          <p id={`${id}-reason-error`} className="field__error">
            {reasonError}
          </p>
        )}
      </div>
      <div className="field line-loss__note">
        <label htmlFor={`${id}-note`}>{reason === 'OTHER' ? 'Ghi chú' : 'Ghi chú (không bắt buộc)'}</label>
        <input
          ref={noteRef}
          id={`${id}-note`}
          type="text"
          autoComplete="off"
          maxLength={MAX_LOSS_NOTE}
          value={note}
          disabled={disabled}
          aria-invalid={noteError ? 'true' : undefined}
          aria-describedby={noteError ? `${id}-note-error` : undefined}
          onChange={(event) => onChange({ note: event.target.value })}
        />
        {noteError && (
          <p id={`${id}-note-error`} className="field__error">
            {noteError}
          </p>
        )}
      </div>
    </div>
  );
}
