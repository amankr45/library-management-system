package com.aman.LibraryManagementSystem.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    public static final String BEARER_AUTH_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI libraryManagementOpenAPI() {

        return new OpenAPI()
                .info(
                        new Info()
                                .title("Library Management System API")
                                .version("1.0.0")
                                .description(
                                        "REST API for managing books, members, "
                                                + "and book issue/return operations."
                                )
                                .license(
                                        new License()
                                                .name("MIT License")
                                )
                )
                .components(
                        new Components()
                                .addSecuritySchemes(
                                        BEARER_AUTH_SCHEME,
                                        new SecurityScheme()
                                                .name(BEARER_AUTH_SCHEME)
                                                .type(SecurityScheme.Type.HTTP)
                                                .scheme("bearer")
                                                .bearerFormat("JWT")
                                )
                )
                .addSecurityItem(
                        new SecurityRequirement()
                                .addList(BEARER_AUTH_SCHEME)
                );
    }
}