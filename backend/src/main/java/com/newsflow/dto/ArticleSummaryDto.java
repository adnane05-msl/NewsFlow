package com.newsflow.dto;

import com.newsflow.model.ArticleStatus;

import java.time.Instant;
import java.util.List;

public record ArticleSummaryDto(
        String id,
        String title,
        String slug,
        String summary,
        String coverImage,
        AuthorDto author,
        CategoryDto category,
        List<TagDto> tags,
        ArticleStatus status,
        boolean featured,
        boolean breaking,
        long viewCount,
        Instant publishedAt,
        Instant createdAt
) {
    public ArticleSummaryDto withViews(long views) {
        return new ArticleSummaryDto(id, title, slug, summary, coverImage, author, category,
                 tags, status, featured, breaking, views, publishedAt, createdAt);
    }
}
