package com.kahvi.salon.security;

import com.kahvi.salon.config.AppProperties;
import com.kahvi.salon.entity.Role;
import com.kahvi.salon.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-unit-test-secret-0123456789";

    private static User user() {
        User u = new User();
        u.setEmail("owner@kahvi.test");
        u.setRole(Role.ADMIN);
        return u;
    }

    @Test
    void issuedTokenValidatesAndCarriesSubject() {
        JwtService jwt = new JwtService(new AppProperties.Jwt(SECRET, 60), new MockEnvironment(), Clock.systemUTC());
        assertThat(jwt.validate(jwt.issue(user()).token())).contains("owner@kahvi.test");
    }

    @Test
    void tamperedOrForeignTokensAreRejected() {
        JwtService jwt = new JwtService(new AppProperties.Jwt(SECRET, 60), new MockEnvironment(), Clock.systemUTC());
        JwtService other = new JwtService(new AppProperties.Jwt("a-completely-different-secret-0123456789ab", 60), new MockEnvironment(), Clock.systemUTC());
        String token = jwt.issue(user()).token();
        assertThat(jwt.validate(token + "x")).isEmpty();
        assertThat(jwt.validate(other.issue(user()).token())).isEmpty();
        assertThat(jwt.validate("not-a-jwt")).isEmpty();
    }

    @Test
    void expiredTokensAreRejected() {
        Clock past = Clock.fixed(Instant.parse("2020-01-01T00:00:00Z"), ZoneOffset.UTC);
        JwtService issuer = new JwtService(new AppProperties.Jwt(SECRET, 1), new MockEnvironment(), past);
        JwtService verifier = new JwtService(new AppProperties.Jwt(SECRET, 1), new MockEnvironment(), Clock.offset(past, Duration.ofHours(1)));
        assertThat(verifier.validate(issuer.issue(user()).token())).isEmpty();
    }

    @Test
    void productionRefusesToStartWithoutAStrongSecret() {
        MockEnvironment prod = new MockEnvironment();
        prod.setActiveProfiles("prod");
        assertThatThrownBy(() -> new JwtService(new AppProperties.Jwt("short", 60), prod, Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class);
    }
}
