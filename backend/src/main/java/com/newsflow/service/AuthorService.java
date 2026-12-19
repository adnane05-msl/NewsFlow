package com.newsflow.service;

import com.newsflow.cache.CacheService;
import com.newsflow.dto.AuthorDto;
import com.newsflow.dto.AuthorRequest;
import com.newsflow.dto.PagedResponse;
import com.newsflow.exception.BadRequestException;
import com.newsflow.exception.ConflictException;
import com.newsflow.exception.ResourceNotFoundException;
import com.newsflow.mapper.ReferenceMapper;
import com.newsflow.model.Author;
import com.newsflow.repository.ArticleRepository;
import com.newsflow.repository.AuthorRepository;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

@Service
public class AuthorService {

    private final AuthorRepository authorRepository;
    private final ArticleRepository articleRepository;
    private final ReferenceMapper referenceMapper;

    private final CacheService cache;

    public AuthorService(
            AuthorRepository authorRepository,
            ArticleRepository articleRepository,
            ReferenceMapper referenceMapper,
            CacheService cache
    ) {
        this.cache = cache;
        this.authorRepository = authorRepository;
        this.articleRepository = articleRepository;
        this.referenceMapper = referenceMapper;
    }

    public PagedResponse<AuthorDto> listAuthors(int page, int size) {
        int clampedSize = Math.min(Math.max(size, 1), 50);
        Page<AuthorDto> result = authorRepository
                .findAllByOrderByNameAsc(PageRequest.of(Math.max(page, 0), clampedSize))
                .map(referenceMapper::toDto);
        return PagedResponse.from(result);
    }

    public AuthorDto getAuthorById(String id) {
        ObjectId objectId = parseId(id, "auteur");
        Author author = authorRepository.findById(objectId)
                .orElseThrow(() -> new ResourceNotFoundException("Auteur introuvable."));
        return referenceMapper.toDto(author);
    }

    public AuthorDto createAuthor(AuthorRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        if (authorRepository.existsByEmail(normalizedEmail)) {
            throw new ConflictException("Un auteur avec cet email existe déjà.");
        }
        Author author = new Author();
        author.setName(request.name().trim());
        author.setEmail(normalizedEmail);
        author.setBiography(request.biography() != null ? request.biography().trim() : "");
        author.setAvatar(request.avatar() != null && !request.avatar().isBlank()
                ? request.avatar().trim()
                : "/images/avatars/avatar-01.svg");
        return referenceMapper.toDto(authorRepository.save(author));
    }

    public AuthorDto updateAuthor(String id, AuthorRequest request) {
        ObjectId objectId = parseId(id, "auteur");
        Author author = authorRepository.findById(objectId)
                .orElseThrow(() -> new ResourceNotFoundException("Auteur introuvable."));
        String normalizedEmail = request.email().trim().toLowerCase();
        authorRepository.findByEmail(normalizedEmail)
                .filter(existing -> !existing.getId().equals(objectId))
                .ifPresent(existing -> {
                    throw new ConflictException("Un autre auteur utilise déjà cet email.");
                });

        author.setName(request.name().trim());
        author.setEmail(normalizedEmail);
        author.setBiography(request.biography() != null ? request.biography().trim() : "");
        if (request.avatar() != null && !request.avatar().isBlank()) {
            author.setAvatar(request.avatar().trim());
        }
        authorRepository.save(author);
        cache.invalidate("author:" + objectId);
        return referenceMapper.toDto(author);
    }

    public void deleteAuthor(String id) {
        ObjectId objectId = parseId(id, "auteur");
        if (!authorRepository.existsById(objectId)) {
            throw new ResourceNotFoundException("Auteur introuvable.");
        }
        if (articleRepository.countByAuthorId(objectId) > 0) {
            throw new ConflictException("Impossible de supprimer un auteur associé à des articles existants.");
        }
        authorRepository.deleteById(objectId);
    }

    public static ObjectId parseId(String id, String resourceLabel) {
        if (id == null || !ObjectId.isValid(id)) {
            throw new BadRequestException("Identifiant " + resourceLabel + " invalide.");
        }
        return new ObjectId(id);
    }
}
