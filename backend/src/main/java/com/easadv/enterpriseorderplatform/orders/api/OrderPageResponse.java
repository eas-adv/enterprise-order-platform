package com.easadv.enterpriseorderplatform.orders.api;

import java.util.List;

public record OrderPageResponse(List<OrderSummaryResponse> content, int page, int size,
                                long totalElements, int totalPages) {
}
