package bio.ferlab.fhir.console;

import ca.uhn.fhir.context.FhirContext;
import ca.uhn.fhir.rest.client.api.IGenericClient;
import ca.uhn.fhir.rest.client.interceptor.BearerTokenAuthInterceptor;
import ca.uhn.fhir.rest.server.util.ITestingUiClientFactory;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.keycloak.authorization.client.AuthzClient;
import org.keycloak.authorization.client.Configuration;
import org.keycloak.representations.idm.authorization.AuthorizationRequest;
import org.keycloak.representations.idm.authorization.AuthorizationResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;

import java.util.Optional;

public class ClientFactory implements ITestingUiClientFactory {

    private static final Logger log = LoggerFactory.getLogger(ClientFactory.class);

    private final BioProperties bioProperties;
    private final OAuth2AuthorizedClientManager authorizedClientManager;
    private final AuthzClient authzClient;

    public ClientFactory(BioProperties bioProperties, OAuth2AuthorizedClientManager authorizedClientManager) {
        this.bioProperties = bioProperties;
        this.authorizedClientManager = authorizedClientManager;

        final Configuration configuration = new Configuration();
        configuration.setAuthServerUrl(bioProperties.getKeycloak().getAuthServerUrl());
        configuration.setRealm(bioProperties.getKeycloak().getRealm());

        this.authzClient = AuthzClient.create(configuration);
    }

    @Override
    public IGenericClient newClient(FhirContext theFhirContext, HttpServletRequest theRequest, String theServerBaseUrl) {
        // Create a client
        IGenericClient client = theFhirContext.newRestfulGenericClient(theServerBaseUrl);
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof OAuth2AuthenticationToken token) {
            try {
                // Returns the current access token, refreshed if expired
                OAuth2AuthorizedClient authorizedClient = authorizedClientManager.authorize(
                        OAuth2AuthorizeRequest.withClientRegistrationId(token.getAuthorizedClientRegistrationId())
                                .principal(token)
                                .attribute(HttpServletRequest.class.getName(), theRequest)
                                .build());
                if (authorizedClient == null) {
                    throw new IllegalStateException("No authorized client for user " + token.getName());
                }
                final String accessToken = authorizedClient.getAccessToken().getTokenValue();

                final AuthorizationRequest request = new AuthorizationRequest();
                request.setAudience(bioProperties.getKeycloak().getAudience());
                final AuthorizationResponse response = authzClient.authorization(accessToken).authorize(request);

                client.registerInterceptor(new BearerTokenAuthInterceptor(response.getToken()));
                theRequest.setAttribute("username", token.getName());
            } catch (Exception e) {
                log.error("Failed to create FHIR new client", e);
                logout(theRequest);
            }
        }

        return client;
    }

    private void logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Optional.ofNullable(session).ifPresent(HttpSession::invalidate);
        SecurityContextHolder.clearContext();
        // The page is still rendered after this call and needs a session to store its CSRF token
        request.getSession(true);
    }
}
