package com.newsflow.dto;

public record LoginResponse(
        String token,
        long expiresIn,
        AdminProfileDto admin
) {
}
