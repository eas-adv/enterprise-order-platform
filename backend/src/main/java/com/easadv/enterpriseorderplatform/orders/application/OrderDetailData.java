package com.easadv.enterpriseorderplatform.orders.application;
import java.util.List;
public record OrderDetailData(OrderHeaderData header, List<OrderLineView> lines) {}
