package com.example.pgvector.repository;

import com.example.pgvector.domain.PostComment;
import io.hypersistence.utils.spring.repository.BaseJpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PostCommentRepository extends BaseJpaRepository<PostComment, Long> {
}
