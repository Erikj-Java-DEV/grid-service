package com.erikj.grid.infrastructure.adapter.in.rest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class GridApiIntegrationTest {

    private static final String STOCK_PATH = "/stock/query";
    private static final String VALID_DEFINITION = """
            {"name":"New arrivals","columns":3,"slots":[{"candidateProductIds":["P001"]}]}
            """;
    private static final WireMockServer STOCK = new WireMockServer(options()
            .dynamicPort()
            .usingFilesUnderDirectory("wiremock")
            .globalTemplating(true));

    private final MockMvc mvc;
    private final ObjectMapper objectMapper;

    @Autowired
    GridApiIntegrationTest(MockMvc mvc, ObjectMapper objectMapper) {
        this.mvc = mvc;
        this.objectMapper = objectMapper;
    }

    @DynamicPropertySource
    static void configureStock(DynamicPropertyRegistry registry) {
        if (!STOCK.isRunning()) {
            STOCK.start();
        }
        registry.add("stock.base-url", STOCK::baseUrl);
    }

    @AfterAll
    static void stopStock() {
        STOCK.stop();
    }

    @BeforeEach
    void resetStock() {
        STOCK.resetAll();
    }

    @Test
    void createsReplacesAndRepeatsDefinitionWithoutQueryingStock() throws Exception {
        save("api-save-grid", VALID_DEFINITION)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("api-save-grid"))
                .andExpect(jsonPath("$.name").value("New arrivals"))
                .andExpect(jsonPath("$.columns").value(3))
                .andExpect(jsonPath("$.slots[0].candidateProductIds[0]").value("P001"))
                .andExpect(jsonPath("$.publication").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.updatedAt").isString());

        String replacement = """
                {"name":"Replacement","columns":1,"slots":[{"candidateProductIds":["P004","P002"]}]}
                """;
        for (int attempt = 0; attempt < 2; attempt++) {
            save("api-save-grid", replacement)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("Replacement"))
                    .andExpect(jsonPath("$.columns").value(1))
                    .andExpect(jsonPath("$.slots.length()").value(1))
                    .andExpect(jsonPath("$.slots[0].candidateProductIds[0]").value("P004"))
                    .andExpect(jsonPath("$.slots[0].candidateProductIds[1]").value("P002"));
        }
        verifyNoStock();
        mvc.perform(get("/grids/api-save-grid"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].product.id").value("P004"));
        verifyStock("""
                {"productIds":["P004","P002"]}
                """);
    }

    @Test
    void resolvesByPriorityAndUniquenessAndReturnsCompleteProduct() throws Exception {
        save("api-priority", """
                {"name":"Priority","columns":3,"slots":[
                  {"candidateProductIds":["P003","P004"]},
                  {"candidateProductIds":["P004"]},
                  {"candidateProductIds":["P001","P002"]},
                  {"candidateProductIds":["P001"]}]}
                """).andExpect(status().isCreated());
        verifyNoStock();

        byte[] response = mvc.perform(get("/grids/api-priority"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("api-priority"))
                .andExpect(jsonPath("$.name").value("Priority"))
                .andExpect(jsonPath("$.columns").value(3))
                .andExpect(jsonPath("$.resolvedAt").isString())
                .andExpect(jsonPath("$.unresolvedSlots").value(2))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].slotIndex").value(0))
                .andExpect(jsonPath("$.items[0].candidateIndex").value(1))
                .andExpect(jsonPath("$.items[0].availability").value("IN_STOCK"))
                .andExpect(jsonPath("$.items[0].product.id").value("P004"))
                .andExpect(jsonPath("$.items[0].product.name").isString())
                .andExpect(jsonPath("$.items[0].product.description").isNotEmpty())
                .andExpect(jsonPath("$.items[0].product.media[0]")
                        .value("https://example.com/placeholder/catalogo/P004/1.jpg"))
                .andExpect(jsonPath("$.items[0].product.price").value(39.95))
                .andExpect(jsonPath("$.items[0].product.currency").value("EUR"))
                .andExpect(jsonPath("$.items[1].slotIndex").value(2))
                .andExpect(jsonPath("$.items[1].candidateIndex").value(0))
                .andExpect(jsonPath("$.items[1].product.id").value("P001"))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(objectMapper.readTree(response).at("/items/0/product/name").asText())
                .isEqualTo("Pantalón wide leg tiro alto");
        verifyStock("""
                {"productIds":["P003","P004","P001","P002"]}
                """);
    }

    @Test
    void preventsCachingResolvedAndMissingGrids() throws Exception {
        mvc.perform(get("/grids/api-cache-policy"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("Cache-Control", "no-store"));
        verifyNoStock();

        save("api-cache-policy", VALID_DEFINITION).andExpect(status().isCreated());
        mvc.perform(get("/grids/api-cache-policy"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.items[0].product.id").value("P001"));
        verifyStock("""
                {"productIds":["P001"]}
                """);
    }

    @Test
    void returnsEmptyItemsWhenNoCandidateIsAvailable() throws Exception {
        save("api-empty-result", definitionFor("P003")).andExpect(status().isCreated());
        mvc.perform(get("/grids/api-empty-result"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unresolvedSlots").value(1))
                .andExpect(jsonPath("$.items").isEmpty());
        verifyStock("""
                {"productIds":["P003"]}
                """);
    }

    @Test
    void degradesAllCandidatesOnOriginal503Mapping() throws Exception {
        save("api-stock-error", """
                {"name":"Fallback","columns":2,"slots":[
                  {"candidateProductIds":["P003","P029"]},
                  {"candidateProductIds":["P003"]},
                  {"candidateProductIds":["P029"]}]}
                """).andExpect(status().isCreated());
        mvc.perform(get("/grids/api-stock-error"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unresolvedSlots").value(1))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].product.id").value("P003"))
                .andExpect(jsonPath("$.items[0].availability").value("UNKNOWN"))
                .andExpect(jsonPath("$.items[1].slotIndex").value(2))
                .andExpect(jsonPath("$.items[1].availability").value("UNKNOWN"));
        verifyStock("""
                {"productIds":["P003","P029"]}
                """);
    }

    @Test
    void degradesWhenOriginalSlowMappingExceedsTimeout() throws Exception {
        save("api-stock-timeout", definitionFor("P030")).andExpect(status().isCreated());
        mvc.perform(get("/grids/api-stock-timeout"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unresolvedSlots").value(0))
                .andExpect(jsonPath("$.items[0].product.id").value("P030"))
                .andExpect(jsonPath("$.items[0].availability").value("UNKNOWN"));
        // WireMock may complete its journal entry after the client has timed out.
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> verifyStock("""
                {"productIds":["P030"]}
                """));
    }

    @Test
    void distinguishesMissingAndUnpublishedBeforeCallingStock() throws Exception {
        mvc.perform(get("/grids/api-not-found"))
                .andExpect(status().isNotFound())
                .andExpect(content().json("""
                        {"info":"Grid not found"}
                        """, JsonCompareMode.STRICT));
        save("api-window", """
                {"name":"Scheduled","columns":1,"slots":[{"candidateProductIds":["P001"]}],
                 "publication":{"from":"2090-01-01T00:00:00+01:00","to":"2090-02-01T00:00:00+01:00"}}
                """).andExpect(status().isCreated());
        mvc.perform(get("/grids/api-window").param("at", "2089-12-31T22:59:59Z"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.info").value("Grid not published at the requested time"));
        mvc.perform(get("/grids/api-window").param("at", "2090-02-01T00:00:00+01:00"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.info").value("Grid not published at the requested time"));
        mvc.perform(get("/grids/api-window"))
                .andExpect(status().isNotFound());
        verifyNoStock();

        Instant before = Instant.now();
        String json = mvc.perform(get("/grids/api-window").param("at", "2089-12-31T23:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].availability").value("IN_STOCK"))
                .andReturn().getResponse().getContentAsString();
        JsonNode response = objectMapper.readTree(json);
        assertThat(Instant.parse(response.path("resolvedAt").asText())).isBetween(before, Instant.now());
        verifyStock("""
                {"productIds":["P001"]}
                """);
    }

    @Test
    void preservesOpenPublicationAndOmittedBounds() throws Exception {
        save("api-open-window", """
                {"name":"Open","columns":1,"slots":[{"candidateProductIds":["P001"]}],
                 "publication":{}}
                """).andExpect(status().isCreated())
                .andExpect(jsonPath("$.publication").isMap())
                .andExpect(jsonPath("$.publication.from").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.publication.to").doesNotHaveJsonPath());
        save("api-one-bound", """
                {"name":"Open","columns":1,"slots":[{"candidateProductIds":["P001"]}],
                 "publication":{"to":"2090-02-01T00:00:00+01:00"}}
                """).andExpect(status().isCreated())
                .andExpect(jsonPath("$.publication.from").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.publication.to").isString());
        verifyNoStock();
    }

    @Test
    void rejectsUnknownProductsInDistinctFirstAppearanceOrder() throws Exception {
        save("api-unknown", """
                {"name":"Unknown","columns":2,"slots":[
                  {"candidateProductIds":["P999","P001","P998"]},
                  {"candidateProductIds":["P999"]}]}
                """).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.info").value("Unknown product ids: P999, P998"));
        mvc.perform(get("/grids/api-unknown")).andExpect(status().isNotFound());
        verifyNoStock();
    }

    @Test
    void rejectsEqualPublicationInstantsAsInconsistent() throws Exception {
        save("api-invalid-window", """
                {"name":"Invalid","columns":1,"slots":[{"candidateProductIds":["P001"]}],
                 "publication":{"from":"2090-01-01T01:00:00+01:00","to":"2090-01-01T00:00:00Z"}}
                """).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.info").value("publication.from must be before publication.to"));
        verifyNoStock();
    }

    @Test
    void failedReplacementLeavesPreviousDefinitionIntact() throws Exception {
        save("api-atomic-replacement", VALID_DEFINITION).andExpect(status().isCreated());
        save("api-atomic-replacement", definitionFor("P999")).andExpect(status().isUnprocessableEntity());
        verifyNoStock();
        mvc.perform(get("/grids/api-atomic-replacement"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("New arrivals"))
                .andExpect(jsonPath("$.items[0].product.id").value("P001"));
        verifyStock("""
                {"productIds":["P001"]}
                """);
    }

    @Test
    void consultsCurrentStockOnEveryGet() throws Exception {
        save("api-current-stock", VALID_DEFINITION).andExpect(status().isCreated());
        mvc.perform(get("/grids/api-current-stock"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].product.id").value("P001"));
        STOCK.stubFor(post(urlEqualTo(STOCK_PATH)).atPriority(1)
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("""
                                {"items":[{"productId":"P001","available":false}]}
                                """)));
        mvc.perform(get("/grids/api-current-stock"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unresolvedSlots").value(1))
                .andExpect(jsonPath("$.items").isEmpty());
        STOCK.verify(2, postRequestedFor(urlEqualTo(STOCK_PATH)));
    }

    @Test
    void rejectsUnexpectedStockResponseAsBadGateway() throws Exception {
        save("api-bad-gateway", VALID_DEFINITION).andExpect(status().isCreated());
        STOCK.stubFor(post(urlEqualTo(STOCK_PATH)).atPriority(1)
                .willReturn(aResponse().withStatus(400)));
        mvc.perform(get("/grids/api-bad-gateway"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.info").value("Invalid stock service response"));
        verifyStock("""
                {"productIds":["P001"]}
                """);
    }

    @Test
    void rejectsIncompleteStockResponseAsBadGateway() throws Exception {
        save("api-incomplete-stock", """
                {"name":"Incomplete stock","columns":1,"slots":[{"candidateProductIds":["P001","P002"]}]}
                """).andExpect(status().isCreated());
        verifyNoStock();
        STOCK.stubFor(post(urlEqualTo(STOCK_PATH)).atPriority(1)
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {"items":[{"productId":"P001","available":true}]}
                                """)));
        mvc.perform(get("/grids/api-incomplete-stock"))
                .andExpect(status().isBadGateway())
                .andExpect(content().json("""
                        {"info":"Invalid stock service response"}
                        """, JsonCompareMode.STRICT));
        verifyStock("""
                {"productIds":["P001","P002"]}
                """);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}", "null", "[]", "{invalid", "",
            "{\"name\":123,\"columns\":1,\"slots\":[{\"candidateProductIds\":[\"P001\"]}]}",
            "{\"name\":\"\",\"columns\":1,\"slots\":[{\"candidateProductIds\":[\"P001\"]}]}",
            "{\"name\":\"N\",\"columns\":\"1\",\"slots\":[{\"candidateProductIds\":[\"P001\"]}]}",
            "{\"name\":\"N\",\"columns\":1.5,\"slots\":[{\"candidateProductIds\":[\"P001\"]}]}",
            "{\"name\":\"N\",\"columns\":5,\"slots\":[{\"candidateProductIds\":[\"P001\"]}]}",
            "{\"name\":\"N\",\"columns\":null,\"slots\":[{\"candidateProductIds\":[\"P001\"]}]}",
            "{\"name\":\"N\",\"columns\":1,\"slots\":[]}",
            "{\"name\":\"N\",\"columns\":1,\"slots\":[null]}",
            "{\"name\":\"N\",\"columns\":1,\"slots\":[{\"candidateProductIds\":[]}]}",
            "{\"name\":\"N\",\"columns\":1,\"slots\":[{\"candidateProductIds\":[\"P001\",\"P001\"]}]}",
            "{\"name\":\"N\",\"columns\":1,\"slots\":[{\"candidateProductIds\":[1]}]}",
            "{\"name\":\"N\",\"columns\":1,\"slots\":[{\"candidateProductIds\":[null]}]}",
            "{\"name\":\"N\",\"columns\":1,\"slots\":[{\"candidateProductIds\":[\"P001\"]}],\"publication\":null}",
            "{\"name\":\"N\",\"columns\":1,\"slots\":[{\"candidateProductIds\":[\"P001\"]}],\"publication\":{\"from\":null}}",
            "{\"name\":\"N\",\"columns\":1,\"slots\":[{\"candidateProductIds\":[\"P001\"]}],\"publication\":{\"from\":\"2090-01-01T00:00:00\"}}",
            "{\"name\":\"N\",\"columns\":1,\"columns\":2,\"slots\":[{\"candidateProductIds\":[\"P001\"]}]}",
            "{\"name\":\"N\",\"columns\":1,\"slots\":[{\"candidateProductIds\":[\"P001\"]}]} {}"
    })
    void rejectsInvalidJsonAndSchema(String body) throws Exception {
        save("api-invalid-body", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.info").isNotEmpty());
        verifyNoStock();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "2090-01-01T00:00:00", "2090-02-30T00:00:00Z", "not-a-date", "2090-01-01"})
    void rejectsInvalidAt(String at) throws Exception {
        mvc.perform(get("/grids/api-invalid-at").param("at", at))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.info").isNotEmpty());
        verifyNoStock();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ABCD", "ab", "with_underscore"})
    void rejectsInvalidGridIdForBothOperations(String gridId) throws Exception {
        save(gridId, VALID_DEFINITION).andExpect(status().isBadRequest());
        mvc.perform(get("/grids/{gridId}", gridId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.info").value("Invalid gridId"));
        verifyNoStock();
    }

    private ResultActions save(String gridId, String definition) throws Exception {
        return mvc.perform(put("/grids/{gridId}", gridId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(definition));
    }

    private static String definitionFor(String productId) {
        return """
                {"name":"Single product","columns":1,"slots":[{"candidateProductIds":["%s"]}]}
                """.formatted(productId);
    }

    private void verifyNoStock() {
        STOCK.verify(0, postRequestedFor(urlEqualTo(STOCK_PATH)));
    }

    private void verifyStock(String requestBody) {
        STOCK.verify(1, postRequestedFor(urlEqualTo(STOCK_PATH)));
        STOCK.verify(1, postRequestedFor(urlEqualTo(STOCK_PATH)).withRequestBody(equalToJson(requestBody)));
    }
}
