package com.shopping.user.service.impl;

import com.shopping.user.dto.UserCreateRequest;
import com.shopping.user.dto.UserResponse;
import com.shopping.user.dto.UserUpdateRequest;
import com.shopping.user.entity.User;
import com.shopping.user.exception.DuplicateEmailException;
import com.shopping.user.exception.UserNotFoundException;
import com.shopping.user.mapper.UserMapper;
import com.shopping.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock
    private UserRepository userRepository;

    private PasswordEncoder passwordEncoder;
    private UserServiceImpl userService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        userService = new UserServiceImpl(userRepository, new UserMapper(), passwordEncoder);
    }

    private User sampleUser(Long id, String fullName, String email, String passwordHash) {
        User user = new User(fullName, email, passwordHash, "+1 555-0100", "123 Main Street");
        user.setId(id);
        LocalDateTime now = LocalDateTime.of(2026, 1, 1, 10, 0);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        return user;
    }

    @Test
    void createUser_hashesPasswordWithBcryptAndNormalizesEmail() {
        UserCreateRequest request = new UserCreateRequest(
                "  Asha Rao  ",
                "  Asha.Rao@Example.COM ",
                "StrongPass123",
                " +91 9876543210 ",
                " 42 MG Road, Bengaluru "
        );
        when(userRepository.existsByEmailIgnoreCase("asha.rao@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            saved.setId(1L);
            return saved;
        });

        UserResponse response = userService.createUser(request);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        User persisted = captor.getValue();

        assertThat(persisted.getEmail()).isEqualTo("asha.rao@example.com");
        assertThat(persisted.getFullName()).isEqualTo("Asha Rao");
        assertThat(persisted.getPasswordHash()).isNotEqualTo("StrongPass123");
        assertThat(passwordEncoder.matches("StrongPass123", persisted.getPasswordHash())).isTrue();

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.email()).isEqualTo("asha.rao@example.com");
    }

    @Test
    void createUser_whenEmailExists_throwsDuplicateEmailException() {
        UserCreateRequest request = new UserCreateRequest(
                "Duplicate User",
                "taken@example.com",
                "StrongPass123",
                "+1 555-0101",
                "10 Oak Avenue"
        );
        when(userRepository.existsByEmailIgnoreCase("taken@example.com")).thenReturn(true);

        assertThatThrownBy(() -> userService.createUser(request))
                .isInstanceOf(DuplicateEmailException.class)
                .hasMessageContaining("taken@example.com");
        verify(userRepository, never()).save(any());
    }

    @Test
    void getAllUsers_returnsMappedList() {
        when(userRepository.findAll()).thenReturn(List.of(
                sampleUser(1L, "Asha Rao", "asha@example.com", "hashed")
        ));

        List<UserResponse> users = userService.getAllUsers();

        assertThat(users).hasSize(1);
        assertThat(users.getFirst().fullName()).isEqualTo("Asha Rao");
    }

    @Test
    void getUserById_whenMissing_throwsUserNotFound() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getUserById(99L))
                .isInstanceOf(UserNotFoundException.class)
                .hasMessageContaining("99");
    }

    @Test
    void updateUser_withoutPassword_keepsExistingHash() {
        String existingHash = passwordEncoder.encode("OldPass123");
        User existing = sampleUser(1L, "Old Name", "asha@example.com", existingHash);
        UserUpdateRequest request = new UserUpdateRequest(
                "New Name",
                "ASHA@example.com",
                null,
                "+91 9000000000",
                "New Address 99"
        );
        when(userRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(userRepository.existsByEmailIgnoreCaseAndIdNot("asha@example.com", 1L)).thenReturn(false);
        when(userRepository.save(existing)).thenReturn(existing);

        UserResponse response = userService.updateUser(1L, request);

        assertThat(existing.getPasswordHash()).isEqualTo(existingHash);
        assertThat(response.fullName()).isEqualTo("New Name");
        assertThat(response.email()).isEqualTo("asha@example.com");
    }

    @Test
    void updateUser_withNewPassword_rehashesPassword() {
        String oldHash = passwordEncoder.encode("OldPass123");
        User existing = sampleUser(1L, "Asha Rao", "asha@example.com", oldHash);
        UserUpdateRequest request = new UserUpdateRequest(
                "Asha Rao",
                "asha@example.com",
                "BrandNewPass9",
                "+91 9000000000",
                "New Address 99"
        );
        when(userRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(userRepository.existsByEmailIgnoreCaseAndIdNot("asha@example.com", 1L)).thenReturn(false);
        when(userRepository.save(existing)).thenReturn(existing);

        userService.updateUser(1L, request);

        assertThat(existing.getPasswordHash()).isNotEqualTo(oldHash);
        assertThat(passwordEncoder.matches("BrandNewPass9", existing.getPasswordHash())).isTrue();
    }

    @Test
    void updateUser_withBlankPassword_throwsIllegalArgument() {
        User existing = sampleUser(1L, "Asha Rao", "asha@example.com", "hashed");
        UserUpdateRequest request = new UserUpdateRequest(
                "Asha Rao",
                "asha@example.com",
                "        ",
                "+91 9000000000",
                "New Address 99"
        );
        when(userRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(userRepository.existsByEmailIgnoreCaseAndIdNot("asha@example.com", 1L)).thenReturn(false);

        assertThatThrownBy(() -> userService.updateUser(1L, request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("blank");
    }

    @Test
    void updateUser_whenEmailTakenByAnotherUser_throwsDuplicateEmail() {
        User existing = sampleUser(1L, "Asha Rao", "asha@example.com", "hashed");
        UserUpdateRequest request = new UserUpdateRequest(
                "Asha Rao",
                "other@example.com",
                null,
                "+91 9000000000",
                "New Address 99"
        );
        when(userRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(userRepository.existsByEmailIgnoreCaseAndIdNot("other@example.com", 1L)).thenReturn(true);

        assertThatThrownBy(() -> userService.updateUser(1L, request))
                .isInstanceOf(DuplicateEmailException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void deleteUser_whenFound_deletesEntity() {
        User existing = sampleUser(1L, "Asha Rao", "asha@example.com", "hashed");
        when(userRepository.findById(1L)).thenReturn(Optional.of(existing));

        userService.deleteUser(1L);

        verify(userRepository).delete(existing);
    }

    @Test
    void deleteUser_whenMissing_throwsNotFoundAndDoesNotDelete() {
        when(userRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.deleteUser(404L))
                .isInstanceOf(UserNotFoundException.class);
        verify(userRepository, never()).delete(any());
    }
}
