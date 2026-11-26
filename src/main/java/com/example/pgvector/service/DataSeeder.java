package com.example.pgvector.service;

import com.example.pgvector.domain.Post;
import com.example.pgvector.domain.PostComment;
import com.example.pgvector.domain.Tag;
import com.example.pgvector.domain.User;
import com.example.pgvector.domain.UserVote;
import com.example.pgvector.repository.PostRepository;
import com.example.pgvector.repository.TagRepository;
import com.example.pgvector.repository.UserRepository;
import com.example.pgvector.repository.UserVoteRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Seeds the sample forum dataset (10 blog posts, 10 tags, 2 users, 8 comments, 5 votes)
 * from the article when the database is empty.
 */
@Component
public class DataSeeder {

    private static final Logger LOGGER = LoggerFactory.getLogger(DataSeeder.class);

    private final PostRepository postRepository;
    private final TagRepository tagRepository;
    private final UserRepository userRepository;
    private final UserVoteRepository userVoteRepository;
    private final ForumService forumService;
    private final boolean seedEnabled;

    public DataSeeder(
            PostRepository postRepository,
            TagRepository tagRepository,
            UserRepository userRepository,
            UserVoteRepository userVoteRepository,
            ForumService forumService,
            @Value("${app.seed.enabled:true}") boolean seedEnabled) {
        this.postRepository = postRepository;
        this.tagRepository = tagRepository;
        this.userRepository = userRepository;
        this.userVoteRepository = userVoteRepository;
        this.forumService = forumService;
        this.seedEnabled = seedEnabled;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        if (!seedEnabled) {
            LOGGER.info("Startup seeding is disabled (app.seed.enabled=false)");
            return;
        }
        try {
            seedIfEmpty();
        } catch (Exception ex) {
            LOGGER.warn("Startup seeding failed (Ollama might still be starting/pulling models): {}", ex.getMessage());
        }
    }

