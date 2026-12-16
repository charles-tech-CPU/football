package com.charles.footresults.service.flashscore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.charles.footresults.domain.Competition;
import com.charles.footresults.domain.CompetitionType;
import com.charles.footresults.domain.FlashscoreLog;
import com.charles.footresults.domain.FlashscoreRun;
import com.charles.footresults.domain.FlashscoreSource;
import com.charles.footresults.repository.CompetitionRepository;
import com.charles.footresults.repository.FlashscoreLogRepository;
import com.charles.footresults.repository.FlashscoreRunRepository;
import com.charles.footresults.repository.FlashscoreSourceRepository;
import java.io.IOException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;

@ExtendWith(MockitoExtension.class)
class FlashscoreImportServiceTest {

    @Mock
    private FlashscoreSourceRepository sourceRepository;

    @Mock
    private CompetitionRepository competitionRepository;

    @Mock
    private FlashscoreRunRepository runRepository;

    @Mock
    private FlashscoreLogRepository logRepository;

    @Mock
    private FlashscoreSyncService syncService;

    private final List<String> fetched = new ArrayList<>();
    private final List<FlashscoreLog> logs = new ArrayList<>();
    private final List<FlashscoreRun> savedRuns = new ArrayList<>();
    /** Base coupee apres l'enregistrement du debut de l'import. */
    private boolean databaseDownAfterStart;

    private FlashscoreImportService service;
    private Competition france;
    private Competition espagne;

    @BeforeEach
    void setUp() {
        FlashscoreFetcher fetcher = url -> {
            fetched.add(url);
            if (url.contains("laliga")) {
                throw new IOException("HTTP 403");
            }
            return FlashscoreParserTest.PAGE;
        };
        service = new FlashscoreImportService(
                sourceRepository,
                competitionRepository,
                runRepository,
                logRepository,
                syncService,
                fetcher,
                "https://www.flashscore.fr/",
                0,
                Clock.systemUTC());
        france = competition(57L, "FRANCE", false);
        espagne = competition(56L, "ESPAGNE", false);
        when(sourceRepository.findByEnabledTrueOrderByCompetitionCode())
                .thenReturn(List.of(
                        source("ESPAGNE", "/football/espagne/laliga/"),
                        source("FRANCE", "/football/france/ligue-1/"),
                        source("ITALIE", "/football/italie/serie-a/")));
        when(competitionRepository.findFirstByCodeOrderBySeasonDesc("FRANCE")).thenReturn(Optional.of(france));
        when(competitionRepository.findFirstByCodeOrderBySeasonDesc("ESPAGNE")).thenReturn(Optional.of(espagne));
        Competition closed = competition(61L, "ITALIE", true);
        when(competitionRepository.findFirstByCodeOrderBySeasonDesc("ITALIE")).thenReturn(Optional.of(closed));
        when(runRepository.save(any())).thenAnswer(i -> {
            FlashscoreRun r = i.getArgument(0);
            if (r.getId() == null) {
                r.setId(7L);
            } else if (databaseDownAfterStart) {
                throw new DataAccessResourceFailureException("connexion perdue");
            }
            savedRuns.add(r);
            return r;
        });
        lenient().when(logRepository.save(any())).thenAnswer(i -> {
            logs.add(i.getArgument(0));
            return i.getArgument(0);
        });
    }

    @Test
    void unePageEnEchecNArretePasLesAutres() {
        when(syncService.sync(eq(france), anyList(), eq(7L))).thenReturn(new FlashscoreSyncService.Counts(3, 1, 2));

        FlashscoreRun run = service.runImport().orElseThrow();

        assertThat(fetched)
                .containsExactly(
                        "https://www.flashscore.fr/football/espagne/laliga/calendrier/",
                        "https://www.flashscore.fr/football/france/ligue-1/calendrier/");
        assertThat(run.getStatus()).isEqualTo(FlashscoreImportService.PARTIAL);
        assertThat(run.getPagesOk()).isEqualTo(1);
        assertThat(run.getPagesFailed()).isEqualTo(1);
        assertThat(run.getUpdated()).isEqualTo(3);
        assertThat(run.getCreated()).isEqualTo(1);
        assertThat(run.getProposed()).isEqualTo(2);
        assertThat(run.getFinishedAt()).isBeforeOrEqualTo(LocalDateTime.now());
        assertThat(logs).singleElement().satisfies(l -> {
            assertThat(l.getKind()).isEqualTo("PAGE_ERROR");
            assertThat(l.getMessage()).contains("HTTP 403");
        });
        verify(syncService, never()).sync(eq(espagne), anyList(), any());
        assertThat(service.isRunning()).isFalse();
    }

    @Test
    void unePanneEnCoursDImportLeMarqueEnEchecSansFaireTomberLeFil() {
        when(syncService.sync(eq(france), anyList(), eq(7L))).thenReturn(new FlashscoreSyncService.Counts(0, 0, 0));
        databaseDownAfterStart = true;

        // Lancement manuel (fil a part) : la panne est tracee, pas propagee hors du fil.
        assertThatCode(service::runImportLogged).doesNotThrowAnyException();

        FlashscoreRun run = savedRuns.getFirst();
        assertThat(run.getStatus()).isEqualTo(FlashscoreImportService.FAILED);
        assertThat(run.getFinishedAt()).isNotNull();
        assertThat(service.isRunning()).isFalse();
    }

    @Test
    void unePanneEnCoursDImportRemonteALAppelant() {
        when(syncService.sync(eq(france), anyList(), eq(7L))).thenReturn(new FlashscoreSyncService.Counts(0, 0, 0));
        databaseDownAfterStart = true;

        assertThatThrownBy(service::runImport).isInstanceOf(DataAccessResourceFailureException.class);
        assertThat(service.isRunning()).isFalse();
    }

    private static FlashscoreSource source(String code, String path) {
        FlashscoreSource s = new FlashscoreSource();
        s.setCompetitionCode(code);
        s.setPath(path);
        return s;
    }

    private static Competition competition(Long id, String code, boolean closed) {
        Competition c = new Competition(code, code, CompetitionType.LEAGUE, code, 2027);
        c.setId(id);
        if (closed) {
            c.setClosedAt(LocalDateTime.of(2026, 6, 1, 0, 0));
        }
        return c;
    }
}
