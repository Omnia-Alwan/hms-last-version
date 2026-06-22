package com.hospital.hms.config;

import com.paypal.base.rest.APIContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

@Configuration
public class KashierConfig {

    @Bean
    public RestTemplate restTemplate() {
        return new RestTemplate();
    }
}
