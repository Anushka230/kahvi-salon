package com.kahvi.salon.sms;

import com.kahvi.salon.config.AppProperties;
import com.twilio.Twilio;
import com.twilio.exception.ApiConnectionException;
import com.twilio.exception.ApiException;
import com.twilio.rest.api.v2010.account.Message;
import com.twilio.type.PhoneNumber;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Production provider using the Twilio Java SDK. Credentials come from environment variables only. */
public class TwilioSmsService implements SmsService {

    private static final Logger log = LoggerFactory.getLogger(TwilioSmsService.class);

    private final AppProperties.Twilio props;

    public TwilioSmsService(AppProperties.Twilio props) {
        this.props = props;
        Twilio.init(props.accountSid(), props.authToken());
    }

    @Override
    public SmsResult send(String toE164, String body) {
        try {
            Message message = (props.messagingServiceSid() != null && !props.messagingServiceSid().isBlank())
                    ? Message.creator(new PhoneNumber(toE164), props.messagingServiceSid(), body).create()
                    : Message.creator(new PhoneNumber(toE164), new PhoneNumber(props.fromNumber()), body).create();
            if (message.getStatus() == Message.Status.FAILED || message.getStatus() == Message.Status.UNDELIVERED) {
                return SmsResult.failed("Twilio status " + message.getStatus() + " (code " + message.getErrorCode() + ")", false);
            }
            return SmsResult.ok(message.getSid());
        } catch (ApiConnectionException e) {
            log.warn("Twilio connection problem: {}", e.getMessage());
            return SmsResult.failed("Connection error: " + e.getMessage(), true);
        } catch (ApiException e) {
            int http = e.getStatusCode() == null ? 0 : e.getStatusCode();
            boolean retryable = http == 429 || http >= 500;   // 4xx (invalid number, opted out, ...) will not improve on retry
            return SmsResult.failed("Twilio error " + e.getCode() + ": " + e.getMessage(), retryable);
        } catch (RuntimeException e) {
            return SmsResult.failed("Unexpected error: " + e.getMessage(), true);
        }
    }

    @Override
    public String providerName() { return "TWILIO"; }
}
