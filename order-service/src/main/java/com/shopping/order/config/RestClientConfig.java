package com.shopping.order.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
public class RestClientConfig {

    @Bean
    public RestClient userRestClient(
            @Value("${services.user.url:http://localhost:8082}") String baseUrl,
            @Value("${services.http.connect-timeout-ms:3000}") long connectTimeoutMs,
            @Value("${services.http.read-timeout-ms:5000}") long readTimeoutMs) {
        return buildClient(baseUrl, connectTimeoutMs, readTimeoutMs);
    }

    @Bean
    public RestClient productRestClient(
            @Value("${services.product.url:http://localhost:8081}") String baseUrl,
            @Value("${services.http.connect-timeout-ms:3000}") long connectTimeoutMs,
            @Value("${services.http.read-timeout-ms:5000}") long readTimeoutMs) {
        return buildClient(baseUrl, connectTimeoutMs, readTimeoutMs);
    }

    private RestClient buildClient(String baseUrl, long connectTimeoutMs, long readTimeoutMs) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }
}
