package com.easadv.enterpriseorderplatform.orders.api;
public record DeliveryAddressResponse(String postalCode, String street, String number, String district, String city, String state, String country, String complement, String recipient) {}
