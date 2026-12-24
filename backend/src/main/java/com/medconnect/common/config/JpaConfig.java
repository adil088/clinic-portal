package com.medconnect.common.config;

import com.medconnect.common.security.CurrentUser;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

import java.time.Clock;
import java.util.UUID;

@Configuration
@EnableJpaAuditing
public class JpaConfig {
    @Bean
    AuditorAware<UUID> auditorAware() {
        return CurrentUser::optionalId;
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
