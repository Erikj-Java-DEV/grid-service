package com.erikj.grid.infrastructure.adapter.out.stock;

import com.erikj.grid.application.exception.StockServiceException;
import com.erikj.grid.application.port.out.StockPort;
import com.erikj.grid.domain.model.StockAvailability;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class StockRestClientAdapter implements StockPort {

    private static final Logger LOGGER = LoggerFactory.getLogger(StockRestClientAdapter.class);
    private static final String STOCK_QUERY_PATH = "/stock/query";

    private final RestClient restClient;
    private final ObjectReader responseReader;

    public StockRestClientAdapter(RestClient restClient, ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.responseReader = objectMapper.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    }

    @Override
    public Map<String, StockAvailability> queryStock(List<String> productIds) {
        List<String> distinctIds = List.copyOf(new LinkedHashSet<>(productIds));
        if (distinctIds.isEmpty()) {
            return Map.of();
        }

        try {
            return restClient.post()
                    .uri(STOCK_QUERY_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(Map.of("productIds", distinctIds))
                    .exchange((request, response) -> handleResponse(response, distinctIds));
        } catch (ResourceAccessException exception) {
            if (Thread.currentThread().isInterrupted()) {
                throw new StockServiceException("Stock query interrupted", exception);
            }
            LOGGER.warn("Stock query failed for {} products ({}); using UNKNOWN availability",
                    distinctIds.size(), exception.getClass().getSimpleName());
            return unknownAvailability(distinctIds);
        }
    }

    private Map<String, StockAvailability> handleResponse(
            ClientHttpResponse response,
            List<String> productIds
    ) throws IOException {
        HttpStatusCode status = response.getStatusCode();
        if (status.is5xxServerError()) {
            LOGGER.warn("Stock service returned HTTP {} for {} products; using UNKNOWN availability",
                    status.value(), productIds.size());
            return unknownAvailability(productIds);
        }
        if (status.value() != 200) {
            throw new StockServiceException("Unexpected stock service status: " + status.value());
        }

        // Read the transport separately from JSON parsing so that connection failures
        // during body transfer are not mistaken for invalid upstream JSON.
        byte[] body = response.getBody().readAllBytes();
        return decodeResponse(body, productIds);
    }

    private Map<String, StockAvailability> decodeResponse(byte[] body, List<String> productIds) {
        JsonNode root;
        try {
            root = responseReader.readTree(body);
        } catch (IOException exception) {
            throw new StockServiceException("Invalid stock service response", exception);
        }

        if (root == null || !root.path("items").isArray()) {
            throw new StockServiceException("Invalid stock service response: expected items array");
        }

        Map<String, StockAvailability> availability = new LinkedHashMap<>();
        productIds.forEach(id -> availability.put(id, StockAvailability.OUT_OF_STOCK));
        Set<String> seen = new HashSet<>();

        for (JsonNode item : root.path("items")) {
            JsonNode id = item.path("productId");
            JsonNode available = item.path("available");
            if (!id.isTextual() || !available.isBoolean()) {
                throw new StockServiceException("Invalid stock service response: invalid item");
            }

            String productId = id.textValue();
            if (!availability.containsKey(productId)) {
                continue;
            }
            if (!seen.add(productId)) {
                throw new StockServiceException("Invalid stock service response: duplicate product id");
            }
            availability.put(productId, available.booleanValue()
                    ? StockAvailability.IN_STOCK
                    : StockAvailability.OUT_OF_STOCK);
        }

        if (seen.size() != productIds.size()) {
            throw new StockServiceException("Invalid stock service response: missing requested product id");
        }

        return Map.copyOf(availability);
    }

    private Map<String, StockAvailability> unknownAvailability(List<String> productIds) {
        Map<String, StockAvailability> result = new LinkedHashMap<>();
        productIds.forEach(id -> result.put(id, StockAvailability.UNKNOWN));
        return Map.copyOf(result);
    }
}
