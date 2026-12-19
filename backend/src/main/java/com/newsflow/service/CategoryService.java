package com.newsflow.service;

import com.newsflow.cache.CacheService;
import com.newsflow.dto.CategoryDto;
import com.newsflow.dto.CategoryRequest;
import com.newsflow.exception.ConflictException;
import com.newsflow.exception.ResourceNotFoundException;
import com.newsflow.mapper.ReferenceMapper;
import com.newsflow.model.Category;
import com.newsflow.repository.ArticleRepository;
import com.newsflow.repository.CategoryRepository;
import com.newsflow.security.SlugUtils;
import org.bson.types.ObjectId;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final ArticleRepository articleRepository;
    private final ReferenceMapper referenceMapper;

    private final CacheService cache;

    public CategoryService(
            CategoryRepository categoryRepository,
            ArticleRepository articleRepository,
            ReferenceMapper referenceMapper,
            CacheService cache
    ) {
        this.cache = cache;
        this.categoryRepository = categoryRepository;
        this.articleRepository = articleRepository;
        this.referenceMapper = referenceMapper;
    }

    public List<CategoryDto> listAllCategories() {
        return categoryRepository.findAllByOrderByNameAsc().stream()
                .map(referenceMapper::toDto)
                .toList();
    }

    public CategoryDto getCategoryById(String id) {
        ObjectId objectId = AuthorService.parseId(id, "rubrique");
        Category category = categoryRepository.findById(objectId)
                .orElseThrow(() -> new ResourceNotFoundException("Rubrique introuvable."));
        return referenceMapper.toDto(category);
    }

    public CategoryDto getCategoryBySlug(String slug) {
        Category category = categoryRepository.findBySlug(slug)
                .orElseThrow(() -> new ResourceNotFoundException("Rubrique introuvable : " + slug));
        return referenceMapper.toDto(category);
    }

    public CategoryDto createCategory(CategoryRequest request) {
        String slug = resolveSlug(request.slug(), request.name());
        if (categoryRepository.existsBySlug(slug)) {
            throw new ConflictException("Une rubrique avec le slug '" + slug + "' existe déjà.");
        }
        Category category = new Category();
        category.setName(request.name().trim());
        category.setSlug(slug);
        category.setDescription(request.description() != null ? request.description().trim() : "");
        categoryRepository.save(category);
        cache.invalidate("category:" + slug);
        return referenceMapper.toDto(category);
    }

    public CategoryDto updateCategory(String id, CategoryRequest request) {
        ObjectId objectId = AuthorService.parseId(id, "rubrique");
        Category category = categoryRepository.findById(objectId)
                .orElseThrow(() -> new ResourceNotFoundException("Rubrique introuvable."));

        String oldSlug = category.getSlug();
        String slug = resolveSlug(request.slug(), request.name());
        categoryRepository.findBySlug(slug)
                .filter(existing -> !existing.getId().equals(objectId))
                .ifPresent(existing -> {
                    throw new ConflictException("Une autre rubrique utilise déjà le slug '" + slug + "'.");
                });

        category.setName(request.name().trim());
        category.setSlug(slug);
        category.setDescription(request.description() != null ? request.description().trim() : "");
        categoryRepository.save(category);
        cache.invalidate("section:" + objectId, "category:" + oldSlug, "category:" + slug);
        return referenceMapper.toDto(category);
    }

    public void deleteCategory(String id) {
        ObjectId objectId = AuthorService.parseId(id, "rubrique");
        if (!categoryRepository.existsById(objectId)) {
            throw new ResourceNotFoundException("Rubrique introuvable.");
        }
        if (articleRepository.countByCategoryId(objectId) > 0) {
            throw new ConflictException("Impossible de supprimer une rubrique contenant des articles.");
        }
        String slug = getCategoryById(id).slug();
        categoryRepository.deleteById(objectId);
        cache.invalidate("category:" + slug, "section:" + objectId);
    }

    private String resolveSlug(String requestedSlug, String name) {
        String base = (requestedSlug != null && !requestedSlug.isBlank()) ? requestedSlug : name;
        return SlugUtils.slugify(base);
    }
}
