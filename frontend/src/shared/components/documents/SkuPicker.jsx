import { useEffect, useId, useState } from 'react';
import { searchUsableSkus } from '../../api/lookupsApi.js';

const SEARCH_DELAY_MS = 300;

/** Ô tìm SKU: chờ 300 ms sau lần gõ cuối, chọn bằng chuột hoặc bằng phím mũi tên và Enter, Escape để đóng. */
export default function SkuPicker({ label, hint, inputRef, onPick, disabled }) {
  const id = useId();
  const [text, setText] = useState('');
  const [result, setResult] = useState(null);
  const [failed, setFailed] = useState(false);
  const [open, setOpen] = useState(false);
  const [active, setActive] = useState(0);
  const q = text.trim();

  useEffect(() => {
    setResult(null);
    setFailed(false);
    if (!q) return undefined;
    const controller = new AbortController();
    const timer = setTimeout(() => {
      searchUsableSkus(q, controller.signal)
        .then((page) => {
          setResult(page);
          setActive(0);
        })
        .catch((err) => {
          if (err.name !== 'AbortError') setFailed(true);
        });
    }, SEARCH_DELAY_MS);
    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [q]);

  const options = result?.content ?? [];
  const expanded = open && Boolean(q);

  useEffect(() => {
    if (expanded && result) document.getElementById(`${id}-option-${active}`)?.scrollIntoView({ block: 'nearest' });
  }, [active, expanded, id, result]);

  function pick(sku) {
    setText('');
    setOpen(false);
    onPick(sku);
  }

  function handleKeyDown(event) {
    if (event.key === 'Enter') {
      // Không để Enter ở ô tìm gửi cả phiếu đi
      event.preventDefault();
      if (expanded && options[active]) pick(options[active]);
    } else if (event.key === 'Escape') {
      setOpen(false);
    } else if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
      event.preventDefault();
      setOpen(true);
      if (expanded && options.length) {
        const step = event.key === 'ArrowDown' ? 1 : -1;
        setActive((index) => (index + step + options.length) % options.length);
      }
    }
  }

  let message = '';
  if (failed) message = 'Chưa tìm được SKU. Kiểm tra kết nối rồi gõ lại.';
  else if (!result) message = 'Đang tìm…';
  else if (!options.length) message = 'Không có SKU nào khớp, hoặc SKU đã ngừng sử dụng.';
  else if (result.totalElements > options.length) {
    message = `Còn ${result.totalElements - options.length} SKU khác. Gõ thêm để thu hẹp.`;
  }

  return (
    <div className="field sku-picker">
      <label htmlFor={id}>{label}</label>
      <div className="sku-picker__control">
        <input
          id={id}
          ref={inputRef}
          type="text"
          role="combobox"
          autoComplete="off"
          spellCheck="false"
          value={text}
          disabled={disabled}
          placeholder="Ví dụ: runfast 42"
          aria-expanded={expanded}
          aria-controls={`${id}-list`}
          aria-autocomplete="list"
          aria-activedescendant={expanded && options.length ? `${id}-option-${active}` : undefined}
          aria-describedby={hint ? `${id}-hint` : undefined}
          onChange={(event) => {
            setText(event.target.value);
            setOpen(true);
          }}
          onFocus={() => setOpen(true)}
          onBlur={() => setOpen(false)}
          onKeyDown={handleKeyDown}
        />
        <div className="sku-picker__popup" hidden={!expanded}>
          <ul id={`${id}-list`} role="listbox" aria-label="SKU tìm thấy" className="sku-picker__list">
            {options.map((sku, index) => (
              <li
                key={sku.id}
                id={`${id}-option-${index}`}
                role="option"
                aria-selected={index === active}
                className="sku-picker__option"
                // mousedown làm ô tìm mất focus và đóng danh sách trước khi click kịp chạy
                onMouseDown={(event) => event.preventDefault()}
                onMouseEnter={() => setActive(index)}
                onClick={() => pick(sku)}
              >
                <span className="code">{sku.code}</span>
                <span className="cell-sub">{[sku.productName, sku.variant].filter(Boolean).join(', ')}</span>
              </li>
            ))}
          </ul>
          {message && (
            <p className="sku-picker__message" role="status">
              {message}
            </p>
          )}
        </div>
      </div>
      {hint && (
        <p id={`${id}-hint`} className="field__hint">
          {hint}
        </p>
      )}
    </div>
  );
}
