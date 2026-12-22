import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import AppLayout from '../AppLayout.jsx';
import {
  REASON_LABELS,
  cancelDocument,
  confirmDocument,
  deleteDocument,
  describeDocumentError,
  documentPagePath,
  getDocument,
  updateDocument,
} from '../../api/documentsApi.js';
import CompensationSection, { CompensationLines } from './CompensationForm.jsx';
import DocumentForm from './DocumentForm.jsx';
import { DocumentStatus } from './DocumentList.jsx';
import { SkuCell } from './LineEditor.jsx';
import { formatDateTime, formatDay, formatNumber, personName } from './format.js';
import { useDocumentForm, valuesOf } from './useDocumentForm.js';
import './documents.css';

/**
 * Chi tiết một phiếu. canEdit (Nhân viên kho) và phiếu còn nháp thì hiện form sửa kèm nút xác nhận, còn lại chỉ xem.
 * text: câu chữ riêng của phiếu nhập hoặc phiếu xuất, gồm backLabel, wrongKind, reasonLabel, linesTitle, confirmLabel,
 * confirmEffect(document), confirmed.
 * showStock: form sửa có cột tồn hiện tại ở kho của phiếu (FR-019).
 */
export default function DocumentDetail({
  kind,
  basePath,
  canEdit,
  Fields,
  validateFields,
  showStock = false,
  text,
}) {
  const { id } = useParams();
  const location = useLocation();
  const navigate = useNavigate();
  const [document, setDocument] = useState(null);
  const [loadError, setLoadError] = useState('');
  const [notice, setNotice] = useState(location.state?.notice ?? '');
  // Tăng lên để form nạp lại từ bản mới nhất
  const [revision, setRevision] = useState(0);
  // Danh sách gửi kèm địa chỉ có bộ lọc; mở thẳng trang này thì không có
  const listPath = location.state?.listPath ?? basePath;

  useEffect(() => {
    if (location.state?.notice) navigate(location.pathname, { replace: true, state: null });
  }, [location, navigate]);

  const load = useCallback(
    (signal) =>
      getDocument(id, signal)
        .then((data) => {
          setDocument(data);
          setRevision((r) => r + 1);
          setLoadError('');
        })
        .catch((err) => {
          if (err.name === 'AbortError') return;
          setDocument(null);
          setLoadError(describeDocumentError(err).message);
        }),
    [id],
  );

  // Tới từ cuối form lập phiếu: về đầu trang để thấy số phiếu và thông báo
  // Phải có ngoặc nhọn: Chrome mới cho scrollTo trả về Promise, React sẽ gọi nhầm nó như hàm dọn dẹp và sập trang
  useEffect(() => {
    window.scrollTo(0, 0);
  }, [id]);

  useEffect(() => {
    const controller = new AbortController();
    setDocument(null);
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  function reload() {
    setNotice('');
    return load();
  }

  const wrongKind = document && document.kind !== kind;
  const error = wrongKind ? text.wrongKind : loadError;
  const editing = canEdit && document?.status === 'DRAFT';
  const compensable = canEdit && document?.status === 'CONFIRMED' && !document.compensates;
  const Editor = document?.compensates ? CompensationDraftEditor : DraftEditor;

  return (
    <AppLayout>
      <Link className="back-link" to={listPath}>
        {text.backLabel}
      </Link>

      {error && (
        <div className="alert alert--action" role="alert">
          <p>{error}</p>
          {!wrongKind && (
            <button type="button" className="btn btn--secondary" onClick={reload}>
              Tải lại
            </button>
          )}
        </div>
      )}
      {!document && !loadError && <p className="message message--spaced">Đang tải phiếu…</p>}

      {document && !wrongKind && (
        <>
          <div className="page-head">
            <div>
              <h1 className="page-head__title">{document.code}</h1>
              <p className="page-head__lead">
                <DocumentStatus status={document.status} /> · {document.warehouse.name} (
                <span className="code">{document.warehouse.code}</span>)
              </p>
            </div>
          </div>

          {notice && (
            <p className="success" role="status">
              {notice}
            </p>
          )}

          <RelatedDocuments document={document} />

          {editing ? (
            <Editor
              key={revision}
              document={document}
              Fields={Fields}
              validateFields={validateFields}
              showStock={showStock}
              text={text}
              onChanged={(next, message) => {
                setDocument(next);
                setNotice(message);
              }}
              onReload={reload}
            />
          ) : (
            <ReadOnlyDocument document={document} text={text} />
          )}
          {editing && (
            <DiscardDraft
              key={`discard-${revision}`}
              document={document}
              onCancelled={(next) => {
                setDocument(next);
                setNotice('Đã hủy phiếu. Tồn kho không thay đổi.');
                window.scrollTo(0, 0);
              }}
              onDeleted={() =>
                navigate(listPath, { replace: true, state: { notice: `Đã xóa phiếu ${document.code}.` } })
              }
              onReload={reload}
            />
          )}
          {compensable && <CompensationSection original={document} />}

          <History document={document} />
        </>
      )}
    </AppLayout>
  );
}

/** Phiếu gốc và các phiếu bù, liên kết hai chiều (FR-028). */
function RelatedDocuments({ document }) {
  const groups = [
    ['Phiếu gốc', document.compensates ? [document.compensates] : []],
    ['Phiếu bù', document.compensations],
  ].filter(([, refs]) => refs.length > 0);
  if (groups.length === 0) return null;
  return (
    <section className="panel panel--wide panel--spaced" aria-labelledby="related-title">
      <h2 id="related-title" className="panel__title">
        Phiếu liên quan
      </h2>
      <dl className="facts">
        {groups.map(([label, refs]) => (
          <div key={label} className="facts__row">
            <dt className="related-label">{label}</dt>
            <dd>
              {refs.map((ref) => (
                <span key={ref.id} className="related-document">
                  <Link className="row-link" to={documentPagePath(ref)}>
                    {ref.code}
                  </Link>
                  <DocumentStatus status={ref.status} />
                </span>
              ))}
            </dd>
          </div>
        ))}
      </dl>
    </section>
  );
}

/** Sửa phiếu bù cần các dòng của phiếu gốc để biết còn bù được bao nhiêu, nên tải phiếu gốc trước. */
function CompensationDraftEditor(props) {
  const { id, code } = props.document.compensates;
  const [original, setOriginal] = useState(null);
  const [error, setError] = useState('');
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setError('');
    getDocument(id, controller.signal)
      .then(setOriginal)
      .catch((err) => {
        if (err.name !== 'AbortError') setError(describeDocumentError(err).message);
      });
    return () => controller.abort();
  }, [id, attempt]);

  if (error) {
    return (
      <div className="alert alert--action" role="alert">
        <p>Chưa tải được phiếu gốc nên chưa sửa được phiếu bù. {error}</p>
        <button type="button" className="btn btn--secondary" onClick={() => setAttempt((n) => n + 1)}>
          Tải lại
        </button>
      </div>
    );
  }
  if (!original) return <p className="message">Đang tải phiếu gốc {code}…</p>;
  return <DraftEditor {...props} Fields={undefined} validateFields={undefined} original={original} />;
}

