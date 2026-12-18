package com.newsflow.dto;

import com.newsflow.model.CommentStatus;

import java.time.Instant;

public record CommentDto(
        String id,
        String articleId,
        String username,
        String content,
        CommentStatus status,
        Instant createdAt
) {
}
