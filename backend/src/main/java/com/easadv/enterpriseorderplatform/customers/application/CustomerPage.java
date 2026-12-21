package com.easadv.enterpriseorderplatform.customers.application;

import com.easadv.enterpriseorderplatform.customers.domain.Customer;

import java.util.List;

public record CustomerPage(
        List<Customer> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public CustomerPage {
        content = List.copyOf(content);
    }
}
