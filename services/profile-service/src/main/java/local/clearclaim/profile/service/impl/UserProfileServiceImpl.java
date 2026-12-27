package local.clearclaim.profile.service.impl;

import local.clearclaim.profile.api.UpdateProfileRequest;
import local.clearclaim.profile.domain.UserProfile;
import local.clearclaim.profile.repository.ProfileRepository;
import local.clearclaim.profile.service.UserProfileService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.oauth2.jwt.Jwt;

@Service
public class UserProfileServiceImpl implements UserProfileService {
    private final ProfileRepository profiles;
    public UserProfileServiceImpl(ProfileRepository profiles) { this.profiles = profiles; }

    @Override
    @Transactional
    public UserProfile get(Jwt jwt) {
        return profiles.findBySubject(jwt.getSubject()).orElseGet(() -> profiles.save(fromToken(jwt, "", "")));
    }

    @Override
    @Transactional
    public UserProfile update(Jwt jwt, UpdateProfileRequest request) {
        var current = get(jwt);
        return profiles.save(new UserProfile(jwt.getSubject(), current.username(), request.displayName().trim(), request.email(),
            clean(request.jobTitle()), clean(request.phone()), current.updatedAt()));
    }

    private UserProfile fromToken(Jwt jwt, String jobTitle, String phone) {
        var username = value(jwt.getClaimAsString("preferred_username"), jwt.getSubject());
        var name = value(jwt.getClaimAsString("name"), username);
        return new UserProfile(jwt.getSubject(), username, name, jwt.getClaimAsString("email"), jobTitle, phone, null);
    }
    private static String value(String candidate, String fallback) { return candidate == null || candidate.isBlank() ? fallback : candidate; }
    private static String clean(String value) { return value == null ? "" : value.trim(); }
}
