package com.example.pgvector.domain;

import io.hypersistence.utils.hibernate.type.basic.PostgreSQLVectorType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import org.hibernate.annotations.Type;

/**
 * Comment on a blog post, storing its own embedding for vote-based recommendations.
 */
@Entity
@Table(name = "post_comments")
public class PostComment {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "post_comments_seq_gen")
    @SequenceGenerator(name = "post_comments_seq_gen", sequenceName = "post_comments_seq", allocationSize = 1)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "post_id", nullable = false)
    private Post post;

    @Column(length = 250, nullable = false)
    private String review;

    @Type(PostgreSQLVectorType.class)
    @Column(columnDefinition = "vector(1024)")
    private float[] embedding;

    public Long getId() {
        return id;
    }

    public PostComment setId(Long id) {
        this.id = id;
        return this;
    }

    public Post getPost() {
        return post;
    }

    public PostComment setPost(Post post) {
        this.post = post;
        return this;
    }

    public String getReview() {
        return review;
    }

    public PostComment setReview(String review) {
        this.review = review;
        return this;
    }

    public float[] getEmbedding() {
        return embedding;
    }

    public PostComment setEmbedding(float[] embedding) {
        this.embedding = embedding;
        return this;
    }
}
