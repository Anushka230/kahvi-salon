package com.kahvi.salon.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

public final class AppProperties {
    private AppProperties() { }

    @ConfigurationProperties(prefix = "app.jwt")
    public record Jwt(String secret, long expirationMinutes) { }

    @ConfigurationProperties(prefix = "app.upload")
    public record Upload(String dir, long maxBytes, String publicBaseUrl) { }

    @ConfigurationProperties(prefix = "app.admin-bootstrap")
    public record AdminBootstrap(String email, String password, String fullName) { }

    @ConfigurationProperties(prefix = "app.rate-limit")
    public record RateLimit(boolean enabled) { }

    /** Shared secret for the cron endpoint (Vercel Cron sends it as "Authorization: Bearer <secret>"). Empty = endpoint disabled. */
    @ConfigurationProperties(prefix = "app.cron")
    public record Cron(String secret) { }

    @ConfigurationProperties(prefix = "stripe")
    public record Stripe(String secretKey, String webhookSecret) { }

    /** Public OAuth client id for "Continue with Google" (not a secret). Empty = the Google button is hidden. */
    @ConfigurationProperties(prefix = "google")
    public record Google(String clientId) { }

    /** Public demo logins (admin / staff / customer) shown on the sign-in page. Turn OFF (DEMO_ACCOUNTS=false) before real customers use the site. */
    @ConfigurationProperties(prefix = "app.demo-accounts")
    public record DemoAccounts(boolean enabled) { }

    @ConfigurationProperties(prefix = "razorpay")
    public record Razorpay(String keyId, String keySecret, String webhookSecret) {
        public boolean configured() { return keyId != null && !keyId.isBlank() && keySecret != null && !keySecret.isBlank(); }
    }

    /** appBaseUrl = the public frontend URL (Stripe redirects customers back to it). holdMinutes = how long an unpaid online booking holds its slot. */
    @ConfigurationProperties(prefix = "app.payments")
    public record Payments(String appBaseUrl, boolean mockEnabled, int holdMinutes) { }

    @ConfigurationProperties(prefix = "twilio")
    public record Twilio(String accountSid, String authToken, String fromNumber, String messagingServiceSid) {
        public boolean configured() {
            return accountSid != null && !accountSid.isBlank() && authToken != null && !authToken.isBlank()
                    && ((fromNumber != null && !fromNumber.isBlank())
                        || (messagingServiceSid != null && !messagingServiceSid.isBlank()));
        }
    }
}
