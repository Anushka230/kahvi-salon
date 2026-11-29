package com.kahvi.salon.service;

import com.kahvi.salon.config.AppProperties;
import com.kahvi.salon.dto.LoginRequest;
import com.kahvi.salon.dto.RegisterRequest;
import com.kahvi.salon.entity.Role;
import com.kahvi.salon.entity.User;
import com.kahvi.salon.exception.ConflictException;
import com.kahvi.salon.repository.UserRepository;
import com.kahvi.salon.security.JwtService;
import com.kahvi.salon.service.impl.AuthServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Clock;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock UserRepository users;
    BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    AuthServiceImpl auth;
    User admin;

    @BeforeEach
    void setUp() {
        JwtService jwt = new JwtService(new AppProperties.Jwt("unit-test-secret-unit-test-secret-0123456789", 60), new MockEnvironment(), Clock.systemUTC());
        auth = new AuthServiceImpl(users, encoder, jwt, org.mockito.Mockito.mock(com.kahvi.salon.security.GoogleTokenVerifier.class));
        admin = new User();
        admin.setEmail("owner@kahvi.test");
        admin.setFullName("Owner");
        admin.setRole(Role.ADMIN);
        admin.setPasswordHash(encoder.encode("correct-horse-battery"));
    }

    @Test
    void loginSucceedsWithCorrectPassword() {
        when(users.findByEmailIgnoreCase("owner@kahvi.test")).thenReturn(Optional.of(admin));
        var res = auth.login(new LoginRequest("owner@kahvi.test", "correct-horse-battery"));
        assertThat(res.token()).isNotBlank();
        assertThat(res.user().role()).isEqualTo(Role.ADMIN);
    }

    @Test
    void wrongPasswordUnknownUserAndDisabledUserAllFailTheSameWay() {
        when(users.findByEmailIgnoreCase("owner@kahvi.test")).thenReturn(Optional.of(admin));
        assertThatThrownBy(() -> auth.login(new LoginRequest("owner@kahvi.test", "wrong"))).isInstanceOf(BadCredentialsException.class);

        when(users.findByEmailIgnoreCase("nobody@kahvi.test")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> auth.login(new LoginRequest("nobody@kahvi.test", "whatever"))).isInstanceOf(BadCredentialsException.class);

        admin.setEnabled(false);
        assertThatThrownBy(() -> auth.login(new LoginRequest("owner@kahvi.test", "correct-horse-battery"))).isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void registerHashesThePasswordAndRejectsDuplicates() {
        when(users.existsByEmailIgnoreCase("New@Kahvi.test")).thenReturn(false);
        when(users.save(any(User.class))).thenAnswer(i -> i.getArgument(0));
        auth.register(new RegisterRequest("New@Kahvi.test", "a-long-enough-password", "New Person", Role.STAFF));
        var captor = org.mockito.ArgumentCaptor.forClass(User.class);
        verify(users).save(captor.capture());
        assertThat(captor.getValue().getPasswordHash()).startsWith("$2").doesNotContain("a-long-enough-password");
        assertThat(captor.getValue().getEmail()).isEqualTo("new@kahvi.test");

        when(users.existsByEmailIgnoreCase("dup@kahvi.test")).thenReturn(true);
        assertThatThrownBy(() -> auth.register(new RegisterRequest("dup@kahvi.test", "a-long-enough-password", "Dup", Role.ADMIN)))
                .isInstanceOf(ConflictException.class);
        verify(users, org.mockito.Mockito.times(1)).save(any());
    }
}
