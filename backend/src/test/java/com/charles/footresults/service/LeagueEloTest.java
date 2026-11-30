package com.charles.footresults.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.charles.footresults.domain.Competition;
import com.charles.footresults.domain.CompetitionType;
import com.charles.footresults.domain.Match;
import com.charles.footresults.domain.MatchStatus;
import com.charles.footresults.domain.Team;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class LeagueEloTest {

    private static final Competition LIGUE1 = new Competition("FRA", "Ligue 1", CompetitionType.LEAGUE, "France", 2027);
    private static final Team PSG = team(1L, "PSG");
    private static final Team OM = team(2L, "OM");
    private static final Team LENS = team(3L, "Lens");

    private long nextId = 1;

    @Test
    void probabilitesCoherentesEtAvantageDuTerrain() {
        LeagueElo.Odds even = LeagueElo.odds(1500, 1500);

        assertThat(even.homeWin() + even.draw() + even.awayWin()).isCloseTo(1, within(1e-9));
        assertThat(even.homeWin()).isGreaterThan(even.awayWin());
        assertThat(even.draw()).isBetween(0.2, LeagueElo.DRAW_MAX);
        assertThat(even.predicted()).isEqualTo("HOME");

        LeagueElo.Odds lopsided = LeagueElo.odds(1300, 1800);
        assertThat(lopsided.awayWin()).isGreaterThan(0.7);
        assertThat(lopsided.homeWin()).isPositive();
        assertThat(lopsided.predicted()).isEqualTo("AWAY");
    }

    @Test
    void unPronosticNeDependQueDesJoursPrecedents() {
        Match day1 = played(1, PSG, OM, 3, 0);
        Match day2SameDayA = played(2, PSG, LENS, 0, 1);
        Match day2SameDayB = played(2, OM, LENS, 2, 2);
        Match upcoming = upcoming(5, LENS, PSG);

        LeagueElo.Result result =
                LeagueElo.run(List.of(upcoming, day2SameDayB, day1, day2SameDayA), Map.of(), LeagueElo.START);

        // Jour 1 : tout le monde a 1500.
        assertThat(result.odds().get(day1.getId()).homeElo()).isEqualTo(LeagueElo.START);
        // Jour 2 : seuls les matchs du jour 1 comptent, pas ceux du meme jour.
        LeagueElo.Odds a = result.odds().get(day2SameDayA.getId());
        LeagueElo.Odds b = result.odds().get(day2SameDayB.getId());
        assertThat(a.homeElo()).isGreaterThan(LeagueElo.START);
        assertThat(a.awayElo()).isEqualTo(LeagueElo.START);
        assertThat(b.awayElo()).isEqualTo(LeagueElo.START);
        // Le match a venir utilise toutes les notes : Lens a gagne a Paris et fait nul a Marseille.
        LeagueElo.Odds next = result.odds().get(upcoming.getId());
        assertThat(next.homeElo()).isGreaterThan(LeagueElo.START);
        assertThat(result.ratings().values().stream()
                        .mapToDouble(Double::doubleValue)
                        .sum())
                .isCloseTo(3 * LeagueElo.START, within(1e-6));
    }

    @Test
    void barragesEtForfaitsHorsCalcul() {
        Match barrage = played(1, PSG, OM, 5, 0);
        barrage.setRoundLabel("BARRAGE - Aller");
        Match forfait = played(1, PSG, LENS, 3, 0);
        forfait.setStatus(MatchStatus.FORFEIT);

        LeagueElo.Result result = LeagueElo.run(List.of(barrage, forfait), Map.of(), LeagueElo.START);

        assertThat(result.odds()).containsOnlyKeys(forfait.getId());
        assertThat(result.ratings()).isEmpty();
    }

    @Test
    void ecartDeButsPlusLourd() {
        Match large = played(1, PSG, OM, 4, 0);
        Match small = played(1, LENS, team(4L, "Lille"), 1, 0);

        Map<Long, Double> ratings =
                LeagueElo.run(List.of(large, small), Map.of(), LeagueElo.START).ratings();

        assertThat(ratings.get(PSG.getId())).isGreaterThan(ratings.get(LENS.getId()));
    }

    @Test
    void saisonSuivanteRameneeVersLaMoyenneEtPromusAuNiveauDesRelegues() {
        Map<Long, Double> previous = Map.of(1L, 1650.0, 2L, 1500.0, 3L, 1380.0);

        Map<Long, Double> seeded = LeagueElo.seed(previous, Set.of(1L, 2L, 9L));

        assertThat(seeded.get(1L)).isCloseTo(1600, within(1e-6));
        assertThat(seeded.get(2L)).isCloseTo(1500, within(1e-6));
        assertThat(seeded.get(9L)).isCloseTo(1420, within(1e-6));
        assertThat(seeded).doesNotContainKey(3L);
    }

    private Match played(int day, Team home, Team away, int s1, int s2) {
        Match m = upcoming(day, home, away);
        m.setScore1(s1);
        m.setScore2(s2);
        m.setStatus(MatchStatus.COMPLETED);
        return m;
    }

    private Match upcoming(int day, Team home, Team away) {
        Match m = new Match();
        m.setId(nextId++);
        m.setCompetition(LIGUE1);
        m.setRoundLabel("J" + day);
        m.setDate(LocalDate.of(2026, 10, day));
        m.setTeam1(home);
        m.setTeam2(away);
        return m;
    }

    private static Team team(Long id, String name) {
        Team team = new Team(name, "France");
        team.setId(id);
        return team;
    }
}
