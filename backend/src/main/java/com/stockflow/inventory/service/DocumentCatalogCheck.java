package com.stockflow.inventory.service;

import com.stockflow.catalog.domain.Sku;
import com.stockflow.catalog.domain.Supplier;
import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.common.error.ErrorResponse.FieldError;
import java.util.ArrayList;
import java.util.List;

/** Phiếu thường không nhận SKU, sản phẩm, nhà cung cấp đã ngừng sử dụng, cả lúc lưu và lúc xác nhận (FR-011). */
final class DocumentCatalogCheck {

    private DocumentCatalogCheck() {
    }

    /** @param skus theo đúng thứ tự dòng hàng, để lỗi chỉ đúng lines[i] */
    static void requireUsable(Supplier supplier, List<Sku> skus) {
        List<FieldError> errors = new ArrayList<>();
        if (supplier != null && !supplier.isActive()) {
            errors.add(new FieldError("supplierId", supplier.getName() + " đã ngừng sử dụng"));
        }
        for (int i = 0; i < skus.size(); i++) {
            if (!skus.get(i).isUsable()) {
                errors.add(new FieldError("lines[" + i + "].skuId", skus.get(i).getCode() + " đã ngừng sử dụng"));
            }
        }
        if (!errors.isEmpty()) {
            throw ApiException.fieldErrors(ErrorCode.CATALOG_INACTIVE, ErrorCode.CATALOG_INACTIVE.defaultMessage(),
                    errors);
        }
    }
}
