package com.novasys.school.parent.dto;

import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** The logged-in parent's own profile. It has no password field on purpose. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ParentProfileResponse {

    private Long id;
    private String fullName;
    private String email;
    private String phone;
    private Role role;

    public static ParentProfileResponse from(User user) {
        return ParentProfileResponse.builder()
                .id(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .phone(user.getPhone())
                .role(user.getRole())
                .build();
    }
}
