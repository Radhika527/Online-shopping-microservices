package com.shopping.user.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopping.user.dto.UserCreateRequest;
import com.shopping.user.dto.UserResponse;
import com.shopping.user.dto.UserUpdateRequest;
import com.shopping.user.exception.DuplicateEmailException;
import com.shopping.user.exception.UserNotFoundException;
import com.shopping.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserController.class)
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private UserService userService;

    private UserResponse sampleResponse(Long id) {
        LocalDateTime now = LocalDateTime.of(2026, 1, 1, 12, 0);
        return new UserResponse(
                id,
                "Asha Rao",
                "asha@example.com",
                "+91 9876543210",
                "42 MG Road, Bengaluru",
                now,
                now
        );
    }

    @Test
    void createUser_returns201WithoutPasswordFields() throws Exception {
        UserCreateRequest request = new UserCreateRequest(
                "Asha Rao",
                "asha@example.com",
                "StrongPass123",
                "+91 9876543210",
                "42 MG Road, Bengaluru"
        );
        when(userService.createUser(any(UserCreateRequest.class))).thenReturn(sampleResponse(5L));

        mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/users/5")))
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.email").value("asha@example.com"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void createUser_withInvalidFields_returns400() throws Exception {
        UserCreateRequest invalid = new UserCreateRequest("", "not-an-email", "short", "abc", "12");

        mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Validation Failed"))
                .andExpect(jsonPath("$.validationErrors.fullName").exists())
                .andExpect(jsonPath("$.validationErrors.email").exists())
                .andExpect(jsonPath("$.validationErrors.password").exists())
                .andExpect(jsonPath("$.validationErrors.phoneNumber").exists())
                .andExpect(jsonPath("$.validationErrors.address").exists());
    }

    @Test
    void createUser_withDuplicateEmail_returns409() throws Exception {
        UserCreateRequest request = new UserCreateRequest(
                "Asha Rao",
                "asha@example.com",
                "StrongPass123",
                "+91 9876543210",
                "42 MG Road, Bengaluru"
        );
        when(userService.createUser(any(UserCreateRequest.class)))
                .thenThrow(new DuplicateEmailException("asha@example.com"));

        mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void getAllUsers_returns200() throws Exception {
        when(userService.getAllUsers()).thenReturn(List.of(sampleResponse(1L)));

        mockMvc.perform(get("/api/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].passwordHash").doesNotExist());
    }

    @Test
    void getUserById_whenMissing_returns404() throws Exception {
        when(userService.getUserById(99L)).thenThrow(new UserNotFoundException(99L));

        mockMvc.perform(get("/api/users/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void updateUser_returns200() throws Exception {
        UserUpdateRequest request = new UserUpdateRequest(
                "Asha Rao",
                "asha@example.com",
                null,
                "+91 9876543210",
                "42 MG Road, Bengaluru"
        );
        when(userService.updateUser(eq(1L), any(UserUpdateRequest.class))).thenReturn(sampleResponse(1L));

        mockMvc.perform(put("/api/users/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void deleteUser_returns204() throws Exception {
        doNothing().when(userService).deleteUser(1L);

        mockMvc.perform(delete("/api/users/1"))
                .andExpect(status().isNoContent());
    }
}
