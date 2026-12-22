package com.stockflow.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body của POST /api/suppliers (data-model.md supplier.name, supplier.phone, supplier.address). */
public record CreateSupplierRequest(
        @NotBlank(message = "Vui lòng nhập tên nhà cung cấp")
        @Size(max = 150, message = "Tên nhà cung cấp tối đa 150 ký tự")
        String name,

        @NotBlank(message = "Vui lòng nhập số điện thoại")
        @Size(max = 30, message = "Số điện thoại tối đa 30 ký tự, kể cả dấu phân cách")
        @Pattern(regexp = PHONE_REGEX, message = PHONE_MESSAGE)
        String phone,

        @Size(max = 255, message = "Địa chỉ tối đa 255 ký tự")
        String address) {

    /** Dấu + chỉ ở đầu; 8 đến 15 chữ số, xen kẽ khoảng trắng, dấu chấm hoặc gạch ngang (FR-024). */
    static final String PHONE_REGEX = "^\\+?(?:[ .-]*[0-9]){8,15}[ .-]*$";
    static final String PHONE_MESSAGE = "Số điện thoại gồm 8 đến 15 chữ số, có thể bắt đầu bằng dấu + và "
            + "phân cách bằng khoảng trắng, dấu chấm hoặc gạch ngang";

    public CreateSupplierRequest {
        name = name == null ? null : name.strip();
        // rỗng thành null để chỉ báo một lỗi "vui lòng nhập", không kèm lỗi sai định dạng
        phone = phone == null || phone.isBlank() ? null : phone.strip();
        address = address == null || address.isBlank() ? null : address.strip();
    }
}
