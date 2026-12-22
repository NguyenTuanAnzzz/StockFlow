package com.stockflow.inventory.service;

import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.common.error.ErrorResponse.FieldError;
import com.stockflow.inventory.domain.LossReason;
import com.stockflow.inventory.domain.StockTransfer;
import com.stockflow.inventory.domain.StockTransferLine;
import com.stockflow.inventory.domain.TransferLeg;
import com.stockflow.inventory.dto.ReceiveTransferRequest;
import com.stockflow.inventory.dto.TransferView;
import com.stockflow.inventory.repository.StockTransferRepository;
import com.stockflow.inventory.service.StockPostingService.LockedStock;
import com.stockflow.inventory.service.StockPostingService.Movement;
import com.stockflow.inventory.service.StockPostingService.PostingResult;
import com.stockflow.security.Caller;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Kết thúc một phiếu đang chuyển: kho đến nhận hàng (FR-019), hoặc kho đi nhận lại toàn bộ (FR-021a). Mỗi thao tác có hiệu
 * lực với cả phiếu hoặc không gì đổi (FR-022). Không kiểm SKU còn dùng hay không, vì hàng đã ở trên đường (FR-020, FR-021c).
 * Thứ tự khóa theo research R3.
 */
@Service
public class TransferReceivingService {

    private final StockTransferRepository transfers;
    private final TransferAccess access;
    private final StockPostingService posting;
    private final TransferViews views;

    public TransferReceivingService(StockTransferRepository transfers, TransferAccess access,
            StockPostingService posting, TransferViews views) {
        this.transfers = transfers;
        this.access = access;
        this.posting = posting;
        this.views = views;
    }

    private record Received(Long lineId, Long skuId, int quantity, LossReason lossReason, String lossNote) {
    }

    @Transactional
    public TransferView receive(Caller caller, Long id, ReceiveTransferRequest request) {
        StockTransfer transfer = access.lockInTransitForReceiving(caller, id);
        Long warehouseId = transfer.getToWarehouse().getId();
        List<Received> received = match(transfer.getLines(), request.lines());

        // Dòng nhận 0 không sinh dòng tồn hay dòng thẻ kho (FR-024)
        List<Movement> movements = received.stream().filter(line -> line.quantity() > 0)
                .map(line -> new Movement(line.lineId(), line.skuId(), line.quantity())).toList();
        LockedStock locked = posting.lock(warehouseId, movements.stream().map(Movement::skuId).toList(), true);
        PostingResult result = posting.post(locked, movements, caller.id(), TransferLeg.IN);

        // Trigger chỉ cho ghi số thực nhận và hao hụt khi phiếu còn Đang chuyển, nên phải ghi trước khi đổi
        // trạng thái (research R5)
        transfers.writeReceived(received.stream().map(Received::lineId).toArray(Long[]::new),
                received.stream().map(Received::quantity).toArray(Integer[]::new),
                received.stream().map(line -> line.lossReason() == null ? null : line.lossReason().name())
                        .toArray(String[]::new),
                received.stream().map(Received::lossNote).toArray(String[]::new));
        StockTransfer written = transfers.findWithLinesById(id).orElseThrow();
        written.receive(caller.id(), result.confirmedAt());
        return views.detail(caller, transfers.saveAndFlush(written));
    }

    @Transactional
    public TransferView sendBack(Caller caller, Long id, String reason) {
        StockTransfer transfer = access.lockInTransitForReturning(caller, id);
        List<Movement> movements = transfer.getLines().stream()
                .map(line -> new Movement(line.getId(), line.getSku().getId(), line.getQuantity())).toList();
        LockedStock locked = posting.lock(transfer.getFromWarehouse().getId(),
                movements.stream().map(Movement::skuId).toList(), false);
        PostingResult result = posting.post(locked, movements, caller.id(), TransferLeg.RETURN);
        transfer.returnToSource(caller.id(), result.confirmedAt(), reason);
        return views.detail(caller, transfers.saveAndFlush(transfer));
    }

    /** Ghép dòng gửi lên với dòng trên phiếu theo SKU. Chỉ số trong lỗi tính theo thứ tự gửi lên. */
    private static List<Received> match(List<StockTransferLine> lines, List<ReceiveTransferRequest.Line> sent) {
        Map<Long, StockTransferLine> waiting = new LinkedHashMap<>();
        lines.forEach(line -> waiting.put(line.getSku().getId(), line));
        List<Received> received = new ArrayList<>();
        List<FieldError> errors = new ArrayList<>();
        for (int i = 0; i < sent.size(); i++) {
            ReceiveTransferRequest.Line each = sent.get(i);
            StockTransferLine line = waiting.remove(each.skuId());
            if (line == null) {
                errors.add(new FieldError("lines[" + i + "].skuId", "SKU không có trên phiếu hoặc đã có ở dòng khác"));
                continue;
            }
            int quantity = each.receivedQuantity().intValueExact();
            if (quantity > line.getQuantity()) {
                errors.add(new FieldError("lines[" + i + "].receivedQuantity",
                        "Số thực nhận không được lớn hơn số đã chuyển là " + line.getQuantity()));
            } else {
                checkLoss(i, quantity < line.getQuantity(), each, errors);
            }
            received.add(new Received(line.getId(), each.skuId(), quantity, each.lossReason(), each.lossNote()));
        }
        if (!waiting.isEmpty()) {
            errors.add(new FieldError("lines", "Thiếu số thực nhận của " + String.join(", ",
                    waiting.values().stream().map(line -> line.getSku().getCode()).toList())));
        }
        if (!errors.isEmpty()) {
            throw ApiException.fieldErrors(ErrorCode.VALIDATION_FAILED, "Số thực nhận chưa hợp lệ", errors);
        }
        return received;
    }

    /** Nhận thiếu phải có lý do, "Lý do khác" phải có ghi chú, nhận đủ thì không có cả hai (FR-018). */
    private static void checkLoss(int index, boolean isShort, ReceiveTransferRequest.Line line,
            List<FieldError> errors) {
        String field = "lines[" + index + "].";
        if (isShort && line.lossReason() == null) {
            errors.add(new FieldError(field + "lossReason", "Nhận thiếu phải có lý do"));
        } else if (isShort && line.lossReason() == LossReason.OTHER && line.lossNote() == null) {
            errors.add(new FieldError(field + "lossNote", "Lý do khác phải kèm ghi chú"));
        } else if (!isShort && line.lossReason() != null) {
            errors.add(new FieldError(field + "lossReason", "Nhận đủ thì không ghi lý do hao hụt"));
        } else if (!isShort && line.lossNote() != null) {
            errors.add(new FieldError(field + "lossNote", "Nhận đủ thì không ghi chú hao hụt"));
        }
    }
}
