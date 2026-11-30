package com.charles.footresults.service.flashscore;

import com.charles.footresults.domain.Competition;
import com.charles.footresults.domain.FlashscoreLog;
import com.charles.footresults.domain.FlashscoreProposal;
import com.charles.footresults.domain.FlashscoreRun;
import com.charles.footresults.domain.FlashscoreTeamLink;
import com.charles.footresults.domain.Match;
import com.charles.footresults.domain.Team;
import com.charles.footresults.dto.FlashscoreStatusDto;
import com.charles.footresults.dto.FlashscoreTeamLinkDto;
import com.charles.footresults.repository.CompetitionRepository;
import com.charles.footresults.repository.FlashscoreLogRepository;
import com.charles.footresults.repository.FlashscoreMatchLinkRepository;
import com.charles.footresults.repository.FlashscoreProposalRepository;
import com.charles.footresults.repository.FlashscoreRunRepository;
import com.charles.footresults.repository.FlashscoreTeamLinkRepository;
import com.charles.footresults.repository.MatchRepository;
import com.charles.footresults.repository.TeamRepository;
import com.charles.footresults.service.MatchPredictionService;
import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ecran FlashScore : dernier import et son journal, validation / refus des changements proposes
 * pour les matchs retouches a la main, association des clubs non reconnus.
 */
@Service
@Transactional
public class FlashscoreReviewService {

    private final FlashscoreRunRepository runRepository;
    private final FlashscoreLogRepository logRepository;
    private final FlashscoreProposalRepository proposalRepository;
    private final FlashscoreMatchLinkRepository matchLinkRepository;
    private final FlashscoreTeamLinkRepository teamLinkRepository;
    private final CompetitionRepository competitionRepository;
    private final MatchRepository matchRepository;
    private final TeamRepository teamRepository;
    private final MatchPredictionService predictionService;
    private final FlashscoreImportService importService;
    private final Clock clock;

    @Autowired
    public FlashscoreReviewService(
            FlashscoreRunRepository runRepository,
            FlashscoreLogRepository logRepository,
            FlashscoreProposalRepository proposalRepository,
            FlashscoreMatchLinkRepository matchLinkRepository,
            FlashscoreTeamLinkRepository teamLinkRepository,
            CompetitionRepository competitionRepository,
            MatchRepository matchRepository,
            TeamRepository teamRepository,
            MatchPredictionService predictionService,
            FlashscoreImportService importService) {
        this.runRepository = runRepository;
        this.logRepository = logRepository;
        this.proposalRepository = proposalRepository;
        this.matchLinkRepository = matchLinkRepository;
        this.teamLinkRepository = teamLinkRepository;
        this.competitionRepository = competitionRepository;
        this.matchRepository = matchRepository;
        this.teamRepository = teamRepository;
        this.predictionService = predictionService;
        this.importService = importService;
        this.clock = Clock.system(FlashscoreEvent.PARIS);
    }

    @Transactional(readOnly = true)
    public FlashscoreStatusDto status() {
        FlashscoreRun run = runRepository.findFirstByOrderByStartedAtDesc().orElse(null);
        List<FlashscoreStatusDto.LogLine> logs = run == null ? List.of() : logLines(run.getId());
        List<FlashscoreStatusDto.Proposal> proposals =
                proposalRepository.findByStateOrderByMatch_DateAscIdAsc(FlashscoreProposal.PENDING).stream()
                        .map(FlashscoreReviewService::toDto)
                        .toList();
        return new FlashscoreStatusDto(importService.isRunning(), run == null ? null : toDto(run), logs, proposals);
    }

    /** Applique un changement propose : date, heure et statut du match remplaces. */
    public void apply(Long proposalId) {
        FlashscoreProposal p = pending(proposalId);
        Match m = p.getMatch();
        Competition competition = m.getCompetition();
        if (competition.isClosed()) {
            throw new IllegalArgumentException(
                    competition.getName() + " est cloturee : rouvre-la pour modifier ses matchs");
        }
        if (m.getScore1() != null && m.getScore2() != null) {
            throw new IllegalArgumentException("Match deja joue : la proposition est refusee automatiquement");
        }
        m.setDate(p.getNewDate());
        m.setTime(p.getNewTime());
        m.setStatus(p.getNewStatus());
        matchRepository.save(m);
        matchLinkRepository.findByMatchId(m.getId()).ifPresent(link -> link.markSynced());
        decide(p, FlashscoreProposal.APPLIED);
        predictionService.freeze(competition.getId());
    }