    public boolean seedIfEmpty() {
        if (postRepository.count() > 0) {
            LOGGER.info("Database already contains posts; skipping seeding.");
            return false;
        }

        LOGGER.info("Seeding sample pgvector blog dataset and generating embeddings via Ollama...");

        Map<String, Tag> tags = tagRepository.persistAll(
            Stream.of(
                "Hibernate", "JPA", "JDBC", "SQL", "PostgreSQL",
                "Spring", "Performance", "Concurrency", "Caching", "Transactions"
            )
            .map(name -> new Tag().setName(name))
            .toList()
        ).stream()
        .collect(Collectors.toMap(Tag::getName, Function.identity()));

        User alice = new User().setFirstName("Alice").setLastName("Smith");
        User bob = new User().setFirstName("Bob").setLastName("Johnson");
        userRepository.persistAll(List.of(alice, bob));

        List<Post> posts = forumService.createPosts(
            List.of(
                new Post()
                    .setTitle("How to batch INSERT and UPDATE statements with Hibernate")
                    .setContent("""
                        Sending one statement per entity requires a database roundtrip for every row.
                        By setting the hibernate.jdbc.batch_size configuration property, Hibernate groups
                        multiple INSERT and UPDATE statements into a single JDBC batch, and the
                        order_inserts and order_updates properties make sure that the statements
                        targeting the same table can be batched together.
                        """)
                    .addTag(tags.get("Hibernate"))
                    .addTag(tags.get("JDBC"))
                    .addTag(tags.get("Performance")),
                new Post()
                    .setTitle("Why you should use a database connection pool")
                    .setContent("""
                        Acquiring a physical database connection requires a TCP handshake, authentication,
                        and session setup, which is very expensive. A connection pool like HikariCP reuses
                        physical connections, and FlexyPool can help you monitor and size the pool
                        according to your actual workload.
                        """)
                    .addTag(tags.get("JDBC"))
                    .addTag(tags.get("Performance")),
                new Post()
                    .setTitle("The best way to fix the N+1 query problem")
                    .setContent("""
                        The N+1 query issue occurs when a lazy association is initialized in a loop,
                        executing one additional SELECT for every parent record. Use JOIN FETCH,
                        entity graphs, or DTO projections to fetch all the data you need in a single query,
                        and assert the number of executed statements in your integration tests.
                        """)
                    .addTag(tags.get("Hibernate"))
                    .addTag(tags.get("JPA"))
                    .addTag(tags.get("Performance")),
                new Post()
                    .setTitle("Optimistic vs. pessimistic locking")
                    .setContent("""
                        Optimistic locking uses a @Version attribute to detect conflicting updates
                        and prevent lost updates without holding any database lock. Pessimistic locking
                        acquires row-level locks with SELECT ... FOR UPDATE, blocking concurrent writers
                        until the current transaction ends.
                        """)
                    .addTag(tags.get("JPA"))
                    .addTag(tags.get("Concurrency")),
                new Post()
                    .setTitle("How does MVCC work in PostgreSQL")
                    .setContent("""
                        PostgreSQL implements Multi-Version Concurrency Control by storing multiple versions
                        of every table row and using the xmin and xmax system columns to decide which tuple
                        version is visible to a given transaction snapshot. Readers don't block writers,
                        and writers don't block readers, while VACUUM reclaims the space taken by dead tuples.
                        """)
                    .addTag(tags.get("PostgreSQL"))
                    .addTag(tags.get("Concurrency")),
                new Post()
                    .setTitle("A beginner's guide to database deadlocks")
                    .setContent("""
                        A deadlock happens when two transactions hold a lock that the other one needs,
                        so neither of them can make progress. The database detects the cycle and aborts
                        one of the transactions, so you should acquire locks in a consistent order
                        and retry the transaction that was rolled back.
                        """)
                    .addTag(tags.get("SQL"))
                    .addTag(tags.get("Concurrency"))
                    .addTag(tags.get("Transactions")),
                new Post()
                    .setTitle("How to choose the right PostgreSQL index")
                    .setContent("""
                        A B-Tree index can speed up equality and range predicates, as well as ORDER BY clauses,
                        while GIN indexes are better suited for JSONB, arrays, and full-text search.
                        Use EXPLAIN ANALYZE to validate that the execution plan uses the index you created.
                        """)
                    .addTag(tags.get("PostgreSQL"))
                    .addTag(tags.get("SQL"))
                    .addTag(tags.get("Performance")),
                new Post()
                    .setTitle("How to use the Hibernate second-level cache")
                    .setContent("""
                        The second-level cache stores entities, collections, and query results across
                        multiple Persistence Contexts, so frequently read data can be loaded without
                        hitting the database. Choose the right cache concurrency strategy, like READ_WRITE
                        or NONSTRICT_READ_WRITE, to balance consistency and performance.
                        """)
                    .addTag(tags.get("Hibernate"))
                    .addTag(tags.get("Caching"))
                    .addTag(tags.get("Performance")),
                new Post()
                    .setTitle("Spring read-only transactions")
                    .setContent("""
                        Marking a service method with @Transactional(readOnly = true) allows Hibernate
                        to skip the dirty checking mechanism, and you can use it to route the read-only
                        transactions to a database replica. The Spring transaction propagation rules decide
                        whether a method joins the current transaction or starts a new one.
                        """)
                    .addTag(tags.get("Spring"))
                    .addTag(tags.get("Transactions")),
                new Post()
                    .setTitle("Keyset pagination with SQL")
                    .setContent("""
                        OFFSET pagination gets slower as the page number grows because the database
                        still has to scan and discard all the skipped rows. Keyset pagination uses the
                        last seen key in the WHERE clause, so every page can be fetched efficiently
                        using an index.
                        """)
                    .addTag(tags.get("SQL"))
                    .addTag(tags.get("Performance"))
            )
        );

        Post batching = posts.get(0);
        Post connectionPool = posts.get(1);
        Post locking = posts.get(3);
        Post mvcc = posts.get(4);

        List<PostComment> comments = forumService.createComments(
            List.of(
                new PostComment()
                    .setPost(batching)
                    .setReview("Setting reWriteBatchedInserts in the PostgreSQL JDBC Driver made our bulk imports five times faster."),
                new PostComment()
                    .setPost(batching)
                    .setReview("Don't forget that the IDENTITY generator disables JDBC batch inserts, so use SEQUENCE instead."),
                new PostComment()
                    .setPost(connectionPool)
                    .setReview("Our response time dropped significantly after we reduced the HikariCP maximum pool size."),
                new PostComment()
                    .setPost(connectionPool)
                    .setReview("Opening a new database connection for every HTTP request was killing our throughput."),
                new PostComment()
                    .setPost(locking)
                    .setReview("The @Version attribute saved us from lost updates when two admins edited the same order."),
                new PostComment()
                    .setPost(locking)
                    .setReview("SELECT FOR UPDATE caused lock contention under heavy load, so we switched to optimistic locking."),
                new PostComment()
                    .setPost(mvcc)
                    .setReview("Long-running transactions prevent VACUUM from removing dead tuples, so keep them short."),
                new PostComment()
                    .setPost(mvcc)
                    .setReview("Finally, I understand why readers don't block writers in PostgreSQL!")
            )
        );

        userVoteRepository.persistAll(
            List.of(
                new UserVote().setUser(alice).setComment(comments.get(0)).setScore(1),
                new UserVote().setUser(alice).setComment(comments.get(2)).setScore(1),
                new UserVote().setUser(bob).setComment(comments.get(4)).setScore(1),
                new UserVote().setUser(bob).setComment(comments.get(6)).setScore(1),
                new UserVote().setUser(bob).setComment(comments.get(1)).setScore(-1)
            )
        );

        LOGGER.info("Seeded {} posts, {} comments, and 5 user votes.", posts.size(), comments.size());
        return true;
    }
}
