package com.kahvi.salon.config;

import com.kahvi.salon.entity.Staff;
import com.kahvi.salon.entity.StaffAvailability;
import com.kahvi.salon.entity.StaffBreak;
import com.kahvi.salon.repository.StaffRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;

/**
 * DEV ONLY (profile "dev" and app.seed-demo-data=true): creates one clearly-labelled placeholder specialist so the booking
 * flow can be demonstrated locally. Never runs in production; the owner adds real staff in the admin dashboard.
 */
@Component
@Profile("dev")
@ConditionalOnProperty(name = "app.seed-demo-data", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
    private final StaffRepository staff;

    public DemoDataSeeder(StaffRepository staff) {
        this.staff = staff;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (staff.count() > 0) return;
        Staff s = new Staff();
        s.setFullName("Demo Specialist (placeholder)");
        s.setSpecialization(null);
        int[] days = {1, 2, 4, 5, 6};
        for (int d : days) {
            StaffAvailability a = new StaffAvailability();
            a.setStaff(s);
            a.setDayOfWeek(d);
            a.setStartTime(d == 6 ? LocalTime.of(9, 0) : LocalTime.of(10, 0));
            a.setEndTime(d == 6 ? LocalTime.of(17, 0) : LocalTime.of(20, 0));
            s.getAvailability().add(a);
            StaffBreak b = new StaffBreak();
            b.setStaff(s);
            b.setDayOfWeek(d);
            b.setStartTime(LocalTime.of(13, 0));
            b.setEndTime(LocalTime.of(14, 0));
            b.setLabel("Lunch");
            s.getBreaks().add(b);
        }
        staff.save(s);
        log.warn("Seeded DEMO specialist (dev profile only). Replace with real staff in the admin dashboard.");
    }
}