    /** Applique tous les changements en attente (matchs ouverts et pas encore joues) ; renvoie leur nombre. */
    public int applyAll() {
        int applied = 0;
        for (FlashscoreProposal p :
                proposalRepository.findByStateOrderByMatch_DateAscIdAsc(FlashscoreProposal.PENDING)) {
            Match m = p.getMatch();
            boolean played = m.getScore1() != null && m.getScore2() != null;
            if (m.getCompetition().isClosed() || played) {
                continue;
            }
            apply(p.getId());
            applied++;
        }
        return applied;
    }

    /** Refuse un changement : le match garde sa saisie, la meme proposition ne reviendra pas. */
    public void reject(Long proposalId) {
        decide(pending(proposalId), FlashscoreProposal.REJECTED);
    }

    /** Associe un club FlashScore non reconnu a un club de l'appli (pris en compte au prochain import). */
    public void linkTeam(FlashscoreTeamLinkDto dto) {
        Team team = teamRepository
                .findById(dto.teamId())
                .orElseThrow(() -> new EntityNotFoundException("Club introuvable : " + dto.teamId()));
        FlashscoreTeamLink link =
                teamLinkRepository.findById(dto.flashscoreId()).orElseGet(FlashscoreTeamLink::new);
        link.setFlashscoreId(dto.flashscoreId());
        link.setFlashscoreName(dto.flashscoreName());
        link.setTeam(team);
        teamLinkRepository.save(link);
    }

    private FlashscoreProposal pending(Long id) {
        FlashscoreProposal p = proposalRepository
                .findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Proposition introuvable : " + id));
        if (!FlashscoreProposal.PENDING.equals(p.getState())) {
            throw new IllegalArgumentException("Proposition deja traitee");
        }
        return p;
    }

    private void decide(FlashscoreProposal p, String state) {
        p.setState(state);
        p.setDecidedAt(LocalDateTime.now(clock));
        proposalRepository.save(p);
    }

    private List<FlashscoreStatusDto.LogLine> logLines(Long runId) {
        Map<Long, Competition> competitions = new HashMap<>();
        Map<String, String> linkedNames = new HashMap<>();
        for (FlashscoreTeamLink l : teamLinkRepository.findAll()) {
            linkedNames.put(l.getFlashscoreId(), l.getTeam().getName());
        }
        return logRepository.findByRunIdOrderById(runId).stream()
                .map(l -> {
                    Competition c = l.getCompetitionId() == null
                            ? null
                            : competitions.computeIfAbsent(
                                    l.getCompetitionId(),
                                    id -> competitionRepository.findById(id).orElse(null));
                    return toDto(l, c, l.getFlashscoreId() == null ? null : linkedNames.get(l.getFlashscoreId()));
                })
                .toList();
    }

    private static FlashscoreStatusDto.LogLine toDto(FlashscoreLog l, Competition c, String linkedTeamName) {
        return new FlashscoreStatusDto.LogLine(
                l.getId(),
                l.getKind(),
                l.getCompetitionId(),
                c == null ? null : c.getName(),
                c == null ? null : c.getCountry(),
                l.getMatchId(),
                l.getFlashscoreId(),
                l.getFlashscoreName(),
                "UNKNOWN_TEAM".equals(l.getKind()) ? linkedTeamName : null,
                l.getMessage());
    }

    private static FlashscoreStatusDto.Run toDto(FlashscoreRun r) {
        return new FlashscoreStatusDto.Run(
                r.getId(),
                r.getStartedAt(),
                r.getFinishedAt(),
                r.getStatus(),
                r.getPagesOk(),
                r.getPagesFailed(),
                r.getUpdated(),
                r.getCreated(),
                r.getProposed());
    }

    private static FlashscoreStatusDto.Proposal toDto(FlashscoreProposal p) {
        Match m = p.getMatch();
        return new FlashscoreStatusDto.Proposal(
                p.getId(),
                m.getId(),
                m.getCompetition().getId(),
                m.getCompetition().getName(),
                m.getRoundLabel(),
                m.getTeam1().getName(),
                m.getTeam2().getName(),
                p.getOldDate(),
                p.getOldTime(),
                p.getOldStatus().name(),
                p.getNewDate(),
                p.getNewTime(),
                p.getNewStatus().name());
    }
}
