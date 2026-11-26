package com.example.pgvector.service;

import com.example.pgvector.domain.Post;
import com.example.pgvector.domain.PostComment;
import com.example.pgvector.domain.Tag;
import com.example.pgvector.domain.User;
import com.example.pgvector.domain.UserVote;
import com.example.pgvector.dto.DistanceComparisonResult;
import com.example.pgvector.dto.PostSearchResult;
import com.example.pgvector.dto.PostSummaryDto;
import com.example.pgvector.dto.RagResponse;
import com.example.pgvector.dto.UserSummaryDto;
import com.example.pgvector.repository.PostCommentRepository;
import com.example.pgvector.repository.PostRepository;
import com.example.pgvector.repository.TagRepository;
import com.example.pgvector.repository.UserRepository;
import com.example.pgvector.repository.UserVoteRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.stream.Collectors;

/**
 * Core service demonstrating pgvector + JPA/Hibernate + Spring AI patterns:
 * - Batch embedding generation outside DB transactions (no connection held during LLM calls)
 * - Semantic similarity search with cosine distance (<=>)
 * - Relational filtering combined with vector search
 * - Distance operator comparison (<=>, <->, <#>, <+>)
 * - HNSW index verification via EXPLAIN
 * - SQL AVG(vector) user recommendations
 * - Dirty-checking updates via new float[] references
 * - Retrieval-Augmented Generation (RAG)
 */
@Service
public class ForumService {

    private final PostRepository postRepository;
    private final PostCommentRepository postCommentRepository;
    private final TagRepository tagRepository;
    private final UserRepository userRepository;
    private final UserVoteRepository userVoteRepository;
    private final EmbeddingModel embeddingModel;
    private final ChatModel chatModel;
    private final TransactionTemplate transactionTemplate;
    private final EntityManager entityManager;

    public ForumService(
            PostRepository postRepository,
            PostCommentRepository postCommentRepository,
            TagRepository tagRepository,
            UserRepository userRepository,
            UserVoteRepository userVoteRepository,
            EmbeddingModel embeddingModel,
            ChatModel chatModel,
            TransactionTemplate transactionTemplate,
            EntityManager entityManager) {
        this.postRepository = postRepository;
        this.postCommentRepository = postCommentRepository;
        this.tagRepository = tagRepository;
        this.userRepository = userRepository;
        this.userVoteRepository = userVoteRepository;
        this.embeddingModel = embeddingModel;
        this.chatModel = chatModel;
        this.transactionTemplate = transactionTemplate;
        this.entityManager = entityManager;
    }

    public List<Post> createPosts(List<Post> posts) {
        List<float[]> embeddings = embeddingModel.embed(
            posts.stream()
                .map(post -> embeddingText(post.getTitle(), post.getContent()))
                .toList()
        );
        for (int i = 0; i < posts.size(); i++) {
            posts.get(i).setEmbedding(embeddings.get(i));
        }
        return postRepository.persistAll(posts);
    }

    public PostSummaryDto createPost(String title, String content, List<String> tagNames) {
        float[] embedding = embeddingModel.embed(embeddingText(title, content));

        return transactionTemplate.execute(status -> {
            Post post = new Post()
                .setTitle(title)
                .setContent(content)
                .setEmbedding(embedding);

            if (tagNames != null) {
                for (String rawName : tagNames) {
                    String name = rawName.trim();
                    if (!name.isEmpty()) {
                        Tag tag = tagRepository.findByName(name)
                            .orElseGet(() -> tagRepository.persist(new Tag().setName(name)));
                        post.addTag(tag);
                    }
                }
            }
            Post saved = postRepository.persist(post);
            return toSummaryDto(saved);
        });
    }

    public List<PostComment> createComments(List<PostComment> comments) {
        List<float[]> embeddings = embeddingModel.embed(
            comments.stream()
                .map(PostComment::getReview)
                .toList()
        );
        for (int i = 0; i < comments.size(); i++) {
            comments.get(i).setEmbedding(embeddings.get(i));
        }
        return postCommentRepository.persistAll(comments);
    }

    public void updatePostContent(Long postId, String content) {
        String title = postRepository.findById(postId)
            .orElseThrow(() -> new NoSuchElementException("Post not found: " + postId))
            .getTitle();

        float[] embedding = embeddingModel.embed(embeddingText(title, content));

        transactionTemplate.executeWithoutResult(status -> {
            Post post = postRepository.findById(postId)
                .orElseThrow(() -> new NoSuchElementException("Post not found: " + postId));
            post.setContent(content);
            post.setEmbedding(embedding);
        });
    }

    public PostSummaryDto updatePost(Long postId, String title, String content) {
        String effectiveTitle = title;
        if (effectiveTitle == null || effectiveTitle.isBlank()) {
            effectiveTitle = postRepository.findById(postId)
                .orElseThrow(() -> new NoSuchElementException("Post not found: " + postId))
                .getTitle();
        }
        String finalTitle = effectiveTitle;
        float[] embedding = embeddingModel.embed(embeddingText(finalTitle, content));

        return transactionTemplate.execute(status -> {
            Post post = postRepository.findById(postId)
                .orElseThrow(() -> new NoSuchElementException("Post not found: " + postId));
            post.setTitle(finalTitle);
            post.setContent(content);
            post.setEmbedding(embedding);
            return toSummaryDto(post);
        });
    }

    @Transactional(readOnly = true)
    public List<PostSummaryDto> listPosts() {
        return postRepository.findAllWithTags().stream()
            .map(this::toSummaryDto)
            .toList();
    }

