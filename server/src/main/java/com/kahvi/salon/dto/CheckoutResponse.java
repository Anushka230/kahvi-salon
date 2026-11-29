package com.kahvi.salon.dto;

/** Redirect providers return url; Razorpay returns keyId/orderId/amount/currency for the checkout popup. */
public record CheckoutResponse(String url, String provider, String keyId, String orderId, long amount, String currency) { }
