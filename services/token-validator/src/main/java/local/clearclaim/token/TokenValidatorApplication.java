package local.clearclaim.token;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@SpringBootApplication
public class TokenValidatorApplication {
    public static void main(String[] args) { SpringApplication.run(TokenValidatorApplication.class, args); }
}

@Configuration
class TokenSecurity {
    @Bean
    JwtDecoder jwtDecoder(@Value("${app.jwk-set-uri}") String jwks, @Value("${app.issuer}") String issuer) {
        var decoder = NimbusJwtDecoder.withJwkSetUri(jwks).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuer));
        return decoder;
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http) throws Exception {
        return http.csrf(csrf -> csrf.disable())
            .authorizeHttpRequests(auth -> auth.requestMatchers("/health").permitAll().anyRequest().authenticated())
            .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> {})).build();
    }
}

@RestController
class TokenValidationController {
    private final byte[] expected;
    TokenValidationController(@Value("${app.api-token}") String token) { expected = token.getBytes(StandardCharsets.UTF_8); }

    @GetMapping("/health") Map<String, String> health() { return Map.of("status", "ok", "service", "token-validator"); }

    @PostMapping("/api/token/validate")
    Map<String, Object> validate(@RequestHeader(value = "dapr-api-token", required = false) String sidecarToken,
                                 JwtAuthenticationToken authentication) {
        if (sidecarToken == null || !MessageDigest.isEqual(expected, sidecarToken.getBytes(StandardCharsets.UTF_8)))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Request did not arrive through an authenticated Dapr sidecar");
        Jwt jwt = authentication.getToken();
        Map<String, Object> realm = jwt.getClaimAsMap("realm_access");
        Object roles = realm == null ? List.of() : realm.getOrDefault("roles", List.of());
        return Map.of("valid", true, "subject", jwt.getSubject(), "username", jwt.getClaimAsString("preferred_username"),
            "issuer", jwt.getIssuer().toString(), "expiresAt", jwt.getExpiresAt().toString(), "roles", roles);
    }
}