    @Transactional(readOnly = true)
    public List<String> listTags() {
        return tagRepository.findAllOrdered().stream()
            .map(Tag::getName)
            .toList();
    }

    @Transactional(readOnly = true)
    public List<UserSummaryDto> listUsers() {
        return userRepository.findAllOrdered().stream()
            .map(user -> {
                List<UserSummaryDto.VoteInfoDto> votes = userVoteRepository
                    .findByUserIdWithDetails(user.getId())
                    .stream()
                    .map(v -> new UserSummaryDto.VoteInfoDto(
                        v.getComment().getId(),
                        v.getComment().getReview(),
                        v.getComment().getPost().getId(),
                        v.getComment().getPost().getTitle(),
                        v.getScore()
                    ))
                    .toList();
                return new UserSummaryDto(user.getId(), user.getFirstName(), user.getLastName(), votes);
            })
            .toList();
    }

    public List<PostSearchResult> findSimilarPosts(String query, int limit) {
        return postRepository.findMostSimilar(
            embeddingModel.embed(query),
            limit
        );
    }

    public List<PostSearchResult> findSimilarPosts(String query, String tag, int limit) {
        return postRepository.findMostSimilarByTag(
            embeddingModel.embed(query),
            tag,
            limit
        );
    }

    @Transactional(readOnly = true)
    public List<PostSearchResult> findRecommendedPosts(Long userId, int limit) {
        return postRepository.findRecommendedForUser(userId, limit);
    }

    public void voteOnComment(Long userId, Long commentId, int score) {
        if (score != 1 && score != -1) {
            throw new IllegalArgumentException("Vote score must be 1 or -1");
        }
        transactionTemplate.executeWithoutResult(status -> {
            User user = userRepository.findById(userId)
                .orElseThrow(() -> new NoSuchElementException("User not found: " + userId));
            PostComment comment = postCommentRepository.findById(commentId)
                .orElseThrow(() -> new NoSuchElementException("Comment not found: " + commentId));

            UserVote vote = userVoteRepository.findByUserIdAndCommentId(userId, commentId)
                .orElseGet(() -> new UserVote().setUser(user).setComment(comment));
            vote.setScore(score);
            if (vote.getId() == null) {
                userVoteRepository.persist(vote);
            }
        });
    }

    @SuppressWarnings("unchecked")
    public List<DistanceComparisonResult> compareDistanceOperators(String query, int limit) {
        float[] queryEmbedding = embeddingModel.embed(query);

        return transactionTemplate.execute(status -> {
            List<Tuple> tuples = entityManager.createNativeQuery("""
                SELECT
                    p.id AS id,
                    p.title AS title,
                    p.embedding <=> CAST(:embedding AS vector) AS cosine_distance,
                    p.embedding <-> CAST(:embedding AS vector) AS euclidean_distance,
                    p.embedding <#> CAST(:embedding AS vector) AS negative_inner_product,
                    p.embedding <+> CAST(:embedding AS vector) AS taxicab_distance
                FROM posts p
                ORDER BY cosine_distance
                LIMIT :limit
                """, Tuple.class)
                .setParameter("embedding", queryEmbedding)
                .setParameter("limit", limit)
                .getResultList();

            return tuples.stream()
                .map(t -> new DistanceComparisonResult(
                    ((Number) t.get("id")).longValue(),
                    (String) t.get("title"),
                    ((Number) t.get("cosine_distance")).doubleValue(),
                    ((Number) t.get("euclidean_distance")).doubleValue(),
                    ((Number) t.get("negative_inner_product")).doubleValue(),
                    ((Number) t.get("taxicab_distance")).doubleValue()
                ))
                .toList();
        });
    }

    @SuppressWarnings("unchecked")
    public List<String> explainSimilarityQuery(String query, int limit) {
        float[] queryEmbedding = embeddingModel.embed(query);

        return transactionTemplate.execute(status -> {
            // Force index scan even on small datasets so HNSW usage is observable
            entityManager.createNativeQuery("SET LOCAL enable_seqscan = off").executeUpdate();
            entityManager.createNativeQuery("SET LOCAL hnsw.ef_search = 100").executeUpdate();

            return entityManager.createNativeQuery("""
                EXPLAIN
                SELECT p.id
                FROM posts p
                ORDER BY p.embedding <=> CAST(:embedding AS vector)
                LIMIT :limit
                """, String.class)
                .setParameter("embedding", queryEmbedding)
                .setParameter("limit", limit)
                .getResultList();
        });
    }

    public RagResponse answerWithSources(String question) {
        List<PostSearchResult> sources = findSimilarPosts(question, 3);
        String context = sources.stream()
            .map(post -> """
                Title: %s
                Content: %s
                """.formatted(post.title(), post.content()))
            .collect(Collectors.joining(System.lineSeparator()));

        String answer = chatModel.call(
            new SystemMessage("""
                You are the assistant of a blog about Java data access and database performance.
                Answer the question in at most three sentences, using only the following blog posts,
                and mention the title of the blog post you used to answer the question.

                %s
                """.formatted(context)),
            new UserMessage(question)
        );

        return new RagResponse(question, answer, sources);
    }

    public String answer(String question) {
        return answerWithSources(question).answer();
    }

    private String embeddingText(String title, String content) {
        return title + System.lineSeparator() + content;
    }

    private PostSummaryDto toSummaryDto(Post post) {
        return new PostSummaryDto(
            post.getId(),
            post.getTitle(),
            post.getContent(),
            post.getTags().stream().map(Tag::getName).sorted().toList(),
            post.getEmbedding() != null ? post.getEmbedding().length : 0
        );
    }
}
