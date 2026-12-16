package com.easadv.enterpriseorderplatform.orders.application;
import java.util.List;
public record OrderPageData(List<OrderListItem> content, long totalElements, int totalPages) {}
