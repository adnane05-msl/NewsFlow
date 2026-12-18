package com.newsflow.controller;

import com.newsflow.dto.CommentCreateRequest;
import com.newsflow.dto.CommentDto;
import com.newsflow.dto.PagedResponse;
import com.newsflow.service.CommentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/articles/{articleId}/comments")
@Tag(name = "Commentaires", description = "Consultation et ajout de commentaires")
public class CommentController {

    private final CommentService commentService;

    public CommentController(CommentService commentService) {
        this.commentService = commentService;
    }

    @GetMapping
    @Operation(summary = "Lister les commentaires approuvés d'un article")
    public PagedResponse<CommentDto> listApproved(
            @PathVariable String articleId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return commentService.getApprovedComments(articleId, page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Publier un commentaire (soumis à modération)")
    public CommentDto create(
            @PathVariable String articleId,
            @Valid @RequestBody CommentCreateRequest request
    ) {
        return commentService.addComment(articleId, request);
    }
}
