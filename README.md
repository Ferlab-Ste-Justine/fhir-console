FHIR Console
==========

Web console (HAPI FHIR tester) protected by a Keycloak OIDC login. Requests sent to the FHIR server carry a
Keycloak RPT obtained for the `bio.keycloak.audience` client.

Requirements: Java 21, Maven 3.9.

# How to run
```mvn clean package && java -jar target/ROOT.war```

# Configuration
See `src/main/resources/application.yml`. Every property can also be set through an environment variable
(e.g. `KEYCLOAK_AUTH_SERVER_URL`).

| Property | Description |
|---|---|
| `keycloak.auth-server-url`, `keycloak.realm` | Keycloak used for the login |
| `keycloak.resource` | Client id of the console (public client by default) |
| `keycloak.public-client`, `keycloak.credentials.secret` | Set `public-client: false` and a secret for a confidential client |
| `keycloak.principal-attribute` | Claim used as user name (default `preferred_username`) |
| `authorized_roles` | Comma separated realm roles allowed to use the console (any authenticated user if empty) |
| `bio.keycloak.*` | Keycloak and audience used to get the RPT for the FHIR server |
| `hapi.fhir.tester` | FHIR servers available in the console |

The Keycloak client of the console must allow the redirect URI `<console url>/login/oauth2/code/keycloak`.
