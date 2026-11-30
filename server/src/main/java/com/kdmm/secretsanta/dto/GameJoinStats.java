package com.kdmm.secretsanta.dto;

/**
 * Everything the join flow needs about a game, resolved in a single query:
 * the game exists, whether the draw is done, how many participants it has, and
 * how many of them already use the requested email (and whether those are
 * confirmed).
 */
public record GameJoinStats(
        String gameId,
        String name,
        boolean assignmentsDone,
        long total,
        long emailMatches,
        long confirmedMatches
) {
}
