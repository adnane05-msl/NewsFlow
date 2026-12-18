package com.newsflow.repository;

import com.newsflow.dto.CategoryStatsDto;
import com.newsflow.model.Article;
import com.newsflow.model.ArticleStatus;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface ArticleRepositoryCustom {

    Page<Article> searchPublishedArticles(String queryText, ObjectId categoryId, String tagSlug, Pageable pageable);

    List<Article> findRelatedArticles(ObjectId excludeArticleId, List<String> tagSlugs, int limit);

    List<CategoryStatsDto> aggregateCategoryStats();

    Page<Article> findAdminArticles(ArticleStatus status, ObjectId categoryId, String queryText, Pageable pageable);

    void updateEmbeddedTag(ObjectId tagId, String newName, String newSlug);

    void removeEmbeddedTag(ObjectId tagId);
}
