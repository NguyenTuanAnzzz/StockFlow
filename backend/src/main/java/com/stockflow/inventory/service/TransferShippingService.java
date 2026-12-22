package com.stockflow.inventory.service;

import com.stockflow.catalog.domain.Sku;
import com.stockflow.catalog.repository.SkuRepository;
import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.inventory.domain.StockTransfer;
import com.stockflow.inventory.domain.StockTransferLine;
import com.stockflow.inventory.domain.TransferLeg;
import com.stockflow.inventory.dto.TransferView;
import com.stockflow.inventory.repository.StockTransferRepository;
import com.stockflow.inventory.service.StockPostingService.LockedStock;
import com.stockflow.inventory.service.StockPostingService.Movement;
import com.stockflow.inventory.service.StockPostingService.PostingResult;
import com.stockflow.security.Caller;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Xác nhận xuất: trừ tồn kho đi, phiếu thành Đang chuyển, hoặc không gì đổi (FR-013, FR-022). Kho đến chưa có hàng cho
 * tới khi nhận. Thứ tự khóa và kiểm theo research R3; đổi thứ tự có thể gây khóa chéo hoặc kiểm trên số cũ.
 */
@Service
public class TransferShippingService {

    private final StockTransferRepository transfers;
    private final SkuRepository skus;
    private final TransferAccess access;
    private final StockPostingService posting;
    private final TransferViews views;

    public TransferShippingService(StockTransferRepository transfers, SkuRepository skus, TransferAccess access,
            StockPostingService posting, TransferViews views) {
        this.transfers = transfers;
        this.skus = skus;
        this.access = access;
        this.posting = posting;
        this.views = views;
    }

    @Transactional
    public TransferView ship(Caller caller, Long id, Long version) {
        StockTransfer transfer = access.lockDraft(caller, id, version);
        List<StockTransferLine> lines = transfer.getLines();
        if (lines.isEmpty()) {
            throw new ApiException(ErrorCode.DOCUMENT_EMPTY);
        }
        List<Long> skuIds = lines.stream().map(line -> line.getSku().getId()).toList();
        // nạp SKU và sản phẩm của mọi dòng trong một truy vấn, thay vì từng dòng
        skus.findWithProductByIdIn(skuIds);
        List<Sku> lineSkus = lines.stream().map(StockTransferLine::getSku).toList();
        TransferService.requireOpen(transfer.getToWarehouse());
        DocumentCatalogCheck.requireUsable(null, lineSkus);

        LockedStock locked = posting.lock(transfer.getFromWarehouse().getId(), skuIds, false);
        PostingResult result = posting.post(locked, lines.stream()
                .map(line -> new Movement(line.getId(), line.getSku().getId(), -line.getQuantity()))
                .toList(), caller.id(), TransferLeg.OUT);
        if (!result.posted()) {
            throw StockShortages.toException(lineSkus, result.shortages());
        }
        transfer.ship(caller.id(), result.confirmedAt());
        return views.detail(caller, transfers.saveAndFlush(transfer));
    }
}
