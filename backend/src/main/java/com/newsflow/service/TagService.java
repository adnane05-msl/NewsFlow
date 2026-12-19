package com.newsflow.service;

import com.newsflow.cache.CacheService;
import com.newsflow.dto.TagDto;
import com.newsflow.dto.TagRequest;
import com.newsflow.exception.ConflictException;
import com.newsflow.exception.ResourceNotFoundException;
import com.newsflow.mapper.ReferenceMapper;
import com.newsflow.model.Tag;
import com.newsflow.repository.ArticleRepository;
import com.newsflow.repository.TagRepository;
import com.newsflow.security.SlugUtils;
import org.bson.types.ObjectId;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class TagService {

    private final TagRepository tagRepository;
    private final ArticleRepository articleRepository;
    private final ReferenceMapper referenceMapper;

    private final CacheService cache;

    public TagService(
            TagRepository tagRepository,
            ArticleRepository articleRepository,
            ReferenceMapper referenceMapper,
            CacheService cache
    ) {
        this.cache = cache;
        this.tagRepository = tagRepository;
        this.articleRepository = articleRepository;
        this.referenceMapper = referenceMapper;
    }

    public List<TagDto> listTags(String query, int limit) {
        int clampedLimit = Math.min(Math.max(limit, 1), 300);
        PageRequest page = PageRequest.of(0, clampedLimit);
        List<Tag> tags = (query != null && !query.isBlank())
                ? tagRepository.findByNameContainingIgnoreCaseOrderByNameAsc(query.trim(), page)
                : tagRepository.findAllByOrderByNameAsc(page);
        return tags.stream().map(referenceMapper::toDto).toList();
    }

    public TagDto getTagById(String id) {
        ObjectId objectId = AuthorService.parseId(id, "tag");
        Tag tag = tagRepository.findById(objectId)
                .orElseThrow(() -> new ResourceNotFoundException("Tag introuvable."));
        return referenceMapper.toDto(tag);
    }

    public TagDto getTagBySlug(String slug) {
        Tag tag = tagRepository.findBySlug(slug)
                .orElseThrow(() -> new ResourceNotFoundException("Tag introuvable : " + slug));
        return referenceMapper.toDto(tag);
    }

    public TagDto createTag(TagRequest request) {
        String slug = resolveSlug(request.slug(), request.name());
        if (tagRepository.existsBySlug(slug)) {
            throw new ConflictException("Un tag avec le slug '" + slug + "' existe déjà.");
        }
        Tag tag = new Tag();
        tag.setName(request.name().trim());
        tag.setSlug(slug);
        return referenceMapper.toDto(tagRepository.save(tag));
    }

    public TagDto updateTag(String id, TagRequest request) {
        ObjectId objectId = AuthorService.parseId(id, "tag");
        Tag tag = tagRepository.findById(objectId)
                .orElseThrow(() -> new ResourceNotFoundException("Tag introuvable."));

        String slug = resolveSlug(request.slug(), request.name());
        tagRepository.findBySlug(slug)
                .filter(existing -> !existing.getId().equals(objectId))
                .ifPresent(existing -> {
                    throw new ConflictException("Un autre tag utilise déjà le slug '" + slug + "'.");
                });

        String newName = request.name().trim();
        tag.setName(newName);
        tag.setSlug(slug);
        Tag saved = tagRepository.save(tag);
        // Maintient la cohérence des sous-documents tags embarqués dans articles
        articleRepository.updateEmbeddedTag(objectId, newName, slug);
        cache.invalidate("tag:" + objectId);
        return referenceMapper.toDto(saved);
    }

    public void deleteTag(String id) {
        ObjectId objectId = AuthorService.parseId(id, "tag");
        if (!tagRepository.existsById(objectId)) {
            throw new ResourceNotFoundException("Tag introuvable.");
        }
        articleRepository.removeEmbeddedTag(objectId);
        tagRepository.deleteById(objectId);
        cache.invalidate("tag:" + objectId);
    }

    private String resolveSlug(String requestedSlug, String name) {
        String base = (requestedSlug != null && !requestedSlug.isBlank()) ? requestedSlug : name;
        return SlugUtils.slugify(base);
    }
}