/** original: phiếu gốc, chỉ có khi đang sửa phiếu bù. */
function DraftEditor({ document, original, Fields, validateFields, showStock, text, onChanged, onReload }) {
  const form = useDocumentForm(valuesOf(document), document.lines, validateFields, original?.lines);
  const [error, setError] = useState(null);
  const [savedNotice, setSavedNotice] = useState('');
  const [busy, setBusy] = useState('');
  // Khóa ngay trong lúc xử lý cú bấm; state chỉ khóa được nút sau lần vẽ kế tiếp
  const locked = useRef(false);

  async function exclusively(action) {
    if (locked.current) return;
    locked.current = true;
    try {
      await action();
    } finally {
      locked.current = false;
      setBusy('');
    }
  }

  function fail(err, prefix = '') {
    const described = describeDocumentError(err);
    form.showErrors(described);
    setError({ ...described, message: prefix + described.message });
  }

  function readyToSend() {
    setError(null);
    setSavedNotice('');
    onChanged(document, '');
    if (form.validate()) return true;
    setError({ message: 'Phiếu có chỗ chưa hợp lệ. Xem lỗi ở từng ô rồi thử lại.' });
    return false;
  }

  async function save() {
    if (!readyToSend()) return;
    setBusy('save');
    try {
      const saved = await updateDocument(document.id, { ...form.content, version: document.version });
      form.accept(saved);
      onChanged(saved, '');
      setSavedNotice('Đã lưu phiếu nháp.');
    } catch (err) {
      fail(err);
    }
  }

  async function confirm() {
    if (!readyToSend()) return;
    const lineCount = form.content.lines.length;
    if (lineCount === 0) {
      setError(describeDocumentError({ code: 'DOCUMENT_EMPTY' }));
      return;
    }
    const question = [
      `Xác nhận phiếu ${document.code}?`,
      text.confirmEffect(document, lineCount),
      form.dirty ? 'Thay đổi chưa lưu sẽ được lưu trước.' : '',
      'Phiếu đã xác nhận thì không sửa hay xóa được nữa.',
    ];
    if (!window.confirm(question.filter(Boolean).join('\n'))) return;

    setBusy('confirm');
    let current = document;
    let savedFirst = false;
    try {
      // Lưu trước rồi xác nhận bằng version vừa nhận (research R14)
      if (form.dirty) {
        current = await updateDocument(document.id, { ...form.content, version: document.version });
        savedFirst = true;
        form.accept(current);
        onChanged(current, '');
      }
      onChanged(await confirmDocument(current.id, current.version), text.confirmed);
      window.scrollTo(0, 0);
    } catch (err) {
      fail(err, savedFirst ? 'Đã lưu thay đổi nhưng chưa xác nhận được. ' : '');
    }
  }

  const feedback = error ? (
    <div className="alert alert--action" role="alert">
      <p>{error.message}</p>
      {error.stale && (
        <button type="button" className="btn btn--secondary" onClick={onReload}>
          Tải lại
        </button>
      )}
    </div>
  ) : (
    savedNotice && (
      <p className="success" role="status">
        {savedNotice}
      </p>
    )
  );

  return (
    <DocumentForm
      form={form}
      Fields={Fields}
      supplier={document.supplier}
      stockWarehouseId={showStock ? String(document.warehouse.id) : undefined}
      linesTitle={original ? 'Hàng cần bù' : text.linesTitle}
      lineEditor={
        original && <CompensationLines form={form} issuing={document.kind === 'ISSUE'} disabled={Boolean(busy)} />
      }
      busy={Boolean(busy)}
      onSubmit={() => exclusively(save)}
      feedback={feedback}
      actions={
        <>
          <button type="button" className="btn btn--primary" disabled={Boolean(busy)} onClick={() => exclusively(confirm)}>
            {busy === 'confirm' ? 'Đang xác nhận…' : text.confirmLabel}
          </button>
          <button type="submit" className="btn btn--secondary" disabled={Boolean(busy) || !form.dirty}>
            {busy === 'save' ? 'Đang lưu…' : 'Lưu nháp'}
          </button>
        </>
      }
    />
  );
}

