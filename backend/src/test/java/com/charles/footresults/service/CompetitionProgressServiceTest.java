package com.charles.footresults.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.charles.footresults.domain.Competition;
import com.charles.footresults.domain.CompetitionType;
import com.charles.footresults.domain.MatchStatus;
import com.charles.footresults.dto.CompetitionProgressDto;
import com.charles.footresults.dto.CompetitionProgressDto.Calendar;
import com.charles.footresults.dto.CompetitionProgressDto.Remaining;
import com.charles.footresults.dto.MatchProgressRow;
import com.charles.footresults.repository.CompetitionRepository;
import com.charles.footresults.repository.MatchRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;

class CompetitionProgressServiceTest {

    private static final String PENDING = "A DETERMINER (1)";

    private final CompetitionRepository competitionRepository = mock(CompetitionRepository.class);
    private final MatchRepository matchRepository = mock(MatchRepository.class);
    private final CompetitionProgressService service = new CompetitionProgressService(
            competitionRepository,
            matchRepository,
            Clock.fixed(Instant.parse("2026-09-26T10:00:00Z"), ZoneId.of("Europe/Paris")));

    @Test
    void toutesLesCompetitionsEnUneSeuleLectureDesMatchs() {
        when(competitionRepository.findByTypeIn(CompetitionProgressService.TRACKED_TYPES))
                .thenReturn(List.of(competition(1L, 1), competition(2L, null), competition(3L, 34)));
        when(matchRepository.findProgressRows(CompetitionProgressService.TRACKED_TYPES))
                .thenReturn(List.of(
                        row(2L, "J1", "2026-10-01", "18:00", null, MatchStatus.SCHEDULED, "A"),
                        row(1L, "J1", "2026-09-01", null, 1, MatchStatus.COMPLETED, "A")));

        List<CompetitionProgressDto> all = service.findAll();

        assertThat(all).extracting(CompetitionProgressDto::competitionId).containsExactly(1L, 2L, 3L);
        assertThat(all).extracting(CompetitionProgressDto::matchCount).containsExactly(1, 1, 0);
        assertThat(all).extracting(p -> p.remaining().finished()).containsExactly(true, false, false);
        verify(matchRepository, times(1)).findProgressRows(CompetitionProgressService.TRACKED_TYPES);
        verifyNoMoreInteractions(matchRepository);
    }

    @Test
    void retardReporteSuspenduOuDatePassee() {
        CompetitionProgressDto p = progress(
                null,
                toPlay("J1", "2026-09-20", null),
                row(1L, "J1", null, null, null, MatchStatus.POSTPONED, "A"),
                row(1L, "J1", "2026-10-10", null, null, MatchStatus.SUSPENDED, "A"),
                // Pas en retard : joue, forfait, du jour, a venir ou sans date
                played("J1", "2026-09-20"),
                row(1L, "J1", "2026-09-20", null, null, MatchStatus.FORFEIT, "A"),
                toPlay("J1", "2026-09-26", null),
                toPlay("J1", "2026-10-01", null),
                toPlay("J1", null, null));

        assertThat(p.late()).isEqualTo(3);
    }

    @Test
    void calendrierComplet() {
        assertThat(progress(2, toPlay("J1", "2026-10-10", "18:00"), toPlay("J2", "2026-10-17", "20:00"))
                        .calendar())
                .isEqualTo(new Calendar(2, 2, null, null));
    }

    @Test
    void horaireManquantEtJourneesPasEncoreSaisies() {
        assertThat(progress(
                                5,
                                toPlay("J1", "2026-10-10", "18:00"),
                                toPlay("J2", "2026-10-18", null),
                                toPlay("J2", "2026-10-17", null),
                                toPlay("J2", "2026-10-17", "20:00"),
                                toPlay("J3", "2026-10-24", "18:00"))
                        .calendar())
                .isEqualTo(new Calendar(5, 2, 2, LocalDate.parse("2026-10-17")));
    }

    @Test
    void sansNombreDeJourneesAttenduLaDerniereSaisieFaitFoi() {
        assertThat(progress(null, toPlay("J1", null, null), toPlay("J4", "2026-10-01", "18:00"))
                        .calendar())
                .isEqualTo(new Calendar(4, 1, 1, null));
        assertThat(progress(null, toPlay("Barrage (2E-5E)", null, null)).calendar())
                .isEqualTo(new Calendar(0, 0, null, null));
    }

    @Test
    void resteAJouerAvecDeuxiemePhaseEtBarrages() {
        assertThat(progress(
                                2,
                                played("J1", "2026-04-10"),
                                played("J2", "2026-04-17"),
                                played("J1", "2026-09-13"),
                                toPlay("J2", "2026-10-17", null),
                                toPlay("J2", "2026-10-18", null),
                                toPlay("J3", "2026-10-24", null),
                                toPlay("Barrage (2E-5E)", null, null),
                                toPlay("Barrage (W1-W2)", null, null))
                        .remaining())
                .isEqualTo(new Remaining(2, 2, false));
    }

    @Test
    void unMatchEnRetardOuUneJourneeAbsenteEmpecheDEtreTermine() {
        assertThat(progress(2, played("J1", "2026-09-01"), toPlay("J2", "2026-09-20", null))
                        .remaining())
                .isEqualTo(new Remaining(0, 0, false));
        assertThat(progress(5, played("J1", "2026-09-01"), toPlay("J2", "2026-10-01", null))
                        .remaining())
                .isEqualTo(new Remaining(4, 0, false));
        assertThat(progress(
                                2,
                                played("J1", "2026-09-01"),
                                row(1L, "J2", "2026-09-08", null, null, MatchStatus.FORFEIT, "A"))
                        .remaining())
                .isEqualTo(new Remaining(0, 0, true));
    }

    @Test
    void barragesSaisisEtEncoreADeterminer() {
        CompetitionProgressDto p = progress(
                null,
                row(1L, "Barrage (a determiner : 2E-5E)", null, null, null, MatchStatus.SCHEDULED, PENDING),
                toPlay("BARRAGES - Aller", null, null),
                toPlay("J1", null, null));

        assertThat(p.playoffs()).isEqualTo(2);
        assertThat(p.pendingPlayoffs()).isEqualTo(1);
    }

    private CompetitionProgressDto progress(Integer totalRounds, MatchProgressRow... rows) {
        when(competitionRepository.findByTypeIn(CompetitionProgressService.TRACKED_TYPES))
                .thenReturn(List.of(competition(1L, totalRounds)));
        when(matchRepository.findProgressRows(CompetitionProgressService.TRACKED_TYPES))
                .thenReturn(List.of(rows));
        return service.findAll().getFirst();
    }

    private static MatchProgressRow played(String round, String date) {
        return row(1L, round, date, null, 1, MatchStatus.COMPLETED, "A");
    }

    private static MatchProgressRow toPlay(String round, String date, String time) {
        return row(1L, round, date, time, null, MatchStatus.SCHEDULED, "A");
    }

    private static MatchProgressRow row(
            Long competitionId,
            String round,
            String date,
            String time,
            Integer score,
            MatchStatus status,
            String team1) {
        return new MatchProgressRow(
                competitionId,
                round,
                date == null ? null : LocalDate.parse(date),
                time == null ? null : LocalTime.parse(time),
                score,
                score,
                status,
                team1,
                "B");
    }

    private static Competition competition(Long id, Integer totalRounds) {
        Competition c = new Competition("C" + id, "Competition " + id, CompetitionType.LEAGUE, "Pays " + id, 2027);
        c.setId(id);
        c.setTotalRounds(totalRounds);
        return c;
    }
}
