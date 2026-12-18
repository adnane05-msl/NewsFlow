package com.newsflow.dto;

public record AdminProfileDto(
        String id,
        String name,
        String email,
        String role
) {
}
