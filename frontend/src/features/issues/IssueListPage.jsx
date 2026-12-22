import DocumentList from '../../shared/components/documents/DocumentList.jsx';
import { useAuth } from '../auth/AuthContext.jsx';

// T040: danh sách phiếu xuất, mọi vai trò xem được trong phạm vi kho của mình; chỉ Nhân viên kho lập phiếu (FR-002).
export default function IssueListPage() {
  const { user } = useAuth();
  const canCreate = user.role === 'STAFF';
  return (
    <DocumentList
      kind="ISSUE"
      basePath="/issues"
      title="Xuất kho"
      lead={
        user.role === 'ADMIN'
          ? 'Phiếu xuất của mọi kho. Tồn kho chỉ giảm khi phiếu được xác nhận.'
          : 'Phiếu xuất của các kho bạn được phân. Tồn kho chỉ giảm khi phiếu được xác nhận.'
      }
      reasonLabel="Lý do xuất"
      noun="phiếu xuất"
      createLabel={canCreate ? 'Lập phiếu xuất' : ''}
      emptyMessage={
        canCreate
          ? 'Chưa có phiếu xuất nào ở các kho của bạn. Bấm "Lập phiếu xuất" khi cần lấy hàng ra khỏi kho.'
          : 'Chưa có phiếu xuất nào. Phiếu do Nhân viên kho lập sẽ hiện ở đây.'
      }
    />
  );
}
