package com.stockflow.user.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD, BOOTSTRAP_ADMIN_RESET (research R10). */
@ConfigurationProperties("stockflow.bootstrap-admin")
public record BootstrapAdminProperties(String email, String password, boolean reset) {
}
