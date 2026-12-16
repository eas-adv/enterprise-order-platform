package com.easadv.enterpriseorderplatform.customers.application.contract;

import java.util.UUID;

public record OrderCustomerSnapshot(UUID id, String commercialName, String taxIdentifier) {
}
