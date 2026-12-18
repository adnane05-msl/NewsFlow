package com.newsflow.controller;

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

    private final ArticleService articleService;

    public ArticleController(ArticleService articleService) {
        this.articleService = articleService;
    }

    @GetMapping
    @Operation(summary = "Lister les articles publiés avec pagination")
    public PagedResponse<ArticleSummaryDto> listPublished(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size,
            @RequestParam(defaultValue = "publishedAt,desc") String sort
    ) {
        return articleService.getPublishedArticles(page, size, sort);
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
        return articleService.searchPublishedArticles(q, category, tag, page, size, sort);
    }

    @GetMapping("/category/{slug}")
    @Operation(summary = "Lister les articles publiés d'une rubrique")
    public PagedResponse<ArticleSummaryDto> byCategory(
            @PathVariable String slug,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size
    ) {
        return articleService.getPublishedByCategorySlug(slug, page, size);
    }

    @GetMapping("/tag/{slug}")
    @Operation(summary = "Lister les articles publiés associés à un tag")
    public PagedResponse<ArticleSummaryDto> byTag(
            @PathVariable String slug,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size
    ) {
        return articleService.getPublishedByTagSlug(slug, page, size);
    }

    @GetMapping("/id/{id}")
    @Operation(summary = "Consulter un article publié par son identifiant ObjectId")
    public ArticleDetailDto getById(@PathVariable String id) {
        return articleService.getPublishedArticleById(id);
    }

    @GetMapping("/{slug}")
    @Operation(summary = "Consulter un article publié par son slug")
    public ArticleDetailDto getBySlug(@PathVariable String slug) {
        return articleService.getPublishedArticleBySlug(slug);
    }

    @GetMapping("/{id}/related")
    @Operation(summary = "Récupérer les articles liés selon les tags communs")
    public List<ArticleSummaryDto> related(@PathVariable String id) {
        return articleService.getRelatedArticles(id);
    }
}
