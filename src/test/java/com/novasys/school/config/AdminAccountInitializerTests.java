package com.novasys.school.config;

import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class AdminAccountInitializerTests {

    private static final String EMAIL = "test.admin@example.com";
    private static final String PASSWORD = "made-up-pass-1";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void savesAnAdminWithAnEncodedPassword() {
        initializer("  Test.Admin@Example.COM ", PASSWORD).run(null);

        User admin = userRepository.findByEmailIgnoreCaseAndRole(EMAIL, Role.ADMIN).orElseThrow();
        assertThat(admin.getEmail()).isEqualTo(EMAIL);
        assertThat(admin.getFullName()).isEqualTo("NovaSys Admin");
        assertThat(admin.getPassword()).isNotEqualTo(PASSWORD);
        assertThat(passwordEncoder.matches(PASSWORD, admin.getPassword())).isTrue();
    }

    @Test
    void runningTwiceKeepsOneAccountAndTheFirstPassword() {
        initializer(EMAIL, PASSWORD).run(null);
        long count = userRepository.count();

        initializer(EMAIL.toUpperCase(), "another-made-up-pass").run(null);

        assertThat(userRepository.count()).isEqualTo(count);
        User admin = userRepository.findByEmailIgnoreCaseAndRole(EMAIL, Role.ADMIN).orElseThrow();
        assertThat(passwordEncoder.matches(PASSWORD, admin.getPassword())).isTrue();
    }

    @Test
    void blankSettingsCreateNothing() {
        long count = userRepository.count();

        initializer("", "").run(null);
        initializer("   ", PASSWORD).run(null);
        initializer(EMAIL, " ").run(null);

        assertThat(userRepository.count()).isEqualTo(count);
        assertThat(userRepository.existsByEmailIgnoreCase(EMAIL)).isFalse();
    }

    @Test
    void aShortPasswordFails() {
        assertThatThrownBy(() -> initializer(EMAIL, "short7!").run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 8 characters")
                .hasMessageNotContaining("short7!");
        assertThat(userRepository.existsByEmailIgnoreCase(EMAIL)).isFalse();
    }

    @Test
    void anExistingParentWithTheSameEmailIsNotChanged() {
        String parentPassword = passwordEncoder.encode("parent-made-up-pass");
        userRepository.saveAndFlush(User.builder()
                .email(EMAIL)
                .password(parentPassword)
                .fullName("Test Parent")
                .role(Role.PARENT)
                .build());

        initializer(EMAIL, PASSWORD).run(null);

        assertThat(userRepository.findByEmailIgnoreCaseAndRole(EMAIL, Role.ADMIN)).isEmpty();
        User parent = userRepository.findByEmailIgnoreCaseAndRole(EMAIL, Role.PARENT).orElseThrow();
        assertThat(parent.getFullName()).isEqualTo("Test Parent");
        assertThat(parent.getPassword()).isEqualTo(parentPassword);
    }

    private AdminAccountInitializer initializer(String email, String password) {
        return new AdminAccountInitializer(userRepository, passwordEncoder, email, password);
    }
}
