import DocumentDetail from '../../shared/components/documents/DocumentDetail.jsx';
import { useAuth } from '../auth/AuthContext.jsx';
import IssueFields from './IssueFields.jsx';

// T040: chi tiết phiếu xuất. Nhân viên kho sửa và xác nhận phiếu nháp; Quản lý kho, Admin chỉ xem (FR-002).
const TEXT = {
  backLabel: 'Quay lại danh sách phiếu xuất',
  wrongKind: 'Đây không phải phiếu xuất.',
  reasonLabel: 'Lý do xuất',
  linesTitle: 'Hàng xuất',
  confirmLabel: 'Xác nhận xuất kho',
  confirmEffect: (document, lineCount) => `Tồn kho ở ${document.warehouse.name} sẽ giảm theo ${lineCount} dòng hàng.`,
  confirmed: 'Đã xác nhận phiếu. Tồn kho đã giảm theo số lượng trên phiếu.',
};

export default function IssueDetailPage() {
  const { user } = useAuth();
  return (
    <DocumentDetail
      kind="ISSUE"
      basePath="/issues"
      canEdit={user.role === 'STAFF'}
      Fields={IssueFields}
      showStock
      text={TEXT}
    />
  );
}
