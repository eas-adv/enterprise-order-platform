package com.easadv.enterpriseorderplatform.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;

import java.util.ArrayList;
import java.util.List;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/**
 * Executable architecture guardrails for the approved modular-monolith dependency matrix.
 *
 * Cross-module dependencies are allowed only through the provider's published application
 * contract. Audit's current published contract is intentionally located in audit.application.
 */
@AnalyzeClasses(packages = "com.easadv.enterpriseorderplatform",
        importOptions = ImportOption.DoNotIncludeTests.class)
class ModuleBoundaryTest {

    private static final String ROOT = "com.easadv.enterpriseorderplatform";
    private static final List<String> MODULES = List.of(
            "identity", "customers", "catalog", "inventory",
            "orders", "processing", "notifications", "audit", "sessions"
    );

    @ArchTest
    static final ArchRule domain_must_not_depend_on_spring_or_jpa =
            noClasses()
                    .that().resideInAnyPackage("..domain..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("org.springframework..", "jakarta.persistence..");

    @ArchTest
    static final ArchRule api_must_not_depend_on_infrastructure =
            noClasses()
                    .that().resideInAnyPackage("..api..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("..infrastructure..");

    @ArchTest
    static final ArchRule application_must_not_depend_on_http_api =
            noClasses()
                    .that().resideInAnyPackage("..application..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("..api..");

    @ArchTest
    static final ArchRule business_modules_must_not_reference_logging_apis =
            noClasses()
                    .that().resideInAnyPackage(
                            ROOT + ".identity..", ROOT + ".customers..", ROOT + ".catalog..",
                            ROOT + ".inventory..", ROOT + ".orders..", ROOT + ".processing..",
                            ROOT + ".notifications..", ROOT + ".audit..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("org.slf4j..", "org.apache.logging.log4j..",
                            "java.util.logging..");

    @ArchTest
    static final ArchRule identity_must_follow_dependency_matrix =
            dependencyMatrixRule("identity", "audit");

    @ArchTest
    static final ArchRule customers_must_follow_dependency_matrix =
            dependencyMatrixRule("customers", "identity", "audit");

    @ArchTest
    static final ArchRule catalog_must_follow_dependency_matrix =
            dependencyMatrixRule("catalog", "identity", "audit");

    @ArchTest
    static final ArchRule inventory_must_follow_dependency_matrix =
            dependencyMatrixRule("inventory", "identity", "catalog", "audit");

    @ArchTest
    static final ArchRule orders_must_follow_dependency_matrix =
            dependencyMatrixRule("orders", "customers", "catalog", "inventory", "identity", "audit");

    @ArchTest
    static final ArchRule processing_must_follow_dependency_matrix =
            dependencyMatrixRule("processing", "orders", "inventory", "identity", "audit");

    @ArchTest
    static final ArchRule notifications_must_follow_dependency_matrix =
            dependencyMatrixRule("notifications", "customers", "orders");

    @ArchTest
    static final ArchRule audit_must_not_depend_on_any_business_module =
            dependencyMatrixRule("audit");

    @ArchTest
    static final ArchRule sessions_must_not_depend_on_business_modules =
            dependencyMatrixRule("sessions");

    @ArchTest
    static final ArchRule core_business_modules_must_not_depend_on_notifications =
            noClasses()
                    .that().resideInAnyPackage(
                            ROOT + ".identity..", ROOT + ".customers..", ROOT + ".catalog..",
                            ROOT + ".inventory..", ROOT + ".orders..", ROOT + ".processing..",
                            ROOT + ".audit..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(ROOT + ".notifications..");

    @ArchTest
    static final ArchRule business_modules_must_be_free_of_cycles =
            slices()
                    .matching("com.easadv.enterpriseorderplatform.(*)..")
                    .should().beFreeOfCycles();

    /**
     * For every module not explicitly allowed, all references are forbidden.
     * For an allowed provider, implementation layers remain private: API, domain,
     * infrastructure and the provider's application implementation package cannot be
     * imported. Only application.contract is public, except Audit's established
     * AuditRecorder/AuditEvent contract in audit.application.
     */
    private static ArchRule dependencyMatrixRule(String consumer, String... allowedProviders) {
        List<String> forbiddenTargets = new ArrayList<>();
        for (String provider : MODULES) {
            if (provider.equals(consumer)) {
                continue;
            }
            if (contains(allowedProviders, provider)) {
                if (!"audit".equals(provider)) {
                    forbiddenTargets.add(ROOT + "." + provider + ".api..");
                    forbiddenTargets.add(ROOT + "." + provider + ".application");
                    forbiddenTargets.add(ROOT + "." + provider + ".domain..");
                    forbiddenTargets.add(ROOT + "." + provider + ".infrastructure..");
                } else {
                    forbiddenTargets.add(ROOT + ".audit.api..");
                    forbiddenTargets.add(ROOT + ".audit.domain..");
                    forbiddenTargets.add(ROOT + ".audit.infrastructure..");
                }
            } else {
                forbiddenTargets.add(ROOT + "." + provider + "..");
            }
        }

        return noClasses()
                .that().resideInAnyPackage(ROOT + "." + consumer + "..")
                .should().dependOnClassesThat()
                .resideInAnyPackage(forbiddenTargets.toArray(String[]::new));
    }

    private static boolean contains(String[] values, String expected) {
        for (String value : values) {
            if (value.equals(expected)) {
                return true;
            }
        }
        return false;
    }
}
