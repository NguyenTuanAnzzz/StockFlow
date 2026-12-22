package com.stockflow.common.error;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Controller chỉ có trong test, để kiểm lỗi theo dòng hàng và lỗi đợi khóa (T004). */
@RestController
class DocumentErrorProbeController {

    record ProbeLine(Long skuId, BigDecimal quantity) {
    }

    record ProbeDocument(Long warehouseId, List<ProbeLine> lines) {
    }

    @PostMapping("/api/test/document/body")
    void body(@RequestBody ProbeDocument document) {
    }

    @PostMapping("/api/test/document/lock-timeout")
    void lockTimeout() {
        throw new CannotAcquireLockException("lock timeout");
    }

    @PostMapping("/api/test/document/deadlock")
    void deadlock() {
        throw new PessimisticLockingFailureException("deadlock detected");
    }

    @PostMapping("/api/test/document/line-errors")
    void lineErrors() {
        throw ApiException.fieldErrors(ErrorCode.INSUFFICIENT_STOCK, "Không đủ hàng để xuất 2 SKU", List.of(
                new ErrorResponse.FieldError("lines[0].quantity", "A: cần 7, còn 6"),
                new ErrorResponse.FieldError("lines[3].quantity", "B: cần 2, còn 0")));
    }
}
