package com.kahvi.salon;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kahvi.salon.security.GoogleTokenVerifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The Google ID-token check itself is stubbed (it calls Google); this verifies what the app does with a verified identity. */
class GoogleLoginIntegrationTest extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean GoogleTokenVerifier verifier;

    @BeforeEach
    void clean() { jdbc.execute("DELETE FROM users WHERE role = 'CUSTOMER'"); }

    private int google(String token) throws Exception {
        return mvc.perform(post("/api/auth/google").contentType(MediaType.APPLICATION_JSON).content("{\"credential\":\"" + token + "\"}")).andReturn().getResponse().getStatus();
    }

    @Test
    void invalidGoogleTokenIsRejected() throws Exception {
        when(verifier.verify(anyString())).thenReturn(Optional.empty());
        assertThat(google("forged")).isEqualTo(401);
    }

    @Test
    void verifiedGoogleIdentityCreatesACustomerAndLogsThemInAgain() throws Exception {
        when(verifier.verify("good")).thenReturn(Optional.of(new GoogleTokenVerifier.GoogleIdentity("gina@example.com", "Gina Google")));
        var res = mvc.perform(post("/api/auth/google").contentType(MediaType.APPLICATION_JSON).content("{\"credential\":\"good\"}")).andExpect(status().isOk()).andReturn();
        JsonNode body = json.readTree(res.getResponse().getContentAsString());
        assertThat(body.get("user").get("role").asText()).isEqualTo("CUSTOMER");
        assertThat(body.get("user").get("fullName").asText()).isEqualTo("Gina Google");
        assertThat(google("good")).isEqualTo(200);   // second time: same account
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE email = 'gina@example.com'", Integer.class)).isEqualTo(1);

        // the new account can add its phone number and then sees its (empty) bookings
        String token = "Bearer " + body.get("token").asText();
        mvc.perform(put("/api/me/phone").header("Authorization", token).contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"6305550501\"}")).andExpect(status().isOk());
        mvc.perform(get("/api/me/appointments").header("Authorization", token)).andExpect(status().isOk());
    }

    @Test
    void googleSignInCanNeverTakeOverAnAdminAccount() throws Exception {
        when(verifier.verify("evil")).thenReturn(Optional.of(new GoogleTokenVerifier.GoogleIdentity("it-admin@kahvi.test", "Not Admin")));
        assertThat(google("evil")).isEqualTo(401);
    }
}
