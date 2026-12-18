package com.newsflow.controller;

import com.newsflow.dto.TagDto;
import com.newsflow.dto.TagRequest;
import com.newsflow.service.TagService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/tags")
@Tag(name = "Administration - Tags", description = "Gestion CRUD des tags et synchronisation avec les articles")
public class AdminTagController {

    private final TagService tagService;

    public AdminTagController(TagService tagService) {
        this.tagService = tagService;
    }

    @GetMapping
    @Operation(summary = "Lister ou rechercher des tags")
    public List<TagDto> list(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "200") int limit
    ) {
        return tagService.listTags(q, limit);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Récupérer un tag par son identifiant")
    public TagDto getById(@PathVariable String id) {
        return tagService.getTagById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer un nouveau tag")
    public TagDto create(@Valid @RequestBody TagRequest request) {
        return tagService.createTag(request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Mettre à jour un tag et propager aux articles")
    public TagDto update(
            @PathVariable String id,
            @Valid @RequestBody TagRequest request
    ) {
        return tagService.updateTag(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer un tag et nettoyer ses références dans les articles")
    public void delete(@PathVariable String id) {
        tagService.deleteTag(id);
    }
}
