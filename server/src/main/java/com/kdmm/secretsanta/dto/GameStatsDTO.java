package com.kdmm.secretsanta.dto;

/**
 * Global totals for the landing page. Deliberately contains no game names,
 * dates or share codes so the endpoint cannot be used to enumerate games.
 */
public record GameStatsDTO(long games, long participants) {}
