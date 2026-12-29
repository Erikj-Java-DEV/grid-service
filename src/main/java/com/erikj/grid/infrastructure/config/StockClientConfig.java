package com.erikj.grid.infrastructure.config;

import com.erikj.grid.application.port.out.StockPort;
import com.erikj.grid.infrastructure.adapter.out.stock.StockRestClientAdapter;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration(proxyBeanMethods = false)
public class StockClientConfig {

    @Bean(destroyMethod = "close")
    public HttpClient stockHttpClient(@Value("${stock.timeout}") Duration timeout) {
        return HttpClient.newBuilder()
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NEVER)
                .version(HttpClient.Version.HTTP_1_1)
                .build();
    }

    @Bean
    public StockPort stockPort(
            RestClient.Builder builder,
            ObjectMapper objectMapper,
            @Qualifier("stockHttpClient") HttpClient httpClient,
            @Value("${stock.base-url}") String baseUrl,
            @Value("${stock.timeout}") Duration timeout
    ) {
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(timeout);
        RestClient restClient = builder.baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
        return new StockRestClientAdapter(restClient, objectMapper);
    }
}
