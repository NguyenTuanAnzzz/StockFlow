package com.stockflow.catalog.service;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import java.util.Arrays;
import java.util.List;
import org.hibernate.query.criteria.HibernateCriteriaBuilder;

/** Tìm không dấu trên cột search_text (research R5): tách theo khoảng trắng, mỗi từ là một điều kiện. Trang tồn kho cũng dùng. */
public final class CatalogSearch {

    private CatalogSearch() {
    }

    public static List<String> words(String q) {
        return q == null || q.isBlank() ? List.of() : Arrays.stream(q.strip().split("\\s+")).distinct().toList();
    }

    /** searchText chứa từ này; từ được bỏ dấu bằng đúng hàm đã sinh ra cột, nên hai bên luôn khớp cách bỏ dấu. */
    public static Predicate contains(CriteriaBuilder cb, Expression<String> searchText, String word) {
        // value() gửi từ khóa thành tham số của câu SQL, không ghép vào chuỗi SQL
        Expression<String> pattern = ((HibernateCriteriaBuilder) cb).value("%" + escapeLike(word) + "%");
        return cb.like(searchText, cb.lower(cb.function("immutable_unaccent", String.class, pattern)), '\\');
    }

    /** Chữ số của từ khóa nếu nó là số điện thoại viết kiểu bất kỳ ("0912.345"); không phải thì chuỗi rỗng. */
    static String phoneDigits(String q) {
        return q != null && q.strip().matches("\\+?[0-9 .-]+") ? q.replaceAll("[^0-9]", "") : "";
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
