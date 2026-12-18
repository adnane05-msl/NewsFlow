package com.newsflow.dto;

import com.newsflow.model.CommentStatus;
import jakarta.validation.constraints.NotNull;

public record CommentStatusRequest(
        @NotNull(message = "Le statut est obligatoire")
        CommentStatus status
) {
}
