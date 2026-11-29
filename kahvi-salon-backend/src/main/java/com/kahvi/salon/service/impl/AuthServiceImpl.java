package com.kahvi.salon.service.impl;

import com.kahvi.salon.dto.*;
import com.kahvi.salon.entity.Role;
import com.kahvi.salon.entity.User;
import com.kahvi.salon.validation.PhoneNumbers;
import com.kahvi.salon.exception.ConflictException;
import com.kahvi.salon.repository.UserRepository;
import com.kahvi.salon.security.JwtService;
import com.kahvi.salon.service.AuthService;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AuthServiceImpl implements AuthService {

    // Compared against when the email is unknown so response time does not reveal which emails exist.
    private static final String DUMMY_HASH = "$2a$12$C6UzMDM.H6dfI/f/IKcEeO5qGzkM5G5N7b5m1iQ2b4g8yWZJ4Rr1e";

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    public AuthServiceImpl(UserRepository users, PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    @Override
    public AuthResponse login(LoginRequest r) {
        User user = users.findByEmailIgnoreCase(r.email().trim()).orElse(null);
        boolean ok = encoder.matches(r.password(), user == null ? DUMMY_HASH : user.getPasswordHash());
        if (user == null || !ok || !user.isEnabled()) throw new BadCredentialsException("Invalid credentials");
        JwtService.Issued issued = jwt.issue(user);
        return new AuthResponse(issued.token(), issued.expiresAt(), toResponse(user));
    }

    @Override @Transactional
    public UserResponse register(RegisterRequest r) {
        if (users.existsByEmailIgnoreCase(r.email().trim())) throw new ConflictException("A user with that email already exists");
        User u = new User();
        u.setEmail(r.email().trim().toLowerCase());
        u.setFullName(r.fullName().trim());
        u.setPasswordHash(encoder.encode(r.password()));
        u.setRole(r.role());
        return toResponse(users.save(u));
    }

    @Override @Transactional
    public AuthResponse registerCustomer(CustomerRegisterRequest r) {
        String email = r.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) throw new ConflictException("An account with that email already exists. Please log in.");
        User u = new User();
        u.setEmail(email);
        u.setFullName(r.fullName().trim());
        u.setPhone(PhoneNumbers.normalize(r.phone()));
        u.setPasswordHash(encoder.encode(r.password()));
        u.setRole(Role.CUSTOMER);
        users.save(u);
        JwtService.Issued issued = jwt.issue(u);
        return new AuthResponse(issued.token(), issued.expiresAt(), toResponse(u));
    }

    @Override
    public UserResponse me(String email) {
        return toResponse(users.findByEmailIgnoreCase(email).orElseThrow(() -> new BadCredentialsException("Unknown user")));
    }

    private UserResponse toResponse(User u) {
        return new UserResponse(u.getId(), u.getEmail(), u.getFullName(), u.getRole(), u.getPhone());
    }
}
