package com.newsflow.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TagRequest(
        @NotBlank(message = "Le nom du tag est obligatoire")
        @Size(min = 2, max = 60)
        String name,

        @Size(max = 80)
        String slug
) {
}
