package com.kahvi.salon;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatIntegrationTest extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private JsonNode ask(String message) throws Exception {
        String body = json.writeValueAsString(java.util.Map.of("message", message));
        var res = mvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk()).andReturn();
        return json.readTree(res.getResponse().getContentAsString());
    }

    @Test
    void answersFromRealServiceDataWithoutLoginAndNeverInventsPrices() throws Exception {
        JsonNode nails = ask("what nail services do you have?");
        assertThat(nails.get("reply").asText()).contains("Nails").contains("Gel Manicure");
        assertThat(nails.get("ai").asBoolean()).isFalse();

        JsonNode price = ask("how much does it cost?");
        // every "$" amount in the answer must be a price that really exists in the catalog; with no prices set it says so
        JsonNode services = json.readTree(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/services"))
                .andReturn().getResponse().getContentAsString());
        java.util.List<String> real = new java.util.ArrayList<>();
        services.forEach(s -> { if (!s.get("price").isNull()) real.add("$" + s.get("price").decimalValue().stripTrailingZeros().toPlainString()); });
        String reply = price.get("reply").asText();
        if (real.isEmpty()) assertThat(reply).containsIgnoringCase("not listed online").doesNotContain("$");
        else java.util.regex.Pattern.compile("\\$\\d+(\\.\\d+)?").matcher(reply).results().forEach(mr -> assertThat(real).contains(mr.group()));
        assertThat(price.get("suggestions").get(0).get("link").asText()).startsWith("/");
    }

    @Test
    void rejectsEmptyOrOversizedMessages() throws Exception {
        mvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"\"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"" + "x".repeat(600) + "\"}")).andExpect(status().isBadRequest());
    }
}
