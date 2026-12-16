package com.easadv.enterpriseorderplatform.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/**
 * Executable guardrails for the modular-monolith package structure.
 *
 * The dependency matrix in docs/architecture/module-boundaries.md remains
 * the source of truth for cross-module application contracts. These baseline
 * rules protect framework independence, inbound API boundaries and cycles.
 */
@AnalyzeClasses(packages = "com.easadv.enterpriseorderplatform",
        importOptions = ImportOption.DoNotIncludeTests.class)
class ModuleBoundaryTest {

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
            noClasses().that().resideInAnyPackage("..application..")
                    .should().dependOnClassesThat().resideInAnyPackage("..api..");

    @ArchTest
    static final ArchRule inventory_may_use_only_catalog_application_contracts =
            noClasses()
                    .that().resideInAnyPackage("..inventory..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("com.easadv.enterpriseorderplatform.catalog.application",
                            "..catalog.api..", "..catalog.domain..", "..catalog.infrastructure..");

    @ArchTest
    static final ArchRule orders_must_use_only_published_provider_contracts =
            noClasses().that().resideInAnyPackage("..orders..")
                    .should().dependOnClassesThat().resideInAnyPackage(
                            "com.easadv.enterpriseorderplatform.customers.application",
                            "..customers.api..", "..customers.domain..", "..customers.infrastructure..",
                            "com.easadv.enterpriseorderplatform.catalog.application",
                            "..catalog.api..", "..catalog.domain..", "..catalog.infrastructure..",
                            "com.easadv.enterpriseorderplatform.inventory.application",
                            "..inventory.api..", "..inventory.domain..", "..inventory.infrastructure..",
                            "com.easadv.enterpriseorderplatform.identity.application",
                            "..identity.api..", "..identity.domain..", "..identity.infrastructure..");

    @ArchTest
    static final ArchRule processing_must_use_only_orders_published_contracts =
            noClasses().that().resideInAnyPackage("..processing..")
                    .should().dependOnClassesThat().resideInAnyPackage(
                            "com.easadv.enterpriseorderplatform.orders.application",
                            "..orders.api..", "..orders.domain..", "..orders.infrastructure..");

    @ArchTest
    static final ArchRule processing_must_use_only_inventory_published_contracts =
            noClasses().that().resideInAnyPackage("..processing..")
                    .should().dependOnClassesThat().resideInAnyPackage(
                            "com.easadv.enterpriseorderplatform.inventory.application",
                            "..inventory.api..", "..inventory.domain..", "..inventory.infrastructure..");

    @ArchTest
    static final ArchRule business_modules_must_be_free_of_cycles =
            slices()
                    .matching("com.easadv.enterpriseorderplatform.(*)..")
                    .should().beFreeOfCycles();
}
