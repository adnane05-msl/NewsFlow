package com.newsflow.service;

import com.newsflow.config.AppProperties;
import com.newsflow.dto.CommentCreateRequest;
import com.newsflow.dto.CommentDto;
import com.newsflow.exception.ResourceNotFoundException;
import com.newsflow.mapper.ReferenceMapper;
import com.newsflow.model.Article;
import com.newsflow.model.ArticleStatus;
import com.newsflow.model.Comment;
import com.newsflow.model.CommentStatus;
import com.newsflow.repository.ArticleRepository;
import com.newsflow.repository.CommentRepository;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CommentServiceTest {

    @Mock
    private CommentRepository commentRepository;
    @Mock
    private ArticleRepository articleRepository;

    private AppProperties properties;
    private CommentService commentService;

    @BeforeEach
    void setUp() {
        properties = new AppProperties();
        commentService = new CommentService(commentRepository, articleRepository, new ReferenceMapper(), properties);
    }

    @Test
    void addCommentSanitizesXssAndUsesPendingStatusWhenApprovalRequired() {
        ObjectId articleId = new ObjectId();
        Article article = new Article();
        article.setId(articleId);
        article.setStatus(ArticleStatus.PUBLISHED);

        properties.getComments().setRequireApproval(true);
        when(articleRepository.findByIdAndStatus(articleId, ArticleStatus.PUBLISHED)).thenReturn(Optional.of(article));
        when(commentRepository.save(any(Comment.class))).thenAnswer(inv -> {
            Comment c = inv.getArgument(0);
            c.setId(new ObjectId());
            return c;
        });

        CommentDto dto = commentService.addComment(
                articleId.toHexString(),
                new CommentCreateRequest("<b>Youssef</b>", "Super <script>alert(1)</script> article !")
        );

        assertEquals("Youssef", dto.username());
        assertEquals("Super alert(1) article !", dto.content());
        assertEquals(CommentStatus.PENDING, dto.status());
    }

    @Test
    void addCommentRejectsUnpublishedOrMissingArticle() {
        ObjectId articleId = new ObjectId();
        when(articleRepository.findByIdAndStatus(articleId, ArticleStatus.PUBLISHED)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () ->
                commentService.addComment(articleId.toHexString(), new CommentCreateRequest("Ali", "Bravo")));
    }
}
