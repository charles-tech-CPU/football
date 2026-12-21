package com.charles.footresults.dto;

/** Nombre de matchs joues ou prevus entre deux equipes, dans cet ordre (cf. TeamDuplicateService). */
public record TeamPairCount(Long team1Id, Long team2Id, long matches) {}
