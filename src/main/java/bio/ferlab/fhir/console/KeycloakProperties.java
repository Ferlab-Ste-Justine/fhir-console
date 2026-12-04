package bio.ferlab.fhir.console;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.Map;

/**
 * OIDC login settings. Keeps the property names of the former Keycloak Spring Boot adapter
 * ({@code keycloak.*}) so existing deployments (env vars such as {@code KEYCLOAK_AUTH_SERVER_URL})
 * keep working.
 */
@Configuration
@ConfigurationProperties(prefix = "keycloak")
public class KeycloakProperties {

    private String authServerUrl;
    private String realm;
    /** Client id of the console in Keycloak. */
    private String resource;
    private boolean publicClient = true;
    private String principalAttribute = "preferred_username";
    /** Only {@code secret} is supported, for confidential clients. */
    private Map<String, String> credentials = new HashMap<>();

    public String getRealmUrl() {
        return StringUtils.trimTrailingCharacter(authServerUrl, '/') + "/realms/" + realm;
    }

    public String getClientSecret() {
        return publicClient ? null : credentials.get("secret");
    }

    public String getAuthServerUrl() {
        return authServerUrl;
    }

    public void setAuthServerUrl(String authServerUrl) {
        this.authServerUrl = authServerUrl;
    }

    public String getRealm() {
        return realm;
    }

    public void setRealm(String realm) {
        this.realm = realm;
    }

    public String getResource() {
        return resource;
    }

    public void setResource(String resource) {
        this.resource = resource;
    }

    public boolean isPublicClient() {
        return publicClient;
    }

    public void setPublicClient(boolean publicClient) {
        this.publicClient = publicClient;
    }

    public String getPrincipalAttribute() {
        return principalAttribute;
    }

    public void setPrincipalAttribute(String principalAttribute) {
        this.principalAttribute = principalAttribute;
    }

    public Map<String, String> getCredentials() {
        return credentials;
    }

    public void setCredentials(Map<String, String> credentials) {
        this.credentials = credentials;
    }
}
