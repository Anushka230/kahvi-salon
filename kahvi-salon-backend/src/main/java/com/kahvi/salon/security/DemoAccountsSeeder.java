package com.kahvi.salon.security;

import com.kahvi.salon.config.AppProperties;
import com.kahvi.salon.dto.DemoAccountDto;
import com.kahvi.salon.entity.Role;
import com.kahvi.salon.entity.Staff;
import com.kahvi.salon.entity.User;
import com.kahvi.salon.repository.StaffRepository;
import com.kahvi.salon.repository.UserRepository;
import com.kahvi.salon.validation.PhoneNumbers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * DEMO ONLY. When DEMO_ACCOUNTS=true, creates three public demo logins (admin, staff, customer) whose credentials are
 * deliberately shown on the sign-in page, like a demo site. Anyone can use them, so keep this OFF for a real salon.
 */
@Component
@org.springframework.core.annotation.Order(100)
@ConditionalOnProperty(name = "app.demo-accounts.enabled", havingValue = "true")
public class DemoAccountsSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoAccountsSeeder.class);
    static final String ADMIN_EMAIL = "admin@kahvi.demo", ADMIN_PASSWORD = "Admin@Demo2026";
    static final String STAFF_EMAIL = "staff@kahvi.demo", STAFF_PASSWORD = "Staff@Demo2026";
    static final String CUSTOMER_EMAIL = "customer@kahvi.demo", CUSTOMER_PASSWORD = "Customer@Demo2026";

    /** What the sign-in page shows (served by /api/settings/public only while demo accounts are enabled). */
    public static List<DemoAccountDto> published() {
        return List.of(
                new DemoAccountDto("ADMIN", "Admin", ADMIN_EMAIL, ADMIN_PASSWORD),
                new DemoAccountDto("STAFF", "Staff", STAFF_EMAIL, STAFF_PASSWORD),
                new DemoAccountDto("CUSTOMER", "Customer", CUSTOMER_EMAIL, CUSTOMER_PASSWORD));
    }

    private final UserRepository users;
    private final StaffRepository staff;
    private final PasswordEncoder encoder;

    public DemoAccountsSeeder(UserRepository users, StaffRepository staff, PasswordEncoder encoder, AppProperties.DemoAccounts props) {
        this.users = users;
        this.staff = staff;
        this.encoder = encoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        create(ADMIN_EMAIL, ADMIN_PASSWORD, "Demo Admin", Role.ADMIN, null, null);
        Staff linked = staff.findAll().stream().filter(Staff::isActive).filter(s -> s.getFullName().equals("Aisha Khan")).findFirst()
                .orElseGet(() -> staff.findAll().stream().filter(Staff::isActive).findFirst().orElse(null));
        create(STAFF_EMAIL, STAFF_PASSWORD, "Demo Staff", Role.STAFF, linked == null ? null : linked.getId(), null);
        create(CUSTOMER_EMAIL, CUSTOMER_PASSWORD, "Demo Customer", Role.CUSTOMER, null, PhoneNumbers.normalize("(630) 555-0100"));
        log.warn("DEMO ACCOUNTS are enabled: the admin/staff/customer logins are published on the sign-in page. Set DEMO_ACCOUNTS=false for a real salon.");
    }

    private void create(String email, String password, String name, Role role, java.util.UUID staffId, String phone) {
        if (users.existsByEmailIgnoreCase(email)) return;
        User u = new User();
        u.setEmail(email);
        u.setFullName(name);
        u.setPasswordHash(encoder.encode(password));
        u.setRole(role);
        u.setStaffId(staffId);
        u.setPhone(phone);
        users.save(u);
    }
}
