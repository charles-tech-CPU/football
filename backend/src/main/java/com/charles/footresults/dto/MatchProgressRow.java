package com.charles.footresults.dto;

import com.charles.footresults.domain.MatchStatus;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Colonnes d'un match utiles au calcul d'avancement (cf. CompetitionProgressService), lues en
 * projection : aucune entite chargee, donc pas de requete supplementaire par equipe.
 */
public record MatchProgressRow(
        Long competitionId,
        String roundLabel,
        LocalDate date,
        LocalTime time,
        Integer score1,
        Integer score2,
        MatchStatus status,
        String team1Name,
        String team2Name) {}
