package com.newsflow.service;

import com.newsflow.config.AppProperties;
import com.newsflow.dto.CommentCreateRequest;
import com.newsflow.dto.CommentDto;
import com.newsflow.dto.PagedResponse;
import com.newsflow.exception.ResourceNotFoundException;
import com.newsflow.mapper.ReferenceMapper;
import com.newsflow.model.Article;
import com.newsflow.model.ArticleStatus;
import com.newsflow.model.Comment;
import com.newsflow.model.CommentStatus;
import com.newsflow.repository.ArticleRepository;
import com.newsflow.repository.CommentRepository;
import com.newsflow.security.InputSanitizer;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class CommentService {

    private final CommentRepository commentRepository;
    private final ArticleRepository articleRepository;
    private final ReferenceMapper referenceMapper;
    private final AppProperties properties;

    public CommentService(
            CommentRepository commentRepository,
            ArticleRepository articleRepository,
            ReferenceMapper referenceMapper,
            AppProperties properties
    ) {
        this.commentRepository = commentRepository;
        this.articleRepository = articleRepository;
        this.referenceMapper = referenceMapper;
        this.properties = properties;
    }

    public PagedResponse<CommentDto> getApprovedComments(String articleId, int page, int size) {
        ObjectId id = AuthorService.parseId(articleId, "article");
        articleRepository.findByIdAndStatus(id, ArticleStatus.PUBLISHED)
                .orElseThrow(() -> new ResourceNotFoundException("Article publié introuvable."));

        int clampedSize = Math.min(Math.max(size, 1), 50);
        Page<CommentDto> comments = commentRepository
                .findByArticleIdAndStatusOrderByCreatedAtDesc(
                        id, CommentStatus.APPROVED, PageRequest.of(Math.max(page, 0), clampedSize))
                .map(referenceMapper::toDto);
        return PagedResponse.from(comments);
    }

    public CommentDto addComment(String articleId, CommentCreateRequest request) {
        ObjectId id = AuthorService.parseId(articleId, "article");
        Article article = articleRepository.findByIdAndStatus(id, ArticleStatus.PUBLISHED)
                .orElseThrow(() -> new ResourceNotFoundException("Impossible de commenter un article inexistant ou non publié."));

        Comment comment = new Comment();
        comment.setArticleId(article.getId());
        comment.setUsername(InputSanitizer.sanitizePlainText(request.username()));
        comment.setContent(InputSanitizer.sanitizePlainText(request.content()));
        comment.setStatus(properties.getComments().isRequireApproval()
                ? CommentStatus.PENDING
                : CommentStatus.APPROVED);
        comment.setCreatedAt(Instant.now());

        return referenceMapper.toDto(commentRepository.save(comment));
    }

    public PagedResponse<CommentDto> listAdminComments(CommentStatus status, int page, int size) {
        int clampedSize = Math.min(Math.max(size, 1), 50);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), clampedSize);
        Page<Comment> result = (status != null)
                ? commentRepository.findByStatusOrderByCreatedAtDesc(status, pageable)
                : commentRepository.findAllByOrderByCreatedAtDesc(pageable);
        return PagedResponse.from(result.map(referenceMapper::toDto));
    }

    public CommentDto updateStatus(String commentId, CommentStatus status) {
        ObjectId id = AuthorService.parseId(commentId, "commentaire");
        Comment comment = commentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Commentaire introuvable."));
        comment.setStatus(status);
        return referenceMapper.toDto(commentRepository.save(comment));
    }

    public void deleteComment(String commentId) {
        ObjectId id = AuthorService.parseId(commentId, "commentaire");
        if (!commentRepository.existsById(id)) {
            throw new ResourceNotFoundException("Commentaire introuvable.");
        }
        commentRepository.deleteById(id);
    }
}
