package com.stockflow.inventory.service;

import com.stockflow.catalog.domain.Sku;
import com.stockflow.catalog.repository.SkuRepository;
import com.stockflow.common.error.ErrorResponse.FieldError;
import com.stockflow.inventory.dto.DocumentLineRequest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Đọc và khóa SKU của các dòng hàng, dùng chung cho phiếu nhập, phiếu xuất và phiếu chuyển. */
@Component
class LineSkuLoader {

    private final SkuRepository skus;

    LineSkuLoader(SkuRepository skus) {
        this.skus = skus;
    }

    /**
     * SKU của từng dòng theo thứ tự gửi lên; null ở dòng có SKU không tồn tại. Giữ khóa chia sẻ trên các SKU tới hết
     * transaction, để không ai đổi mã hay xóa SKU trong lúc nó đang được đưa lên phiếu (tính năng 3, research R8).
     */
    List<Sku> lock(List<DocumentLineRequest> lines, List<FieldError> errors) {
        if (lines.isEmpty()) {
            return List.of();
        }
        Set<Long> ids = lines.stream().map(DocumentLineRequest::skuId).collect(Collectors.toSet());
        skus.lockForShare(ids);
        Map<Long, Sku> found = skus.findWithProductByIdIn(ids).stream()
                .collect(Collectors.toMap(Sku::getId, Function.identity()));
        List<Sku> result = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (int i = 0; i < lines.size(); i++) {
            Long skuId = lines.get(i).skuId();
            Sku sku = found.get(skuId);
            if (sku == null) {
                errors.add(new FieldError("lines[" + i + "].skuId", "SKU không tồn tại"));
            } else if (!seen.add(skuId)) {
                errors.add(new FieldError("lines[" + i + "].skuId", sku.getCode() + " đã có ở dòng khác"));
            }
            result.add(sku);
        }
        return result;
    }
}
