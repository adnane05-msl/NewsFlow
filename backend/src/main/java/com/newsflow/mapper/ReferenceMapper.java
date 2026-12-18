package com.newsflow.mapper;

import com.newsflow.dto.AdminProfileDto;
import com.newsflow.dto.AuthorDto;
import com.newsflow.dto.CategoryDto;
import com.newsflow.dto.CommentDto;
import com.newsflow.dto.TagDto;
import com.newsflow.model.Admin;
import com.newsflow.model.Author;
import com.newsflow.model.Category;
import com.newsflow.model.Comment;
import com.newsflow.model.EmbeddedTag;
import com.newsflow.model.Tag;
import org.springframework.stereotype.Component;

@Component
public class ReferenceMapper {

    public AuthorDto toDto(Author author) {
        if (author == null) {
            return null;
        }
        return new AuthorDto(
                author.getId() != null ? author.getId().toHexString() : null,
                author.getName(),
                author.getEmail(),
                author.getBiography(),
                author.getAvatar()
        );
    }

    public CategoryDto toDto(Category category) {
        if (category == null) {
            return null;
        }
        return new CategoryDto(
                category.getId() != null ? category.getId().toHexString() : null,
                category.getName(),
                category.getSlug(),
                category.getDescription()
        );
    }

    public TagDto toDto(Tag tag) {
        if (tag == null) {
            return null;
        }
        return new TagDto(
                tag.getId() != null ? tag.getId().toHexString() : null,
                tag.getName(),
                tag.getSlug()
        );
    }

    public TagDto toDto(EmbeddedTag tag) {
        if (tag == null) {
            return null;
        }
        return new TagDto(
                tag.getTagId() != null ? tag.getTagId().toHexString() : null,
                tag.getName(),
                tag.getSlug()
        );
    }

    public CommentDto toDto(Comment comment) {
        if (comment == null) {
            return null;
        }
        return new CommentDto(
                comment.getId() != null ? comment.getId().toHexString() : null,
                comment.getArticleId() != null ? comment.getArticleId().toHexString() : null,
                comment.getUsername(),
                comment.getContent(),
                comment.getStatus(),
                comment.getCreatedAt()
        );
    }

    public AdminProfileDto toDto(Admin admin) {
        if (admin == null) {
            return null;
        }
        return new AdminProfileDto(
                admin.getId() != null ? admin.getId().toHexString() : null,
                admin.getName(),
                admin.getEmail(),
                admin.getRole()
        );
    }
}
