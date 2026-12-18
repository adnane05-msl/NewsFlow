package com.newsflow.controller;

import com.newsflow.dto.CommentDto;
import com.newsflow.dto.CommentStatusRequest;
import com.newsflow.dto.PagedResponse;
import com.newsflow.model.CommentStatus;
import com.newsflow.service.CommentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/comments")
@Tag(name = "Administration - Commentaires", description = "Modération et suppression des commentaires")
public class AdminCommentController {

    private final CommentService commentService;

    public AdminCommentController(CommentService commentService) {
        this.commentService = commentService;
    }

    @GetMapping
    @Operation(summary = "Lister les commentaires avec filtrage optionnel par statut")
    public PagedResponse<CommentDto> list(
            @RequestParam(required = false) CommentStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return commentService.listAdminComments(status, page, size);
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Modifier le statut d'un commentaire (PENDING, APPROVED, REJECTED)")
    public CommentDto updateStatus(
            @PathVariable String id,
            @Valid @RequestBody CommentStatusRequest request
    ) {
        return commentService.updateStatus(id, request.status());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer définitivement un commentaire")
    public void delete(@PathVariable String id) {
        commentService.deleteComment(id);
    }
}
