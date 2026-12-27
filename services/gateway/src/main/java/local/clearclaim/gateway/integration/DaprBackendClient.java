package local.clearclaim.gateway.integration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class DaprBackendClient {
    private final RestClient dapr;
    private final String daprApiToken;
    private final String claimsAppId;
    private final String profileAppId;

    public DaprBackendClient(@Value("${app.dapr-url}") String daprUrl,
                             @Value("${app.dapr-api-token}") String daprApiToken,
                             @Value("${app.claims-app-id}") String claimsAppId,
                             @Value("${app.profile-app-id}") String profileAppId) {
        this.dapr = RestClient.builder().baseUrl(daprUrl).build();
        this.daprApiToken = daprApiToken;
        this.claimsAppId = claimsAppId;
        this.profileAppId = profileAppId;
    }

    public Object getClaims(String path, JwtAuthenticationToken user) {
        return invoke("GET", claimsAppId, path, user, null);
    }
    public Object postClaims(String path, JwtAuthenticationToken user, Object request) {
        return invoke("POST", claimsAppId, path, user, request);
    }
    public Object getProfile(JwtAuthenticationToken user) {
        return invoke("GET", profileAppId, "/internal/profile", user, null);
    }
    public Object updateProfile(JwtAuthenticationToken user, Object request) {
        return invoke("PUT", profileAppId, "/internal/profile", user, request);
    }

    private Object invoke(String method, String appId, String path, JwtAuthenticationToken user, Object body) {
        var request = dapr.method(HttpMethod.valueOf(method)).uri("/v1.0/invoke/" + appId + "/method" + path)
            .header("dapr-api-token", daprApiToken)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.getToken().getTokenValue());
        try {
            return (body == null ? request : request.body(body)).retrieve().body(Object.class);
        } catch (RestClientResponseException ex) {
            throw new ResponseStatusException(ex.getStatusCode(), ex.getResponseBodyAsString(), ex);
        }
    }
}
