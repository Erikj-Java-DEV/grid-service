package com.erikj.grid.infrastructure.adapter.out.persistence.catalog;

import com.erikj.grid.domain.model.Product;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.commons.csv.DuplicateHeaderMode;

import java.io.IOException;
import java.io.Reader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.util.Arrays;
import java.util.Currency;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

final class ProductCsvReader {

    private static final Set<String> REQUIRED_HEADERS = Set.of(
            "id", "nombre", "descripcion", "contenido_multimedia", "precio");

    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .setDuplicateHeaderMode(DuplicateHeaderMode.DISALLOW)
            .get();

    private ProductCsvReader() {
    }

    static long read(Reader reader, Consumer<Product> sink) throws IOException {
        try (CSVParser parser = FORMAT.parse(reader)) {
            if (!Set.copyOf(parser.getHeaderNames()).containsAll(REQUIRED_HEADERS)) {
                throw new IllegalArgumentException("Missing required product CSV headers");
            }

            int headerCount = parser.getHeaderNames().size();
            long count = 0;
            for (CSVRecord record : parser) {
                Product product;
                try {
                    if (record.size() > headerCount) {
                        throw new IllegalArgumentException("Too many CSV fields");
                    }
                    product = toProduct(record);
                } catch (IllegalArgumentException | ArithmeticException exception) {
                    throw new IllegalArgumentException(
                            "Invalid product CSV record " + record.getRecordNumber()
                                    + ": " + exception.getMessage(), exception);
                }
                sink.accept(product);
                count++;
            }
            return count;
        }
    }

    private static Product toProduct(CSVRecord record) {
        return new Product(
                required(record, "id"),
                required(record, "nombre"),
                required(record, "descripcion"),
                parseMedia(required(record, "contenido_multimedia")),
                parsePrice(required(record, "precio")),
                parseCurrency(record));
    }

    private static String required(CSVRecord record, String column) {
        if (!record.isSet(column) || record.get(column).isBlank()) {
            throw new IllegalArgumentException("Missing required field: " + column);
        }
        return record.get(column).strip();
    }

    private static List<String> parseMedia(String value) {
        List<String> media = Arrays.stream(value.split("\\|", -1))
                .map(String::strip)
                .toList();
        for (String url : media) {
            if (url.isEmpty() || !URI.create(url).isAbsolute()) {
                throw new IllegalArgumentException("Invalid media URI: " + url);
            }
        }
        return media;
    }

    private static BigDecimal parsePrice(String value) {
        BigDecimal price = new BigDecimal(value).setScale(4, RoundingMode.UNNECESSARY);
        if (price.precision() > 19) {
            throw new IllegalArgumentException("Price exceeds supported precision");
        }
        return price;
    }

    private static String parseCurrency(CSVRecord record) {
        String currency = record.isMapped("moneda") && record.isSet("moneda")
                ? record.get("moneda").strip() : "";
        return Currency.getInstance(currency.isEmpty() ? "EUR" : currency).getCurrencyCode();
    }
}
