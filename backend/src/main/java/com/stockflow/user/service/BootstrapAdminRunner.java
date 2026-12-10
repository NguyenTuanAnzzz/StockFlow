package com.stockflow.user.service;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Chạy lúc khởi động; ném lỗi thì ứng dụng dừng (không chạy khi không ai đăng nhập được). */
@Component
public class BootstrapAdminRunner implements ApplicationRunner {

    private final BootstrapAdminService service;

    public BootstrapAdminRunner(BootstrapAdminService service) {
        this.service = service;
    }

    @Override
    public void run(ApplicationArguments args) {
        service.run();
    }
}
