package com.erikj.grid.infrastructure.adapter.out.stock;

import com.erikj.grid.application.exception.StockServiceException;
import com.erikj.grid.application.port.out.StockPort;
import com.erikj.grid.domain.model.StockAvailability;
import com.erikj.grid.infrastructure.config.StockClientConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertTimeout;

class StockRestClientAdapterIntegrationTest {

    private static final String STOCK_QUERY_PATH = "/stock/query";
    private static final Duration STOCK_TIMEOUT = Duration.ofSeconds(1);
    private static final StockClientConfig CONFIG = new StockClientConfig();
    private static final WireMockServer SERVER = new WireMockServer(options()
            .dynamicPort()
            .usingFilesUnderDirectory("wiremock")
            .globalTemplating(true));
    private static HttpClient httpClient;
    private static StockPort stock;

    @BeforeAll
    static void startServer() {
        SERVER.start();
        httpClient = CONFIG.stockHttpClient(STOCK_TIMEOUT);
        stock = createStockPort(SERVER.baseUrl());
    }

    @AfterAll
    static void stopServer() {
        try {
            SERVER.stop();
        } finally {
            if (httpClient != null) {
                httpClient.close();
            }
        }
    }

    @BeforeEach
    void resetServer() {
        SERVER.resetAll();
    }

    @Test
    void queriesDistinctIdsInFirstAppearanceOrderUsingOneRequest() {
        Map<String, StockAvailability> result = stock.queryStock(List.of("P004", "P003", "P004", "P999"));

        assertThat(result).containsExactlyInAnyOrderEntriesOf(Map.of(
                "P004", StockAvailability.IN_STOCK,
                "P003", StockAvailability.OUT_OF_STOCK,
                "P999", StockAvailability.OUT_OF_STOCK));
        SERVER.verify(1, postRequestedFor(urlEqualTo(STOCK_QUERY_PATH)));
        SERVER.verify(1, postRequestedFor(urlEqualTo(STOCK_QUERY_PATH))
                .withRequestBody(equalToJson("""
                        {"productIds":["P004","P003","P999"]}
                        """)));
    }

    @Test
    void usesProductIdsRatherThanResponseOrder() {
        stubResponse(200, """
                {"items":[{"productId":"P002","available":false},{"productId":"P001","available":true}]}
                """);

        assertThat(stock.queryStock(List.of("P001", "P002")))
                .containsExactlyInAnyOrderEntriesOf(Map.of(
                        "P001", StockAvailability.IN_STOCK,
                        "P002", StockAvailability.OUT_OF_STOCK));
    }

    @Test
    void degradesAllProductsOnOriginal503Mapping() {
        assertThat(stock.queryStock(List.of("P003", "P029", "P001")))
                .containsExactlyInAnyOrderEntriesOf(Map.of(
                        "P003", StockAvailability.UNKNOWN,
                        "P029", StockAvailability.UNKNOWN,
                        "P001", StockAvailability.UNKNOWN));
        SERVER.verify(1, postRequestedFor(urlEqualTo(STOCK_QUERY_PATH)));
    }

    @Test
    void degradesAllProductsOnOtherServerErrors() {
        stubResponse(500, "Internal server error");

        assertThat(stock.queryStock(List.of("P001", "P003")))
                .containsExactlyInAnyOrderEntriesOf(Map.of(
                        "P001", StockAvailability.UNKNOWN,
                        "P003", StockAvailability.UNKNOWN));
        SERVER.verify(1, postRequestedFor(urlEqualTo(STOCK_QUERY_PATH)));
    }

    @Test
    void timesOutBeforeOriginalThreeSecondDelayAndDoesNotRetry() {
        Map<String, StockAvailability> result = assertTimeout(Duration.ofMillis(2500),
                () -> stock.queryStock(List.of("P003", "P030")));

        assertThat(result).containsExactlyInAnyOrderEntriesOf(Map.of(
                "P003", StockAvailability.UNKNOWN,
                "P030", StockAvailability.UNKNOWN));
        // Request journal registration can occur when the delayed response completes.
        // Wait for that server-side event, not for another client request.
        awaitSingleStockRequest();
    }

