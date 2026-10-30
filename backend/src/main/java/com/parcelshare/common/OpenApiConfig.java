package com.parcelshare.common;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Interactive API documentation at /swagger-ui.html (JSON at /v3/api-docs). Use "Authorize" with a token from POST /auth/login. */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI parcelShareApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("ParcelShare API")
                        .version("1.0")
                        .description("Peer-to-peer parcel sharing: trips, parcels, matching, bookings with a code-based handover, "
                                + "held payments, a tamper-evident custody log, chat, reviews and disputes.")
                        .contact(new Contact().name("ParcelShare")))
                .components(new Components().addSecuritySchemes("bearer",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearer"));
    }
}
