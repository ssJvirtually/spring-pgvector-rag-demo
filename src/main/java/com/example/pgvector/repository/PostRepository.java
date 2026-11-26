package com.example.pgvector.repository;

import com.example.pgvector.domain.Post;
import com.example.pgvector.dto.PostSearchResult;
import io.hypersistence.utils.spring.repository.BaseJpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PostRepository extends BaseJpaRepository<Post, Long> {

    @Query("""
        SELECT DISTINCT p
        FROM Post p
        LEFT JOIN FETCH p.tags
        ORDER BY p.id
        """)
    List<Post> findAllWithTags();

    @Query(
        value = """
            SELECT
                p.id AS id,
                p.title AS title,
                p.content AS content,
                p.embedding <=> CAST(:embedding AS vector) AS distance
            FROM posts p
            ORDER BY distance
            LIMIT :limit
            """,
        nativeQuery = true
    )
    List<PostSearchResult> findMostSimilar(
        @Param("embedding") float[] embedding,
        @Param("limit") int limit
    );

    @Query(
        value = """
            SELECT
                p.id AS id,
                p.title AS title,
                p.content AS content,
                p.embedding <=> CAST(:embedding AS vector) AS distance
            FROM posts p
            WHERE EXISTS (
                SELECT 1
                FROM post_tags pt
                JOIN tags t ON t.id = pt.tag_id
                WHERE
                    pt.post_id = p.id AND
                    t.name = :tag
            )
            ORDER BY distance
            LIMIT :limit
            """,
        nativeQuery = true
    )
    List<PostSearchResult> findMostSimilarByTag(
        @Param("embedding") float[] embedding,
        @Param("tag") String tag,
        @Param("limit") int limit
    );

    @Query(
        value = """
            SELECT
                p.id AS id,
                p.title AS title,
                p.content AS content,
                p.embedding <=> (
                    SELECT AVG(pc.embedding)
                    FROM user_votes uv
                    JOIN post_comments pc ON pc.id = uv.comment_id
                    WHERE
                        uv.user_id = :userId AND
                        uv.score > 0
                ) AS distance
            FROM posts p
            WHERE NOT EXISTS (
                SELECT 1
                FROM user_votes uv
                JOIN post_comments pc ON pc.id = uv.comment_id
                WHERE
                    uv.user_id = :userId AND
                    pc.post_id = p.id
            )
            ORDER BY distance
            LIMIT :limit
            """,
        nativeQuery = true
    )
    List<PostSearchResult> findRecommendedForUser(
        @Param("userId") Long userId,
        @Param("limit") int limit
    );
}
