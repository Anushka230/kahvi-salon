package com.kahvi.salon.sms;

/** Outcome of one provider call. {@code retryable} tells the retry job whether another attempt could succeed. */
public record SmsResult(boolean success, String providerReference, String error, boolean retryable) {
    public static SmsResult ok(String reference) { return new SmsResult(true, reference, null, false); }
    public static SmsResult failed(String error, boolean retryable) { return new SmsResult(false, null, error, retryable); }
}
