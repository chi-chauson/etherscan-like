package com.indexer.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
            .info(new Info()
                .title("Blockchain Indexer API")
                .description(
                    "Etherscan-equivalent REST API. " +
                    "Backed by Oracle DB (point lookups) and Kafka distribution bus. " +
                    "EVM-first; UTXO and Solana contexts are stub/scaffolded."
                )
                .version("v1")
                .contact(new Contact().name("Indexer Team")));
    }
}
