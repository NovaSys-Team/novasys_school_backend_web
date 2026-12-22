package com.novasys.school.config;

import com.novasys.school.entity.enums.Role;
import com.novasys.school.repository.UserRepository;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/** Loads admin accounts for the /admin sign-in. Users with any other role cannot sign in here. */
@Service
public class AdminUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public AdminUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        String email = username == null ? "" : username.trim();
        return userRepository.findByEmailIgnoreCaseAndRole(email, Role.ADMIN)
                .map(admin -> User.withUsername(admin.getEmail())
                        .password(admin.getPassword())
                        .roles(Role.ADMIN.name())
                        .build())
                .orElseThrow(() -> new UsernameNotFoundException("No admin account for that email"));
    }
}
