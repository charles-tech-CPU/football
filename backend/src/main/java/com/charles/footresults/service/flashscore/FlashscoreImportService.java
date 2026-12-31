package com.charles.footresults.service.flashscore;

import com.charles.footresults.domain.Competition;
import com.charles.footresults.domain.FlashscoreLog;
import com.charles.footresults.domain.FlashscoreRun;
import com.charles.footresults.domain.FlashscoreSource;
import com.charles.footresults.repository.CompetitionRepository;
import com.charles.footresults.repository.FlashscoreLogRepository;
import com.charles.footresults.repository.FlashscoreRunRepository;
import com.charles.footresults.repository.FlashscoreSourceRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Import des dates / horaires / reports depuis les pages publiques "calendrier" de FlashScore :
 * une page par competition suivie (flashscore_source), lues l'une apres l'autre avec une pause
 * entre deux pages. Lance chaque nuit (cf. NightlyJobs) ou a la main depuis l'ecran d'import ;
 * jamais au chargement d'une page de l'appli. Une page en echec n'arrete pas les suivantes.
 */
@Service
public class FlashscoreImportService {

    public static final String RUNNING = "RUNNING";
    public static final String SUCCESS = "SUCCESS";
    public static final String PARTIAL = "PARTIAL";
    public static final String FAILED = "FAILED";

    private static final Logger LOG = LoggerFactory.getLogger(FlashscoreImportService.class);

    private final FlashscoreSourceRepository sourceRepository;
    private final CompetitionRepository competitionRepository;
    private final FlashscoreRunRepository runRepository;
    private final FlashscoreLogRepository logRepository;
    private final FlashscoreSyncService syncService;
    private final FlashscoreFetcher fetcher;
    private final String baseUrl;
    private final long delayMillis;
    private final Clock clock;
    private final AtomicBoolean running = new AtomicBoolean(false);

    @Autowired
    public FlashscoreImportService(
            FlashscoreSourceRepository sourceRepository,
            CompetitionRepository competitionRepository,
            FlashscoreRunRepository runRepository,
            FlashscoreLogRepository logRepository,
            FlashscoreSyncService syncService,
            FlashscoreFetcher fetcher,
            @Value("${flashscore.base-url:https://www.flashscore.fr}") String baseUrl,
            @Value("${flashscore.delay-ms:3000}") long delayMillis) {
        this(
                sourceRepository,
                competitionRepository,
                runRepository,
                logRepository,
                syncService,
                fetcher,
                baseUrl,
                delayMillis,
                Clock.system(FlashscoreEvent.PARIS));
    }

    FlashscoreImportService(
            FlashscoreSourceRepository sourceRepository,
            CompetitionRepository competitionRepository,
            FlashscoreRunRepository runRepository,
            FlashscoreLogRepository logRepository,
            FlashscoreSyncService syncService,
            FlashscoreFetcher fetcher,
            String baseUrl,
            long delayMillis,
            Clock clock) {
        this.sourceRepository = sourceRepository;
        this.competitionRepository = competitionRepository;
        this.runRepository = runRepository;
        this.logRepository = logRepository;
        this.syncService = syncService;
        this.fetcher = fetcher;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.delayMillis = delayMillis;
        this.clock = clock;
    }

    public boolean isRunning() {
        return running.get();
    }

    /** Lance l'import en arriere-plan ; false si un import est deja en cours. */
    public boolean startInBackground() {
        if (running.get()) {
            return false;
        }
        Thread worker = new Thread(this::runImportLogged, "flashscore-import");
        worker.setDaemon(true);
        worker.start();
        return true;
    }

    /**
     * Import lance a la main, dans son propre fil : sans ce filet, une panne (base coupee...)
     * partait dans la sortie d'erreur du fil, hors des journaux de l'appli.
     */
    void runImportLogged() {
        try {
            runImport();
        } catch (RuntimeException e) {
            LOG.error("Import FlashScore lance a la main en echec", e);
        }
    }

    /** Import complet ; vide (sans rien faire) si un import est deja en cours. */
    public Optional<FlashscoreRun> runImport() {
        if (!running.compareAndSet(false, true)) {
            return Optional.empty();
        }
        try {
            return Optional.of(doRun());
        } finally {
            running.set(false);
        }
    }

    private FlashscoreRun doRun() {
        FlashscoreRun run = new FlashscoreRun();
        run.setStartedAt(LocalDateTime.now(clock));
        run.setStatus(RUNNING);
        run = runRepository.save(run);
        try {
            return importAll(run);
        } catch (RuntimeException e) {
            markFailed(run, e);
            throw e;
        }
    }

    /**
     * Panne en cours d'import (hors page en echec, deja comptee) : l'import passe en FAILED pour
     * ne pas rester "en cours" indefiniment a l'ecran ; si la base ne repond plus, on le trace.
     */
    private void markFailed(FlashscoreRun run, RuntimeException cause) {
        try {
            run.setFinishedAt(LocalDateTime.now(clock));
            run.setStatus(FAILED);
            runRepository.save(run);
        } catch (RuntimeException e) {
            LOG.error(
                    "Import FlashScore {} : impossible de le marquer en echec ({})",
                    run.getId(),
                    cause.getMessage(),
                    e);
        }
    }

