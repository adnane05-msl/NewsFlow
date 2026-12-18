package com.newsflow.dto;

import java.time.Instant;

public record CategoryStatsDto(
        String categoryId,
        String name,
        String slug,
        long articleCount,
        long totalViews,
        double avgViews,
        Instant latestPublishedAt
) {
}
