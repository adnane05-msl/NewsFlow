package com.newsflow.repository;

import com.newsflow.model.Article;
import com.newsflow.model.ArticleStatus;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ArticleRepository extends MongoRepository<Article, ObjectId>, ArticleRepositoryCustom {

    Optional<Article> findBySlugAndStatus(String slug, ArticleStatus status);

    Optional<Article> findByIdAndStatus(ObjectId id, ArticleStatus status);

    Optional<Article> findBySlug(String slug);

    boolean existsBySlug(String slug);

    Page<Article> findByStatus(ArticleStatus status, Pageable pageable);

    Page<Article> findByStatusOrderByPublishedAtDesc(ArticleStatus status, Pageable pageable);

    Page<Article> findByStatusAndCategoryIdOrderByPublishedAtDesc(ArticleStatus status, ObjectId categoryId, Pageable pageable);

    @Query("{ 'status': ?0, 'tags.slug': ?1 }")
    Page<Article> findByStatusAndTagSlugOrderByPublishedAtDesc(ArticleStatus status, String tagSlug, Pageable pageable);

    List<Article> findByStatusAndFeaturedTrueOrderByPublishedAtDesc(ArticleStatus status, Pageable pageable);

    List<Article> findByStatusAndBreakingTrueOrderByPublishedAtDesc(ArticleStatus status, Pageable pageable);

    long countByStatus(ArticleStatus status);

    long countByCategoryId(ObjectId categoryId);

    Page<Article> findByStatusAndAuthorIdOrderByPublishedAtDesc(ArticleStatus status, ObjectId authorId, Pageable pageable);

    long countByAuthorId(ObjectId authorId);
}