    private FlashscoreRun importAll(FlashscoreRun run) {
        List<FlashscoreSource> sources = sourceRepository.findByEnabledTrueOrderByCompetitionCode();
        boolean first = true;
        for (FlashscoreSource source : sources) {
            Optional<Competition> competition =
                    competitionRepository.findFirstByCodeOrderBySeasonDesc(source.getCompetitionCode());
            if (competition.isEmpty() || competition.get().isClosed()) {
                continue;
            }
            if (!first && !pause()) {
                LOG.warn("Import FlashScore {} interrompu avant {}", run.getId(), source.getCompetitionCode());
                log(run, "PAGE_ERROR", competition.get(), "Import interrompu");
                break;
            }
            first = false;
            importPage(run, source, competition.get());
        }
        run.setFinishedAt(LocalDateTime.now(clock));
        if (run.getPagesOk() == 0 && run.getPagesFailed() > 0) {
            run.setStatus(FAILED);
        } else {
            run.setStatus(run.getPagesFailed() > 0 ? PARTIAL : SUCCESS);
        }
        LOG.info(
                "Import FlashScore {} : {} page(s) lue(s), {} en echec, {} mise(s) a jour, {} creation(s), {} proposition(s)",
                run.getStatus(),
                run.getPagesOk(),
                run.getPagesFailed(),
                run.getUpdated(),
                run.getCreated(),
                run.getProposed());
        return runRepository.save(run);
    }

    private void importPage(FlashscoreRun run, FlashscoreSource source, Competition competition) {
        String url = baseUrl + source.getPath() + "calendrier/";
        try {
            List<FlashscoreEvent> events = FlashscoreParser.parse(fetcher.fetch(url));
            if (events.isEmpty()) {
                run.setPagesFailed(run.getPagesFailed() + 1);
                LOG.warn("Page FlashScore sans match lisible : {}", url);
                log(run, "PAGE_ERROR", competition, "Aucun match lu sur " + url + " (format de page change ?)");
                return;
            }
            FlashscoreSyncService.Counts counts =
                    syncService.sync(competition, selectPhase(source, events), run.getId());
            run.setPagesOk(run.getPagesOk() + 1);
            run.setUpdated(run.getUpdated() + counts.updated());
            run.setCreated(run.getCreated() + counts.created());
            run.setProposed(run.getProposed() + counts.proposed());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            run.setPagesFailed(run.getPagesFailed() + 1);
            LOG.warn("Import FlashScore interrompu pendant la lecture de {}", url);
            log(run, "PAGE_ERROR", competition, "Import interrompu pendant la lecture de " + url);
        } catch (Exception e) {
            run.setPagesFailed(run.getPagesFailed() + 1);
            LOG.warn("Page FlashScore en echec : {}", url, e);
            log(run, "PAGE_ERROR", competition, "Echec de lecture de " + url + " : " + e.getMessage());
        }
    }

    /**
     * Championnat scinde (cf. V142) : sans les matchs du groupe de phase 2 a ignorer, et avec les
     * journees de l'autre groupe numerotees a la suite de la saison reguliere (Journée 1 -> 22), sauf
     * si FlashScore poursuit deja la numerotation.
     */
    static List<FlashscoreEvent> selectPhase(FlashscoreSource source, List<FlashscoreEvent> events) {
        return events.stream()
                .filter(e -> !isIgnored(source.getIgnoredGroup(), e.group()))
                .map(e -> renumber(source.getRegularRounds(), e))
                .toList();
    }

    private static boolean isIgnored(String ignoredGroup, String group) {
        return ignoredGroup != null
                && group != null
                && TeamNameMatcher.normalize(group).contains(TeamNameMatcher.normalize(ignoredGroup));
    }

    private static FlashscoreEvent renumber(Integer regularRounds, FlashscoreEvent e) {
        Integer round = FlashscoreParser.roundNumber(e.round());
        if (regularRounds == null || e.group() == null || round == null || round > regularRounds) {
            return e;
        }
        return e.withRound("Journée " + (regularRounds + round));
    }

    /** Pause entre deux pages (pas de rafale de requetes) ; false si le fil est interrompu. */
    private boolean pause() {
        if (delayMillis <= 0) {
            return true;
        }
        try {
            Thread.sleep(delayMillis);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private void log(FlashscoreRun run, String kind, Competition competition, String message) {
        FlashscoreLog entry = new FlashscoreLog();
        entry.setRunId(run.getId());
        entry.setKind(kind);
        entry.setCompetitionId(competition == null ? null : competition.getId());
        entry.setMessage(message.length() > 500 ? message.substring(0, 500) : message);
        logRepository.save(entry);
    }
}
