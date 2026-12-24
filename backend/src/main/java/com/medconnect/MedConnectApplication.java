package com.medconnect;

import com.medconnect.common.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(AppProperties.class)
public class MedConnectApplication {
    public static void main(String[] args) {
        SpringApplication.run(MedConnectApplication.class, args);
    }
}
