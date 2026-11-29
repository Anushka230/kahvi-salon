package com.kahvi.salon.dto;

/** A demo login that is intentionally published on the sign-in page (only when DEMO_ACCOUNTS=true). */
public record DemoAccountDto(String role, String label, String email, String password) { }
