package com.charles.footresults.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Pronostic maison fige d'un match de championnat (cf. MatchPredictionService, V140) : probabilites
 * victoire domicile / nul / victoire exterieur et notes Elo des deux clubs avant le match.
 * homeTeamId/awayTeamId : equipes au moment du calcul (pronostic caduc si elles changent).
 */
@Entity
@Table(name = "match_prediction")
@Getter
@Setter
@NoArgsConstructor
public class MatchPrediction {

    @Id
    @Column(name = "match_id")
    private Long matchId;

    @Column(name = "home_team_id", nullable = false)
    private Long homeTeamId;

    @Column(name = "away_team_id", nullable = false)
    private Long awayTeamId;

    @Column(name = "home_win", nullable = false)
    private double homeWin;

    @Column(nullable = false)
    private double draw;

    @Column(name = "away_win", nullable = false)
    private double awayWin;

    @Column(name = "home_elo", nullable = false)
    private int homeElo;

    @Column(name = "away_elo", nullable = false)
    private int awayElo;

    @Column(name = "frozen_at", nullable = false)
    private LocalDateTime frozenAt;

    /** Le pronostic vaut-il encore pour ce match (memes equipes, meme sens) ? */
    public boolean matches(Match m) {
        return m.getTeam1().getId().equals(homeTeamId) && m.getTeam2().getId().equals(awayTeamId);
    }
}
