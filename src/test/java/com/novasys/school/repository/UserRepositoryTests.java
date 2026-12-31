package com.novasys.school.repository;

import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class UserRepositoryTests {

    private static final String PLAIN_PASSWORD = "correct-horse-42";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void anAdminIsFoundWhateverTheCaseOfTheEmail() {
        save("shehani@novasys.lk", Role.ADMIN);

        assertThat(userRepository.findByEmailIgnoreCaseAndRole("SHEHANI@NovaSys.LK", Role.ADMIN))
                .hasValueSatisfying(user -> assertThat(user.getEmail()).isEqualTo("shehani@novasys.lk"));
        assertThat(userRepository.existsByEmailIgnoreCase("Shehani@novasys.lk")).isTrue();
    }

    @Test
    void aParentIsNotFoundWhenLookingForAnAdmin() {
        save("nadeesha@example.com", Role.PARENT);

        assertThat(userRepository.findByEmailIgnoreCaseAndRole("nadeesha@example.com", Role.ADMIN)).isEmpty();
        assertThat(userRepository.findByEmailIgnoreCaseAndRole("nadeesha@example.com", Role.PARENT)).isPresent();
    }

    @Test
    void thePasswordIsStoredEncoded() {
        save("kavindu@novasys.lk", Role.ADMIN);

        String stored = userRepository.findByEmailIgnoreCaseAndRole("kavindu@novasys.lk", Role.ADMIN)
                .orElseThrow()
                .getPassword();

        assertThat(stored).isNotEqualTo(PLAIN_PASSWORD);
        assertThat(passwordEncoder.matches(PLAIN_PASSWORD, stored)).isTrue();
        assertThat(passwordEncoder.matches("wrong-password", stored)).isFalse();
    }

    private void save(String email, Role role) {
        userRepository.saveAndFlush(User.builder()
                .email(email)
                .password(passwordEncoder.encode(PLAIN_PASSWORD))
                .fullName("Test " + role)
                .role(role)
                .build());
    }
}
