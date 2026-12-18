package com.newsflow.controller;

import com.newsflow.dto.AuthorDto;
import com.newsflow.dto.AuthorRequest;
import com.newsflow.dto.PagedResponse;
import com.newsflow.service.AuthorService;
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

@RestController
@RequestMapping("/api/admin/authors")
@Tag(name = "Administration - Auteurs", description = "Gestion CRUD des auteurs")
public class AdminAuthorController {

    private final AuthorService authorService;

    public AdminAuthorController(AuthorService authorService) {
        this.authorService = authorService;
    }

    @GetMapping
    @Operation(summary = "Lister les auteurs avec pagination")
    public PagedResponse<AuthorDto> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return authorService.listAuthors(page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Récupérer un auteur par son identifiant")
    public AuthorDto getById(@PathVariable String id) {
        return authorService.getAuthorById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer un nouvel auteur")
    public AuthorDto create(@Valid @RequestBody AuthorRequest request) {
        return authorService.createAuthor(request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Mettre à jour un auteur existant")
    public AuthorDto update(
            @PathVariable String id,
            @Valid @RequestBody AuthorRequest request
    ) {
        return authorService.updateAuthor(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer un auteur")
    public void delete(@PathVariable String id) {
        authorService.deleteAuthor(id);
    }
}
