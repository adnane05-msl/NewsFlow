package com.newsflow.repository;

import com.newsflow.model.Author;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface AuthorRepository extends MongoRepository<Author, ObjectId> {
    Optional<Author> findByEmail(String email);
    boolean existsByEmail(String email);
    Page<Author> findAllByOrderByNameAsc(Pageable pageable);
}
