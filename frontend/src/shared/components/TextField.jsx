/**
 * Ô nhập có nhãn, gợi ý và lỗi ngay dưới ô (FR-029), dùng chung cho các form.
 * multiline: dùng textarea cho nội dung dài như mô tả sản phẩm.
 */
export default function TextField({
  id,
  label,
  value,
  onChange,
  error,
  hint,
  inputRef,
  className,
  multiline = false,
  ...rest
}) {
  const describedBy = [hint ? `${id}-hint` : null, error ? `${id}-error` : null].filter(Boolean).join(' ');
  const Control = multiline ? 'textarea' : 'input';
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <Control
        id={id}
        ref={inputRef}
        type={multiline ? undefined : 'text'}
        className={className}
        value={value}
        onChange={(event) => onChange(event.target.value)}
        aria-invalid={error ? 'true' : undefined}
        aria-describedby={describedBy || undefined}
        {...rest}
      />
      {hint && (
        <p id={`${id}-hint`} className="field__hint">
          {hint}
        </p>
      )}
      {error && (
        <p id={`${id}-error`} className="field__error" role="alert">
          {error}
        </p>
      )}
    </div>
  );
}
