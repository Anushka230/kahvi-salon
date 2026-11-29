package com.kahvi.salon.dto;

/** paymentsProvider: STRIPE, MOCK or NONE (NONE = the online-payment option is hidden). */
public record PublicSettingsResponse(ContactSettingsDto contact, BookingSettingsDto booking, boolean hoursVerified, String timezone, String paymentsProvider, String googleClientId,
                               java.util.List<DemoAccountDto> demoAccounts) { }