/** Hai cách bỏ một phiếu nháp. Nói rõ khác nhau ở đâu ngay cạnh nút, vì cả hai đều không hoàn tác được (FR-005, FR-006). */
function DiscardDraft({ document, onCancelled, onDeleted, onReload }) {
  const [busy, setBusy] = useState('');
  const [error, setError] = useState(null);
  // Khóa ngay trong lúc xử lý cú bấm; state chỉ khóa được nút sau lần vẽ kế tiếp
  const locked = useRef(false);

  async function run(name, question, action) {
    if (locked.current || !window.confirm(question.join('\n'))) return;
    locked.current = true;
    setBusy(name);
    setError(null);
    try {
      await action();
    } catch (err) {
      setError(describeDocumentError(err));
      setBusy('');
    } finally {
      locked.current = false;
    }
  }

  const cancel = () =>
    run(
      'cancel',
      [
        `Hủy phiếu ${document.code}?`,
        'Phiếu được giữ lại theo bản đã lưu gần nhất, ai có quyền vẫn xem được.',
        'Phiếu đã hủy thì không sửa, xác nhận hay xóa được nữa.',
      ],
      async () => onCancelled(await cancelDocument(document.id, document.version)),
    );

  const remove = () =>
    run(
      'delete',
      [`Xóa hẳn phiếu ${document.code}?`, 'Phiếu và các dòng hàng trên phiếu sẽ mất, không lấy lại được.'],
      async () => {
        await deleteDocument(document.id, document.version);
        onDeleted();
      },
    );

  return (
    <section className="panel panel--wide discard" aria-labelledby="discard-title">
      <h2 id="discard-title" className="panel__title">
        Không dùng phiếu này nữa
      </h2>
      {error && (
        <div className="alert alert--action" role="alert">
          <p>{error.message}</p>
          {error.stale && (
            <button type="button" className="btn btn--secondary" onClick={onReload}>
              Tải lại
            </button>
          )}
        </div>
      )}
      <div className="discard__choice">
        <p id="cancel-help">
          Hủy thì phiếu vẫn còn trong danh sách với trạng thái Đã hủy, để sau này tra lại được.
        </p>
        <button
          type="button"
          className="btn btn--secondary"
          aria-describedby="cancel-help"
          disabled={Boolean(busy)}
          onClick={cancel}
        >
          {busy === 'cancel' ? 'Đang hủy…' : 'Hủy phiếu'}
        </button>
      </div>
      <div className="discard__choice">
        <p id="delete-help">Xóa thì phiếu mất hẳn. Hợp khi lập nhầm; số phiếu này không được dùng lại.</p>
        <button
          type="button"
          className="btn btn--danger"
          aria-describedby="delete-help"
          disabled={Boolean(busy)}
          onClick={remove}
        >
          {busy === 'delete' ? 'Đang xóa…' : 'Xóa phiếu'}
        </button>
      </div>
    </section>
  );
}

