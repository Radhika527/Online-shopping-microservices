package com.shopping.user.mapper;

import com.shopping.user.dto.UserCreateRequest;
import com.shopping.user.dto.UserResponse;
import com.shopping.user.dto.UserUpdateRequest;
import com.shopping.user.entity.User;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Component
public class UserMapper {

    public String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    public User toEntity(UserCreateRequest request, String encodedPassword) {
        return new User(
                request.fullName().trim(),
                normalizeEmail(request.email()),
                encodedPassword,
                request.phoneNumber().trim(),
                request.address().trim()
        );
    }

    public void updateEntity(User user, UserUpdateRequest request, String encodedPasswordOrNull) {
        user.setFullName(request.fullName().trim());
        user.setEmail(normalizeEmail(request.email()));
        user.setPhoneNumber(request.phoneNumber().trim());
        user.setAddress(request.address().trim());
        if (encodedPasswordOrNull != null) {
            user.setPasswordHash(encodedPasswordOrNull);
        }
    }

    public UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhoneNumber(),
                user.getAddress(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}
