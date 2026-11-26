package com.example.pgvector;

import com.example.pgvector.domain.Post;
import com.example.pgvector.dto.DistanceComparisonResult;
import com.example.pgvector.dto.PostSearchResult;
import com.example.pgvector.dto.RagResponse;
import com.example.pgvector.repository.PostRepository;
import com.example.pgvector.service.ForumService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.Arrays;
import java.util.List;

import static org.hamcrest.Matchers.containsStringIgnoringCase;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PgvectorRagIntegrationTest {

    private static final Logger LOGGER = LoggerFactory.getLogger(PgvectorRagIntegrationTest.class);

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("pgvector/pgvector:pg18")
        .withDatabaseName("pgvector_demo")
        .withUsername("postgres")
        .withPassword("postgres");

    @Autowired
    private PostRepository postRepository;

    @Autowired
    private ForumService forumService;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private MockMvc mockMvc;

    @Test
    @Order(1)
    void testVectorMapping() {
        Post post = postRepository.findById(1L).orElseThrow();
        float[] embedding = post.getEmbedding();
        assertEquals(1024, embedding.length);

        Tuple vectorInfo = (Tuple) entityManager.createNativeQuery("""
            SELECT
                vector_dims(embedding) AS dimensions,
                vector_norm(embedding) AS norm
            FROM posts
            WHERE id = :id
            """, Tuple.class)
            .setParameter("id", post.getId())
            .getSingleResult();

        int dimensions = ((Number) vectorInfo.get("dimensions")).intValue();
        double norm = ((Number) vectorInfo.get("norm")).doubleValue();

        LOGGER.info("Post [{}] dimensions={}, norm={}", post.getTitle(), dimensions, norm);
        assertEquals(1024, dimensions);
        assertEquals(1.0, norm, 0.001);
    }

    @Test
    @Order(2)
    void testSemanticSearch() {
        List<PostSearchResult> batchResults = forumService.findSimilarPosts(
            "How can I group many writes so they reach the database together?",
            3
        );
        batchResults.forEach(r -> LOGGER.info("Search result: [{}] dist={}", r.title(), r.distance()));
        assertEquals(1L, batchResults.get(0).id());

        List<PostSearchResult> deadlockResults = forumService.findSimilarPosts(
            "Two transactions are waiting for each other, and one of them gets aborted.",
            3
        );
        assertEquals(6L, deadlockResults.get(0).id());
    }

    @Test
    @Order(3)
    void testSemanticSearchByTag() {
        String query = "How can I make my SQL queries run faster?";

        List<PostSearchResult> allResults = forumService.findSimilarPosts(query, 3);
        assertEquals(3, allResults.size());

        List<PostSearchResult> pgResults = forumService.findSimilarPosts(query, "PostgreSQL", 3);
        pgResults.forEach(r -> LOGGER.info("PG filtered result: [{}] dist={}", r.title(), r.distance()));
        assertEquals(2, pgResults.size());
        assertEquals(7L, pgResults.get(0).id());
    }

    @Test
    @Order(4)
    void testDistanceOperators() {
        List<DistanceComparisonResult> results = forumService.compareDistanceOperators(
            "How can I prevent lost updates?",
            3
        );

        assertEquals(3, results.size());
        assertEquals("Optimistic vs. pessimistic locking", results.get(0).title());

        for (DistanceComparisonResult r : results) {
            LOGGER.info(
                "Post [{}]: cos={}, l2={}, -ip={}, l1={}",
                r.title(), r.cosineDistance(), r.euclideanDistance(), r.negativeInnerProduct(), r.taxicabDistance()
            );
            assertEquals(r.cosineDistance(), 1.0 + r.negativeInnerProduct(), 0.001);
            assertEquals(r.euclideanDistance() * r.euclideanDistance(), 2.0 * r.cosineDistance(), 0.001);
        }
    }

    @Test
    @Order(5)
    void testHnswIndexUsage() {
        List<String> plan = forumService.explainSimilarityQuery("How can I prevent lost updates?", 3);
        LOGGER.info("EXPLAIN plan:\n{}", String.join("\n", plan));
        assertTrue(plan.stream().anyMatch(line -> line.contains("Index Scan using idx_posts_embedding")));
    }

    @Test
    @Order(6)
    void testRecommendations() {
        List<PostSearchResult> aliceRecs = forumService.findRecommendedPosts(1L, 3);
        List<PostSearchResult> bobRecs = forumService.findRecommendedPosts(2L, 3);

        assertTrue(aliceRecs.stream().noneMatch(post -> post.id() <= 2L));
        assertTrue(bobRecs.stream().noneMatch(post -> List.of(1L, 4L, 5L).contains(post.id())));
        assertEquals(6L, bobRecs.get(0).id());
    }

    @Test
    @Order(7)
    void testRetrievalAugmentedGeneration() {
        String question = "How can I speed up saving thousands of entities with Hibernate?";
        RagResponse response = forumService.answerWithSources(question);

        LOGGER.info("RAG Question: {}\nRAG Answer: {}", question, response.answer());
        assertFalse(response.answer().isBlank());
        assertTrue(response.answer().toLowerCase().contains("batch"));
        assertEquals(3, response.sources().size());
    }

    @Test
    @Order(8)
    void testRestApiEndpoints() throws Exception {
        mockMvc.perform(get("/api/posts"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(10)))
            .andExpect(jsonPath("$[0].embeddingDimensions").value(1024));

        mockMvc.perform(get("/api/search")
                .param("query", "How can I make my SQL queries run faster?")
                .param("tag", "PostgreSQL")
                .param("limit", "3"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(2)))
            .andExpect(jsonPath("$[0].id").value(7));

        mockMvc.perform(get("/api/search/explain")
                .param("query", "How can I prevent lost updates?"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.usesHnswIndex").value(true));

        mockMvc.perform(get("/api/recommendations/2").param("limit", "3"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(6));

        mockMvc.perform(post("/api/rag/ask")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"question": "How can I speed up saving thousands of entities with Hibernate?"}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.answer", containsStringIgnoringCase("batch")))
            .andExpect(jsonPath("$.sources", hasSize(3)));

        mockMvc.perform(post("/api/posts")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "title": "PostgreSQL BRIN indexes for time-series tables",
                      "content": "A BRIN index stores min and max values per block range, making it tiny and ideal for huge append-only time-series tables.",
                      "tags": ["PostgreSQL", "Performance"]
                    }
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.embeddingDimensions").value(1024));

        mockMvc.perform(get("/api/posts"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(11))));
    }

    @Test
    @Order(9)
    void testUpdatePostContent() {
        String query = "Which index should I use for a huge append-only time-series table?";

        float[] oldEmbedding = postRepository.findById(7L).orElseThrow().getEmbedding();
        double oldDistance = distanceFromPost(query, 7L);

        forumService.updatePostContent(7L, """
            A B-Tree index can speed up equality and range predicates, as well as ORDER BY clauses,
            while GIN indexes are better suited for JSONB, arrays, and full-text search.
            For very large append-only tables, like time-series data, a BRIN index is much smaller
            than a B-Tree index since it only stores the min and max values of each block range.
            Use EXPLAIN ANALYZE to validate that the execution plan uses the index you created.
            """);

        float[] newEmbedding = postRepository.findById(7L).orElseThrow().getEmbedding();
        double newDistance = distanceFromPost(query, 7L);

        LOGGER.info("Post 7 distance went from {} to {}", oldDistance, newDistance);
        assertFalse(Arrays.equals(oldEmbedding, newEmbedding));
        assertTrue(newDistance < oldDistance);
    }

    private double distanceFromPost(String query, Long postId) {
        return forumService.findSimilarPosts(query, 20)
            .stream()
            .filter(post -> post.id().equals(postId))
            .findFirst()
            .orElseThrow()
            .distance();
    }
}
