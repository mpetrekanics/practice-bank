package com.example.bank.transfer;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Exercises the API end to end through the HTTP layer (MockMvc) against the real H2 database. */
@SpringBootTest
@AutoConfigureMockMvc
class TransferApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void transferUpdatesBothAccountsAndIsListed() throws Exception {
        long anna = createAccount("Anna Kovacs", "EUR", "1000.00");
        long bela = createAccount("Bela Nagy", "EUR", "0");

        transfer(anna, bela, "250.50")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.sourceAccountId").value(anna))
                .andExpect(jsonPath("$.targetAccountId").value(bela))
                .andExpect(jsonPath("$.amount").value(250.50))
                .andExpect(jsonPath("$.currency").value("EUR"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
        transfer(bela, anna, "0.50").andExpect(status().isCreated());

        mockMvc.perform(get("/api/accounts/{id}", anna))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(750.00));
        mockMvc.perform(get("/api/accounts/{id}", bela))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(250.00));

        mockMvc.perform(get("/api/accounts/{id}/transfers", anna))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].amount").value(0.50))
                .andExpect(jsonPath("$[1].amount").value(250.50));
    }

    @Test
    void insufficientBalanceReturns422AndChangesNothing() throws Exception {
        long source = createAccount("Source", "EUR", "10.00");
        long target = createAccount("Target", "EUR", "0");

        transfer(source, target, "10.01")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.error").value("Unprocessable Entity"))
                .andExpect(jsonPath("$.message").value("Insufficient balance on account " + source))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());

        mockMvc.perform(get("/api/accounts/{id}", source)).andExpect(jsonPath("$.balance").value(10.00));
        mockMvc.perform(get("/api/accounts/{id}", target)).andExpect(jsonPath("$.balance").value(0.00));
    }

    @Test
    void amountWithMoreThanTwoDecimalsReturns400() throws Exception {
        long source = createAccount("Source", "EUR", "10.00");
        long target = createAccount("Target", "EUR", "0");

        transfer(source, target, "1.005")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("amount")));
    }

    @Test
    void transferToUnknownAccountReturns404() throws Exception {
        long source = createAccount("Source", "EUR", "10.00");

        transfer(source, 999_999, "1.00")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Account 999999 not found"));
    }

    @Test
    void createAccountValidatesInput() throws Exception {
        mockMvc.perform(post("/api/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"ownerName": " ", "currency": "eur", "initialBalance": -1}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("ownerName")))
                .andExpect(jsonPath("$.message", containsString("currency")))
                .andExpect(jsonPath("$.message", containsString("initialBalance")));

        mockMvc.perform(post("/api/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"ownerName": "Anna", "currency": "ABC", "initialBalance": 1}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unknown currency code: ABC"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"XXX", "XTS", "XAU"})
    void createAccountRejectsIsoCodesThatAreNotMoney(String code) throws Exception {
        mockMvc.perform(post("/api/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"ownerName": "Anna", "currency": "%s", "initialBalance": 1}
                                """.formatted(code)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unknown currency code: " + code));
    }

    @ParameterizedTest
    @ValueSource(strings = {"EUR", "HUF", "USD"})
    void createAccountAcceptsRealCurrencies(String code) throws Exception {
        createAccount("Anna", code, "1");
    }

    @Test
    void unknownAccountReturns404() throws Exception {
        mockMvc.perform(get("/api/accounts/{id}", 999_999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
        mockMvc.perform(get("/api/accounts/{id}/transfers", 999_999))
                .andExpect(status().isNotFound());
    }

    private long createAccount(String owner, String currency, String initialBalance) throws Exception {
        String body = """
                {"ownerName": "%s", "currency": "%s", "initialBalance": %s}
                """.formatted(owner, currency, initialBalance);
        String response = mockMvc.perform(post("/api/accounts").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn().getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(response);
        return json.get("id").asLong();
    }

    private ResultActions transfer(long sourceId, long targetId, String amount) throws Exception {
        String body = """
                {"sourceAccountId": %d, "targetAccountId": %d, "amount": %s}
                """.formatted(sourceId, targetId, amount);
        return mockMvc.perform(post("/api/transfers").contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
