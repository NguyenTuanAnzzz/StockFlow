import { useEffect, useState } from 'react';
import { findStockQuantities } from '../../api/lookupsApi.js';

const NOTHING = { warehouseId: '', quantities: new Map() };

/**
 * Tồn hiện tại của các SKU ở một kho, để tham khảo khi lập phiếu xuất (FR-019). Server vẫn kiểm lại lúc xác nhận.
 * Tải lại khi đổi kho, khi thêm SKU và khi refreshKey đổi.
 */
export function useWarehouseStock(warehouseId, skuIds, refreshKey) {
  const [stock, setStock] = useState(NOTHING);
  const [failed, setFailed] = useState(false);
  const [attempt, setAttempt] = useState(0);
  const wanted = [...skuIds].sort((a, b) => a - b).join(',');

  useEffect(() => {
    if (!warehouseId || !wanted) return undefined;
    const controller = new AbortController();
    setFailed(false);
    findStockQuantities(warehouseId, wanted.split(',').map(Number), controller.signal)
      .then((quantities) => setStock({ warehouseId, quantities }))
      .catch((err) => {
        if (err.name === 'AbortError') return;
        // Không giữ số cũ: số sai còn tệ hơn không có số
        setStock(NOTHING);
        setFailed(true);
      });
    return () => controller.abort();
  }, [warehouseId, wanted, refreshKey, attempt]);

  return {
    failed,
    retry: () => setAttempt((n) => n + 1),
    /** undefined khi chưa biết: chưa chọn kho, đang tải, hoặc tải lỗi. */
    quantityOf: (skuId) => (stock.warehouseId === warehouseId ? stock.quantities.get(skuId) : undefined),
  };
}
