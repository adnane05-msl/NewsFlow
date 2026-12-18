package com.newsflow.repository;

import com.newsflow.model.Comment;
import com.newsflow.model.CommentStatus;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface CommentRepository extends MongoRepository<Comment, ObjectId> {
    Page<Comment> findByArticleIdAndStatusOrderByCreatedAtDesc(ObjectId articleId, CommentStatus status, Pageable pageable);
    Page<Comment> findByStatusOrderByCreatedAtDesc(CommentStatus status, Pageable pageable);
    Page<Comment> findAllByOrderByCreatedAtDesc(Pageable pageable);
    long countByStatus(CommentStatus status);
    void deleteByArticleId(ObjectId articleId);
}
