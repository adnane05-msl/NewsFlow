package com.newsflow.controller;

import com.newsflow.cache.CacheService;
import com.newsflow.cache.ViewCounterService;
import com.newsflow.config.AppProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import com.newsflow.dto.ArticleDetailDto;
import com.newsflow.dto.ArticleSummaryDto;
import com.newsflow.dto.PagedResponse;
import com.newsflow.service.ArticleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/articles")
@Tag(name = "Articles", description = "Consultation publique des articles publiés")
public class ArticleController {

    private final ViewCounterService views;
    private final CacheService cache;
    private final AppProperties.Cache ttl;
    private final ArticleService articleService;

    public ArticleController(ArticleService articleService, CacheService cache, AppProperties props, ViewCounterService views) {
        this.views = views;
        this.cache = cache;
        this.ttl = props.getCache();
        this.articleService = articleService;
    }

    @GetMapping
    @Operation(summary = "Lister les articles publiés avec pagination")
    public PagedResponse<ArticleSummaryDto> listPublished(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size,
            @RequestParam(defaultValue = "publishedAt,desc") String sort
    ) {
        return current(articleService.getPublishedArticles(page, size, sort));
    }

    @GetMapping("/search")
    @Operation(summary = "Rechercher des articles publiés (plein texte français + filtres)")
    public PagedResponse<ArticleSummaryDto> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String tag,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size,
            @RequestParam(required = false) String sort
    ) {
        return current(articleService.searchPublishedArticles(q, category, tag, page, size, sort));
    }

    @GetMapping("/author/{id}")
    @Operation(summary = "Lister les articles publiés d’un auteur")
    public PagedResponse<ArticleSummaryDto> byAuthor(
            @PathVariable String id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size
    ) {
        return current(articleService.getPublishedByAuthor(id, page, size));
    }

    @GetMapping("/category/{slug}")
    @Operation(summary = "Lister les articles publiés d'une rubrique")
    public PagedResponse<ArticleSummaryDto> byCategory(
            @PathVariable String slug,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size
    ) {
        PagedResponse<ArticleSummaryDto> data = cache.read("category:" + slug + ":page:" + Math.max(page, 0)
                        + ":size:" + Math.min(50, Math.max(1, size)), ttl.getTtlCategory(),
                new TypeReference<>() {}, () -> articleService.getPublishedByCategorySlug(slug, page, size));
        return current(data);
    }

    @GetMapping("/tag/{slug}")
    @Operation(summary = "Lister les articles publiés associés à un tag")
    public PagedResponse<ArticleSummaryDto> byTag(
            @PathVariable String slug,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size
    ) {
        return current(articleService.getPublishedByTagSlug(slug, page, size));
    }

    @GetMapping("/id/{id}")
    @Operation(summary = "Consulter un article publié par son identifiant ObjectId")
    public ArticleDetailDto getById(@PathVariable String id) {
        ArticleDetailDto article = cache.read("article:id:" + id.toLowerCase(java.util.Locale.ROOT), ttl.getTtlArticle(),
                new TypeReference<>() {}, () -> articleService.getPublishedArticleById(id));
        return views.detail(article, false);
    }

    @GetMapping("/{slug}")
    @Operation(summary = "Consulter un article publié par son slug")
    public ArticleDetailDto getBySlug(@PathVariable String slug,
                                      @RequestParam(defaultValue = "true") boolean trackView) {
        ArticleDetailDto article = cache.read("article:slug:" + slug, ttl.getTtlArticle(),
                new TypeReference<>() {}, () -> articleService.getPublishedArticleBySlug(slug));
        return views.detail(article, trackView);
    }

    @GetMapping("/{id}/related")
    @Operation(summary = "Récupérer les articles liés selon les tags communs")
    public List<ArticleSummaryDto> related(@PathVariable String id) {
        List<ArticleSummaryDto> related = cache.read("related:" + id.toLowerCase(java.util.Locale.ROOT), ttl.getTtlRelated(),
                new TypeReference<>() {}, () -> articleService.getRelatedArticles(id));
        return views.refresh(related);
    }

    private PagedResponse<ArticleSummaryDto> current(PagedResponse<ArticleSummaryDto> data) {
        return new PagedResponse<>(views.refresh(data.content()), data.page(), data.size(),
                data.totalElements(), data.totalPages(), data.last());
    }
}
