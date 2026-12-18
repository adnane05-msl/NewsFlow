package com.newsflow.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AuthorDto(
        String id,
        String name,
        String email,
        String biography,
        String avatar
) {
}
