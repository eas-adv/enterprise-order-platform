package com.easadv.enterpriseorderplatform.orders.application;
import com.easadv.enterpriseorderplatform.orders.domain.FulfillmentMethod;
import java.util.List;
public record PlaceOrderCommand(FulfillmentMethod fulfillmentMethod, List<OrderLineCommand> lines, OrderDeliveryAddressCommand deliveryAddress) {}
