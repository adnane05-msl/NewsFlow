package com.newsflow.controller;

import com.newsflow.dto.AuthorDto;
import com.newsflow.dto.CategoryDto;
import com.newsflow.dto.PagedResponse;
import com.newsflow.dto.TagDto;
import com.newsflow.service.AuthorService;
import com.newsflow.service.CategoryService;
import com.newsflow.service.TagService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
@Tag(name = "Référentiels", description = "Rubriques, tags et auteurs")
public class CatalogController {

    private final CategoryService categoryService;
    private final TagService tagService;
    private final AuthorService authorService;

    public CatalogController(
            CategoryService categoryService,
            TagService tagService,
            AuthorService authorService
    ) {
        this.categoryService = categoryService;
        this.tagService = tagService;
        this.authorService = authorService;
    }

    @GetMapping("/categories")
    @Operation(summary = "Lister toutes les rubriques")
    public List<CategoryDto> listCategories() {
        return categoryService.listAllCategories();
    }

    @GetMapping("/tags")
    @Operation(summary = "Lister ou rechercher des tags")
    public List<TagDto> listTags(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "200") int limit
    ) {
        return tagService.listTags(q, limit);
    }

    @GetMapping("/authors")
    @Operation(summary = "Lister les auteurs avec pagination")
    public PagedResponse<AuthorDto> listAuthors(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size
    ) {
        return authorService.listAuthors(page, size);
    }

    @GetMapping("/authors/{id}")
    @Operation(summary = "Consulter le profil d'un auteur")
    public AuthorDto getAuthor(@PathVariable String id) {
        return authorService.getAuthorById(id);
    }
}
