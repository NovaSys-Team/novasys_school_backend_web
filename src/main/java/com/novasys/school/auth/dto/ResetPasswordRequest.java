package com.novasys.school.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import tools.jackson.databind.annotation.JsonDeserialize;

/**
 * Body of POST /api/auth/reset-password. The new password follows the registration rules:
 * 8 to 72 characters here, and at most 72 bytes (checked in PasswordResetService).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResetPasswordRequest {

    @NotBlank(message = "Email is required")
    @Email(message = "Email must be a valid email address")
    @Size(max = 160, message = "Email must be at most 160 characters")
    @JsonDeserialize(using = StripSpacesDeserializer.class)
    private String email;

    @NotBlank(message = "Code is required")
    @Pattern(regexp = "^$|^[0-9]{6}$", message = "Code must be 6 digits")
    @JsonDeserialize(using = StripSpacesDeserializer.class)
    private String code;

    @NotBlank(message = "New password is required")
    @Size(min = 8, max = 72, message = "New password must be between 8 and 72 characters")
    private String newPassword;
}
