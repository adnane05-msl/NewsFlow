package com.newsflow.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AuthorRequest(
        @NotBlank(message = "Le nom est obligatoire")
        @Size(min = 2, max = 100)
        String name,

        @NotBlank(message = "L'email est obligatoire")
        @Email(message = "Format d'email invalide")
        String email,

        @Size(max = 500)
        String biography,

        @Size(max = 300)
        String avatar
) {
}
