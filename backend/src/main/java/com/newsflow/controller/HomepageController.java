package com.newsflow.controller;

import com.newsflow.cache.CacheService;
import com.newsflow.cache.ViewCounterService;
import com.newsflow.config.AppProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import com.newsflow.dto.HomepageDto;
import com.newsflow.service.ArticleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/homepage")
@Tag(name = "Accueil", description = "Données agrégées de la page d'accueil")
public class HomepageController {

    private final ViewCounterService views;
    private final CacheService cache;
    private final AppProperties.Cache ttl;
    private final ArticleService articleService;

    public HomepageController(ArticleService articleService, CacheService cache, AppProperties props, ViewCounterService views) {
        this.views = views;
        this.cache = cache;
        this.ttl = props.getCache();
        this.articleService = articleService;
    }

    @GetMapping
    @Operation(summary = "Récupérer les données de la page d'accueil")
    public HomepageDto getHomepage() {
        HomepageDto home = cache.read("homepage", ttl.getTtlHomepage(),
                new TypeReference<>() {}, () -> articleService.getHomepage());
        return views.refresh(home);
    }
}
