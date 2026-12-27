package local.clearclaim.profile.repository;

import java.util.Optional;
import local.clearclaim.profile.domain.UserProfile;

public interface ProfileRepository {
    Optional<UserProfile> findBySubject(String subject);
    UserProfile save(UserProfile profile);
}
