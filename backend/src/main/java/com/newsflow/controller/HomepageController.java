package com.newsflow.controller;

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

    private final ArticleService articleService;

    public HomepageController(ArticleService articleService) {
        this.articleService = articleService;
    }

    @GetMapping
    @Operation(summary = "Récupérer les données de la page d'accueil")
    public HomepageDto getHomepage() {
        return articleService.getHomepage();
    }
}
