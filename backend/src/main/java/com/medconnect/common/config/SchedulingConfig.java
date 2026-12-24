package com.medconnect.common.config;

import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableAsync
public class SchedulingConfig {

    @Configuration
    @EnableScheduling
    @EnableSchedulerLock(defaultLockAtMostFor = "5m")
    @ConditionalOnProperty("app.scheduling.enabled")
    static class Scheduling {
        @Bean
        LockProvider lockProvider(JdbcTemplate jdbc) {
            return new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
                    .withJdbcTemplate(jdbc).usingDbTime().build());
        }
    }
}
