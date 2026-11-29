package com.kahvi.salon.security;

import com.kahvi.salon.config.AppProperties;
import com.kahvi.salon.entity.Role;
import com.kahvi.salon.entity.User;
import com.kahvi.salon.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Secure first-admin setup. Runs only while the users table is EMPTY and only when
 * ADMIN_BOOTSTRAP_EMAIL and ADMIN_BOOTSTRAP_PASSWORD (12+ chars) are provided via the environment.
 * There is no default password anywhere in the code. After the first start, remove the variables.
 */
@Component
@org.springframework.core.annotation.Order(1)   // before the demo-account seeder, which would otherwise make the users table non-empty
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);
    private static final int MIN_PASSWORD_LENGTH = 12;

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AppProperties.AdminBootstrap props;

    public AdminBootstrap(UserRepository users, PasswordEncoder encoder, AppProperties.AdminBootstrap props) {
        this.users = users;
        this.encoder = encoder;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.count() > 0) return;
        if (props.email() == null || props.email().isBlank() || props.password() == null || props.password().isBlank()) {
            log.warn("No admin user exists. Set ADMIN_BOOTSTRAP_EMAIL and ADMIN_BOOTSTRAP_PASSWORD (12+ chars) and restart to create the first admin.");
            return;
        }
        if (props.password().length() < MIN_PASSWORD_LENGTH) {
            log.error("ADMIN_BOOTSTRAP_PASSWORD is shorter than {} characters; refusing to create the admin account.", MIN_PASSWORD_LENGTH);
            return;
        }
        User admin = new User();
        admin.setEmail(props.email().trim().toLowerCase());
        admin.setFullName(props.fullName() == null || props.fullName().isBlank() ? "Salon Admin" : props.fullName());
        admin.setPasswordHash(encoder.encode(props.password()));
        admin.setRole(Role.ADMIN);
        users.save(admin);
        log.info("Created initial admin user {}. Remove ADMIN_BOOTSTRAP_* from the environment now.", admin.getEmail());
    }
}
