import { useEffect, useRef, useState } from 'react';
import TextField from '../../shared/components/TextField.jsx';
import { CatalogStatus } from './ProductListPage.jsx';
import { activateSku, createSku, deactivateSku, deleteSku, describeCatalogError, updateSku } from './catalogApi.js';

const CODE_PATTERN = /^[A-Z0-9-]{3,40}$/;

/**
 * T045: bảng SKU của một sản phẩm. form là null, { mode: 'create' } hoặc { mode: 'edit', sku }.
 * sku trong form là bản lúc bấm Sửa, nên version gửi lên luôn đúng với dữ liệu người dùng đang nhìn (FR-028).
 */
export default function SkuPanel({ product, canEdit, onChanged, reload }) {
  const [form, setForm] = useState(null);
  const [error, setError] = useState('');
  const [busyId, setBusyId] = useState(null);
  const addButtonRef = useRef(null);
  const returnFocus = useRef(false);
  const skus = product.skus ?? [];

  function openForm(next) {
    setError('');
    setForm(next);
  }

  // Nút "Thêm SKU" chỉ hiện lại sau khi form đóng; trả focus về đó để người dùng bàn phím không bị mất chỗ
  useEffect(() => {
    if (form || !returnFocus.current) return;
    returnFocus.current = false;
    addButtonRef.current?.focus();
  }, [form]);

  function closeForm() {
    returnFocus.current = true;
    setForm(null);
  }

  async function handleReloadSku(id) {
    const fresh = await reload();
    const sku = fresh?.skus.find((s) => s.id === id);
    if (sku) openForm({ mode: 'edit', sku });
    else closeForm();
  }

  async function run(sku, action, message) {
    setBusyId(sku.id);
    setError('');
    try {
      await action(sku.id);
      if (form?.sku?.id === sku.id) setForm(null);
      await onChanged(message);
    } catch (err) {
      setError(describeCatalogError(err).message);
    } finally {
      setBusyId(null);
    }
  }

  function handleToggle(sku) {
    if (sku.status !== 'ACTIVE') {
      run(sku, activateSku, `SKU ${sku.code} đã được sử dụng lại.`);
      return;
    }
    if (!window.confirm(`Ngừng sử dụng SKU ${sku.code}? SKU sẽ không dùng được cho chứng từ mới.`)) return;
    run(sku, deactivateSku, `Đã ngừng sử dụng SKU ${sku.code}.`);
  }

  function handleDelete(sku) {
    if (!window.confirm(`Xóa SKU ${sku.code}? Không khôi phục được, nhưng mã này dùng lại được.`)) return;
    run(sku, deleteSku, `Đã xóa SKU ${sku.code}.`);
  }

  return (
    <section className="section" aria-labelledby="skus-title">
      <div className="section__head">
        <h2 id="skus-title" className="panel__title">
          SKU ({skus.length})
        </h2>
        {canEdit && !form && (
          <button
            type="button"
            ref={addButtonRef}
            className="btn btn--primary"
            onClick={() => openForm({ mode: 'create' })}
          >
            Thêm SKU
          </button>
        )}
      </div>

      {error && (
        <p className="alert" role="alert">
          {error}
        </p>
      )}

      {canEdit && form && (
        <SkuForm
          key={form.sku ? `${form.sku.id}-${form.sku.version}` : 'create'}
          productId={product.id}
          sku={form.sku}
          onClose={closeForm}
          onChanged={onChanged}
          onReload={() => handleReloadSku(form.sku.id)}
        />
      )}

      {skus.length === 0 ? (
        <p className="message">
          {canEdit
            ? 'Sản phẩm chưa có SKU nào. Thêm ít nhất một SKU để nhập, xuất được sản phẩm này.'
            : 'Sản phẩm chưa có SKU nào.'}
        </p>
      ) : (
        <div className="table-wrap">
          <table className={`data-table${canEdit ? ' data-table--wide' : ''}`}>
            <caption className="sr-only">SKU của {product.name}, sắp theo mã</caption>
            <thead>
              <tr>
                <th scope="col">Mã SKU</th>
                <th scope="col">Biến thể</th>
                <th scope="col">Đơn vị tính</th>
                <th scope="col">Trạng thái</th>
                {canEdit && <th scope="col">Thao tác</th>}
              </tr>
            </thead>
            <tbody>
              {skus.map((sku) => (
                <tr key={sku.id}>
                  <td className="code nowrap">{sku.code}</td>
                  <td>{sku.variant}</td>
                  <td>{sku.unit}</td>
                  <td>
                    <CatalogStatus status={sku.status} />
                    {!sku.usable && <span className="cell-note">Không dùng được cho chứng từ mới</span>}
                    {sku.used && <span className="cell-note">Đã có trên chứng từ</span>}
                  </td>
                  {canEdit && (
                    <td>
                      <div className="row-actions">
                        <button
                          type="button"
                          className="btn btn--secondary"
                          onClick={() => openForm({ mode: 'edit', sku })}
                          disabled={busyId !== null}
                          aria-label={`Sửa SKU ${sku.code}`}
                        >
                          Sửa
                        </button>
                        <button
                          type="button"
                          className="btn btn--secondary"
                          onClick={() => handleToggle(sku)}
                          disabled={busyId !== null}
                          aria-label={`${sku.status === 'ACTIVE' ? 'Ngừng sử dụng' : 'Sử dụng lại'} SKU ${sku.code}`}
                        >
                          {sku.status === 'ACTIVE' ? 'Ngừng sử dụng' : 'Sử dụng lại'}
                        </button>
                        {!sku.used && (
                          <button
                            type="button"
                            className="btn btn--danger"
                            onClick={() => handleDelete(sku)}
                            disabled={busyId !== null}
                            aria-label={`Xóa SKU ${sku.code}`}
                          >
                            Xóa
                          </button>
                        )}
                      </div>
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}

function validateSku({ code, variant, unit }) {
  const errors = {};
  if (!code.trim()) errors.code = 'Vui lòng nhập mã SKU.';
  else if (!CODE_PATTERN.test(code.trim().toUpperCase()))
    errors.code = 'Mã SKU gồm 3 đến 40 ký tự: chữ cái không dấu, chữ số hoặc dấu gạch ngang.';
  if (!variant.trim()) errors.variant = 'Vui lòng nhập mô tả biến thể.';
  else if (variant.trim().length > 100) errors.variant = 'Mô tả biến thể tối đa 100 ký tự.';
  if (!unit.trim()) errors.unit = 'Vui lòng nhập đơn vị tính.';
  else if (unit.trim().length > 20) errors.unit = 'Đơn vị tính tối đa 20 ký tự.';
  return errors;
}

function SkuForm({ productId, sku, onClose, onChanged, onReload }) {
  const editing = Boolean(sku);
  const locked = Boolean(sku?.used);
  const firstRef = useRef(null);
  const [values, setValues] = useState({
    code: sku?.code ?? '',
    variant: sku?.variant ?? '',
    unit: sku?.unit ?? '',
  });
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [stale, setStale] = useState(false);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    firstRef.current?.focus();
  }, []);

  function change(field, value) {
    setValues((prev) => ({ ...prev, [field]: value }));
    if (fieldErrors[field]) setFieldErrors((prev) => ({ ...prev, [field]: undefined }));
  }

  async function handleSubmit(event) {
    event.preventDefault();
    if (saving) return;
    const errors = validateSku(values);
    setFieldErrors(errors);
    if (Object.keys(errors).length) return;

    const body = {
      code: values.code.trim().toUpperCase(),
      variant: values.variant.trim(),
      unit: values.unit.trim(),
    };
    setSaving(true);
    setError('');
    setStale(false);
    try {
      if (editing) {
        await updateSku(sku.id, { ...body, version: sku.version });
        await onChanged(`Đã lưu SKU ${body.code}.`);
        onClose();
        return;
      }
      await createSku(productId, body);
      // Giữ form mở và giữ đơn vị tính: một sản phẩm thường có nhiều SKU liên tiếp (SC-003)
      setValues({ code: '', variant: '', unit: body.unit });
      firstRef.current?.focus();
      await onChanged(`Đã thêm SKU ${body.code}.`);
    } catch (err) {
      const described = describeCatalogError(err);
      setFieldErrors(described.fieldErrors);
      setError(described.message);
      setStale(described.stale);
    }
    setSaving(false);
  }

  const lockedHint = 'Không đổi được vì SKU đã có trên chứng từ.';

  return (
    <div className="panel panel--spaced">
      <h3 className="panel__title">{editing ? `Sửa SKU ${sku.code}` : 'Thêm SKU'}</h3>
      {error && (
        <div className="alert alert--action" role="alert">
          <p>{error}</p>
          {stale && (
            <button type="button" className="btn btn--secondary" onClick={onReload}>
              Tải lại
            </button>
          )}
        </div>
      )}
      <form className="form" noValidate onSubmit={handleSubmit}>
        <TextField
          id="sku-code"
          label="Mã SKU"
          inputRef={locked ? undefined : firstRef}
          value={values.code}
          onChange={(v) => change('code', v.toUpperCase())}
          error={fieldErrors.code}
          hint={locked ? lockedHint : 'Ví dụ: RUNFAST-DEN-42. Mã không trùng với SKU nào khác.'}
          readOnly={locked}
          autoComplete="off"
          className="code"
        />
        <TextField
          id="sku-variant"
          label="Mô tả biến thể"
          inputRef={locked ? firstRef : undefined}
          value={values.variant}
          onChange={(v) => change('variant', v)}
          error={fieldErrors.variant}
          hint="Ví dụ: Đen, size 42"
          autoComplete="off"
        />
        <TextField
          id="sku-unit"
          label="Đơn vị tính"
          value={values.unit}
          onChange={(v) => change('unit', v)}
          error={fieldErrors.unit}
          hint={locked ? lockedHint : 'Ví dụ: đôi, cái, hộp'}
          readOnly={locked}
        />
        <div className="form__actions">
          <button type="submit" className="btn btn--primary" disabled={saving}>
            {saving ? 'Đang lưu…' : editing ? 'Lưu SKU' : 'Thêm SKU này'}
          </button>
          <button type="button" className="btn btn--secondary" onClick={onClose} disabled={saving}>
            Đóng
          </button>
        </div>
      </form>
    </div>
  );
}
