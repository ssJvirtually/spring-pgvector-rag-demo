package com.example.pgvector.dto;

import java.util.List;

public record PostSummaryDto(
    Long id,
    String title,
    String content,
    List<String> tags,
    Integer embeddingDimensions
) {
}
