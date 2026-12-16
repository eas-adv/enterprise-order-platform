package com.easadv.enterpriseorderplatform.orders.application;
import java.util.List;
public record OrderPageView(List<OrderSummaryView> content, int page, int size, long totalElements, int totalPages) {}
