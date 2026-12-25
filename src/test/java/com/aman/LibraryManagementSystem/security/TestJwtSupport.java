package com.aman.LibraryManagementSystem.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import com.aman.LibraryManagementSystem.enums.Role;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;

public final class TestJwtSupport {

    private TestJwtSupport() {}

    public static SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor jwtWithRole(
            Role role) {
        return jwt().jwt(builder -> builder.claim("role", role.name()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    public static SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor librarianJwt() {
        return jwtWithRole(Role.LIBRARIAN);
    }
}
