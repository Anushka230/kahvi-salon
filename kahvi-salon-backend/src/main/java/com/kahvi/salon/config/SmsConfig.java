package com.kahvi.salon.config;

import com.kahvi.salon.sms.MockSmsService;
import com.kahvi.salon.sms.SmsService;
import com.kahvi.salon.sms.TwilioSmsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Chooses the provider: Twilio when fully configured through environment variables, otherwise the mock. */
@Configuration
public class SmsConfig {

    private static final Logger log = LoggerFactory.getLogger(SmsConfig.class);

    @Bean
    SmsService smsService(AppProperties.Twilio twilio) {
        if (twilio.configured()) {
            log.info("SMS provider: Twilio");
            return new TwilioSmsService(twilio);
        }
        log.warn("Twilio is not configured: using MockSmsService (messages are logged, not sent). See README to enable real SMS.");
        return new MockSmsService();
    }
}
