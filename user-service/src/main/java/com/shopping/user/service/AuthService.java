package com.shopping.user.service;

import com.shopping.user.dto.AuthResponse;
import com.shopping.user.dto.LoginRequest;

public interface AuthService {

    AuthResponse login(LoginRequest request);
}
