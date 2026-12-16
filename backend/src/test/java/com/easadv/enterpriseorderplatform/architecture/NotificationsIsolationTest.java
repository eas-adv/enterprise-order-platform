package com.easadv.enterpriseorderplatform.architecture;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.stereotype.Component;
import org.springframework.core.type.filter.AnnotationTypeFilter;

import static org.junit.jupiter.api.Assertions.assertTrue;

class NotificationsIsolationTest {

    @Test
    void notificationsMustRemainWithoutRuntimeSpringComponentsInMvp() {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Component.class));

        var candidates = scanner.findCandidateComponents(
                "com.easadv.enterpriseorderplatform.notifications");

        assertTrue(candidates.isEmpty(),
                "Notifications is an extension seam only; MVP business flows must not start delivery components");
    }
}
