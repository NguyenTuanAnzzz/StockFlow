import DocumentCreate from '../../shared/components/documents/DocumentCreate.jsx';
import ReceiptFields, { validateReceipt } from './ReceiptFields.jsx';

// T029: Nhân viên kho lập phiếu nhập (US1).
const TEXT = {
  backLabel: 'Quay lại danh sách phiếu nhập',
  title: 'Lập phiếu nhập',
  lead: 'Phiếu được lưu thành bản nháp, chưa làm tăng tồn kho. Bạn hoặc đồng nghiệp cùng kho kiểm lại rồi xác nhận.',
  warehouseLabel: 'Nhập vào kho',
  linesTitle: 'Hàng nhập',
  saved: (document) => `Đã lưu phiếu nháp ${document.code}. Kiểm lại số lượng rồi xác nhận để tăng tồn kho.`,
};

export default function ReceiptCreatePage() {
  return (
    <DocumentCreate
      kind="RECEIPT"
      basePath="/receipts"
      initialReason="SUPPLIER"
      Fields={ReceiptFields}
      validateFields={validateReceipt}
      text={TEXT}
    />
  );
}
