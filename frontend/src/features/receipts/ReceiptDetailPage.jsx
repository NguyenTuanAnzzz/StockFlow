import DocumentDetail from '../../shared/components/documents/DocumentDetail.jsx';
import { useAuth } from '../auth/AuthContext.jsx';
import ReceiptFields, { validateReceipt } from './ReceiptFields.jsx';

// T029: chi tiết phiếu nhập. Nhân viên kho sửa và xác nhận phiếu nháp; Quản lý kho, Admin chỉ xem (FR-002).
const TEXT = {
  backLabel: 'Quay lại danh sách phiếu nhập',
  wrongKind: 'Đây không phải phiếu nhập.',
  reasonLabel: 'Loại nhập',
  linesTitle: 'Hàng nhập',
  confirmLabel: 'Xác nhận nhập kho',
  confirmEffect: (document, lineCount) => `Tồn kho ở ${document.warehouse.name} sẽ tăng theo ${lineCount} dòng hàng.`,
  confirmed: 'Đã xác nhận phiếu. Tồn kho đã tăng theo số lượng trên phiếu.',
};

export default function ReceiptDetailPage() {
  const { user } = useAuth();
  return (
    <DocumentDetail
      kind="RECEIPT"
      basePath="/receipts"
      canEdit={user.role === 'STAFF'}
      Fields={ReceiptFields}
      validateFields={validateReceipt}
      text={TEXT}
    />
  );
}
