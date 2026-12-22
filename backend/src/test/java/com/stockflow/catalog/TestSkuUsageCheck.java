package com.stockflow.catalog;

import com.stockflow.catalog.service.SkuUsageCheck;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/** Bean giả cho research R4: đánh dấu một SKU là đã có chứng từ, vì chứng từ chỉ có từ tính năng 3. */
@Component
public class TestSkuUsageCheck implements SkuUsageCheck {

    private final Set<Long> used = ConcurrentHashMap.newKeySet();

    public void markUsed(long skuId) {
        used.add(skuId);
    }

    @Override
    public boolean isUsed(Long skuId) {
        return used.contains(skuId);
    }
}