function ReadOnlyDocument({ document, text }) {
  return (
    <>
      <section className="panel panel--wide" aria-labelledby="facts-title">
        <h2 id="facts-title" className="panel__title">
          Thông tin phiếu
        </h2>
        <dl className="facts">
          <dt>{text.reasonLabel}</dt>
          <dd>{REASON_LABELS[document.reason] ?? document.reason}</dd>
          {document.supplier && (
            <>
              <dt>Nhà cung cấp</dt>
              <dd>{document.supplier.name}</dd>
            </>
          )}
          <dt>Ngày trên phiếu</dt>
          <dd>{formatDay(document.documentDate)}</dd>
          <dt>Ghi chú</dt>
          <dd className="pre-line">{document.note || <span className="muted">Không có</span>}</dd>
        </dl>
      </section>

      <section className="section section--spaced" aria-labelledby="lines-title">
        <div className="section__head">
          <h2 id="lines-title" className="panel__title">
            {text.linesTitle}
          </h2>
        </div>
        {document.lines.length === 0 ? (
          <p className="message">Phiếu chưa có dòng hàng nào.</p>
        ) : (
          <div className="table-wrap">
            <table className="data-table line-table">
              <caption className="sr-only">Các dòng hàng trên phiếu {document.code}</caption>
              <thead>
                <tr>
                  <th scope="col">Hàng</th>
                  <th scope="col" className="cell-number">
                    Số lượng
                  </th>
                  <th scope="col" className="cell-number">
                    Tồn hiện tại
                  </th>
                </tr>
              </thead>
              <tbody>
                {document.lines.map((line) => (
                  <tr key={line.skuId}>
                    <td>
                      <SkuCell line={line} />
                    </td>
                    <td className="cell-number">
                      {formatNumber(line.quantity)} {line.unit}
                      {line.originalQuantity !== null && (
                        <span className="cell-note">Phiếu gốc {formatNumber(line.originalQuantity)}</span>
                      )}
                      {line.originalQuantity === null && line.compensatedQuantity > 0 && (
                        <span className="cell-note">Đã bù {formatNumber(line.compensatedQuantity)}</span>
                      )}
                    </td>
                    <td className="cell-number muted">
                      {formatNumber(line.stockQuantity)} {line.unit}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </>
  );
}

/** Ai làm gì, lúc nào (FR-012). */
function History({ document }) {
  const steps = [
    ['Tạo', document.createdBy, document.createdAt],
    ['Sửa gần nhất', document.updatedBy, document.updatedAt],
    ['Xác nhận', document.confirmedBy, document.confirmedAt],
    ['Hủy', document.cancelledBy, document.cancelledAt],
  ].filter(([, , at]) => at);
  return (
    <section className="panel panel--wide document-history" aria-labelledby="history-title">
      <h2 id="history-title" className="panel__title">
        Quá trình xử lý
      </h2>
      <dl className="facts">
        {steps.map(([label, who, at]) => (
          <div key={label} className="facts__row">
            <dt>{label}</dt>
            <dd>
              {personName(who)}, {formatDateTime(at)}
            </dd>
          </div>
        ))}
      </dl>
    </section>
  );
}
