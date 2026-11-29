package com.kahvi.salon.controller;

import com.kahvi.salon.dto.*;
import com.kahvi.salon.entity.*;
import com.kahvi.salon.service.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }


    @PostMapping("/login")
    @Operation(summary = "Log in and receive a JWT")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return auth.login(request);
    }

    @PostMapping("/register")
    @Operation(summary = "Create another admin/staff user (ADMIN only)")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return auth.register(request);
    }

    @PostMapping("/register-customer")
    @Operation(summary = "Public customer sign-up (CUSTOMER role: no admin access)")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse registerCustomer(@Valid @RequestBody CustomerRegisterRequest request) {
        return auth.registerCustomer(request);
    }

    @PostMapping("/google")
    @Operation(summary = "Customer sign-in / sign-up with a Google ID token")
    public AuthResponse google(@Valid @RequestBody GoogleLoginRequest request) {
        return auth.loginWithGoogle(request.credential());
    }

    @GetMapping("/me")
    @Operation(summary = "Current user")
    public UserResponse me(Authentication authentication) {
        return auth.me(authentication.getName());
    }
}
