package com.charles.footresults.dto;

import java.time.LocalDate;

/** Avancement d'une competition (badges de la page Competitions, cf. CompetitionProgressService). */
public record CompetitionProgressDto(
        Long competitionId,
        /** Nombre de matchs saisis ; 0 = calendrier pas encore tire au sort. */
        int matchCount,
        /** Matchs en retard : reportes, suspendus ou a jouer a une date passee. */
        int late,
        Calendar calendar,
        Remaining remaining,
        /** Matchs de barrage saisis, et parmi eux ceux dont une equipe reste "A DETERMINER". */
        int playoffs,
        int pendingPlayoffs) {

    /**
     * Journees dont tous les matchs sont programmes, sur les journees attendues. firstMissing =
     * premiere journee incomplete ou absente, firstUntimedDate = date la plus proche d'un match sans
     * horaire (null si aucune).
     */
    public record Calendar(int total, int complete, Integer firstMissing, LocalDate firstUntimedDate) {}

    /**
     * Reste a jouer, hors matchs en retard : journees de championnat et autres tours. finished = plus
     * aucun match a jouer (y compris en retard) ni journee manquante.
     */
    public record Remaining(int rounds, int otherRounds, boolean finished) {}
}
