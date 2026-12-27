package local.clearclaim.integration;

import java.util.Map;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import local.clearclaim.api.dto.ClaimValidationRequestDto;
import local.clearclaim.api.dto.ClinicalAnalysisRequestDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.RestClient;

@Component
public class DaprServiceClient {
    private final RestClient dapr;
    private final String apiToken;
    private final String tokenValidatorId;
    private final ObjectMapper mapper;

    public DaprServiceClient(@Value("${app.dapr-url}") String daprUrl,
                             @Value("${app.dapr-api-token}") String apiToken,
                             @Value("${app.token-validator-id}") String tokenValidatorId,
                             ObjectMapper mapper) {
        this.dapr = RestClient.builder().baseUrl(daprUrl).build();
        this.apiToken = apiToken;
        this.tokenValidatorId = tokenValidatorId;
        this.mapper = mapper;
    }

    public void validateUserToken(Authentication authentication) {
        dapr.post().uri("/v1.0/invoke/{appId}/method/api/token/validate", tokenValidatorId)
            .header("dapr-api-token", apiToken)
            .header(HttpHeaders.AUTHORIZATION, bearer(authentication))
            .body(Map.of()).retrieve().toBodilessEntity();
    }

    public Map<?, ?> analyze(ClinicalAnalysisRequestDto request, Authentication authentication) {
        return dapr.post().uri("/v1.0/invoke/clearclaim-analyzer/method/analyze")
            .header("dapr-api-token", apiToken).header(HttpHeaders.AUTHORIZATION, bearer(authentication))
            .body(request).retrieve().body(Map.class);
    }

    public Map<?, ?> validateClaim(ClaimValidationRequestDto request, Authentication authentication) {
        return dapr.post().uri("/v1.0/invoke/clearclaim-analyzer/method/validate")
            .header("dapr-api-token", apiToken).header(HttpHeaders.AUTHORIZATION, bearer(authentication))
            .body(request).retrieve().body(Map.class);
    }

    public void publishEvent(String eventType, String eventJson) {
        try {
            var event = mapper.readValue(eventJson, new TypeReference<Map<String, Object>>() {});
            event.putIfAbsent("eventType", eventType);
            event.putIfAbsent("service", "clearclaim-api");
            event.putIfAbsent("occurredAt", java.time.Instant.now().toString());
            dapr.post().uri("/v1.0/publish/claim-events/claim-events")
                .header("dapr-api-token", apiToken).body(event).retrieve().toBodilessEntity();
        } catch (Exception ex) {
            throw new IllegalStateException("Could not publish domain event through Dapr", ex);
        }
    }

    private String bearer(Authentication authentication) {
        if (authentication instanceof JwtAuthenticationToken jwt) return "Bearer " + jwt.getToken().getTokenValue();
        throw new IllegalArgumentException("A Keycloak bearer token is required");
    }
}
