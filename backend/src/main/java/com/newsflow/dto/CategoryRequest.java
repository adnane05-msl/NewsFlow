package com.newsflow.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CategoryRequest(
        @NotBlank(message = "Le nom de la rubrique est obligatoire")
        @Size(min = 2, max = 80)
        String name,

        @Size(max = 100)
        String slug,

        @Size(max = 300)
        String description
) {
}
