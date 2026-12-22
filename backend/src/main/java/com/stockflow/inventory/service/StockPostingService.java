package com.stockflow.inventory.service;

import com.stockflow.common.config.BusinessTime;
import com.stockflow.inventory.domain.TransferLeg;
import com.stockflow.inventory.repository.StockLedgerRepository;
import com.stockflow.inventory.repository.StockRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Nơi duy nhất ghi tồn kho và thẻ kho (research R2, R3). Gọi {@link #lock} trước, kiểm điều kiện nghiệp vụ trên số đã
 * khóa, rồi gọi {@link #post}. Cả hai chạy trong transaction của nơi gọi, để phiếu, tồn kho và thẻ kho cùng thành công
 * hoặc cùng không đổi (FR-020).
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class StockPostingService {

    /**
     * @param lineId dòng phiếu nhập, xuất, hoặc dòng phiếu chuyển, tùy hàm post được gọi
     * @param change dương là nhập, âm là xuất
     */
    public record Movement(Long lineId, Long skuId, int change) {
    }

    public record Shortage(Long skuId, long required, long available) {
    }

    /** Thiếu hàng thì shortages nêu mọi SKU thiếu, confirmedAt là null và chưa ghi gì. */
    public record PostingResult(Instant confirmedAt, List<Shortage> shortages) {

        public boolean posted() {
            return shortages.isEmpty();
        }
    }

    /** Số tồn đang được transaction hiện tại giữ khóa. Chỉ {@link #lock} tạo ra được. */
    public static final class LockedStock {

        private final Long warehouseId;
        private final Set<Long> skuIds;
        private final Map<Long, Long> quantities;

        private LockedStock(Long warehouseId, Set<Long> skuIds, Map<Long, Long> quantities) {
            this.warehouseId = warehouseId;
            this.skuIds = skuIds;
            this.quantities = quantities;
        }

        /** SKU chưa từng có ở kho thì là 0. */
        public long quantityOf(Long skuId) {
            return quantities.getOrDefault(skuId, 0L);
        }
    }

    private final StockRepository stock;
    private final StockLedgerRepository ledger;
    private final Clock clock;

    public StockPostingService(StockRepository stock, StockLedgerRepository ledger, Clock clock) {
        this.stock = stock;
        this.ledger = ledger;
        this.clock = clock;
    }

    /**
     * Khóa tồn của các SKU ở một kho, luôn theo sku_id tăng dần để hai phiếu cùng SKU không khóa chéo nhau.
     *
     * @param createMissing true khi nhập: tạo dòng tồn 0 cho SKU chưa từng có ở kho
     */
    public LockedStock lock(Long warehouseId, Collection<Long> skuIds, boolean createMissing) {
        Map<Long, Long> quantities = new HashMap<>();
        if (!skuIds.isEmpty()) {
            stock.limitLockWait();
            if (createMissing) {
                stock.createMissing(warehouseId, skuIds);
            }
            for (Object[] row : stock.lockQuantities(warehouseId, skuIds)) {
                quantities.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
            }
        }
        return new LockedStock(warehouseId, Set.copyOf(skuIds), quantities);
    }

    /**
     * Ghi tồn kho và một dòng thẻ kho cho mỗi biến động của phiếu nhập, xuất. Mỗi SKU chỉ có một biến động trong một lần
     * gọi (FR-008).
     */
    public PostingResult post(LockedStock locked, List<Movement> movements, Long userId) {
        return post(locked, movements, (skuIds, lineIds, changes, balances, at) ->
                ledger.append(locked.warehouseId, skuIds, lineIds, changes, balances, userId, at));
    }

    /**
     * Như trên, cho phiếu chuyển (tính năng 4, research R4). Danh sách rỗng là hợp lệ: kho đến có thể nhận 0 ở mọi dòng,
     * khi đó chỉ trả về thời điểm.
     */
    public PostingResult post(LockedStock locked, List<Movement> movements, Long userId, TransferLeg leg) {
        return post(locked, movements, (skuIds, lineIds, changes, balances, at) ->
                ledger.appendTransfer(locked.warehouseId, skuIds, lineIds, leg.name(), changes, balances, userId, at));
    }

    /** Phần tử thứ i của các mảng tạo thành một dòng thẻ kho. */
    private interface LedgerWriter {
        void write(Long[] skuIds, Long[] lineIds, Integer[] changes, Long[] balances, Instant confirmedAt);
    }

    private PostingResult post(LockedStock locked, List<Movement> movements, LedgerWriter writer) {
        requireLockedOnce(locked, movements);

        List<Shortage> shortages = new ArrayList<>();
        for (Movement movement : movements) {
            long available = locked.quantityOf(movement.skuId());
            if (available + movement.change() < 0) {
                shortages.add(new Shortage(movement.skuId(), -(long) movement.change(), available));
            }
        }
        if (!shortages.isEmpty()) {
            return new PostingResult(null, List.copyOf(shortages));
        }

        // Lấy thời điểm sau khi đã giữ khóa, để thứ tự thời gian khớp thứ tự thẻ kho.
        Instant confirmedAt = BusinessTime.now(clock);
        if (movements.isEmpty()) {
            return new PostingResult(confirmedAt, List.of());
        }
        // Cả phiếu trong hai câu lệnh: ghi từng dòng thì phiếu 200 dòng mất hơn 2 giây (SC-007, research R3)
        Long[] skuIds = movements.stream().map(Movement::skuId).toArray(Long[]::new);
        Long[] balances = movements.stream().map(m -> locked.quantityOf(m.skuId()) + m.change()).toArray(Long[]::new);
        int written = stock.setQuantities(locked.warehouseId, skuIds, balances);
        if (written != movements.size()) {
            throw new IllegalStateException("Wrote " + written + " of " + movements.size() + " stock rows");
        }
        writer.write(skuIds, movements.stream().map(Movement::lineId).toArray(Long[]::new),
                movements.stream().map(Movement::change).toArray(Integer[]::new), balances, confirmedAt);
        return new PostingResult(confirmedAt, List.of());
    }

    private static void requireLockedOnce(LockedStock locked, List<Movement> movements) {
        Set<Long> seen = new HashSet<>();
        for (Movement movement : movements) {
            if (!locked.skuIds.contains(movement.skuId())) {
                throw new IllegalArgumentException("Stock is not locked for sku " + movement.skuId());
            }
            if (!seen.add(movement.skuId())) {
                throw new IllegalArgumentException("More than one movement for sku " + movement.skuId());
            }
        }
    }
}
