package com.kahvi.salon.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kahvi.salon.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;

/**
 * Asks Google to validate the ID token (signature, expiry) via the tokeninfo endpoint, then checks that it was issued for THIS
 * app's client id and that the email is verified. Nothing is trusted from the browser except the opaque token.
 */
@Component
public class HttpGoogleTokenVerifier implements GoogleTokenVerifier {

    private static final Logger log = LoggerFactory.getLogger(HttpGoogleTokenVerifier.class);
    private final String clientId;
    private final ObjectMapper mapper;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public HttpGoogleTokenVerifier(AppProperties.Google google, ObjectMapper mapper) {
        this.clientId = google.clientId() == null ? "" : google.clientId().trim();
        this.mapper = mapper;
    }

    @Override
    public Optional<GoogleIdentity> verify(String idToken) {
        if (clientId.isEmpty() || idToken == null || idToken.isBlank()) return Optional.empty();
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create("https://oauth2.googleapis.com/tokeninfo?id_token=" + URLEncoder.encode(idToken, StandardCharsets.UTF_8)))
                    .timeout(Duration.ofSeconds(8)).GET().build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) return Optional.empty();
            JsonNode t = mapper.readTree(res.body());
            String iss = t.path("iss").asText("");
            boolean issuerOk = iss.equals("accounts.google.com") || iss.equals("https://accounts.google.com");
            if (!clientId.equals(t.path("aud").asText("")) || !issuerOk || !"true".equals(t.path("email_verified").asText(""))) return Optional.empty();
            String email = t.path("email").asText("");
            if (email.isBlank()) return Optional.empty();
            return Optional.of(new GoogleIdentity(email, t.path("name").asText("")));
        } catch (Exception e) {
            log.warn("Google token verification failed: {}", e.toString());
            return Optional.empty();
        }
    }
}
