package com.easadv.enterpriseorderplatform.processing.application;

public class FulfillmentCompletionNotFoundException extends RuntimeException {
    public FulfillmentCompletionNotFoundException() {
        super("Fulfillment completion was not found");
    }
}
