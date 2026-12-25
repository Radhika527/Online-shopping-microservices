package com.shopping.user.service.impl;

import com.shopping.user.dto.UserCreateRequest;
import com.shopping.user.dto.UserResponse;
import com.shopping.user.dto.UserUpdateRequest;
import com.shopping.user.entity.User;
import com.shopping.user.exception.DuplicateEmailException;
import com.shopping.user.exception.UserNotFoundException;
import com.shopping.user.mapper.UserMapper;
import com.shopping.user.repository.UserRepository;
import com.shopping.user.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class UserServiceImpl implements UserService {

    private static final Logger log = LoggerFactory.getLogger(UserServiceImpl.class);

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    public UserServiceImpl(UserRepository userRepository,
                           UserMapper userMapper,
                           PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public UserResponse createUser(UserCreateRequest request) {
        String normalizedEmail = userMapper.normalizeEmail(request.email());
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateEmailException(normalizedEmail);
        }

        String encodedPassword = passwordEncoder.encode(request.password());
        User saved = userRepository.save(userMapper.toEntity(request, encodedPassword));
        log.info("Registered user id={}", saved.getId());
        return userMapper.toResponse(saved);
    }

    @Override
    public List<UserResponse> getAllUsers() {
        return userRepository.findAll().stream()
                .map(userMapper::toResponse)
                .toList();
    }

    @Override
    public UserResponse getUserById(Long id) {
        return userMapper.toResponse(findUserOrThrow(id));
    }

    @Override
    @Transactional
    public UserResponse updateUser(Long id, UserUpdateRequest request) {
        User existing = findUserOrThrow(id);
        String normalizedEmail = userMapper.normalizeEmail(request.email());
        if (userRepository.existsByEmailIgnoreCaseAndIdNot(normalizedEmail, id)) {
            throw new DuplicateEmailException(normalizedEmail);
        }

        String encodedPassword = null;
        if (request.password() != null) {
            if (request.password().isBlank()) {
                throw new IllegalArgumentException("Password cannot be blank when provided");
            }
            encodedPassword = passwordEncoder.encode(request.password());
        }

        userMapper.updateEntity(existing, request, encodedPassword);
        User updated = userRepository.save(existing);
        log.info("Updated user id={}", updated.getId());
        return userMapper.toResponse(updated);
    }

    @Override
    @Transactional
    public void deleteUser(Long id) {
        User existing = findUserOrThrow(id);
        userRepository.delete(existing);
        log.info("Deleted user id={}", id);
    }

    private User findUserOrThrow(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException(id));
    }
}
