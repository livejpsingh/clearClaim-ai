package local.clearclaim.profile.api;

import java.time.OffsetDateTime;

public record ProfileDto(String username, String displayName, String email, String jobTitle, String phone, OffsetDateTime updatedAt) {}
