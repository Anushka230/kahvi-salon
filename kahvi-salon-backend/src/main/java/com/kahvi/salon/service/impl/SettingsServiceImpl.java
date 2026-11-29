package com.kahvi.salon.service.impl;

import com.kahvi.salon.config.SalonProperties;
import com.kahvi.salon.dto.*;
import com.kahvi.salon.entity.BusinessHours;
import com.kahvi.salon.entity.Holiday;
import com.kahvi.salon.entity.SalonSetting;
import com.kahvi.salon.exception.BusinessRuleException;
import com.kahvi.salon.exception.ConflictException;
import com.kahvi.salon.exception.NotFoundException;
import com.kahvi.salon.repository.BusinessHoursRepository;
import com.kahvi.salon.repository.HolidayRepository;
import com.kahvi.salon.repository.SalonSettingRepository;
import com.kahvi.salon.service.SettingsService;
import com.kahvi.salon.payment.PaymentGateway;
import com.kahvi.salon.sms.SmsService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class SettingsServiceImpl implements SettingsService {

    private final SalonSettingRepository settings;
    private final BusinessHoursRepository hours;
    private final HolidayRepository holidays;
    private final SalonProperties props;
    private final SmsService sms;
    private final PaymentGateway gateway;
    private final String googleClientId;
    private final com.kahvi.salon.config.AppProperties.DemoAccounts demoAccounts;
    private final Clock clock;

    public SettingsServiceImpl(SalonSettingRepository settings, BusinessHoursRepository hours, HolidayRepository holidays,
                               SalonProperties props, SmsService sms, PaymentGateway gateway, Clock clock,
                               com.kahvi.salon.config.AppProperties.Google google,
                               com.kahvi.salon.config.AppProperties.DemoAccounts demoAccounts) {
        this.demoAccounts = demoAccounts;
        this.googleClientId = google.clientId() == null ? "" : google.clientId().trim();
        this.gateway = gateway;
        this.settings = settings;
        this.hours = hours;
        this.holidays = holidays;
        this.props = props;
        this.sms = sms;
        this.clock = clock;
    }

    private String get(String key, String def) {
        return settings.findById(key).map(SalonSetting::getValue).orElse(def);
    }

    private int getInt(String key, int def) {
        try { return Integer.parseInt(get(key, String.valueOf(def)).trim()); } catch (NumberFormatException e) { return def; }
    }

    private void put(String key, String value) {
        SalonSetting s = settings.findById(key).orElseGet(() -> { SalonSetting n = new SalonSetting(); n.setKey(key); return n; });
        s.setValue(value == null ? "" : value);
        s.setUpdatedAt(Instant.now(clock));
        settings.save(s);
    }

    // ---- booking
    @Override
    public BookingSettingsDto getBookingSettings() {
        return new BookingSettingsDto(getInt("booking.max_advance_days", 60), getInt("booking.min_notice_hours", 2),
                getInt("booking.buffer_minutes", 10), getInt("booking.slot_interval_minutes", 15),
                getInt("cancellation.min_hours_before", 24), get("cancellation.policy_text", ""));
    }

    @Override @Transactional
    public BookingSettingsDto updateBookingSettings(BookingSettingsDto d) {
        put("booking.max_advance_days", String.valueOf(d.maxAdvanceDays()));
        put("booking.min_notice_hours", String.valueOf(d.minNoticeHours()));
        put("booking.buffer_minutes", String.valueOf(d.bufferMinutes()));
        put("booking.slot_interval_minutes", String.valueOf(d.slotIntervalMinutes()));
        put("cancellation.min_hours_before", String.valueOf(d.cancellationMinHoursBefore()));
        put("cancellation.policy_text", d.cancellationPolicyText());
        return getBookingSettings();
    }

    // ---- contact
    @Override
    public ContactSettingsDto getContact() {
        return new ContactSettingsDto(get("salon.name", props.name()), get("salon.address", ""), get("salon.phone", ""),
                get("contact.email", ""));
    }

    @Override @Transactional
    public ContactSettingsDto updateContact(ContactSettingsDto d) {
        put("salon.name", d.name());
        put("salon.address", d.address());
        put("salon.phone", d.phone());
        put("contact.email", d.email());
        return getContact();
    }

    // ---- sms (credentials live in environment variables only)
    @Override
    public SmsSettingsResponse getSms() {
        return new SmsSettingsResponse(isSmsEnabled(), reminderHours(), sms.providerName());
    }

    @Override @Transactional
    public SmsSettingsResponse updateSms(SmsSettingsDto d) {
        put("sms.enabled", String.valueOf(d.enabled()));
        put("sms.reminder_hours", String.valueOf(d.reminderHours()));
        return getSms();
    }

    @Override
    public boolean isSmsEnabled() { return Boolean.parseBoolean(get("sms.enabled", "true")); }

    @Override
    public int reminderHours() { return getInt("sms.reminder_hours", 24); }

    @Override
    public AdminNotifySettingsDto getAdminNotify() {
        return new AdminNotifySettingsDto(Boolean.parseBoolean(get("notify.admin.enabled", "true")), get("notify.admin.phone", ""));
    }

    @Override @Transactional
    public AdminNotifySettingsDto updateAdminNotify(AdminNotifySettingsDto d) {
        String phone = d.phone() == null || d.phone().isBlank() ? "" : com.kahvi.salon.validation.PhoneNumbers.normalize(d.phone());
        if (phone == null) throw new BusinessRuleException("Enter a valid mobile number for alerts, e.g. (630) 555-0100");
        put("notify.admin.enabled", String.valueOf(d.enabled()));
        put("notify.admin.phone", phone);
        return getAdminNotify();
    }

    @Override
    public PublicSettingsResponse getPublic() {
        return new PublicSettingsResponse(getContact(), getBookingSettings(),
                Boolean.parseBoolean(get("hours.verified", "false")), props.timezone().getId(), gateway.providerName(), googleClientId,
                demoAccounts.enabled() ? com.kahvi.salon.security.DemoAccountsSeeder.published() : java.util.List.of());
    }

    // ---- business hours
    @Override
    public BusinessHoursResponse getBusinessHours() {
        return new BusinessHoursResponse(Boolean.parseBoolean(get("hours.verified", "false")),
                hours.findAllByOrderByDayOfWeekAsc().stream()
                        .map(h -> new BusinessHoursDto(h.getDayOfWeek(), h.getOpenTime(), h.getCloseTime(), h.isClosed())).toList());
    }

    @Override @Transactional
    public BusinessHoursResponse updateBusinessHours(BusinessHoursUpdateRequest req) {
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (BusinessHoursDto d : req.hours()) {
            if (!seen.add(d.dayOfWeek())) throw new BusinessRuleException("Duplicate day of week: " + d.dayOfWeek());
            if (!d.closed() && (d.openTime() == null || d.closeTime() == null || !d.openTime().isBefore(d.closeTime()))) {
                throw new BusinessRuleException("Opening time must be before closing time (day " + d.dayOfWeek() + ")");
            }
        }
        for (BusinessHoursDto d : req.hours()) {
            BusinessHours h = hours.findByDayOfWeek(d.dayOfWeek()).orElseGet(() -> {
                BusinessHours n = new BusinessHours(); n.setDayOfWeek(d.dayOfWeek()); return n; });
            h.setClosed(d.closed());
            h.setOpenTime(d.closed() ? null : d.openTime());
            h.setCloseTime(d.closed() ? null : d.closeTime());
            hours.save(h);
        }
        put("hours.verified", String.valueOf(req.verified()));
        return getBusinessHours();
    }

    // ---- holidays
    @Override
    public List<HolidayResponse> listHolidays(boolean upcomingOnly) {
        List<Holiday> list = upcomingOnly
                ? holidays.findByDateGreaterThanEqualOrderByDateAsc(LocalDate.now(clock.withZone(props.timezone())))
                : holidays.findAllByOrderByDateAsc();
        return list.stream().map(h -> new HolidayResponse(h.getId(), h.getDate(), h.getName())).toList();
    }

    @Override @Transactional
    public HolidayResponse addHoliday(HolidayRequest r) {
        if (holidays.existsByDate(r.date())) throw new ConflictException("A holiday already exists on that date");
        Holiday h = new Holiday();
        h.setDate(r.date());
        h.setName(r.name());
        h = holidays.save(h);
        return new HolidayResponse(h.getId(), h.getDate(), h.getName());
    }

    @Override @Transactional
    public HolidayResponse updateHoliday(UUID id, HolidayRequest r) {
        Holiday h = holidays.findById(id).orElseThrow(() -> new NotFoundException("Holiday not found"));
        if (holidays.existsByDateAndIdNot(r.date(), id)) throw new ConflictException("A holiday already exists on that date");
        h.setDate(r.date());
        h.setName(r.name());
        return new HolidayResponse(h.getId(), h.getDate(), h.getName());
    }

    @Override @Transactional
    public void deleteHoliday(UUID id) {
        if (!holidays.existsById(id)) throw new NotFoundException("Holiday not found");
        holidays.deleteById(id);
    }
}
