package com.kahvi.salon.service;

import com.kahvi.salon.dto.*;

public interface AuthService {
    AuthResponse login(LoginRequest request);
    UserResponse register(RegisterRequest request);
    AuthResponse registerCustomer(CustomerRegisterRequest request);
    UserResponse me(String email);
}
