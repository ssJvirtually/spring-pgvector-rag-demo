package com.example.pgvector.dto;

import java.util.List;

public record RagResponse(
    String question,
    String answer,
    List<PostSearchResult> sources
) {
}
