package com.newsflow.dto;

public record CategoryDto(
        String id,
        String name,
        String slug,
        String description
) {
}
