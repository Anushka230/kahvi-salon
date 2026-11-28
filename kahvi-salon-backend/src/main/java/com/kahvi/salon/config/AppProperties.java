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

    @ConfigurationProperties(prefix = "twilio")
    public record Twilio(String accountSid, String authToken, String fromNumber, String messagingServiceSid) {
        public boolean configured() {
            return accountSid != null && !accountSid.isBlank() && authToken != null && !authToken.isBlank()
                    && ((fromNumber != null && !fromNumber.isBlank())
                        || (messagingServiceSid != null && !messagingServiceSid.isBlank()));
        }
    }
}
