package com.shopping.user.service;

import com.shopping.user.dto.UserCreateRequest;
import com.shopping.user.dto.UserResponse;
import com.shopping.user.dto.UserUpdateRequest;

import java.util.List;

public interface UserService {

    UserResponse createUser(UserCreateRequest request);

    List<UserResponse> getAllUsers();

    UserResponse getUserById(Long id);

    UserResponse updateUser(Long id, UserUpdateRequest request);

    void deleteUser(Long id);
}
