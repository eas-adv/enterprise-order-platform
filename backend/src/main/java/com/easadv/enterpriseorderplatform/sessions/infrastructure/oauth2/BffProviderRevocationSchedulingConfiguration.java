package com.easadv.enterpriseorderplatform.sessions.infrastructure.oauth2;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables the durable provider-session revocation queue only when explicitly configured. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "app.bff", name = "enabled", havingValue = "true")
@ConditionalOnProperty(prefix = "app.bff.oauth2-client", name = "enabled", havingValue = "true")
@ConditionalOnProperty(prefix = "app.bff.provider-revocation", name = "enabled", havingValue = "true")
@EnableScheduling
public class BffProviderRevocationSchedulingConfiguration {
}
