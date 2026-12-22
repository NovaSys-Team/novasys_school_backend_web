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
 * Body of POST /api/auth/register. Maximum lengths match the users table columns.
 * The password maximum is 72 because BCrypt only accepts up to 72 bytes.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegisterRequest {

    /** Empty, or an optional + followed by 7 to 15 digits, with spaces, brackets or dashes between them. */
    static final String PHONE_PATTERN = "^$|^\\+?[ ()\\-]*(?:[0-9][ ()\\-]*){7,15}$";

    @NotBlank(message = "Full name is required")
    @Size(max = 160, message = "Full name must be at most 160 characters")
    private String fullName;

    /** Spaces around the email are removed while the JSON is read, before @Email checks it. */
    @NotBlank(message = "Email is required")
    @Email(message = "Email must be a valid email address")
    @Size(max = 160, message = "Email must be at most 160 characters")
    @JsonDeserialize(using = StripSpacesDeserializer.class)
    private String email;

    @NotBlank(message = "Password is required")
    @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters")
    private String password;

    /**
     * Optional: missing or blank is allowed. If given, it uses the same rule as the app:
     * 7 to 15 digits with an optional leading +, ignoring spaces, brackets and dashes.
     */
    @Size(max = 32, message = "Phone must be at most 32 characters")
    @Pattern(regexp = PHONE_PATTERN, message = "Phone must be a valid mobile number")
    @JsonDeserialize(using = StripSpacesDeserializer.class)
    private String phone;

    /** PARENT or DRIVER. Checked in AuthService so ADMIN gets a clear message. */
    @NotBlank(message = "Role is required (PARENT or DRIVER)")
    private String role;
}
