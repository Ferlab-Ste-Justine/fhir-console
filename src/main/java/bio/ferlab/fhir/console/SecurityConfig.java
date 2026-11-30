package bio.ferlab.fhir.console;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProviderBuilder;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@Configuration
@EnableWebSecurity
class SecurityConfig {

    static final String REGISTRATION_ID = "keycloak";

    @Value("${authorized_roles:}")
    private String authorizedRoles;

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            OAuth2UserService<OidcUserRequest, OidcUser> oidcUserService) throws Exception {
        String[] roles = Arrays.stream(StringUtils.commaDelimitedListToStringArray(authorizedRoles))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .toArray(String[]::new);

        http
                .authorizeHttpRequests(authz -> {
                    authz.requestMatchers("/resources/**").permitAll();
                    if (roles.length > 0) {
                        authz.anyRequest().hasAnyRole(roles);
                    } else {
                        authz.anyRequest().authenticated();
                    }
                })
                .oauth2Login(login -> login.userInfoEndpoint(userInfo -> userInfo.oidcUserService(oidcUserService)))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.ALWAYS));
        return http.build();
    }

    @Bean
    ClientRegistrationRepository clientRegistrationRepository(KeycloakProperties keycloak) {
        String oidcBase = keycloak.getRealmUrl() + "/protocol/openid-connect";
        ClientRegistration.Builder builder = ClientRegistration.withRegistrationId(REGISTRATION_ID)
                .clientId(keycloak.getResource())
                .clientName("Keycloak")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .scope("openid")
                .issuerUri(keycloak.getRealmUrl())
                .authorizationUri(oidcBase + "/auth")
                .tokenUri(oidcBase + "/token")
                .jwkSetUri(oidcBase + "/certs")
                .userInfoUri(oidcBase + "/userinfo")
                .userNameAttributeName(keycloak.getPrincipalAttribute());

        String secret = keycloak.getClientSecret();
        if (StringUtils.hasText(secret)) {
            builder.clientSecret(secret).clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC);
        } else {
            // Public client: PKCE is applied automatically
            builder.clientAuthenticationMethod(ClientAuthenticationMethod.NONE);
        }
        return new InMemoryClientRegistrationRepository(builder.build());
    }

    /** Keep the authorized clients (tokens) in the HTTP session, like the former Keycloak adapter. */
    @Bean
    OAuth2AuthorizedClientRepository authorizedClientRepository() {
        return new HttpSessionOAuth2AuthorizedClientRepository();
    }

    /** Gives access to a valid (refreshed if needed) access token of the logged-in user. */
    @Bean
    OAuth2AuthorizedClientManager authorizedClientManager(ClientRegistrationRepository clientRegistrationRepository,
                                                          OAuth2AuthorizedClientRepository authorizedClientRepository) {
        DefaultOAuth2AuthorizedClientManager manager =
                new DefaultOAuth2AuthorizedClientManager(clientRegistrationRepository, authorizedClientRepository);
        manager.setAuthorizedClientProvider(OAuth2AuthorizedClientProviderBuilder.builder()
                .authorizationCode()
                .refreshToken()
                .build());
        return manager;
    }

    /**
     * Maps the Keycloak realm roles of the access token to {@code ROLE_<role>} authorities, as the former
     * adapter did (KeycloakAuthenticationProvider + SimpleAuthorityMapper).
     */
    @Bean
    OAuth2UserService<OidcUserRequest, OidcUser> oidcUserService(ClientRegistrationRepository clientRegistrationRepository) {
        OidcUserService delegate = new OidcUserService();
        JwtDecoder accessTokenDecoder = NimbusJwtDecoder.withJwkSetUri(
                clientRegistrationRepository.findByRegistrationId(REGISTRATION_ID).getProviderDetails().getJwkSetUri()
        ).build();

        return userRequest -> {
            OidcUser user = delegate.loadUser(userRequest);
            Jwt accessToken = accessTokenDecoder.decode(userRequest.getAccessToken().getTokenValue());

            Set<GrantedAuthority> authorities = new HashSet<>(user.getAuthorities());
            Object realmAccess = accessToken.getClaims().get("realm_access");
            if (realmAccess instanceof Map<?, ?> realmAccessMap
                    && realmAccessMap.get("roles") instanceof Collection<?> realmRoles) {
                realmRoles.forEach(role -> authorities.add(new SimpleGrantedAuthority("ROLE_" + role)));
            }

            String nameAttribute = userRequest.getClientRegistration().getProviderDetails()
                    .getUserInfoEndpoint().getUserNameAttributeName();
            return new DefaultOidcUser(authorities, user.getIdToken(), user.getUserInfo(), nameAttribute);
        };
    }
}
