package com.easadv.enterpriseorderplatform.orders.application;
public record OrderDeliveryAddressCommand(String postalCode, String street, String number, String district, String city, String state, String country, String complement, String recipient) {}
