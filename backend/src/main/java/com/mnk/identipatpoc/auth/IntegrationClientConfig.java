package com.mnk.identipatpoc.auth;

import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

@Configuration
public class IntegrationClientConfig {
    @Bean
    RestTemplate integrationRestTemplate(RestTemplateBuilder builder) {
        return builder.build();
    }
}
