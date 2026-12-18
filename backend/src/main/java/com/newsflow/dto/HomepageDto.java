package com.newsflow.dto;

import java.util.List;

public record HomepageDto(
        List<ArticleSummaryDto> breakingArticles,
        ArticleSummaryDto featuredArticle,
        List<ArticleSummaryDto> secondaryArticles,
        List<ArticleSummaryDto> latestArticles,
        List<CategorySectionDto> categorySections
) {
    public record CategorySectionDto(
            CategoryDto category,
            List<ArticleSummaryDto> articles
    ) {
    }
}
