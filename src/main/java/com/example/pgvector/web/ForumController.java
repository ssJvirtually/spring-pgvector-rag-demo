package com.example.pgvector.web;

import com.example.pgvector.dto.DistanceComparisonResult;
import com.example.pgvector.dto.PostSearchResult;
import com.example.pgvector.dto.PostSummaryDto;
import com.example.pgvector.dto.RagResponse;
import com.example.pgvector.dto.UserSummaryDto;
import com.example.pgvector.service.DataSeeder;
import com.example.pgvector.service.ForumService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api")
public class ForumController {

    private final ForumService forumService;
    private final DataSeeder dataSeeder;

    public ForumController(ForumService forumService, DataSeeder dataSeeder) {
        this.forumService = forumService;
        this.dataSeeder = dataSeeder;
    }

    public record CreatePostRequest(
        @NotBlank String title,
        @NotBlank String content,
        List<String> tags
    ) {}

    public record UpdatePostRequest(
        String title,
        @NotBlank String content
    ) {}

    public record RagRequest(@NotBlank String question) {}

    public record VoteRequest(Long userId, int score) {}

    @GetMapping("/posts")
    public List<PostSummaryDto> listPosts() {
        return forumService.listPosts();
    }

    @PostMapping("/posts")
    @ResponseStatus(HttpStatus.CREATED)
    public PostSummaryDto createPost(@Valid @RequestBody CreatePostRequest request) {
        return forumService.createPost(request.title(), request.content(), request.tags());
    }

    @PutMapping("/posts/{id}")
    public PostSummaryDto updatePost(
            @PathVariable Long id,
            @Valid @RequestBody UpdatePostRequest request) {
        return forumService.updatePost(id, request.title(), request.content());
    }

    @GetMapping("/tags")
    public List<String> listTags() {
        return forumService.listTags();
    }

    @GetMapping("/users")
    public List<UserSummaryDto> listUsers() {
        return forumService.listUsers();
    }

    @PostMapping("/comments/{commentId}/vote")
    public Map<String, Object> voteOnComment(
            @PathVariable Long commentId,
            @RequestBody VoteRequest request) {
        forumService.voteOnComment(request.userId(), commentId, request.score());
        return Map.of("status", "ok", "commentId", commentId, "userId", request.userId(), "score", request.score());
    }

    @GetMapping("/search")
    public List<PostSearchResult> search(
            @RequestParam String query,
            @RequestParam(required = false) String tag,
            @RequestParam(defaultValue = "3") @Min(1) @Max(50) int limit) {
        if (tag != null && !tag.isBlank()) {
            return forumService.findSimilarPosts(query, tag.trim(), limit);
        }
        return forumService.findSimilarPosts(query, limit);
    }

    @GetMapping("/search/distances")
    public List<DistanceComparisonResult> compareDistances(
            @RequestParam String query,
            @RequestParam(defaultValue = "3") @Min(1) @Max(20) int limit) {
        return forumService.compareDistanceOperators(query, limit);
    }

    @GetMapping("/search/explain")
    public Map<String, Object> explainQuery(
            @RequestParam String query,
            @RequestParam(defaultValue = "3") @Min(1) @Max(20) int limit) {
        List<String> plan = forumService.explainSimilarityQuery(query, limit);
        boolean usesHnswIndex = plan.stream().anyMatch(line -> line.contains("idx_posts_embedding"));
        return Map.of("usesHnswIndex", usesHnswIndex, "plan", plan);
    }

    @GetMapping("/recommendations/{userId}")
    public List<PostSearchResult> recommend(
            @PathVariable Long userId,
            @RequestParam(defaultValue = "3") @Min(1) @Max(20) int limit) {
        return forumService.findRecommendedPosts(userId, limit);
    }

    @PostMapping("/rag/ask")
    public RagResponse askPost(@Valid @RequestBody RagRequest request) {
        return forumService.answerWithSources(request.question());
    }

    @GetMapping("/rag/ask")
    public RagResponse askGet(@RequestParam String question) {
        return forumService.answerWithSources(question);
    }

    @PostMapping("/seed")
    public Map<String, Object> seed() {
        boolean seeded = dataSeeder.seedIfEmpty();
        return Map.of("seeded", seeded, "postCount", forumService.listPosts().size());
    }

    @ExceptionHandler(NoSuchElementException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Map<String, String> handleNotFound(NoSuchElementException ex) {
        return Map.of("error", ex.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> handleBadRequest(IllegalArgumentException ex) {
        return Map.of("error", ex.getMessage());
    }
}
