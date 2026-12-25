package com.shopping.user.repository;

import com.shopping.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class UserRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Test
    void saveAndEmailQueries_workCaseInsensitively() {
        User saved = userRepository.saveAndFlush(new User(
                "Asha Rao",
                "asha@example.com",
                "$2a$10$examplehashvalue123456789012345678901234567890",
                "+91 9876543210",
                "42 MG Road, Bengaluru"
        ));

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
        assertThat(userRepository.existsByEmailIgnoreCase("ASHA@EXAMPLE.COM")).isTrue();
        assertThat(userRepository.existsByEmailIgnoreCaseAndIdNot("asha@example.com", saved.getId())).isFalse();
        assertThat(userRepository.findByEmailIgnoreCase("Asha@Example.com")).isPresent();
    }

    @Test
    void save_duplicateEmail_violatesUniqueConstraint() {
        userRepository.saveAndFlush(new User(
                "First User",
                "unique@example.com",
                "$2a$10$hashone",
                "+91 9876543210",
                "1 First Street"
        ));

        assertThatThrownBy(() -> userRepository.saveAndFlush(new User(
                "Second User",
                "unique@example.com",
                "$2a$10$hashtwo",
                "+91 9876543211",
                "2 Second Street"
        ))).isInstanceOf(DataIntegrityViolationException.class);
    }
}
