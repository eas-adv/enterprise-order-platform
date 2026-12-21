package com.easadv.enterpriseorderplatform.customers.api;

import com.easadv.enterpriseorderplatform.customers.application.CustomerPage;

import java.util.List;

public record CustomerQueuePageResponse(
        List<CustomerQueueItemResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    static CustomerQueuePageResponse from(CustomerPage page) {
        return new CustomerQueuePageResponse(
                page.content().stream().map(CustomerQueueItemResponse::from).toList(),
                page.page(),
                page.size(),
                page.totalElements(),
                page.totalPages());
    }
}
