package com.stockflow.inventory.service;

import com.stockflow.catalog.domain.Sku;
import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.common.error.ErrorResponse.FieldError;
import com.stockflow.inventory.service.StockPostingService.Shortage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Nêu mọi SKU thiếu cùng lúc, để Nhân viên sửa phiếu một lần là đủ. Dùng chung cho phiếu xuất và phiếu chuyển. */
final class StockShortages {

    private StockShortages() {
    }

    /** @param skus theo đúng thứ tự dòng hàng, để lỗi chỉ đúng lines[i] */
    static ApiException toException(List<Sku> skus, List<Shortage> shortages) {
        Map<Long, Shortage> bySku = shortages.stream()
                .collect(Collectors.toMap(Shortage::skuId, Function.identity()));
        List<FieldError> errors = new ArrayList<>();
        for (int i = 0; i < skus.size(); i++) {
            Shortage shortage = bySku.get(skus.get(i).getId());
            if (shortage != null) {
                errors.add(new FieldError("lines[" + i + "].quantity", "%s: cần %d, còn %d"
                        .formatted(skus.get(i).getCode(), shortage.required(), shortage.available())));
            }
        }
        return ApiException.fieldErrors(ErrorCode.INSUFFICIENT_STOCK,
                "Không đủ hàng để xuất " + errors.size() + " SKU", errors);
    }
}
