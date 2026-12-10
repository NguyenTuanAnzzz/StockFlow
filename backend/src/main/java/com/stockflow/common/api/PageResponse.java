package com.stockflow.common.api;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;

/** Một trang kết quả, định dạng ổn định thay vì serialize thẳng Page của Spring. */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <E, T> PageResponse<T> of(Page<E> page, Function<E, T> mapper) {
        return new PageResponse<>(page.getContent().stream().map(mapper).toList(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
