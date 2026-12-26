package com.aman.LibraryManagementSystem.config;

import com.aman.LibraryManagementSystem.enums.Role;
import com.aman.LibraryManagementSystem.repository.UserRepository;
import com.aman.LibraryManagementSystem.security.CustomUserDetailsService;
import com.aman.LibraryManagementSystem.security.UserAccountStatusService;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final CustomUserDetailsService userDetailsService;

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Value("${app.swagger.public:false}")
    private boolean swaggerPublic;

    @Value("${jwt.issuer:library-management-system}")
    private String jwtIssuer;

    @Value("${jwt.audience:library-management-api}")
    private String jwtAudience;

    @Value("${library.security.user-status-cache.enabled:true}")
    private boolean userStatusCacheEnabled;

    @Value("${library.security.user-status-cache.ttl:30s}")
    private Duration userStatusCacheTtl;

    @Value("${library.security.user-status-cache.max-size:10000}")
    private long userStatusCacheMaxSize;

    public SecurityConfig(CustomUserDetailsService userDetailsService) {
        this.userDetailsService = userDetailsService;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecretKey jwtSecretKey() {

        byte[] decodedSecret = Base64.getDecoder().decode(jwtSecret);

        return new SecretKeySpec(decodedSecret, "HmacSHA256");
    }

    @Bean
    public JwtEncoder jwtEncoder(SecretKey jwtSecretKey) {
        return NimbusJwtEncoder.withSecretKey(jwtSecretKey).build();
    }

    @Bean
    public UserAccountStatusService userAccountStatusService(
            ObjectProvider<UserRepository> userRepositoryProvider) {
        return new UserAccountStatusService(
                userRepositoryProvider,
                userStatusCacheEnabled,
                userStatusCacheTtl,
                userStatusCacheMaxSize);
    }

    @Bean
    public JwtDecoder jwtDecoder(
            SecretKey jwtSecretKey,
            ObjectProvider<UserRepository> userRepositoryProvider,
            UserAccountStatusService userAccountStatusService) {
        NimbusJwtDecoder decoder =
                NimbusJwtDecoder.withSecretKey(jwtSecretKey)
                        .macAlgorithm(MacAlgorithm.HS256)
                        .build();

        OAuth2TokenValidator<Jwt> issuerValidator =
                JwtValidators.createDefaultWithIssuer(jwtIssuer);

        OAuth2TokenValidator<Jwt> audienceValidator =
                new JwtClaimValidator<List<String>>(
                        JwtClaimNames.AUD, aud -> aud != null && aud.contains(jwtAudience));

        OAuth2TokenValidator<Jwt> enabledAccountValidator =
                jwt -> {
                    String subject = jwt.getSubject();
                    if (subject == null || subject.isBlank()) {
                        return OAuth2TokenValidatorResult.failure(
                                new OAuth2Error("invalid_token", "Token subject is missing", null));
                    }

                    UserRepository userRepository = userRepositoryProvider.getIfAvailable();
                    if (userRepository == null) {
                        return OAuth2TokenValidatorResult.failure(
                                new OAuth2Error(
                                        "invalid_token",
                                        "Unable to verify user account status",
                                        null));
                    }

                    boolean activeAccount = userAccountStatusService.isAccountEnabled(subject);

                    if (!activeAccount) {
                        return OAuth2TokenValidatorResult.failure(
                                new OAuth2Error(
                                        "invalid_token",
                                        "User account is disabled or does not exist",
                                        null));
                    }

                    return OAuth2TokenValidatorResult.success();
                };

        decoder.setJwtValidator(
                new DelegatingOAuth2TokenValidator<>(
                        issuerValidator, audienceValidator, enabledAccountValidator));

        return decoder;
    }

    @Bean
    public DaoAuthenticationProvider authenticationProvider() {

        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);

        provider.setPasswordEncoder(passwordEncoder());

        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager() {

        return new org.springframework.security.authentication.ProviderManager(
                authenticationProvider());
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {

        JwtGrantedAuthoritiesConverter grantedAuthoritiesConverter =
                new JwtGrantedAuthoritiesConverter();
        grantedAuthoritiesConverter.setAuthoritiesClaimName("role");
        grantedAuthoritiesConverter.setAuthorityPrefix("ROLE_");

        Set<String> allowedAuthorities =
                Arrays.stream(Role.values())
                        .map(role -> "ROLE_" + role.name())
                        .collect(Collectors.toUnmodifiableSet());

        JwtAuthenticationConverter authenticationConverter = new JwtAuthenticationConverter();
        authenticationConverter.setJwtGrantedAuthoritiesConverter(
                jwt -> {
                    Collection<GrantedAuthority> authorities =
                            grantedAuthoritiesConverter.convert(jwt);
                    if (authorities == null) {
                        return List.of();
                    }
                    return authorities.stream()
                            .filter(
                                    authority ->
                                            allowedAuthorities.contains(authority.getAuthority()))
                            .toList();
                });

        return authenticationConverter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            @Qualifier("handlerExceptionResolver")
                    ObjectProvider<HandlerExceptionResolver> handlerExceptionResolverProvider)
            throws Exception {

        http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(
                        session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(
                        exceptions ->
                                exceptions.accessDeniedHandler(
                                        (request, response, accessDeniedException) -> {
                                            HandlerExceptionResolver resolver =
                                                    handlerExceptionResolverProvider
                                                            .getIfAvailable();
                                            if (resolver != null) {
                                                resolver.resolveException(
                                                        request,
                                                        response,
                                                        null,
                                                        accessDeniedException);
                                            } else {
                                                response.sendError(
                                                        HttpStatus.FORBIDDEN.value(),
                                                        accessDeniedException.getMessage());
                                            }
                                        }))
                .authorizeHttpRequests(
                        auth -> {
                            auth.requestMatchers("/api/auth/**").permitAll();

                            if (swaggerPublic) {
                                auth.requestMatchers(
                                                "/swagger-ui/**",
                                                "/swagger-ui.html",
                                                "/v3/api-docs/**")
                                        .permitAll();
                            }

                            auth.requestMatchers("/actuator/health")
                                    .permitAll()
                                    .requestMatchers(HttpMethod.DELETE, "/books/**", "/members/**")
                                    .hasRole(Role.ADMIN.name())
                                    .requestMatchers(
                                            HttpMethod.GET,
                                            "/books/**",
                                            "/members/**",
                                            "/book-issues/**",
                                            "/fines/**",
                                            "/circulation-policies/**")
                                    .hasAnyRole(Role.ADMIN.name(), Role.LIBRARIAN.name())
                                    .requestMatchers(
                                            HttpMethod.POST,
                                            "/books/**",
                                            "/members/**",
                                            "/book-issues/**",
                                            "/issues/**")
                                    .hasAnyRole(Role.ADMIN.name(), Role.LIBRARIAN.name())
                                    .requestMatchers(
                                            HttpMethod.PUT,
                                            "/books/**",
                                            "/members/**",
                                            "/book-issues/**",
                                            "/fines/**",
                                            "/circulation-policies/**")
                                    .hasAnyRole(Role.ADMIN.name(), Role.LIBRARIAN.name())
                                    .requestMatchers(HttpMethod.PATCH, "/books/**", "/members/**")
                                    .hasAnyRole(Role.ADMIN.name(), Role.LIBRARIAN.name())
                                    .anyRequest()
                                    .denyAll();
                        })
                .oauth2ResourceServer(
                        oauth2 ->
                                oauth2.jwt(
                                        jwt ->
                                                jwt.jwtAuthenticationConverter(
                                                        jwtAuthenticationConverter())));

        return http.build();
    }
}