    @Test
    void timesOutWhileReadingPartialResponseBodyAndDoesNotRetry() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AtomicInteger requests = new AtomicInteger();
        AtomicBoolean firstChunkSent = new AtomicBoolean();
        byte[] firstChunk = "{\"items\":[".getBytes(StandardCharsets.UTF_8);
        byte[] lastChunk = """
                {"productId":"P001","available":true},
                {"productId":"P002","available":false}]}
                """.getBytes(StandardCharsets.UTF_8);
        server.createContext(STOCK_QUERY_PATH, exchange -> {
            requests.incrementAndGet();
            try (exchange) {
                exchange.getRequestBody().transferTo(OutputStream.nullOutputStream());
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, firstChunk.length + lastChunk.length);
                OutputStream body = exchange.getResponseBody();
                body.write(firstChunk);
                body.flush();
                firstChunkSent.set(true);
                try {
                    Thread.sleep(Duration.ofSeconds(3));
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    return;
                }
                body.write(lastChunk);
            }
        });
        server.start();
        try {
            StockPort slowStock = createStockPort("http://127.0.0.1:" + server.getAddress().getPort());
            Map<String, StockAvailability> result = assertTimeout(Duration.ofMillis(2500),
                    () -> slowStock.queryStock(List.of("P001", "P002")));

            assertThat(firstChunkSent).isTrue();
            assertThat(result).containsExactlyInAnyOrderEntriesOf(Map.of(
                    "P001", StockAvailability.UNKNOWN,
                    "P002", StockAvailability.UNKNOWN));
            assertThat(requests).hasValue(1);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void degradesAllProductsWhenConnectionIsRefused() throws IOException {
        int unusedPort;
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            unusedPort = socket.getLocalPort();
        }
        StockPort unavailableStock = createStockPort("http://127.0.0.1:" + unusedPort);

        assertThat(unavailableStock.queryStock(List.of("P001", "P003")))
                .containsExactlyInAnyOrderEntriesOf(Map.of(
                        "P001", StockAvailability.UNKNOWN,
                        "P003", StockAvailability.UNKNOWN));
    }

    @Test
    void ignoresUnrequestedIdsWhenAllRequestedIdsArePresent() {
        stubResponse(200, """
                {"items":[{"productId":"P001","available":true},
                          {"productId":"P002","available":false},
                          {"productId":"P999","available":true}]}
                """);

        assertThat(stock.queryStock(List.of("P001", "P002")))
                .containsExactlyInAnyOrderEntriesOf(Map.of(
                        "P001", StockAvailability.IN_STOCK,
                        "P002", StockAvailability.OUT_OF_STOCK));
        SERVER.verify(1, postRequestedFor(urlEqualTo(STOCK_QUERY_PATH)));
    }

    @Test
    void rejectsResponsesMissingRequestedIds() {
        stubResponse(200, """
                {"items":[{"productId":"P001","available":true}]}
                """);

        assertThatThrownBy(() -> stock.queryStock(List.of("P001", "P002")))
                .isInstanceOf(StockServiceException.class)
                .hasMessage("Invalid stock service response: missing requested product id");
        SERVER.verify(1, postRequestedFor(urlEqualTo(STOCK_QUERY_PATH)));
    }

    @Test
    void rejectsClientErrorsInsteadOfAssumingAvailability() {
        stubResponse(400, "{}");

        assertThatThrownBy(() -> stock.queryStock(List.of("P001")))
                .isInstanceOf(StockServiceException.class)
                .hasMessage("Unexpected stock service status: 400");
        SERVER.verify(1, postRequestedFor(urlEqualTo(STOCK_QUERY_PATH)));
    }

    @Test
    void rejectsMalformedJson() {
        stubResponse(200, "{invalid JSON");

        assertThatThrownBy(() -> stock.queryStock(List.of("P001")))
                .isInstanceOf(StockServiceException.class)
                .hasMessage("Invalid stock service response");
    }

    @Test
    void rejectsMissingItemsArray() {
        stubResponse(200, "{}");

        assertThatThrownBy(() -> stock.queryStock(List.of("P001")))
                .isInstanceOf(StockServiceException.class)
                .hasMessage("Invalid stock service response: expected items array");
    }

    @Test
    void rejectsNonBooleanAvailability() {
        stubResponse(200, """
                {"items":[{"productId":"P001","available":"true"}]}
                """);

        assertThatThrownBy(() -> stock.queryStock(List.of("P001")))
                .isInstanceOf(StockServiceException.class)
                .hasMessage("Invalid stock service response: invalid item");
    }

    @Test
    void rejectsDuplicateRequestedIdsInResponse() {
        stubResponse(200, """
                {"items":[{"productId":"P001","available":true},{"productId":"P001","available":false}]}
                """);

        assertThatThrownBy(() -> stock.queryStock(List.of("P001")))
                .isInstanceOf(StockServiceException.class)
                .hasMessage("Invalid stock service response: duplicate product id");
    }

    @Test
    void doesNotCallStockForAnEmptyList() {
        assertThat(stock.queryStock(List.of())).isEmpty();
        SERVER.verify(0, postRequestedFor(urlEqualTo(STOCK_QUERY_PATH)));
    }

    private static StockPort createStockPort(String baseUrl) {
        return CONFIG.stockPort(RestClient.builder(), new ObjectMapper(), httpClient, baseUrl, STOCK_TIMEOUT);
    }

    private void stubResponse(int status, String body) {
        SERVER.stubFor(post(urlEqualTo(STOCK_QUERY_PATH)).atPriority(1)
                .willReturn(aResponse()
                        .withStatus(status)
                        .withHeader("Content-Type", "application/json")
                        .withBody(body)));
    }

    private void awaitSingleStockRequest() {
        await()
                .atMost(Duration.ofSeconds(4))
                .untilAsserted(() -> SERVER.verify(1, postRequestedFor(urlEqualTo(STOCK_QUERY_PATH))));
    }
}
