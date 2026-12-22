package com.dellivery.tms;

import java.net.http.HttpClient;
import jakarta.validation.Validator;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
public class TmsClientConfiguration {

    @Bean
    RestClient tmsRestClient(RestClient.Builder builder, TmsProperties properties, ObjectMapper objectMapper) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.getConnectTimeout())
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.getReadTimeout());

        return builder
            .messageConverters(converters -> {
                converters.removeIf(MappingJackson2HttpMessageConverter.class::isInstance);
                converters.add(0, new MappingJackson2HttpMessageConverter(objectMapper));
            })
            .baseUrl(properties.getBaseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    @Bean
    TmsRateLimiter tmsRateLimiter(TmsProperties properties) {
        return new TmsRateLimiter(properties.getMaxRequestsPerWindow(), properties.getRequestWindow());
    }

    @Bean
    TmsRetryPolicy tmsRetryPolicy(TmsProperties properties, TmsRateLimiter rateLimiter) {
        return new TmsRetryPolicy(properties, rateLimiter);
    }

    @Bean
    TmsClient tmsClient(RestClient tmsRestClient, TmsProperties properties,
            TmsRetryPolicy retryPolicy, Validator validator) {
        return new TmsClient(tmsRestClient, properties, retryPolicy, validator);
    }
}
