package com.kahvi.salon.sms;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/** Local-development provider: logs messages instead of sending them and remembers them for inspection/tests. */
public class MockSmsService implements SmsService {

    public record Sent(String to, String body) { }

    private static final Logger log = LoggerFactory.getLogger(MockSmsService.class);
    private final List<Sent> sent = new CopyOnWriteArrayList<>();
    private volatile String failWith;   // test hook

    @Override
    public SmsResult send(String toE164, String body) {
        if (failWith != null) return SmsResult.failed(failWith, true);
        sent.add(new Sent(toE164, body));
        log.info("[MOCK SMS] to={} body=\"{}\"", toE164, body);
        return SmsResult.ok("MOCK-" + UUID.randomUUID());
    }

    @Override
    public String providerName() { return "MOCK"; }

    public List<Sent> getSent() { return List.copyOf(sent); }
    public void clear() { sent.clear(); failWith = null; }
    public void failNextWith(String error) { this.failWith = error; }
    public void stopFailing() { this.failWith = null; }
}
