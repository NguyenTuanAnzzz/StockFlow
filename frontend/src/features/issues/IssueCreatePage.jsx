import DocumentCreate from '../../shared/components/documents/DocumentCreate.jsx';
import IssueFields from './IssueFields.jsx';

// T040: Nhân viên kho lập phiếu xuất (US2). Số lớn hơn tồn vẫn lưu nháp được (FR-019).
const TEXT = {
  backLabel: 'Quay lại danh sách phiếu xuất',
  title: 'Lập phiếu xuất',
  lead: 'Phiếu được lưu thành bản nháp, chưa trừ tồn kho và không giữ chỗ hàng. Hàng chỉ được trừ khi phiếu được xác nhận.',
  warehouseLabel: 'Xuất từ kho',
  linesTitle: 'Hàng xuất',
  saved: (document) => `Đã lưu phiếu nháp ${document.code}. Kiểm lại số lượng rồi xác nhận để trừ tồn kho.`,
};

export default function IssueCreatePage() {
  return (
    <DocumentCreate
      kind="ISSUE"
      basePath="/issues"
      initialReason="CUSTOMER"
      Fields={IssueFields}
      showStock
      text={TEXT}
    />
  );
}
