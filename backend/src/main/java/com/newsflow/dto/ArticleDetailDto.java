package com.newsflow.dto;

import com.newsflow.model.ArticleStatus;

import java.time.Instant;
import java.util.List;

public record ArticleDetailDto(
        String id,
        String title,
        String slug,
        String summary,
        String content,
        String coverImage,
        AuthorDto author,
        CategoryDto category,
        List<TagDto> tags,
        ArticleStatus status,
        boolean featured,
        boolean breaking,
        long viewCount,
        Instant createdAt,
        Instant publishedAt,
        Instant updatedAt
) {
    public ArticleDetailDto withViews(long views) {
        return new ArticleDetailDto(id, title, slug, summary, content, coverImage, author, category,
                 tags, status, featured, breaking, views, createdAt, publishedAt, updatedAt);
    }
}
