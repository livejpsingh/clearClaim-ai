package local.clearclaim.profile.api;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import local.clearclaim.profile.service.UserProfileService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/internal/profile")
public class ProfileController {
    private final UserProfileService profiles;
    private final byte[] expectedAppToken;

    public ProfileController(UserProfileService profiles, @Value("${app.api-token}") String appToken) {
        this.profiles = profiles;
        this.expectedAppToken = appToken.getBytes(StandardCharsets.UTF_8);
    }

    @GetMapping
    public ProfileDto get(@RequestHeader(value = "dapr-api-token", required = false) String appToken, JwtAuthenticationToken auth) {
        validateSidecar(appToken);
        return dto(profiles.get(auth.getToken()));
    }

    @PutMapping
    public ProfileDto update(@RequestHeader(value = "dapr-api-token", required = false) String appToken,
                             JwtAuthenticationToken auth, @Valid @RequestBody UpdateProfileRequest request) {
        validateSidecar(appToken);
        return dto(profiles.update(auth.getToken(), request));
    }

    private void validateSidecar(String token) {
        if (token == null || !MessageDigest.isEqual(expectedAppToken, token.getBytes(StandardCharsets.UTF_8)))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Request did not arrive through an authenticated Dapr sidecar");
    }
    private static ProfileDto dto(local.clearclaim.profile.domain.UserProfile p) {
        return new ProfileDto(p.username(), p.displayName(), p.email(), p.jobTitle(), p.phone(), p.updatedAt());
    }
}
