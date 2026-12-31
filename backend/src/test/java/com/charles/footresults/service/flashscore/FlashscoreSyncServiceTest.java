package com.charles.footresults.service.flashscore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;

import com.charles.footresults.domain.Competition;
import com.charles.footresults.domain.CompetitionType;
import com.charles.footresults.domain.FlashscoreLog;
import com.charles.footresults.domain.FlashscoreMatchLink;
import com.charles.footresults.domain.FlashscoreProposal;
import com.charles.footresults.domain.FlashscoreTeamLink;
import com.charles.footresults.domain.Match;
import com.charles.footresults.domain.MatchStatus;
import com.charles.footresults.domain.Team;
import com.charles.footresults.repository.FlashscoreLogRepository;
import com.charles.footresults.repository.FlashscoreMatchLinkRepository;
import com.charles.footresults.repository.FlashscoreProposalRepository;
import com.charles.footresults.repository.FlashscoreTeamLinkRepository;
import com.charles.footresults.repository.MatchRepository;
import com.charles.footresults.repository.TeamCompetitionStatusRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Regles de rapprochement, avec des depots en memoire. */
@ExtendWith(MockitoExtension.class)
class FlashscoreSyncServiceTest {

    private static final ZoneId PARIS = ZoneId.of("Europe/Paris");

    @Mock
    private MatchRepository matchRepository;

    @Mock
    private TeamCompetitionStatusRepository statusRepository;

    @Mock
    private FlashscoreTeamLinkRepository teamLinkRepository;

    @Mock
    private FlashscoreMatchLinkRepository matchLinkRepository;

    @Mock
    private FlashscoreProposalRepository proposalRepository;

    @Mock
    private FlashscoreLogRepository logRepository;

    private FlashscoreSyncService service;
    private Competition ligue1;
    private final Team psg = team(1L, "PSG");
    private final Team om = team(2L, "Marseille");
    private final Team lens = team(3L, "Lens");
    private final List<Match> matches = new ArrayList<>();
    private final List<FlashscoreTeamLink> teamLinks = new ArrayList<>();
    private final Map<String, FlashscoreMatchLink> matchLinks = new HashMap<>();
    private final List<FlashscoreProposal> proposals = new ArrayList<>();
    private final List<FlashscoreLog> logs = new ArrayList<>();
    private long nextId = 100;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-11-30T00:00:00Z"), PARIS);
        service = new FlashscoreSyncService(
                matchRepository,
                statusRepository,
                teamLinkRepository,
                matchLinkRepository,
                proposalRepository,
                logRepository,
                clock);
        ligue1 = new Competition("FRANCE", "Ligue 1", CompetitionType.LEAGUE, "France", 2027);
        ligue1.setId(57L);
        link("fs-psg", psg);
        link("fs-om", om);

