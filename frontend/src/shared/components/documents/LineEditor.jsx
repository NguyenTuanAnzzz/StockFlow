import { useEffect, useRef, useState } from 'react';
import { MAX_LINES } from '../../api/documentsApi.js';
import SkuPicker from './SkuPicker.jsx';
import { formatNumber } from './format.js';
import { useWarehouseStock } from './useWarehouseStock.js';

export function SkuCell({ line }) {
  return (
    <>
      <span className="code">{line.skuCode}</span>
      <span className="cell-sub">{[line.productName, line.variant].filter(Boolean).join(', ')}</span>
      {!line.usable && <span className="cell-note">Đã ngừng sử dụng</span>}
    </>
  );
}

/**
 * Bảng dòng hàng sửa được. Nhập liên tục bằng bàn phím: chọn SKU, con trỏ nhảy tới ô số lượng, Enter quay lại ô tìm.
 * Mỗi SKU chỉ có một dòng (FR-008): chọn lại SKU đã có thì đưa con trỏ tới dòng đó.
 * stockWarehouseId: có thì thêm cột tồn hiện tại ở kho đó (FR-019), chỉ để tham khảo nên không chặn số lớn hơn tồn.
 */
export default function LineEditor({ lines, setLines, disabled, stockWarehouseId, stockRefreshKey }) {
  const showStock = stockWarehouseId !== undefined;
  const stock = useWarehouseStock(
    stockWarehouseId,
    showStock ? lines.map((line) => line.skuId) : [],
    stockRefreshKey,
  );
  const pickerRef = useRef(null);
  const quantityRefs = useRef(new Map());
  const [focusSku, setFocusSku] = useState(null);
  const [notice, setNotice] = useState('');

  // Dòng mới chỉ có ô số lượng sau khi vẽ xong
  useEffect(() => {
    if (focusSku === null) return;
    const input = quantityRefs.current.get(focusSku);
    input?.focus();
    input?.select();
    setFocusSku(null);
  }, [focusSku]);

  function add(sku) {
    if (lines.some((line) => line.skuId === sku.id)) {
      setNotice(`${sku.code} đã có trên phiếu. Sửa số lượng ở dòng đó.`);
    } else if (lines.length >= MAX_LINES) {
      setNotice(`Phiếu có tối đa ${MAX_LINES} dòng. Lập thêm phiếu khác cho phần còn lại.`);
      return;
    } else {
      setNotice('');
      setLines((prev) => [
        ...prev,
        {
          skuId: sku.id,
          skuCode: sku.code,
          productName: sku.productName,
          variant: sku.variant,
          unit: sku.unit,
          usable: true,
          quantity: '',
          error: '',
        },
      ]);
    }
    setFocusSku(sku.id);
  }

  function changeQuantity(skuId, quantity) {
    setLines((prev) => prev.map((line) => (line.skuId === skuId ? { ...line, quantity, error: '' } : line)));
  }

  function remove(line) {
    setLines((prev) => prev.filter((other) => other.skuId !== line.skuId));
    setNotice(`Đã bỏ ${line.skuCode} khỏi phiếu.`);
    // Nút vừa bấm biến mất, đưa con trỏ về chỗ còn dùng được
    pickerRef.current?.focus();
  }

  function stockText(line) {
    if (!stockWarehouseId) return 'Chưa chọn kho';
    const quantity = stock.quantityOf(line.skuId);
    if (quantity !== undefined) return `${formatNumber(quantity)} ${line.unit}`;
    return stock.failed ? 'Chưa rõ' : 'Đang tải…';
  }

  return (
    <>
      <SkuPicker
        label="Thêm hàng"
        hint="Tìm theo mã, tên sản phẩm, màu hoặc cỡ."
        inputRef={pickerRef}
        onPick={add}
        disabled={disabled}
      />
      <p className="line-notice" role="status">
        {notice}
      </p>
      {stock.failed && lines.length > 0 && (
        <p className="field__error" role="alert">
          Chưa tải được tồn hiện tại. Bạn vẫn lập phiếu được.{' '}
          <button type="button" className="link-button" onClick={stock.retry}>
            Tải lại
          </button>
        </p>
      )}

      {lines.length === 0 ? (
        <p className="line-empty">Phiếu chưa có dòng hàng nào. Tìm SKU ở ô trên để thêm.</p>
      ) : (
        <div className="table-wrap">
          <table className="data-table line-table">
            <caption className="sr-only">Các dòng hàng trên phiếu</caption>
            <thead>
              <tr>
                <th scope="col">Hàng</th>
                {showStock && (
                  <th scope="col" className="cell-number line-stock-column">
                    Tồn hiện tại
                  </th>
                )}
                <th scope="col">Số lượng</th>
                <th scope="col">
                  <span className="sr-only">Thao tác</span>
                </th>
              </tr>
            </thead>
            <tbody>
              {lines.map((line) => {
                const errorId = `line-${line.skuId}-error`;
                const warningId = `line-${line.skuId}-warning`;
                const available = showStock ? stock.quantityOf(line.skuId) : undefined;
                // Có lỗi thì lỗi đã nói rõ hơn, không nhắc thêm lần nữa
                const overStock = !line.error && available !== undefined && Number(line.quantity) > available;
                return (
                  <tr key={line.skuId}>
                    <td>
                      <SkuCell line={line} />
                      {showStock && <span className="cell-note line-stock-inline">Tồn: {stockText(line)}</span>}
                      {line.error && (
                        <p id={errorId} className="field__error line-error">
                          {line.error}
                        </p>
                      )}
                      {overStock && (
                        <p id={warningId} className="line-warning">
                          Lớn hơn tồn hiện tại, chỉ lưu nháp được.
                        </p>
                      )}
                    </td>
                    {showStock && <td className="cell-number muted line-stock-column">{stockText(line)}</td>}
                    <td>
                      <div className="field line-quantity">
                        <input
                          ref={(node) => {
                            if (node) quantityRefs.current.set(line.skuId, node);
                            else quantityRefs.current.delete(line.skuId);
                          }}
                          type="text"
                          inputMode="numeric"
                          autoComplete="off"
                          maxLength={9}
                          value={line.quantity}
                          disabled={disabled}
                          aria-label={`Số lượng ${line.skuCode}, đơn vị ${line.unit}`}
                          aria-invalid={line.error ? 'true' : undefined}
                          aria-describedby={line.error ? errorId : overStock ? warningId : undefined}
                          onChange={(event) => changeQuantity(line.skuId, event.target.value)}
                          onKeyDown={(event) => {
                            if (event.key !== 'Enter') return;
                            event.preventDefault();
                            pickerRef.current?.focus();
                          }}
                        />
                        <span>{line.unit}</span>
                      </div>
                    </td>
                    <td className="line-table__action">
                      <button
                        type="button"
                        className="btn btn--secondary"
                        disabled={disabled}
                        aria-label={`Bỏ ${line.skuCode} khỏi phiếu`}
                        onClick={() => remove(line)}
                      >
                        Bỏ
                      </button>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
      {lines.length > 0 && <p className="line-count">{formatNumber(lines.length)} dòng hàng</p>}
    </>
  );
}
