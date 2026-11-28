package com.kahvi.salon;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CronEndpointIntegrationTest extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;

    @Test
    void rejectsMissingOrWrongSecretAndAcceptsTheRightOne() throws Exception {
        mvc.perform(get("/api/internal/cron/sms")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/internal/cron/sms").header("Authorization", "Bearer nope")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/internal/cron/sms").header("Authorization", "Bearer test-cron-secret"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reminders").isNumber()).andExpect(jsonPath("$.retried").isNumber());
    }
}
