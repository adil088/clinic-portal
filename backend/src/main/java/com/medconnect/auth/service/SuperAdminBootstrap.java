package com.medconnect.auth.service;

import com.medconnect.auth.entity.Role;
import com.medconnect.common.config.AppProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** Creates the first super admin from the environment; does nothing once one exists. */
@Slf4j
@Component
@RequiredArgsConstructor
public class SuperAdminBootstrap implements ApplicationRunner {
    private final UserService userService;
    private final AppProperties props;

    @Override
    public void run(ApplicationArguments args) {
        var admin = props.bootstrapAdmin();
        if (admin == null || !StringUtils.hasText(admin.email()) || !StringUtils.hasText(admin.password())
                || userService.superAdminExists()) return;
        userService.create(null, "Super Admin", admin.email(), null, admin.password(), Role.SUPER_ADMIN);
        log.info("Created the first super admin");
    }
}
