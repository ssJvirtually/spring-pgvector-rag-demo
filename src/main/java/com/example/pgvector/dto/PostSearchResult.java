package com.example.pgvector.dto;

/**
 * Projection returned by vector similarity and recommendation queries.
 * Omits the 1024-dimension embedding array to avoid transferring 4 KB per row unnecessarily.
 */
public record PostSearchResult(
    Long id,
    String title,
    String content,
    Double distance
) {
}
