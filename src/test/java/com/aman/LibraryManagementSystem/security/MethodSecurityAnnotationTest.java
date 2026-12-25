package com.aman.LibraryManagementSystem.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.aman.LibraryManagementSystem.config.SecurityConfig;
import com.aman.LibraryManagementSystem.controller.BookController;
import com.aman.LibraryManagementSystem.controller.BookHoldController;
import com.aman.LibraryManagementSystem.controller.BookIssueController;
import com.aman.LibraryManagementSystem.controller.CirculationPolicyController;
import com.aman.LibraryManagementSystem.controller.FineController;
import com.aman.LibraryManagementSystem.controller.MemberController;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.web.bind.annotation.RequestMapping;

class MethodSecurityAnnotationTest {

    private static final List<Class<?>> PROTECTED_CONTROLLERS =
            List.of(
                    BookController.class,
                    BookHoldController.class,
                    MemberController.class,
                    BookIssueController.class,
                    CirculationPolicyController.class,
                    FineController.class);

    @Test
    void securityConfigShouldEnableMethodSecurity() {
        assertThat(
                        AnnotatedElementUtils.hasAnnotation(
                                SecurityConfig.class, EnableMethodSecurity.class))
                .isTrue();
    }

    @Test
    void everyProtectedControllerHandlerShouldDeclarePreAuthorize() {
        for (Class<?> controller : PROTECTED_CONTROLLERS) {
            List<Method> handlerMethods =
                    Arrays.stream(controller.getDeclaredMethods())
                            .filter(
                                    method ->
                                            AnnotatedElementUtils.hasAnnotation(
                                                    method, RequestMapping.class))
                            .toList();

            assertThat(handlerMethods)
                    .as("Expected HTTP handler methods in %s", controller.getSimpleName())
                    .isNotEmpty();

            for (Method method : handlerMethods) {
                PreAuthorize preAuthorize =
                        AnnotatedElementUtils.findMergedAnnotation(method, PreAuthorize.class);

                assertThat(preAuthorize)
                        .as(
                                "Handler %s#%s must declare @PreAuthorize",
                                controller.getSimpleName(), method.getName())
                        .isNotNull();

                assertThat(preAuthorize.value())
                        .as(
                                "@PreAuthorize expression on %s#%s must not be blank",
                                controller.getSimpleName(), method.getName())
                        .isNotBlank();
            }
        }
    }

    @Test
    void deleteHandlersShouldRequireAdminRole() throws NoSuchMethodException {
        PreAuthorize deleteBookAuth =
                BookController.class
                        .getDeclaredMethod("deleteBook", Long.class)
                        .getAnnotation(PreAuthorize.class);
        PreAuthorize deleteMemberAuth =
                MemberController.class
                        .getDeclaredMethod("deleteMember", Long.class)
                        .getAnnotation(PreAuthorize.class);

        assertThat(deleteBookAuth).isNotNull();
        assertThat(deleteBookAuth.value()).isEqualTo("hasRole('ADMIN')");

        assertThat(deleteMemberAuth).isNotNull();
        assertThat(deleteMemberAuth.value()).isEqualTo("hasRole('ADMIN')");
    }
}
