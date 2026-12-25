package com.shopping.user.service.impl;

import com.shopping.user.dto.AuthResponse;
import com.shopping.user.dto.LoginRequest;
import com.shopping.user.entity.User;
import com.shopping.user.exception.InvalidCredentialsException;
import com.shopping.user.mapper.UserMapper;
import com.shopping.user.repository.UserRepository;
import com.shopping.user.security.JwtService;
import com.shopping.user.service.AuthService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AuthServiceImpl implements AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthServiceImpl.class);

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthServiceImpl(UserRepository userRepository,
                           UserMapper userMapper,
                           PasswordEncoder passwordEncoder,
                           JwtService jwtService) {
        this.userRepository = userRepository;
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Override
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = userMapper.normalizeEmail(request.email());
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(InvalidCredentialsException::new);

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            log.warn("Failed login attempt for user id={}", user.getId());
            throw new InvalidCredentialsException();
        }

        String token = jwtService.generateToken(user);
        log.info("Issued JWT token for user id={}", user.getId());
        return AuthResponse.bearer(token, jwtService.getExpirationSeconds(), userMapper.toResponse(user));
    }
}
