package com.example.pgvector.dto;

/**
 * Comparison of all four pgvector distance operators for a query embedding.
 */
public record DistanceComparisonResult(
    Long id,
    String title,
    Double cosineDistance,
    Double euclideanDistance,
    Double negativeInnerProduct,
    Double taxicabDistance
) {
}
