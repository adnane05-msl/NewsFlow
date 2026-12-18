package com.newsflow.controller;

import com.newsflow.dto.ArticleAdminRequest;
import com.newsflow.dto.ArticleDetailDto;
import com.newsflow.dto.ArticleSummaryDto;
import com.newsflow.dto.PagedResponse;
import com.newsflow.model.ArticleStatus;
import com.newsflow.service.ArticleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/articles")
@Tag(name = "Administration - Articles", description = "Gestion éditoriale CRUD des articles")
public class AdminArticleController {

    private final ArticleService articleService;

    public AdminArticleController(ArticleService articleService) {
        this.articleService = articleService;
    }

    @GetMapping
    @Operation(summary = "Lister tous les articles (brouillons et publiés) avec filtres")
    public PagedResponse<ArticleSummaryDto> list(
            @RequestParam(required = false) ArticleStatus status,
            @RequestParam(required = false) String categoryId,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size
    ) {
        return articleService.getAdminArticles(status, categoryId, q, page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Récupérer le détail d'un article (brouillon ou publié) pour édition")
    public ArticleDetailDto getById(@PathVariable String id) {
        return articleService.getAdminArticleById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer un nouvel article")
    public ArticleDetailDto create(@Valid @RequestBody ArticleAdminRequest request) {
        return articleService.createArticle(request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Mettre à jour un article existant")
    public ArticleDetailDto update(
            @PathVariable String id,
            @Valid @RequestBody ArticleAdminRequest request
    ) {
        return articleService.updateArticle(id, request);
    }

    @PatchMapping("/{id}/publish")
    @Operation(summary = "Publier un article")
    public ArticleDetailDto publish(@PathVariable String id) {
        return articleService.publishArticle(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer un article et ses commentaires associés")
    public void delete(@PathVariable String id) {
        articleService.deleteArticle(id);
    }
}
