package local.clearclaim.profile.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
    @NotBlank @Size(max = 160) String displayName,
    @Email @Size(max = 254) String email,
    @Size(max = 120) String jobTitle,
    @Size(max = 40) String phone
) {}
