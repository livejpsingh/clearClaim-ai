package local.clearclaim.profile.service;

import local.clearclaim.profile.api.UpdateProfileRequest;
import local.clearclaim.profile.domain.UserProfile;
import org.springframework.security.oauth2.jwt.Jwt;

public interface UserProfileService {
    UserProfile get(Jwt jwt);
    UserProfile update(Jwt jwt, UpdateProfileRequest request);
}
