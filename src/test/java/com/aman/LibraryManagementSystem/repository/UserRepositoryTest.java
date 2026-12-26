package com.aman.LibraryManagementSystem.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.aman.LibraryManagementSystem.TestcontainersConfiguration;
import com.aman.LibraryManagementSystem.entity.User;
import com.aman.LibraryManagementSystem.enums.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class UserRepositoryTest {

    @Autowired private UserRepository userRepository;

    @Test
    void shouldReturnTrueForEnabledUserAndFalseForDisabledOrMissingUser() {
        User enabledUser =
                new User(
                        "Enabled Librarian",
                        "enabled-user@library.test",
                        "encoded-password",
                        Role.LIBRARIAN);
        userRepository.save(enabledUser);

        User disabledUser =
                new User(
                        "Disabled Librarian",
                        "disabled-user@library.test",
                        "encoded-password",
                        Role.LIBRARIAN);
        disabledUser.setEnabled(false);
        userRepository.save(disabledUser);

        assertThat(userRepository.existsByEmailAndEnabledTrue("enabled-user@library.test"))
                .isTrue();
        assertThat(userRepository.existsByEmailAndEnabledTrue("disabled-user@library.test"))
                .isFalse();
        assertThat(userRepository.existsByEmailAndEnabledTrue("missing-user@library.test"))
                .isFalse();
    }
}
