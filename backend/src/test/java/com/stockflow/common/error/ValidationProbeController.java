package com.stockflow.common.error;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Controller chỉ có trong test, để kiểm định dạng lỗi validate chung (T008). */
@RestController
class ValidationProbeController {

    record ProbeRequest(@NotBlank @Email String email, @NotBlank String name) {
    }

    @PostMapping("/api/test/validation")
    ProbeRequest echo(@Valid @RequestBody ProbeRequest request) {
        return request;
    }
}
