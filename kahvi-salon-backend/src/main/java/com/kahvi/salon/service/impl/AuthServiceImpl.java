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
    private final com.kahvi.salon.security.GoogleTokenVerifier google;

    public AuthServiceImpl(UserRepository users, PasswordEncoder encoder, JwtService jwt, com.kahvi.salon.security.GoogleTokenVerifier google) {
        this.google = google;
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    @Override
    public AuthResponse login(LoginRequest r) {
        String id = r.email().trim();
        User user = (id.contains("@") ? users.findByEmailIgnoreCase(id) : phoneLogin(id)).orElse(null);
        boolean ok = encoder.matches(r.password(), user == null ? DUMMY_HASH : user.getPasswordHash());
        if (user == null || !ok || !user.isEnabled()) throw new BadCredentialsException("Invalid credentials");
        JwtService.Issued issued = jwt.issue(user);
        return new AuthResponse(issued.token(), issued.expiresAt(), toResponse(user));
    }

    /** Customers may sign in with the mobile number they registered with. Staff/admin accounts always use email. */
    private java.util.Optional<User> phoneLogin(String raw) {
        String phone = PhoneNumbers.normalize(raw);
        return phone == null ? java.util.Optional.empty() : users.findFirstByPhoneAndRole(phone, Role.CUSTOMER);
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

    /** Google sign-in is for customers only: an email that belongs to a salon (ADMIN/STAFF) account can never be taken over this way. */
    @Override @Transactional
    public AuthResponse loginWithGoogle(String credential) {
        var identity = google.verify(credential).orElseThrow(() -> new BadCredentialsException("Google sign-in failed"));
        String email = identity.email().trim().toLowerCase();
        User u = users.findByEmailIgnoreCase(email).orElse(null);
        if (u == null) {
            u = new User();
            u.setEmail(email);
            u.setFullName(identity.name() == null || identity.name().isBlank() ? email.substring(0, email.indexOf('@')) : identity.name().trim());
            u.setPasswordHash(encoder.encode(java.util.UUID.randomUUID().toString()));   // unusable: this account signs in with Google
            u.setRole(Role.CUSTOMER);
            users.save(u);
        } else if (u.getRole() != Role.CUSTOMER || !u.isEnabled()) {
            throw new BadCredentialsException("Google sign-in failed");
        }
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
