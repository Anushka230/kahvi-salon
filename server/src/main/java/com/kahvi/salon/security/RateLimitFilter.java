package com.kahvi.salon.security;

import com.kahvi.salon.config.AppProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Fixed-window, per-IP rate limiting for abuse-prone public endpoints (login, booking, reference lookup,
 * contact form). In-memory, so limits are per instance; put a gateway limit in front when scaling out.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private record Rule(String name, String method, Pattern path, int limit, long windowMs) { }

    private static final List<Rule> RULES = List.of(
            new Rule("login", "POST", Pattern.compile("^/api/auth/login$"), 10, 60_000),
            new Rule("book", "POST", Pattern.compile("^/api/appointments$"), 10, 60_000),
            new Rule("lookup", "GET", Pattern.compile("^/api/appointments/(?!availability$)[^/]+$"), 20, 60_000),
            new Rule("cancel", "POST", Pattern.compile("^/api/appointments/[^/]+/cancel$"), 10, 60_000),
            new Rule("checkout", "POST", Pattern.compile("^/api/appointments/[^/]+/checkout$"), 10, 60_000),
            new Rule("mockpay", "POST", Pattern.compile("^/api/payments/mock/complete$"), 10, 60_000),
            new Rule("contact", "POST", Pattern.compile("^/api/contact$"), 5, 60_000),
            new Rule("rzpverify", "POST", Pattern.compile("^/api/payments/razorpay/verify$"), 10, 60_000),
            new Rule("google", "POST", Pattern.compile("^/api/auth/google$"), 10, 60_000),
            new Rule("signup", "POST", Pattern.compile("^/api/auth/register-customer$"), 5, 60_000),
            new Rule("chat", "POST", Pattern.compile("^/api/chat$"), 20, 60_000));

    private record Window(long start, int count) { }

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final boolean enabled;
    private final Clock clock;

    public RateLimitFilter(AppProperties.RateLimit props, Clock clock) {
        this.enabled = props.enabled();
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        if (enabled) {
            for (Rule rule : RULES) {
                if (rule.method().equals(req.getMethod()) && rule.path().matcher(req.getRequestURI()).matches()) {
                    if (!allow(rule, req.getRemoteAddr())) {
                        res.setStatus(429);
                        res.setContentType("application/json");
                        res.setHeader("Retry-After", String.valueOf(rule.windowMs() / 1000));
                        res.getWriter().write("{\"status\":429,\"error\":\"Too Many Requests\",\"message\":\"Too many requests. Please wait a moment and try again.\"}");
                        return;
                    }
                    break;
                }
            }
        }
        chain.doFilter(req, res);
    }

    private boolean allow(Rule rule, String ip) {
        long now = clock.millis();
        if (windows.size() > 10_000) windows.entrySet().removeIf(e -> now - e.getValue().start() > 120_000);
        Window w = windows.compute(rule.name() + "|" + ip, (k, old) ->
                old == null || now - old.start() >= rule.windowMs() ? new Window(now, 1) : new Window(old.start(), old.count() + 1));
        return w.count() <= rule.limit();
    }
}
