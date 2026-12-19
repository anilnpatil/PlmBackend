package com.nextfirst.plm.auth.dto;

import java.util.Set;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Email;

public record UpdateUserRequest(
        @Email @NotBlank @Size(max = 254) String email,
        @NotBlank @Size(max = 120) String fullName,
        @Size(max = 25) String mobileNumber,
        @Size(min = 12, max = 72) String password,
        @NotNull Set<@NotBlank String> roleCodes) {}
