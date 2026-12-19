package com.newsflow.service;

import com.newsflow.cache.CacheService;
import com.newsflow.dto.ArticleAdminRequest;
import com.newsflow.dto.ArticleDetailDto;
import com.newsflow.dto.ArticleSummaryDto;
import com.newsflow.dto.HomepageDto;
import com.newsflow.dto.PagedResponse;
import com.newsflow.exception.ConflictException;
import com.newsflow.exception.ResourceNotFoundException;
import com.newsflow.mapper.ArticleMapper;
import com.newsflow.mapper.ReferenceMapper;
import com.newsflow.model.Article;
import com.newsflow.model.ArticleStatus;
import com.newsflow.model.Author;
import com.newsflow.model.Category;
import com.newsflow.model.EmbeddedTag;
import com.newsflow.model.Tag;
import com.newsflow.repository.ArticleRepository;
import com.newsflow.repository.AuthorRepository;
import com.newsflow.repository.CategoryRepository;
import com.newsflow.repository.CommentRepository;
import com.newsflow.repository.TagRepository;
import com.newsflow.security.SlugUtils;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Page;
import com.newsflow.exception.BadRequestException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ArticleService {

    private static final int MAX_PAGE_SIZE = 50;

    private final ArticleRepository articleRepository;
    private final AuthorRepository authorRepository;
    private final CategoryRepository categoryRepository;
    private final TagRepository tagRepository;
    private final CommentRepository commentRepository;
    private final ArticleMapper articleMapper;
    private final ReferenceMapper referenceMapper;

    private final CacheService cache;

    public ArticleService(
            ArticleRepository articleRepository,
            AuthorRepository authorRepository,
            CategoryRepository categoryRepository,
            TagRepository tagRepository,
            CommentRepository commentRepository,
            ArticleMapper articleMapper,
            ReferenceMapper referenceMapper,
            CacheService cache
    ) {
        this.cache = cache;
        this.articleRepository = articleRepository;
        this.authorRepository = authorRepository;
        this.categoryRepository = categoryRepository;
        this.tagRepository = tagRepository;
        this.commentRepository = commentRepository;
        this.articleMapper = articleMapper;
        this.referenceMapper = referenceMapper;
    }

    public HomepageDto getHomepage() {
        List<Article> breaking = articleRepository
                .findByStatusAndBreakingTrueOrderByPublishedAtDesc(ArticleStatus.PUBLISHED, PageRequest.of(0, 5));
        List<Article> featuredList = articleRepository
                .findByStatusAndFeaturedTrueOrderByPublishedAtDesc(ArticleStatus.PUBLISHED, PageRequest.of(0, 5));
        Page<Article> latestPage = articleRepository
                .findByStatusOrderByPublishedAtDesc(ArticleStatus.PUBLISHED, PageRequest.of(0, 12));

        List<Category> categories = categoryRepository.findAllByOrderByNameAsc();
        List<Category> topCategories = categories.stream().limit(4).toList();
        Map<ObjectId, List<Article>> byCategory = new HashMap<>();
        for (Category cat : topCategories) {
            Page<Article> catPage = articleRepository.findByStatusAndCategoryIdOrderByPublishedAtDesc(
                    ArticleStatus.PUBLISHED, cat.getId(), PageRequest.of(0, 4));
            byCategory.put(cat.getId(), catPage.getContent());
        }

        // Pré-chargement en batch de tous les auteurs et rubriques nécessaires
        List<Article> allArticles = new ArrayList<>();
        allArticles.addAll(breaking);
        allArticles.addAll(featuredList);
        allArticles.addAll(latestPage.getContent());
        byCategory.values().forEach(allArticles::addAll);

        Map<ObjectId, Author> authorsMap = loadAuthorsMap(allArticles);
        Map<ObjectId, Category> categoriesMap = loadCategoriesMap(categories);

        List<ArticleSummaryDto> breakingDtos = mapSummaries(breaking, authorsMap, categoriesMap);
        List<ArticleSummaryDto> featuredDtos = mapSummaries(featuredList, authorsMap, categoriesMap);

        ArticleSummaryDto hero = !featuredDtos.isEmpty() ? featuredDtos.get(0) : null;
        List<ArticleSummaryDto> secondary = featuredDtos.size() > 1
                ? featuredDtos.subList(1, Math.min(featuredDtos.size(), 4))
                : List.of();
        List<ArticleSummaryDto> latestDtos = mapSummaries(latestPage.getContent(), authorsMap, categoriesMap);

        List<HomepageDto.CategorySectionDto> sections = topCategories.stream()
                .map(cat -> new HomepageDto.CategorySectionDto(
                        referenceMapper.toDto(cat),
                        mapSummaries(byCategory.getOrDefault(cat.getId(), List.of()), authorsMap, categoriesMap)
                ))
                .toList();

        return new HomepageDto(breakingDtos, hero, secondary, latestDtos, sections);
    }

    private Sort publicationSort(String sort) {
        return switch (sort) {
            case "publishedAt,asc" -> Sort.by(Sort.Direction.ASC, "publishedAt");
            case "publishedAt,desc" -> Sort.by(Sort.Direction.DESC, "publishedAt");
            default -> throw new BadRequestException("Tri attendu : publishedAt,asc ou publishedAt,desc");
        };
    }

    public PagedResponse<ArticleSummaryDto> getPublishedArticles(int page, int size, String sort) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), clampSize(size), publicationSort(sort));
        Page<Article> articlePage = articleRepository.findByStatus(ArticleStatus.PUBLISHED, pageable);
        return toSummaryPagedResponse(articlePage);
    }

    public ArticleDetailDto getPublishedArticleBySlug(String slug) {
        Article article = articleRepository.findBySlugAndStatus(slug, ArticleStatus.PUBLISHED)
                .orElseThrow(() -> new ResourceNotFoundException("Article publié introuvable : " + slug));
        return toDetailDto(article);
    }

    public ArticleDetailDto getPublishedArticleById(String id) {
        ObjectId objectId = AuthorService.parseId(id, "article");
        Article article = articleRepository.findByIdAndStatus(objectId, ArticleStatus.PUBLISHED)
                .orElseThrow(() -> new ResourceNotFoundException("Article publié introuvable."));
        return toDetailDto(article);
    }

    public PagedResponse<ArticleSummaryDto> getPublishedByAuthor(String id, int page, int size) {
        ObjectId authorId = AuthorService.parseId(id, "auteur");
        if (!authorRepository.existsById(authorId)) {
            throw new ResourceNotFoundException("Auteur introuvable.");
        }
        return toSummaryPagedResponse(articleRepository.findByStatusAndAuthorIdOrderByPublishedAtDesc(
                ArticleStatus.PUBLISHED, authorId, PageRequest.of(Math.max(0, page), clampSize(size))));
    }

    public PagedResponse<ArticleSummaryDto> getPublishedByCategorySlug(String categorySlug, int page, int size) {
        Category category = categoryRepository.findBySlug(categorySlug)
                .orElseThrow(() -> new ResourceNotFoundException("Rubrique introuvable : " + categorySlug));
        PageRequest pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        Page<Article> articlePage = articleRepository.findByStatusAndCategoryIdOrderByPublishedAtDesc(
                ArticleStatus.PUBLISHED, category.getId(), pageable);
        return toSummaryPagedResponse(articlePage);
    }

    public PagedResponse<ArticleSummaryDto> getPublishedByTagSlug(String tagSlug, int page, int size) {
        if (!tagRepository.existsBySlug(tagSlug)) {
            throw new ResourceNotFoundException("Tag introuvable : " + tagSlug);
        }
        PageRequest pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        Page<Article> articlePage = articleRepository.findByStatusAndTagSlugOrderByPublishedAtDesc(
                ArticleStatus.PUBLISHED, tagSlug, pageable);
        return toSummaryPagedResponse(articlePage);
    }

    public PagedResponse<ArticleSummaryDto> searchPublishedArticles(
            String q, String categorySlug, String tagSlug, int page, int size, String sort) {
        boolean hasText = q != null && !q.isBlank();
        boolean byScore = "textScore,desc".equals(sort);
        if (byScore && !hasText) {
            throw new BadRequestException("Le tri par pertinence exige une recherche non vide");
        }
        Sort order = byScore || (sort == null && hasText)
                ? Sort.unsorted()
                : publicationSort(sort == null ? "publishedAt,desc" : sort);
        ObjectId categoryId = null;
        if (categorySlug != null && !categorySlug.isBlank()) {
            Category cat = categoryRepository.findBySlug(categorySlug.trim())
                    .orElseThrow(() -> new ResourceNotFoundException("Rubrique introuvable : " + categorySlug));
            categoryId = cat.getId();
        }
        PageRequest pageable = PageRequest.of(Math.max(page, 0), clampSize(size), order);
        Page<Article> articlePage = articleRepository.searchPublishedArticles(q, categoryId, tagSlug, pageable);
        return toSummaryPagedResponse(articlePage);
    }

    public List<ArticleSummaryDto> getRelatedArticles(String articleId) {
        ObjectId id = AuthorService.parseId(articleId, "article");
        Article source = articleRepository.findByIdAndStatus(id, ArticleStatus.PUBLISHED)
                .orElseThrow(() -> new ResourceNotFoundException("Article publié introuvable."));
        List<String> tagSlugs = source.getTags().stream().map(EmbeddedTag::getSlug).toList();
        List<Article> related = articleRepository.findRelatedArticles(id, tagSlugs, 4);
        return mapSummariesBatch(related);
    }

    // --- Opérations Administrateur ---

    public PagedResponse<ArticleSummaryDto> getAdminArticles(
            ArticleStatus status, String categoryId, String q, int page, int size) {
        ObjectId catId = (categoryId != null && !categoryId.isBlank())
                ? AuthorService.parseId(categoryId, "rubrique")
                : null;
        PageRequest pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        Page<Article> articlePage = articleRepository.findAdminArticles(status, catId, q, pageable);
        return toSummaryPagedResponse(articlePage);
    }

    public ArticleDetailDto getAdminArticleById(String id) {
        ObjectId objectId = AuthorService.parseId(id, "article");
        Article article = articleRepository.findById(objectId)
                .orElseThrow(() -> new ResourceNotFoundException("Article introuvable."));
        return toDetailDto(article);
    }

    public ArticleDetailDto createArticle(ArticleAdminRequest request) {
        ObjectId authorId = AuthorService.parseId(request.authorId(), "auteur");
        Author author = authorRepository.findById(authorId)
                .orElseThrow(() -> new ResourceNotFoundException("Auteur introuvable."));

        ObjectId categoryId = AuthorService.parseId(request.categoryId(), "rubrique");
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Rubrique introuvable."));

        List<EmbeddedTag> embeddedTags = resolveEmbeddedTags(request.tagIds());
        String slug = resolveUniqueArticleSlug(request.slug(), request.title(), null);

        Instant now = Instant.now();
        Article article = new Article();
        article.setTitle(request.title().trim());
        article.setSlug(slug);
        article.setSummary(request.summary().trim());
        article.setContent(request.content().trim());
        article.setCoverImage(resolveCoverImage(request.coverImage(), category.getSlug()));
        article.setAuthorId(author.getId());
        article.setCategoryId(category.getId());
        article.setTags(embeddedTags);
        article.setStatus(request.status());
        article.setFeatured(request.featured());
        article.setBreaking(request.breaking());
        article.setViewCount(0L);
        article.setCreatedAt(now);
        article.setUpdatedAt(now);
        if (request.status() == ArticleStatus.PUBLISHED) {
            article.setPublishedAt(now);
        }

        Article saved = articleRepository.save(article);
        cache.invalidate("category:" + category.getSlug());
        return articleMapper.toDetailDto(saved, author, category);
    }

    public ArticleDetailDto updateArticle(String id, ArticleAdminRequest request) {
        ObjectId objectId = AuthorService.parseId(id, "article");
        Article article = articleRepository.findById(objectId)
                .orElseThrow(() -> new ResourceNotFoundException("Article introuvable."));

        String oldGroup = categoryGroup(article);
        ObjectId authorId = AuthorService.parseId(request.authorId(), "auteur");
        Author author = authorRepository.findById(authorId)
                .orElseThrow(() -> new ResourceNotFoundException("Auteur introuvable."));

        ObjectId categoryId = AuthorService.parseId(request.categoryId(), "rubrique");
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Rubrique introuvable."));

        String slug = resolveUniqueArticleSlug(request.slug(), request.title(), objectId);
        List<EmbeddedTag> embeddedTags = resolveEmbeddedTags(request.tagIds());

        Instant now = Instant.now();
        article.setTitle(request.title().trim());
        article.setSlug(slug);
        article.setSummary(request.summary().trim());
        article.setContent(request.content().trim());
        article.setCoverImage(resolveCoverImage(request.coverImage(), category.getSlug()));
        article.setAuthorId(author.getId());
        article.setCategoryId(category.getId());
        article.setTags(embeddedTags);
        article.setStatus(request.status());
        article.setFeatured(request.featured());
        article.setBreaking(request.breaking());
        article.setUpdatedAt(now);

        if (request.status() == ArticleStatus.PUBLISHED && article.getPublishedAt() == null) {
            article.setPublishedAt(now);
        } else if (request.status() == ArticleStatus.DRAFT) {
            article.setPublishedAt(null);
        }

        Article saved = articleRepository.save(article);
        cache.invalidate("article:" + objectId, oldGroup, "category:" + category.getSlug());
        return articleMapper.toDetailDto(saved, author, category);
    }

    public ArticleDetailDto publishArticle(String id) {
        ObjectId objectId = AuthorService.parseId(id, "article");
        Article article = articleRepository.findById(objectId)
                .orElseThrow(() -> new ResourceNotFoundException("Article introuvable."));
        Instant now = Instant.now();
        article.setStatus(ArticleStatus.PUBLISHED);
        if (article.getPublishedAt() == null) {
            article.setPublishedAt(now);
        }
        article.setUpdatedAt(now);
        Article saved = articleRepository.save(article);
        cache.invalidate("article:" + objectId, categoryGroup(saved));
        return toDetailDto(saved);
    }

    public void deleteArticle(String id) {
        ObjectId objectId = AuthorService.parseId(id, "article");
        Article article = articleRepository.findById(objectId)
                .orElseThrow(() -> new ResourceNotFoundException("Article introuvable."));
        String group = categoryGroup(article);
        commentRepository.deleteByArticleId(objectId);
        articleRepository.deleteById(objectId);
        cache.invalidate("article:" + objectId, group);
    }

    private String categoryGroup(Article article) {
        return categoryRepository.findById(article.getCategoryId())
                .map(category -> "category:" + category.getSlug()).orElse(null);
    }

    // --- Helpers internes ---

    private int clampSize(int size) {
        return Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
    }

    private String resolveCoverImage(String coverImage, String categorySlug) {
        if (coverImage != null && !coverImage.isBlank()) {
            return coverImage.trim();
        }
        return "/images/covers/" + categorySlug + "-1.svg";
    }

    private String resolveUniqueArticleSlug(String requestedSlug, String title, ObjectId excludeId) {
        String base = (requestedSlug != null && !requestedSlug.isBlank())
                ? SlugUtils.slugify(requestedSlug)
                : SlugUtils.slugify(title);
        var existing = articleRepository.findBySlug(base);
        if (existing.isEmpty() || (excludeId != null && existing.get().getId().equals(excludeId))) {
            return base;
        }
        if (requestedSlug != null && !requestedSlug.isBlank()) {
            throw new ConflictException("Un article utilise déjà le slug '" + base + "'.");
        }
        return base + "-" + UUID.randomUUID().toString().substring(0, 6);
    }

    private List<EmbeddedTag> resolveEmbeddedTags(List<String> tagIds) {
        if (tagIds == null || tagIds.isEmpty()) {
            return List.of();
        }
        List<ObjectId> ids = tagIds.stream()
                .map(tid -> AuthorService.parseId(tid, "tag"))
                .distinct()
                .toList();
        Iterable<Tag> found = tagRepository.findAllById(ids);
        List<EmbeddedTag> result = new ArrayList<>();
        for (Tag tag : found) {
            result.add(new EmbeddedTag(tag.getId(), tag.getName(), tag.getSlug()));
        }
        if (result.size() != ids.size()) {
            throw new ResourceNotFoundException("Un ou plusieurs tags spécifiés sont introuvables.");
        }
        return result;
    }

    private ArticleDetailDto toDetailDto(Article article) {
        Author author = article.getAuthorId() != null
                ? authorRepository.findById(article.getAuthorId()).orElse(null) : null;
        Category category = article.getCategoryId() != null
                ? categoryRepository.findById(article.getCategoryId()).orElse(null) : null;
        return articleMapper.toDetailDto(article, author, category);
    }

    private PagedResponse<ArticleSummaryDto> toSummaryPagedResponse(Page<Article> articlePage) {
        List<ArticleSummaryDto> dtos = mapSummariesBatch(articlePage.getContent());
        return new PagedResponse<>(
                dtos,
                articlePage.getNumber(),
                articlePage.getSize(),
                articlePage.getTotalElements(),
                articlePage.getTotalPages(),
                articlePage.isLast()
        );
    }

    public List<ArticleSummaryDto> publishedByIds(java.util.Set<String> ids) {
        Map<String, Article> published = new HashMap<>();
        articleRepository.findAllById(ids.stream().map(ObjectId::new).toList()).forEach(article -> {
            if (article.getStatus() == ArticleStatus.PUBLISHED) {
                published.put(article.getId().toHexString(), article);
            }
        });
        return mapSummariesBatch(ids.stream().map(published::get).filter(java.util.Objects::nonNull).toList());
    }

    private List<ArticleSummaryDto> mapSummariesBatch(List<Article> articles) {
        if (articles.isEmpty()) {
            return List.of();
        }
        Map<ObjectId, Author> authorsMap = loadAuthorsMap(articles);
        Set<ObjectId> catIds = new HashSet<>();
        for (Article a : articles) {
            if (a.getCategoryId() != null) {
                catIds.add(a.getCategoryId());
            }
        }
        Map<ObjectId, Category> categoriesMap = new HashMap<>();
        categoryRepository.findAllById(catIds).forEach(c -> categoriesMap.put(c.getId(), c));
        return mapSummaries(articles, authorsMap, categoriesMap);
    }

    private Map<ObjectId, Author> loadAuthorsMap(List<Article> articles) {
        Set<ObjectId> authorIds = new HashSet<>();
        for (Article a : articles) {
            if (a.getAuthorId() != null) {
                authorIds.add(a.getAuthorId());
            }
        }
        Map<ObjectId, Author> map = new HashMap<>();
        if (!authorIds.isEmpty()) {
            authorRepository.findAllById(authorIds).forEach(a -> map.put(a.getId(), a));
        }
        return map;
    }

    private Map<ObjectId, Category> loadCategoriesMap(List<Category> categories) {
        Map<ObjectId, Category> map = new HashMap<>();
        for (Category c : categories) {
            map.put(c.getId(), c);
        }
        return map;
    }

    private List<ArticleSummaryDto> mapSummaries(
            List<Article> articles,
            Map<ObjectId, Author> authorsMap,
            Map<ObjectId, Category> categoriesMap
    ) {
        return articles.stream()
                .map(a -> articleMapper.toSummaryDto(
                        a,
                        authorsMap.get(a.getAuthorId()),
                        categoriesMap.get(a.getCategoryId())
                ))
                .toList();
    }
}
