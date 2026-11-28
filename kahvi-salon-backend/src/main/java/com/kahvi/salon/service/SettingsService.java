package com.kahvi.salon.service;

import com.kahvi.salon.dto.*;

import java.util.List;
import java.util.UUID;

public interface SettingsService {
    BookingSettingsDto getBookingSettings();
    BookingSettingsDto updateBookingSettings(BookingSettingsDto dto);

    ContactSettingsDto getContact();
    ContactSettingsDto updateContact(ContactSettingsDto dto);

    SmsSettingsResponse getSms();
    SmsSettingsResponse updateSms(SmsSettingsDto dto);
    boolean isSmsEnabled();
    int reminderHours();

    AdminNotifySettingsDto getAdminNotify();
    AdminNotifySettingsDto updateAdminNotify(AdminNotifySettingsDto dto);

    PublicSettingsResponse getPublic();

    BusinessHoursResponse getBusinessHours();
    BusinessHoursResponse updateBusinessHours(BusinessHoursUpdateRequest request);

    List<HolidayResponse> listHolidays(boolean upcomingOnly);
    HolidayResponse addHoliday(HolidayRequest request);
    HolidayResponse updateHoliday(UUID id, HolidayRequest request);
    void deleteHoliday(UUID id);
}
