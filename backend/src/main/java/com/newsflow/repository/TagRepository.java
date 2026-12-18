package com.newsflow.repository;

import com.newsflow.model.Tag;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface TagRepository extends MongoRepository<Tag, ObjectId> {
    Optional<Tag> findBySlug(String slug);
    boolean existsBySlug(String slug);
    List<Tag> findByNameContainingIgnoreCaseOrderByNameAsc(String q, Pageable pageable);
    List<Tag> findAllByOrderByNameAsc(Pageable pageable);
}
