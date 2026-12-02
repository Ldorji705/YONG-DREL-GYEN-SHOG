package com.yongdrel.authservice.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Email String email,
        @NotBlank @Size(min = 12, max = 128) String password,
        @Size(max = 150) String fullName
) {
    public RegisterRequest(String email, String password) {
        this(email, password, null);
    }
}
