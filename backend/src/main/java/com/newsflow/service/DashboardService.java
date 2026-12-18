package com.newsflow.service;

import com.newsflow.dto.CategoryStatsDto;
import com.newsflow.dto.DashboardStatsDto;
import com.newsflow.model.ArticleStatus;
import com.newsflow.model.CommentStatus;
import com.newsflow.repository.ArticleRepository;
import com.newsflow.repository.AuthorRepository;
import com.newsflow.repository.CategoryRepository;
import com.newsflow.repository.CommentRepository;
import com.newsflow.repository.TagRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class DashboardService {

    private final ArticleRepository articleRepository;
    private final AuthorRepository authorRepository;
    private final CategoryRepository categoryRepository;
    private final TagRepository tagRepository;
    private final CommentRepository commentRepository;

    public DashboardService(
            ArticleRepository articleRepository,
            AuthorRepository authorRepository,
            CategoryRepository categoryRepository,
            TagRepository tagRepository,
            CommentRepository commentRepository
    ) {
        this.articleRepository = articleRepository;
        this.authorRepository = authorRepository;
        this.categoryRepository = categoryRepository;
        this.tagRepository = tagRepository;
        this.commentRepository = commentRepository;
    }

    public DashboardStatsDto getDashboardStats() {
        long totalArticles = articleRepository.count();
        long publishedArticles = articleRepository.countByStatus(ArticleStatus.PUBLISHED);
        long draftArticles = articleRepository.countByStatus(ArticleStatus.DRAFT);
        long totalAuthors = authorRepository.count();
        long totalCategories = categoryRepository.count();
        long totalTags = tagRepository.count();
        long totalComments = commentRepository.count();
        long pendingComments = commentRepository.countByStatus(CommentStatus.PENDING);
        long approvedComments = commentRepository.countByStatus(CommentStatus.APPROVED);
        List<CategoryStatsDto> categoryStats = articleRepository.aggregateCategoryStats();

        return new DashboardStatsDto(
                totalArticles,
                publishedArticles,
                draftArticles,
                totalAuthors,
                totalCategories,
                totalTags,
                totalComments,
                pendingComments,
                approvedComments,
                categoryStats
        );
    }

    public List<CategoryStatsDto> getCategoryStats() {
        return articleRepository.aggregateCategoryStats();
    }
}
