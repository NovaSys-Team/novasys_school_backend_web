package com.novasys.school.auth.security;

import com.novasys.school.entity.enums.Role;

/**
 * The caller of a protected API request, as read from a valid JWT.
 * Controllers get it with {@code @AuthenticationPrincipal AuthenticatedUser user}.
 */
public record AuthenticatedUser(Long id, String email, Role role) {
}
