package com.example.pgvector.repository;

import com.example.pgvector.domain.UserVote;
import io.hypersistence.utils.spring.repository.BaseJpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserVoteRepository extends BaseJpaRepository<UserVote, Long> {

    @Query("""
        SELECT uv
        FROM UserVote uv
        JOIN FETCH uv.comment c
        JOIN FETCH c.post
        WHERE uv.user.id = :userId
        ORDER BY uv.id
        """)
    List<UserVote> findByUserIdWithDetails(@Param("userId") Long userId);

    Optional<UserVote> findByUserIdAndCommentId(Long userId, Long commentId);
}
