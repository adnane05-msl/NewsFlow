package com.newsflow.dto;

import java.util.List;

public record DashboardStatsDto(
        long totalArticles,
        long publishedArticles,
        long draftArticles,
        long totalAuthors,
        long totalCategories,
        long totalTags,
        long totalComments,
        long pendingComments,
        long approvedComments,
        List<CategoryStatsDto> categoryStats
) {
}
