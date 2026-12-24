package com.aman.LibraryManagementSystem.config;

import com.aman.LibraryManagementSystem.controller.BookController;
import com.aman.LibraryManagementSystem.security.CustomUserDetailsService;
import com.aman.LibraryManagementSystem.service.BookService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(BookController.class)
@Import(SecurityConfig.class)
@ActiveProfiles("docker")
@TestPropertySource(properties = {
        "jwt.secret=dGVzdC1qd3Qtc2VjcmV0LWZvci10ZXN0aW5nLW9ubHk="
})
class SwaggerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private Environment environment;

    @MockitoBean
    private BookService bookService;

    @MockitoBean
    private CustomUserDetailsService userDetailsService;

    @Test
    void shouldRejectUnauthenticatedAccessToBooksAndApiDocsUnderDockerProfile() throws Exception {
        mockMvc.perform(get("/books"))
                .andExpect(status().isUnauthorized());

        // Under docker profile, unauthenticated GET /v3/api-docs must not return HTTP 200
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRejectUnauthenticatedAccessToSwaggerUiUnderDockerProfile() throws Exception {
        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldDisableSpringdocEndpointsUnderDockerProfile() throws Exception {
        assertThat(environment.getProperty("springdoc.api-docs.enabled")).isEqualTo("false");
        assertThat(environment.getProperty("springdoc.swagger-ui.enabled")).isEqualTo("false");
        assertThat(environment.getProperty("spring.jpa.show-sql")).isEqualTo("false");

        mockMvc.perform(get("/v3/api-docs").with(jwt()))
                .andExpect(status().isForbidden());
    }
}
