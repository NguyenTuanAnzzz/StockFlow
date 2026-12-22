import DocumentList from '../../shared/components/documents/DocumentList.jsx';
import { useAuth } from '../auth/AuthContext.jsx';

// T029: danh sách phiếu nhập, mọi vai trò xem được trong phạm vi kho của mình; chỉ Nhân viên kho lập phiếu (FR-002).
export default function ReceiptListPage() {
  const { user } = useAuth();
  const canCreate = user.role === 'STAFF';
  return (
    <DocumentList
      kind="RECEIPT"
      basePath="/receipts"
      title="Nhập kho"
      lead={
        user.role === 'ADMIN'
          ? 'Phiếu nhập của mọi kho. Tồn kho chỉ tăng khi phiếu được xác nhận.'
          : 'Phiếu nhập của các kho bạn được phân. Tồn kho chỉ tăng khi phiếu được xác nhận.'
      }
      reasonLabel="Loại nhập"
      noun="phiếu nhập"
      createLabel={canCreate ? 'Lập phiếu nhập' : ''}
      emptyMessage={
        canCreate
          ? 'Chưa có phiếu nhập nào ở các kho của bạn. Bấm "Lập phiếu nhập" khi có hàng về.'
          : 'Chưa có phiếu nhập nào. Phiếu do Nhân viên kho lập sẽ hiện ở đây.'
      }
    />
  );
}
