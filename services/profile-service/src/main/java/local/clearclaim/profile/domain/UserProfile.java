package local.clearclaim.profile.domain;

import java.time.OffsetDateTime;

public record UserProfile(String subject, String username, String displayName, String email, String jobTitle, String phone, OffsetDateTime updatedAt) {}
