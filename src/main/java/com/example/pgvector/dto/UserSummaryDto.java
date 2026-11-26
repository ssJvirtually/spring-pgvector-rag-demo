package com.example.pgvector.dto;

import java.util.List;

public record UserSummaryDto(
    Long id,
    String firstName,
    String lastName,
    List<VoteInfoDto> votes
) {
    public record VoteInfoDto(
        Long commentId,
        String commentReview,
        Long postId,
        String postTitle,
        int score
    ) {}
}
