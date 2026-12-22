import { SkuCell } from '../../shared/components/documents/LineEditor.jsx';
import { formatNumber } from '../../shared/components/documents/format.js';
import { LOSS_REASON_LABELS } from './transfersApi.js';

/** Bảng hàng của phiếu đã nhận: số chuyển, thực nhận, hao hụt, lý do và ghi chú từng dòng (FR-029). */
export default function ReceivedLines({ transfer }) {
  return (
    <section className="section section--spaced" aria-labelledby="lines-title">
      <div className="section__head">
        <h2 id="lines-title" className="panel__title">
          Hàng chuyển
        </h2>
      </div>
      <div className="table-wrap">
        <table className="data-table line-table">
          <caption className="sr-only">Số chuyển, thực nhận và hao hụt từng dòng của phiếu {transfer.code}</caption>
          <thead>
            <tr>
              <th scope="col">Hàng</th>
              <th scope="col" className="cell-number">
                Đã chuyển
              </th>
              <th scope="col" className="cell-number">
                Thực nhận
              </th>
              <th scope="col" className="cell-number">
                Hao hụt
              </th>
            </tr>
          </thead>
          <tbody>
            {transfer.lines.map((line) => (
              <tr key={line.skuId}>
                <td>
                  <SkuCell line={line} />
                  {line.lossQuantity > 0 && (
                    <p className="line-warning">
                      {LOSS_REASON_LABELS[line.lossReason]}
                      {line.lossNote && <span className="line-warning__note">: {line.lossNote}</span>}
                    </p>
                  )}
                </td>
                <td className="cell-number">
                  {formatNumber(line.quantity)} {line.unit}
                </td>
                <td className="cell-number">
                  {formatNumber(line.receivedQuantity)} {line.unit}
                </td>
                <td className="cell-number">
                  {line.lossQuantity > 0 ? (
                    <strong>
                      {formatNumber(line.lossQuantity)} {line.unit}
                    </strong>
                  ) : (
                    <span className="muted">Không</span>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  );
}
