package com.kahvi.salon.sms;

/** Provider abstraction. Implementations: {@link MockSmsService} (default) and {@link TwilioSmsService}. */
public interface SmsService {
    SmsResult send(String toE164, String body);
    String providerName();
}
