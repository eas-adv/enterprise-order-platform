package com.easadv.enterpriseorderplatform.sessions.infrastructure;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables durable BFF maintenance workers only when the BFF capability is enabled. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(prefix = "app.bff", name = "enabled", havingValue = "true")
public class BffSchedulingConfiguration {

    @Bean
    Clock bffClock() {
        return Clock.systemUTC();
    }
}
