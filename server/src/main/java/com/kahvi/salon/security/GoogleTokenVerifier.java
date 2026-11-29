package com.kahvi.salon.security;

import java.util.Optional;

/** Verifies a Google Sign-In ID token and returns the verified identity (empty if the token is invalid for this app). */
public interface GoogleTokenVerifier {
    Optional<GoogleIdentity> verify(String idToken);

    record GoogleIdentity(String email, String name) { }
}
