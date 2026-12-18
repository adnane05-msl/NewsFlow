package com.newsflow.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CommentCreateRequest(
        @NotBlank(message = "Le nom d'utilisateur est obligatoire")
        @Size(min = 2, max = 50, message = "Le nom d'utilisateur doit contenir entre 2 et 50 caractères")
        String username,

        @NotBlank(message = "Le contenu du commentaire est obligatoire")
        @Size(min = 3, max = 1000, message = "Le commentaire doit contenir entre 3 et 1000 caractères")
        String content
) {
}
