package com.aman.LibraryManagementSystem.config;

import com.aman.LibraryManagementSystem.controller.AuthController;
import com.aman.LibraryManagementSystem.dto.request.GoogleLoginRequest;
import com.aman.LibraryManagementSystem.dto.request.LoginRequest;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;

class OpenApiConfigTest {

    @Test
    void shouldRegisterBearerJwtSecuritySchemeAndGlobalRequirement() {
        OpenApiConfig config = new OpenApiConfig();

        OpenAPI openAPI = config.libraryManagementOpenAPI();

        assertNotNull(openAPI.getComponents());
        assertNotNull(openAPI.getComponents().getSecuritySchemes());

        SecurityScheme scheme = openAPI.getComponents()
                .getSecuritySchemes()
                .get(OpenApiConfig.BEARER_AUTH_SCHEME);

        assertNotNull(scheme);
        assertEquals(SecurityScheme.Type.HTTP, scheme.getType());
        assertEquals("bearer", scheme.getScheme());
        assertEquals("JWT", scheme.getBearerFormat());

        assertNotNull(openAPI.getSecurity());
        assertTrue(
                openAPI.getSecurity().stream()
                        .anyMatch(req -> req.containsKey(OpenApiConfig.BEARER_AUTH_SCHEME))
        );
    }

    @Test
    void shouldMarkAuthEndpointsWithEmptySecurityRequirements() throws NoSuchMethodException {
        Method loginMethod = AuthController.class.getMethod("login", LoginRequest.class);
        Method googleLoginMethod = AuthController.class.getMethod("googleLogin", GoogleLoginRequest.class);

        SecurityRequirements loginAnnotation =
                loginMethod.getAnnotation(SecurityRequirements.class);
        SecurityRequirements googleAnnotation =
                googleLoginMethod.getAnnotation(SecurityRequirements.class);

        assertNotNull(loginAnnotation);
        assertEquals(0, loginAnnotation.value().length);

        assertNotNull(googleAnnotation);
        assertEquals(0, googleAnnotation.value().length);
    }
}
