package com.newsflow.service;

import com.newsflow.dto.ArticleAdminRequest;
import com.newsflow.dto.ArticleDetailDto;
import com.newsflow.exception.ConflictException;
import com.newsflow.exception.ResourceNotFoundException;
import com.newsflow.mapper.ArticleMapper;
import com.newsflow.mapper.ReferenceMapper;
import com.newsflow.model.Article;
import com.newsflow.model.ArticleStatus;
import com.newsflow.model.Author;
import com.newsflow.model.Category;
import com.newsflow.model.Tag;
import com.newsflow.repository.ArticleRepository;
import com.newsflow.repository.AuthorRepository;
import com.newsflow.repository.CategoryRepository;
import com.newsflow.repository.CommentRepository;
import com.newsflow.repository.TagRepository;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ArticleServiceTest {

    @Mock
    private ArticleRepository articleRepository;
    @Mock
    private AuthorRepository authorRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private TagRepository tagRepository;
    @Mock
    private CommentRepository commentRepository;

    private ArticleService articleService;

    @BeforeEach
    void setUp() {
        ReferenceMapper referenceMapper = new ReferenceMapper();
        ArticleMapper articleMapper = new ArticleMapper(referenceMapper);
        articleService = new ArticleService(
                articleRepository,
                authorRepository,
                categoryRepository,
                tagRepository,
                commentRepository,
                articleMapper,
                referenceMapper,
                org.mockito.Mockito.mock(com.newsflow.cache.CacheService.class)
        );
    }

    @Test
    void createArticleGeneratesDefaultCoverAndSlug() {
        ObjectId authorId = new ObjectId();
        ObjectId categoryId = new ObjectId();
        ObjectId tagId = new ObjectId();

        Author author = new Author();
        author.setId(authorId);
        author.setName("Sara Bennani");
        author.setEmail("sara@newsflow.local");

        Category category = new Category();
        category.setId(categoryId);
        category.setName("Tech");
        category.setSlug("tech");

        Tag tag = new Tag();
        tag.setId(tagId);
        tag.setName("IA");
        tag.setSlug("ia");

        when(authorRepository.findById(authorId)).thenReturn(Optional.of(author));
        when(categoryRepository.findById(categoryId)).thenReturn(Optional.of(category));
        when(tagRepository.findAllById(List.of(tagId))).thenReturn(List.of(tag));
        when(articleRepository.findBySlug("nouvelle-avancee-ia")).thenReturn(Optional.empty());
        when(articleRepository.save(any(Article.class))).thenAnswer(inv -> {
            Article a = inv.getArgument(0);
            a.setId(new ObjectId());
            return a;
        });

        ArticleAdminRequest req = new ArticleAdminRequest(
                "Nouvelle avancée IA",
                null,
                "Un résumé suffisamment long pour la validation.",
                "Un contenu éditorial détaillé qui dépasse vingt caractères.",
                null,
                authorId.toHexString(),
                categoryId.toHexString(),
                List.of(tagId.toHexString()),
                ArticleStatus.PUBLISHED,
                true,
                false
        );

        ArticleDetailDto dto = articleService.createArticle(req);
        assertEquals("nouvelle-avancee-ia", dto.slug());
        assertEquals("/images/covers/tech-1.svg", dto.coverImage());
        assertNotNull(dto.publishedAt());
        assertEquals(1, dto.tags().size());
    }

    @Test
    void createArticleThrowsConflictWhenExplicitSlugAlreadyExists() {
        ObjectId authorId = new ObjectId();
        ObjectId categoryId = new ObjectId();
        Author author = new Author();
        author.setId(authorId);
        Category category = new Category();
        category.setId(categoryId);
        category.setSlug("tech");

        Article existing = new Article();
        existing.setId(new ObjectId());
        existing.setSlug("mon-slug");

        when(authorRepository.findById(authorId)).thenReturn(Optional.of(author));
        when(categoryRepository.findById(categoryId)).thenReturn(Optional.of(category));
        when(articleRepository.findBySlug("mon-slug")).thenReturn(Optional.of(existing));

        ArticleAdminRequest req = new ArticleAdminRequest(
                "Titre",
                "mon-slug",
                "Résumé valide de plus de 10 caractères",
                "Contenu valide de plus de 20 caractères.",
                null,
                authorId.toHexString(),
                categoryId.toHexString(),
                List.of(),
                ArticleStatus.DRAFT,
                false,
                false
        );

        assertThrows(ConflictException.class, () -> articleService.createArticle(req));
    }

    @Test
    void deleteArticleDeletesCommentsAndArticle() {
        ObjectId id = new ObjectId();
        when(articleRepository.findById(id)).thenReturn(java.util.Optional.of(new Article()));

        articleService.deleteArticle(id.toHexString());

        verify(commentRepository).deleteByArticleId(id);
        verify(articleRepository).deleteById(id);
    }

    @Test
    void getPublishedArticleBySlugThrowsWhenNotFound() {
        when(articleRepository.findBySlugAndStatus("missing", ArticleStatus.PUBLISHED)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> articleService.getPublishedArticleBySlug("missing"));
    }
}
