package com.charles.footresults.dto;

/**
 * Pronostic d'un match de championnat (cf. MatchPredictionService) : probabilites (0 a 1) de
 * victoire domicile, nul, victoire exterieur ; notes Elo avant le match.
 * frozen : pronostic fige (match du jour ou deja joue) plutot que calcule a la volee.
 * predicted : issue la plus probable, "HOME", "DRAW" ou "AWAY".
 * correct : pronostic verifie par le resultat (match joue) ; null tant que le match n'est pas joue.
 */
public record MatchPredictionDto(
        Long matchId,
        double homeWin,
        double draw,
        double awayWin,
        int homeElo,
        int awayElo,
        boolean frozen,
        String predicted,
        Boolean correct) {}