        lenient()
                .when(matchRepository.findByCompetitionIdOrderByDateAscTimeAsc(57L))
                .thenAnswer(i -> new ArrayList<>(matches));
        lenient().when(matchRepository.save(any(Match.class))).thenAnswer(i -> {
            Match m = i.getArgument(0);
            if (m.getId() == null) {
                m.setId(nextId++);
            }
            return m;
        });
        lenient().when(statusRepository.findByCompetitionId(57L)).thenReturn(List.of());
        lenient().when(teamLinkRepository.findAll()).thenAnswer(i -> new ArrayList<>(teamLinks));
        lenient().when(teamLinkRepository.save(any())).thenAnswer(i -> {
            teamLinks.add(i.getArgument(0));
            return i.getArgument(0);
        });
        lenient()
                .when(matchLinkRepository.findById(anyString()))
                .thenAnswer(i -> Optional.ofNullable(matchLinks.get(i.<String>getArgument(0))));
        lenient()
                .when(matchLinkRepository.findByMatchId(anyLong()))
                .thenAnswer(i -> matchLinks.values().stream()
                        .filter(l -> l.getMatch().getId().equals(i.getArgument(0)))
                        .findFirst());
        lenient().when(matchLinkRepository.save(any())).thenAnswer(i -> {
            FlashscoreMatchLink l = i.getArgument(0);
            matchLinks.put(l.getFlashscoreId(), l);
            return l;
        });
        lenient()
                .when(proposalRepository.findByMatchId(anyLong()))
                .thenAnswer(i -> proposals.stream()
                        .filter(p -> p.getMatch().getId().equals(i.getArgument(0)))
                        .toList());
        lenient().when(proposalRepository.save(any())).thenAnswer(i -> {
            FlashscoreProposal p = i.getArgument(0);
            if (!proposals.contains(p)) {
                proposals.add(p);
            }
            return p;
        });
        lenient()
                .doAnswer(i -> {
                    proposals.removeAll(i.<Collection<FlashscoreProposal>>getArgument(0));
                    return null;
                })
                .when(proposalRepository)
                .deleteAll(any());
        lenient().when(logRepository.save(any())).thenAnswer(i -> {
            logs.add(i.getArgument(0));
            return i.getArgument(0);
        });
    }

    @Test
    void matchSansDateCompleteDirectement() {
        Match m = match("J13", psg, om, null, null);

        FlashscoreSyncService.Counts counts = service.sync(
                ligue1, List.of(event("e1", "fs-psg", "fs-om", "Journée 13", "1", kickoff(12, 6, 21, 0))), 1L);

        assertThat(counts.updated()).isEqualTo(1);
        assertThat(m.getDate()).isEqualTo(LocalDate.of(2026, 12, 6));
        assertThat(m.getTime()).isEqualTo(LocalTime.of(21, 0));
        assertThat(matchLinks.get("e1").untouchedSinceSync()).isTrue();
        assertThat(logs).extracting(FlashscoreLog::getKind).containsExactly("UPDATED");
    }

    @Test
    void premierImportSurUneDateSaisieDifferenteProposeSansEcraser() {
        Match m = match("J13", psg, om, LocalDate.of(2026, 12, 5), LocalTime.of(20, 45));

        FlashscoreSyncService.Counts counts = service.sync(
                ligue1, List.of(event("e1", "fs-psg", "fs-om", "Journée 13", "1", kickoff(12, 6, 21, 0))), 1L);

        assertThat(counts.proposed()).isEqualTo(1);
        assertThat(m.getDate()).isEqualTo(LocalDate.of(2026, 12, 5));
        assertThat(proposals).singleElement().satisfies(p -> {
            assertThat(p.getState()).isEqualTo(FlashscoreProposal.PENDING);
            assertThat(p.getNewDate()).isEqualTo(LocalDate.of(2026, 12, 6));
        });

        // Nuit suivante, meme information : pas de nouvelle proposition.
        assertThat(service.sync(
                                ligue1,
                                List.of(event("e1", "fs-psg", "fs-om", "Journée 13", "1", kickoff(12, 6, 21, 0))),
                                2L)
                        .proposed())
                .isZero();
        assertThat(proposals).hasSize(1);
    }

    @Test
    void matchNonRetoucheDepuisLeDernierImportMisAJourDirectement() {
        Match m = match("J13", psg, om, LocalDate.of(2026, 12, 5), LocalTime.of(20, 45));
        FlashscoreMatchLink link = new FlashscoreMatchLink();
        link.setFlashscoreId("e1");
        link.setMatch(m);
        link.markSynced();
        matchLinks.put("e1", link);

        service.sync(ligue1, List.of(event("e1", "fs-psg", "fs-om", "Journée 13", "1", kickoff(12, 7, 17, 0))), 1L);

        assertThat(m.getDate()).isEqualTo(LocalDate.of(2026, 12, 7));
        assertThat(m.getTime()).isEqualTo(LocalTime.of(17, 0));
        assertThat(proposals).isEmpty();
    }

    @Test
    void reportPuisNouvelleDate() {
        Match m = match("J13", psg, om, LocalDate.of(2026, 12, 6), LocalTime.of(21, 0));
        FlashscoreMatchLink link = new FlashscoreMatchLink();
        link.setFlashscoreId("e1");
        link.setMatch(m);
        link.markSynced();
        matchLinks.put("e1", link);

        service.sync(ligue1, List.of(event("e1", "fs-psg", "fs-om", "Journée 13", "4", kickoff(12, 6, 21, 0))), 1L);
        assertThat(m.getStatus()).isEqualTo(MatchStatus.POSTPONED);
        assertThat(m.getDate()).isNull();

        service.sync(ligue1, List.of(event("e1", "fs-psg", "fs-om", "Journée 13", "1", kickoff(1, 14, 19, 0))), 2L);
        assertThat(m.getStatus()).isEqualTo(MatchStatus.SCHEDULED);
        assertThat(m.getDate()).isEqualTo(LocalDate.of(2027, 1, 14));
    }

    @Test
    void propositionRefuseeNeRevientPas() {
        Match m = match("J13", psg, om, LocalDate.of(2026, 12, 5), LocalTime.of(20, 45));
        FlashscoreProposal refused = new FlashscoreProposal();
        refused.setMatch(m);
        refused.setState(FlashscoreProposal.REJECTED);
        refused.setNewDate(LocalDate.of(2026, 12, 6));
        refused.setNewTime(LocalTime.of(21, 0));
        refused.setNewStatus(MatchStatus.SCHEDULED);
        proposals.add(refused);

        assertThat(service.sync(
                                ligue1,
                                List.of(event("e1", "fs-psg", "fs-om", "Journée 13", "1", kickoff(12, 6, 21, 0))),
                                1L)
                        .proposed())
                .isZero();
        assertThat(proposals).hasSize(1);
    }

    @Test
    void matchJoueJamaisTouche() {
        Match m = match("J13", psg, om, LocalDate.of(2026, 12, 5), LocalTime.of(20, 45));
        m.setScore1(1);
        m.setScore2(0);
        m.setStatus(MatchStatus.COMPLETED);

        FlashscoreSyncService.Counts counts = service.sync(
                ligue1, List.of(event("e1", "fs-psg", "fs-om", "Journée 13", "1", kickoff(12, 6, 21, 0))), 1L);

        assertThat(counts).isEqualTo(new FlashscoreSyncService.Counts(0, 0, 0));
        assertThat(m.getDate()).isEqualTo(LocalDate.of(2026, 12, 5));
    }

    @Test
    void nouveauMatchCreeQuandLesDeuxClubsSontReconnus() {
        matches.add(playedMatch("J1", psg, lens));

        FlashscoreSyncService.Counts counts = service.sync(
                ligue1,
                List.of(event("e9", "fs-lens", "fs-psg", "Journée 14", "1", kickoff(12, 13, 15, 0), "Lens", "PSG")),
                1L);

        assertThat(counts.created()).isEqualTo(1);
        Match created = matchLinks.get("e9").getMatch();
        assertThat(created.getRoundLabel()).isEqualTo("J14");
        assertThat(created.getTeam1()).isSameAs(lens);
        assertThat(created.getDate()).isEqualTo(LocalDate.of(2026, 12, 13));
        // Lens reconnu par son nom : association enregistree pour les nuits suivantes.
        assertThat(teamLinks).extracting(FlashscoreTeamLink::getFlashscoreId).contains("fs-lens");
    }

    @Test
    void pasDeDoublonQuandLAfficheExisteSousUneAutreJournee() {
        Match existing = match("J25", psg, om, LocalDate.of(2027, 4, 16), null);

        FlashscoreSyncService.Counts counts = service.sync(
                ligue1, List.of(event("e3", "fs-psg", "fs-om", "Journée 3", "1", kickoff(12, 20, 20, 0))), 1L);

        assertThat(counts.created()).isZero();
        assertThat(existing.getDate()).isEqualTo(LocalDate.of(2027, 4, 16));
        assertThat(logs).singleElement().satisfies(l -> {
            assertThat(l.getKind()).isEqualTo("NOT_CREATED");
            assertThat(l.getMessage()).contains("deja au calendrier en J25");
        });
    }

    @Test
    void afficheRejoueeLorsDUnTourSuivantCreee() {
        matches.add(playedMatch("J1", psg, om));
        matches.add(playedMatch("J18", om, psg));

        FlashscoreSyncService.Counts counts = service.sync(
                ligue1,
                List.of(
                        event("t1", "fs-psg", "fs-om", "Journée 19", "1", kickoff(2, 13, 17, 0)),
                        event("t2", "fs-om", "fs-psg", "Journée 28", "1", kickoff(4, 24, 17, 0))),
                1L);

        assertThat(counts.created()).isEqualTo(2);
        assertThat(matchLinks.get("t1").getMatch().getRoundLabel()).isEqualTo("J19");
        assertThat(matchLinks.get("t2").getMatch().getRoundLabel()).isEqualTo("J28");
        assertThat(logs).extracting(FlashscoreLog::getKind).containsOnly("CREATED");
    }

    @Test
    void tourSuivantCompletePourUnClubAssocieApresCoup() {
        // PSG a deja tout son calendrier ; Lens, associe apres coup, s'arrete a la J18.
        link("fs-lens", lens);
        matches.add(playedMatch("J1", psg, lens));
        match("J20", psg, om, LocalDate.of(2027, 2, 20), null);

        FlashscoreSyncService.Counts counts = service.sync(
                ligue1, List.of(event("t3", "fs-psg", "fs-lens", "Journée 19", "1", kickoff(2, 13, 17, 0))), 1L);

        assertThat(counts.created()).isEqualTo(1);
    }

    @Test
    void saisonSuivanteDejaEnLigneNonMelangeeALaSaisonEnCours() {
        // La page affiche deja la saison d'apres : memes affiches, journees reparties a 1.
        matches.add(playedMatch("J1", om, psg));
        matches.add(playedMatch("J2", psg, om));

        FlashscoreSyncService.Counts counts = service.sync(
                ligue1, List.of(event("t4", "fs-psg", "fs-om", "Journée 1", "1", kickoff(3, 13, 17, 0))), 1L);

        assertThat(counts.created()).isZero();
        assertThat(logs).extracting(FlashscoreLog::getKind).containsExactly("NOT_CREATED");
    }

    @Test
    void afficheInverseeNonDupliquee() {
        // Domicile / exterieur inverse entre l'appli et FlashScore : la journee est deja prise.
        matches.add(playedMatch("J1", psg, om));
        match("J23", om, psg, LocalDate.of(2027, 3, 6), null);

        FlashscoreSyncService.Counts counts = service.sync(
                ligue1, List.of(event("t5", "fs-psg", "fs-om", "Journée 23", "1", kickoff(3, 6, 17, 0))), 1L);

        assertThat(counts.created()).isZero();
    }

    @Test
    void matchTermineOuPasseJamaisCree() {
        FlashscoreEvent finished = new FlashscoreEvent(
                "e4", kickoff(12, 20, 20, 0), "3", "3", null, "Journée 14", "fs-psg", "PSG", "fs-om", "Marseille");
        FlashscoreEvent past = event("e5", "fs-om", "fs-psg", "Journée 2", "1", kickoff(9, 1, 20, 0));

        FlashscoreSyncService.Counts counts = service.sync(ligue1, List.of(finished, past), 1L);

        assertThat(counts.created()).isZero();
        assertThat(matchLinks).isEmpty();
    }

    @Test
    void clubInconnuSignaleUneSeuleFois() {
        match("J13", psg, om, null, null);

        service.sync(
                ligue1,
                List.of(
                        event("e1", "fs-x", "fs-om", "Journée 13", "1", kickoff(12, 6, 21, 0), "Paris SG", "Marseille"),
                        event("e2", "fs-om", "fs-x", "Journée 20", "1", kickoff(1, 6, 21, 0), "Marseille", "Paris SG")),
                1L);

        assertThat(logs).extracting(FlashscoreLog::getKind).containsExactly("UNKNOWN_TEAM");
        assertThat(logs.get(0).getFlashscoreName()).isEqualTo("Paris SG");
    }

    @Test
    void tourNonReconnuSignaleSansCreer() {
        service.sync(ligue1, List.of(event("e1", "fs-psg", "fs-om", "Barrage", "1", kickoff(5, 30, 20, 0))), 1L);

        assertThat(logs).extracting(FlashscoreLog::getKind).containsExactly("NOT_CREATED");
        assertThat(matchLinks).isEmpty();
    }

    @Test
    void libellesDeTour() {
        Competition ldc = new Competition("LDC", "Ligue des Champions", CompetitionType.CONTINENTAL_CUP, null, 2027);
        assertThat(FlashscoreSyncService.roundLabel(ligue1, "Journée 7")).isEqualTo("J7");
        assertThat(FlashscoreSyncService.roundLabel(ldc, "Journée 7")).isEqualTo("PHASE DE LIGUE");
        assertThat(FlashscoreSyncService.roundLabel(ldc, "Finale")).isNull();
    }

    private Match match(String round, Team home, Team away, LocalDate date, LocalTime time) {
        Match m = new Match();
        m.setId(nextId++);
        m.setCompetition(ligue1);
        m.setRoundLabel(round);
        m.setTeam1(home);
        m.setTeam2(away);
        m.setDate(date);
        m.setTime(time);
        matches.add(m);
        return m;
    }

    private Match playedMatch(String round, Team home, Team away) {
        Match m = new Match();
        m.setId(nextId++);
        m.setCompetition(ligue1);
        m.setRoundLabel(round);
        m.setTeam1(home);
        m.setTeam2(away);
        m.setScore1(1);
        m.setScore2(1);
        m.setStatus(MatchStatus.COMPLETED);
        return m;
    }

    private void link(String flashscoreId, Team team) {
        FlashscoreTeamLink l = new FlashscoreTeamLink();
        l.setFlashscoreId(flashscoreId);
        l.setFlashscoreName(team.getName());
        l.setTeam(team);
        teamLinks.add(l);
    }

    private static Instant kickoff(int month, int day, int hour, int minute) {
        int year = month >= 8 ? 2026 : 2027;
        return LocalDateTime.of(year, month, day, hour, minute).atZone(PARIS).toInstant();
    }

    private static FlashscoreEvent event(
            String id, String home, String away, String round, String stage, Instant kickoff) {
        return event(id, home, away, round, stage, kickoff, home, away);
    }

    private static FlashscoreEvent event(
            String id,
            String home,
            String away,
            String round,
            String stage,
            Instant kickoff,
            String homeName,
            String awayName) {
        return new FlashscoreEvent(id, kickoff, "1", stage, null, round, home, homeName, away, awayName);
    }

    private static Team team(Long id, String name) {
        Team t = new Team(name, "France");
        t.setId(id);
        return t;
    }
}
