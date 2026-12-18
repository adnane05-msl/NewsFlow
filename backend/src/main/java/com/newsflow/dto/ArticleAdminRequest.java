package com.newsflow.dto;

import com.newsflow.model.ArticleStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ArticleAdminRequest(
        @NotBlank(message = "Le titre est obligatoire")
        @Size(min = 5, max = 220)
        String title,

        @Size(max = 240)
        String slug,

        @NotBlank(message = "Le résumé est obligatoire")
        @Size(min = 10, max = 600)
        String summary,

        @NotBlank(message = "Le contenu est obligatoire")
        @Size(min = 20)
        String content,

        @Size(max = 350)
        String coverImage,

        @NotBlank(message = "L'auteur est obligatoire")
        String authorId,

        @NotBlank(message = "La rubrique est obligatoire")
        String categoryId,

        List<String> tagIds,

        @NotNull(message = "Le statut est obligatoire")
        ArticleStatus status,

        boolean featured,
        boolean breaking
) {
}
