import { TRANSFER_STATUS_LABELS } from './transfersApi.js';

export default function TransferStatus({ status }) {
  return (
    <span className={`status${status === 'CANCELLED' ? ' status--inactive' : ''}`}>
      {TRANSFER_STATUS_LABELS[status] ?? status}
    </span>
  );
}
