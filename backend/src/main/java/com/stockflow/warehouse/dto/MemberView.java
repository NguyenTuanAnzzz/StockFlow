package com.stockflow.warehouse.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;

/**
 * Một người được phân vào kho (contract MemberView). email, status, assignedAt chỉ có khi người xem là Admin
 * (FR-014); với đồng nghiệp các trường này null và không xuất hiện trong JSON.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MemberView(Long userId, String fullName, String role, String email, String status,
        Instant assignedAt) {
}
