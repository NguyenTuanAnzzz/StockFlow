package com.stockflow.warehouse;

import com.stockflow.warehouse.service.WarehouseClosingCheck;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Bean giả chỉ có trong test (research R4): tính năng 2 chưa có phiếu nhập, xuất, nên test tự đánh dấu
 * kho nào "còn vướng" để kiểm WarehouseService từ chối ngừng hoạt động (FR-003a).
 */
@Component
public class TestWarehouseClosingCheck implements WarehouseClosingCheck {

    private final Map<Long, String> blocked = new ConcurrentHashMap<>();

    public void block(long warehouseId, String reason) {
        blocked.put(warehouseId, reason);
    }

    public void unblock(long warehouseId) {
        blocked.remove(warehouseId);
    }

    @Override
    public List<String> blockers(Long warehouseId) {
        String reason = blocked.get(warehouseId);
        return reason == null ? List.of() : List.of(reason);
    }
}
