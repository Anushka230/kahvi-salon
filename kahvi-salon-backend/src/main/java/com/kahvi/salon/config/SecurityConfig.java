package com.kahvi.salon.config;

import com.kahvi.salon.security.JwtAuthFilter;
import com.kahvi.salon.security.RateLimitFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, JwtAuthFilter jwtFilter, RateLimitFilter rateLimitFilter,
                                    ObjectMapper mapper) throws Exception {
        http
            .csrf(csrf -> csrf.disable()) // stateless bearer-token API; no cookies are used for auth
            .cors(Customizer.withDefaults())
            .headers(h -> h.frameOptions(f -> f.deny()).contentTypeOptions(Customizer.withDefaults()))
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) -> writeError(mapper, res, 401, "Authentication required"))
                .accessDeniedHandler((req, res, ex) -> writeError(mapper, res, 403, "Access denied")))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers("/actuator/health/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/uploads/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/register-customer", "/api/auth/google").permitAll()
                .requestMatchers("/api/staff-portal/**").hasRole("STAFF")
                .requestMatchers("/api/me/**").hasAnyRole("CUSTOMER", "ADMIN", "STAFF")
                .requestMatchers(HttpMethod.GET, "/api/internal/cron/**").permitAll()   // protected by the shared secret in CronController
                .requestMatchers("/api/admin/**", "/api/auth/register").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
                .requestMatchers(HttpMethod.GET, "/api/services", "/api/services/*", "/api/service-categories",
                        "/api/staff", "/api/gallery", "/api/reviews", "/api/settings/**", "/api/public/**",
                        "/api/appointments/availability", "/api/appointments/*").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/appointments", "/api/appointments/*/cancel", "/api/appointments/*/checkout", "/api/contact",
                        "/api/payments/stripe/webhook", "/api/payments/mock/complete", "/api/payments/razorpay/verify", "/api/payments/razorpay/webhook", "/api/chat").permitAll()
                .anyRequest().denyAll())
            .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private static void writeError(ObjectMapper mapper, jakarta.servlet.http.HttpServletResponse res, int status, String msg)
            throws java.io.IOException {
        res.setStatus(status);
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        mapper.writeValue(res.getWriter(), Map.of("timestamp", Instant.now().toString(), "status", status, "message", msg));
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(SalonProperties props) {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOrigins(props.cors().allowedOrigins());
        cfg.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        cfg.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        cfg.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cfg);
        return source;
    }
}
