package com.kahvi.salon;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ReviewsIntegrationTest extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void clean() { jdbc.execute("TRUNCATE reviews"); }

    private String token() throws Exception {
        var res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"it-admin@kahvi.test\",\"password\":\"Integration-Test-Pass-1\"}")).andExpect(status().isOk()).andReturn();
        return "Bearer " + json.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    @Test
    void nothingIsPrefilledAndOnlyPublishedReviewsAreVisibleToThepublic() throws Exception {
        assertThat(json.readTree(mvc.perform(get("/api/reviews")).andReturn().getResponse().getContentAsString())).isEmpty();

        String t = token();
        mvc.perform(post("/api/admin/reviews").header("Authorization", t).contentType(MediaType.APPLICATION_JSON)
                .content("{\"authorName\":\"A. Customer\",\"rating\":5,\"text\":\"Great visit\",\"source\":\"Google\",\"published\":true}")).andExpect(status().isCreated());
        mvc.perform(post("/api/admin/reviews").header("Authorization", t).contentType(MediaType.APPLICATION_JSON)
                .content("{\"authorName\":\"Hidden\",\"rating\":4,\"text\":\"Not yet approved\",\"published\":false}")).andExpect(status().isCreated());

        JsonNode pub = json.readTree(mvc.perform(get("/api/reviews")).andReturn().getResponse().getContentAsString());
        assertThat(pub).hasSize(1);
        assertThat(pub.get(0).get("authorName").asText()).isEqualTo("A. Customer");
        assertThat(json.readTree(mvc.perform(get("/api/admin/reviews").header("Authorization", t)).andReturn().getResponse().getContentAsString())).hasSize(2);
    }

    @Test
    void managingReviewsRequiresAdminAndValidatesRatings() throws Exception {
        mvc.perform(post("/api/admin/reviews").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/reviews")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/admin/reviews").header("Authorization", token()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"authorName\":\"X\",\"rating\":9,\"text\":\"bad rating\",\"published\":true}")).andExpect(status().isBadRequest());
    }
}
