package com.easadv.enterpriseorderplatform.orders.application;
public record OrderAddressView(String postalCode, String street, String number, String district, String city, String state, String country, String complement, String recipient) {}
