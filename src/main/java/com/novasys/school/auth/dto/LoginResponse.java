package com.novasys.school.auth.dto;

import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** Result of a successful login. It has no password field on purpose. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoginResponse {

    private String token;
    /** Always "Bearer": the app sends the token as "Authorization: Bearer &lt;token&gt;". */
    private String tokenType;
    /** When the token stops working, in UTC. */
    private Instant expiresAt;
    private Long id;
    private String fullName;
    private String email;
    private Role role;

    public static LoginResponse of(IssuedToken issued, User user) {
        return LoginResponse.builder()
                .token(issued.token())
                .tokenType("Bearer")
                .expiresAt(issued.expiresAt())
                .id(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .role(user.getRole())
                .build();
    }
}
