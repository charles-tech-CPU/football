package com.charles.footresults.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.charles.footresults.domain.Competition;
import com.charles.footresults.domain.CompetitionType;
import com.charles.footresults.domain.Match;
import com.charles.footresults.domain.MatchPrediction;
import com.charles.footresults.domain.MatchStatus;
import com.charles.footresults.domain.Team;
import com.charles.footresults.dto.MatchPredictionDto;
import com.charles.footresults.dto.PredictionAccuracyDto;
import com.charles.footresults.repository.CompetitionRepository;
import com.charles.footresults.repository.MatchPredictionRepository;
import com.charles.footresults.repository.MatchRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MatchPredictionServiceTest {

    @Mock
    private MatchRepository matchRepository;

    @Mock
    private CompetitionRepository competitionRepository;

    @Mock
    private MatchPredictionRepository predictionRepository;

    private MatchPredictionService service;
    private Competition ligue1;
    private final Team psg = team(1L, "PSG");
    private final Team om = team(2L, "OM");
    private long nextId = 1;

    @BeforeEach
    void setUp() {
        // "Aujourd'hui" : 10 octobre 2026, 1h du matin a Paris.
        Clock clock = Clock.fixed(Instant.parse("2026-10-09T23:00:00Z"), MatchPredictionService.PARIS);
        service = new MatchPredictionService(matchRepository, competitionRepository, predictionRepository, clock);
        ligue1 = new Competition("FRA", "Ligue 1", CompetitionType.LEAGUE, "France", 2027);
        ligue1.setId(10L);
        lenient().when(competitionRepository.findById(10L)).thenReturn(Optional.of(ligue1));
        lenient()
                .when(competitionRepository.findFirstByTypeAndCountryAndSeason(any(), anyString(), anyInt()))
                .thenReturn(Optional.empty());
    }

    @Test
    void figeLesMatchsJouesEtCeuxDuJourPasLesMatchsAVenir() {
        Match played = played(1, psg, om, 2, 0);
        Match today = match(10, om, psg);
        Match future = match(20, psg, om);
        givenMatches(played, today, future);
        when(predictionRepository.findByMatchIdIn(anyCollection())).thenReturn(List.of());

        int frozen = service.freeze(10L);

        assertThat(frozen).isEqualTo(2);
        List<MatchPrediction> saved = savedPredictions();
        assertThat(saved).extracting(MatchPrediction::getMatchId).containsExactly(played.getId(), today.getId());
        // Le match du jour tient compte de la victoire du PSG le 1er : PSG mieux note.
        MatchPrediction todays = saved.get(1);
        assertThat(todays.getAwayElo()).isGreaterThan(todays.getHomeElo());
        assertThat(todays.getHomeTeamId()).isEqualTo(om.getId());
    }

    @Test
    void unPronosticFigeNeBougePlusSaufSiLesEquipesChangent() {
        Match played = played(1, psg, om, 2, 0);
        Match swapped = played(2, om, psg, 1, 1);
        givenMatches(played, swapped);
        MatchPrediction kept = prediction(played, psg, om);
        MatchPrediction stale = prediction(swapped, psg, om);
        when(predictionRepository.findByMatchIdIn(anyCollection())).thenReturn(List.of(kept, stale));

        service.freeze(10L);

        verify(predictionRepository).deleteAll(List.of(stale));
        assertThat(savedPredictions()).extracting(MatchPrediction::getMatchId).containsExactly(swapped.getId());
    }

    @Test
    void matchReporteRedevientAVenir() {
        Match postponed = match(5, psg, om);
        postponed.setStatus(MatchStatus.POSTPONED);
        givenMatches(postponed);
        MatchPrediction old = prediction(postponed, psg, om);
        when(predictionRepository.findByMatchIdIn(anyCollection())).thenReturn(List.of(old));

        assertThat(service.freeze(10L)).isZero();
        verify(predictionRepository).deleteAll(List.of(old));
    }

    @Test
    void aucuneActionPourUneCoupe() {
        Competition cup = new Competition("CDF", "Coupe de France", CompetitionType.DOMESTIC_CUP, "France", 2027);
        cup.setId(11L);
        when(competitionRepository.findById(11L)).thenReturn(Optional.of(cup));

        assertThat(service.freeze(11L)).isZero();
        verify(matchRepository, never()).findByCompetitionIdOrderByDateAscTimeAsc(anyLong());
    }

    @Test
    void pronosticsFigesEtAlaVoleeAvecVerdict() {
        Match played = played(1, psg, om, 0, 1);
        Match future = match(20, psg, om);
        givenMatches(played, future);
        when(competitionRepository.findAllById(any())).thenReturn(List.of(ligue1));
        MatchPrediction frozen = prediction(played, psg, om);
        when(predictionRepository.findByMatchIdIn(anyCollection())).thenReturn(List.of(frozen));

        List<MatchPredictionDto> dtos = service.forCompetitions(List.of(10L));

        assertThat(dtos).hasSize(2);
        MatchPredictionDto first = dtos.get(0);
        assertThat(first.frozen()).isTrue();
        assertThat(first.homeWin()).isEqualTo(0.6);
        assertThat(first.predicted()).isEqualTo("HOME");
        assertThat(first.correct()).isFalse();
        MatchPredictionDto next = dtos.get(1);
        assertThat(next.frozen()).isFalse();
        assertThat(next.correct()).isNull();
        // L'OM a gagne a Paris : il est mieux note pour le match retour.
        assertThat(next.awayElo()).isGreaterThan(next.homeElo());
    }

    @Test
    void tauxDeReussiteParChampionnat() {
        Match won = played(1, psg, om, 2, 0);
        Match drawn = played(2, om, psg, 1, 1);
        when(competitionRepository.findByType(CompetitionType.LEAGUE)).thenReturn(List.of(ligue1));
        when(matchRepository.findByCompetitionIdAndStatusInOrderByDateAscTimeAsc(eq(10L), any()))
                .thenReturn(List.of(won, drawn));
        when(predictionRepository.findAll()).thenReturn(List.of(prediction(won, psg, om), prediction(drawn, om, psg)));

        List<PredictionAccuracyDto> rows = service.accuracy();

        assertThat(rows).hasSize(1);
        PredictionAccuracyDto row = rows.get(0);
        assertThat(row.evaluated()).isEqualTo(2);
        assertThat(row.correct()).isEqualTo(1);
        assertThat(row.rate()).isEqualTo(0.5);
        assertThat(row.averageProbability()).isEqualTo((0.6 + 0.25) / 2);
    }

    private void givenMatches(Match... matches) {
        when(matchRepository.findByCompetitionIdOrderByDateAscTimeAsc(10L)).thenReturn(List.of(matches));
    }

    @SuppressWarnings("unchecked")
    private List<MatchPrediction> savedPredictions() {
        ArgumentCaptor<List<MatchPrediction>> captor = ArgumentCaptor.forClass(List.class);
        verify(predictionRepository).saveAll(captor.capture());
        return new ArrayList<>(captor.getValue());
    }

    private static MatchPrediction prediction(Match m, Team home, Team away) {
        MatchPrediction p = new MatchPrediction();
        p.setMatchId(m.getId());
        p.setHomeTeamId(home.getId());
        p.setAwayTeamId(away.getId());
        p.setHomeWin(0.6);
        p.setDraw(0.25);
        p.setAwayWin(0.15);
        p.setHomeElo(1550);
        p.setAwayElo(1450);
        return p;
    }

    private Match played(int day, Team home, Team away, int s1, int s2) {
        Match m = match(day, home, away);
        m.setScore1(s1);
        m.setScore2(s2);
        m.setStatus(MatchStatus.COMPLETED);
        return m;
    }

    private Match match(int day, Team home, Team away) {
        Match m = new Match();
        m.setId(nextId++);
        m.setCompetition(ligue1);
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
