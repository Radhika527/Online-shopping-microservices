package com.shopping.order.client.feign;

import com.shopping.order.exception.ExternalServiceException;
import com.shopping.order.exception.InsufficientStockException;
import com.shopping.order.exception.ResourceNotFoundException;
import feign.Response;
import feign.codec.ErrorDecoder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FeignConfig {

    @Bean
    public ErrorDecoder feignErrorDecoder() {
        return new CustomErrorDecoder();
    }

    static class CustomErrorDecoder implements ErrorDecoder {

        @Override
        public Exception decode(String methodKey, Response response) {
            int status = response.status();
            return switch (status) {
                case 404 -> new ResourceNotFoundException("Requested resource not found via " + methodKey);
                case 409 -> new InsufficientStockException("Conflict reported by downstream service on " + methodKey);
                case 400 -> new IllegalArgumentException("Invalid request sent to downstream service on " + methodKey);
                default -> new ExternalServiceException(
                        "Downstream service call failed (" + status + ") on " + methodKey);
            };
        }
    }
}
