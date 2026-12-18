package com.newsflow.mapper;

import com.newsflow.dto.ArticleDetailDto;
import com.newsflow.dto.ArticleSummaryDto;
import com.newsflow.dto.TagDto;
import com.newsflow.model.Article;
import com.newsflow.model.Author;
import com.newsflow.model.Category;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ArticleMapper {

    private final ReferenceMapper referenceMapper;

    public ArticleMapper(ReferenceMapper referenceMapper) {
        this.referenceMapper = referenceMapper;
    }

    public ArticleSummaryDto toSummaryDto(Article article, Author author, Category category) {
        List<TagDto> tags = article.getTags().stream()
                .map(referenceMapper::toDto)
                .toList();

        return new ArticleSummaryDto(
                article.getId().toHexString(),
                article.getTitle(),
                article.getSlug(),
                article.getSummary(),
                article.getCoverImage(),
                referenceMapper.toDto(author),
                referenceMapper.toDto(category),
                tags,
                article.getStatus(),
                article.isFeatured(),
                article.isBreaking(),
                article.getViewCount(),
                article.getPublishedAt(),
                article.getCreatedAt()
        );
    }

    public ArticleDetailDto toDetailDto(Article article, Author author, Category category) {
        List<TagDto> tags = article.getTags().stream()
                .map(referenceMapper::toDto)
                .toList();

        return new ArticleDetailDto(
                article.getId().toHexString(),
                article.getTitle(),
                article.getSlug(),
                article.getSummary(),
                article.getContent(),
                article.getCoverImage(),
                referenceMapper.toDto(author),
                referenceMapper.toDto(category),
                tags,
                article.getStatus(),
                article.isFeatured(),
                article.isBreaking(),
                article.getViewCount(),
                article.getCreatedAt(),
                article.getPublishedAt(),
                article.getUpdatedAt()
        );
    }
}
