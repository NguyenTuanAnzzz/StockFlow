package com.stockflow.inventory.service;

import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import java.time.LocalDate;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;

/**
 * Điều kiện lọc giống nhau của danh sách phiếu nhập, xuất và phiếu chuyển. Áp dụng cho entity có trường code và
 * documentDate. Giá trị null là không lọc.
 */
final class DocumentFilters {

    /** Ngày xa hơn thì database không lưu được; không phiếu nào nằm ngoài khoảng này. */
    private static final LocalDate FIRST_DAY = LocalDate.of(1, 1, 1);
    private static final LocalDate LAST_DAY = LocalDate.of(9999, 12, 31);

    private DocumentFilters() {
    }

    static <T> Specification<T> equal(String field, Object value) {
        return (root, query, cb) -> value == null ? cb.conjunction() : cb.equal(root.get(field), value);
    }

    /** Một phần số phiếu, không phân biệt hoa thường. */
    static <T> Specification<T> codeContains(String q) {
        if (q == null || q.isBlank()) {
            return (root, query, cb) -> cb.conjunction();
        }
        // locate chứ không phải like, nên % và _ người dùng gõ chỉ là chữ thường. Số phiếu luôn viết hoa.
        String part = q.strip().toUpperCase(Locale.ROOT);
        return (root, query, cb) -> cb.greaterThan(cb.locate(root.get("code"), part), 0);
    }

    /** Ngày trên phiếu, gồm cả hai đầu. */
    static <T> Specification<T> documentDateBetween(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw ApiException.fieldError(ErrorCode.VALIDATION_FAILED, "to",
                    "Ngày kết thúc phải từ ngày bắt đầu trở đi");
        }
        Specification<T> since = from == null ? null
                : (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("documentDate"), withinRange(from));
        Specification<T> until = to == null ? null
                : (root, query, cb) -> cb.lessThanOrEqualTo(root.get("documentDate"), withinRange(to));
        return Specification.where(since).and(until);
    }

    private static LocalDate withinRange(LocalDate day) {
        if (day.isBefore(FIRST_DAY)) {
            return FIRST_DAY;
        }
        return day.isAfter(LAST_DAY) ? LAST_DAY : day;
    }
}
