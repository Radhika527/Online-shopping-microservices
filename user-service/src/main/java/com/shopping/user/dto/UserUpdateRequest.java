package com.shopping.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UserUpdateRequest(
        @NotBlank(message = "Full name is required")
        @Size(min = 2, max = 120, message = "Full name must be between 2 and 120 characters")
        String fullName,

        @NotBlank(message = "Email is required")
        @Email(message = "Email must be a valid email address")
        @Size(max = 180, message = "Email cannot exceed 180 characters")
        String email,

        // Optional on update: omit (null) to keep existing password; if provided, must be 8-72 chars
        @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters")
        String password,

        @NotBlank(message = "Phone number is required")
        @Pattern(
                regexp = "^[+]?[0-9\\s()-]{7,20}$",
                message = "Phone number must contain 7 to 20 valid phone characters"
        )
        String phoneNumber,

        @NotBlank(message = "Address is required")
        @Size(min = 5, max = 500, message = "Address must be between 5 and 500 characters")
        String address
) {
}
