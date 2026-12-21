package com.charles.footresults.dto;

/**
 * Deux clubs aux noms tres proches, peut-etre le meme (cf. TeamDuplicateService). similarity : de 0 a
 * 100 ; matches1/matches2 : matchs enregistres de chacun.
 */
public record TeamDuplicateDto(TeamDto team1, TeamDto team2, int similarity, long matches1, long matches2) {}
