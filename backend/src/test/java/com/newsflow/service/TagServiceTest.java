package com.newsflow.service;

import com.newsflow.dto.TagDto;
import com.newsflow.dto.TagRequest;
import com.newsflow.mapper.ReferenceMapper;
import com.newsflow.model.Tag;
import com.newsflow.repository.ArticleRepository;
import com.newsflow.repository.TagRepository;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TagServiceTest {

    @Mock
    private TagRepository tagRepository;
    @Mock
    private ArticleRepository articleRepository;

    private TagService tagService;

    @BeforeEach
    void setUp() {
        tagService = new TagService(tagRepository, articleRepository, new ReferenceMapper(), org.mockito.Mockito.mock(com.newsflow.cache.CacheService.class));
    }

    @Test
    void updateTagPropagatesRenameToEmbeddedTags() {
        ObjectId id = new ObjectId();
        Tag tag = new Tag();
        tag.setId(id);
        tag.setName("Ancien");
        tag.setSlug("ancien");

        when(tagRepository.findById(id)).thenReturn(Optional.of(tag));
        when(tagRepository.findBySlug("nouveau-tag")).thenReturn(Optional.empty());
        when(tagRepository.save(any(Tag.class))).thenAnswer(inv -> inv.getArgument(0));

        TagDto updated = tagService.updateTag(id.toHexString(), new TagRequest("Nouveau Tag", null));

        assertEquals("nouveau-tag", updated.slug());
        verify(articleRepository).updateEmbeddedTag(id, "Nouveau Tag", "nouveau-tag");
    }

    @Test
    void deleteTagRemovesEmbeddedReferencesFromArticles() {
        ObjectId id = new ObjectId();
        when(tagRepository.existsById(id)).thenReturn(true);

        tagService.deleteTag(id.toHexString());

        verify(articleRepository).removeEmbeddedTag(id);
        verify(tagRepository).deleteById(id);
    }
}
