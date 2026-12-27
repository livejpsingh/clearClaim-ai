package local.clearclaim.gateway.api;

import java.util.Map;
import local.clearclaim.gateway.integration.DaprBackendClient;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class GatewayController {
    private final DaprBackendClient backends;
    public GatewayController(DaprBackendClient backends) { this.backends = backends; }

    @GetMapping("/health")
    public Map<String, String> health() { return Map.of("status", "ok", "service", "clearclaim-gateway"); }
    @GetMapping("/dashboard")
    public Object dashboard(JwtAuthenticationToken user) { return backends.getClaims("/api/dashboard", user); }
    @GetMapping("/claims/{id}")
    public Object claim(@PathVariable String id, JwtAuthenticationToken user) { return backends.getClaims("/api/claims/" + id, user); }
    @GetMapping("/claims/{id}/audit")
    public Object audit(@PathVariable String id, JwtAuthenticationToken user) { return backends.getClaims("/api/claims/" + id + "/audit", user); }
    @PostMapping("/claims/{id}/review")
    public Object review(@PathVariable String id, @RequestBody Map<String, Object> request, JwtAuthenticationToken user) {
        return backends.postClaims("/api/claims/" + id + "/review", user, request);
    }
    @PostMapping("/analyze")
    public Object analyze(@RequestBody Map<String, Object> request, JwtAuthenticationToken user) { return backends.postClaims("/api/analyze", user, request); }
    @PostMapping("/validate")
    public Object validate(@RequestBody Map<String, Object> request, JwtAuthenticationToken user) { return backends.postClaims("/api/validate", user, request); }
    @GetMapping("/profile")
    public Object profile(JwtAuthenticationToken user) { return backends.getProfile(user); }
    @PutMapping("/profile")
    public Object updateProfile(@RequestBody Map<String, Object> request, JwtAuthenticationToken user) { return backends.updateProfile(user, request); }
}
