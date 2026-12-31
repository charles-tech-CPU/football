package com.charles.footresults.service.flashscore;

import com.charles.footresults.domain.Competition;
import com.charles.footresults.domain.CompetitionType;
import com.charles.footresults.domain.FlashscoreLog;
import com.charles.footresults.domain.FlashscoreMatchLink;
import com.charles.footresults.domain.FlashscoreProposal;
import com.charles.footresults.domain.FlashscoreTeamLink;
import com.charles.footresults.domain.Match;
import com.charles.footresults.domain.MatchStatus;
import com.charles.footresults.domain.Team;
import com.charles.footresults.domain.TeamCompetitionStatus;
import com.charles.footresults.repository.FlashscoreLogRepository;
import com.charles.footresults.repository.FlashscoreMatchLinkRepository;
import com.charles.footresults.repository.FlashscoreProposalRepository;
import com.charles.footresults.repository.FlashscoreTeamLinkRepository;
import com.charles.footresults.repository.MatchRepository;
import com.charles.footresults.repository.TeamCompetitionStatusRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Rapproche les matchs d'une page FlashScore des matchs d'une competition et applique les regles
 * decidees avec l'utilisateur :
 *
 * <ul>
 *   <li>jamais de score ; un match deja joue (score saisi), suspendu ou forfait n'est pas touche ;
 *   <li>date / heure (heure de Paris) et report : mis a jour directement si le match n'a pas ete
 *       retouche a la main depuis le dernier import (ou s'il n'avait pas de date), sinon propose
 *       dans l'ecran "Mises a jour FlashScore" ; une proposition refusee n'est pas reproposee ;
 *   <li>reporte sur FlashScore : statut POSTPONED, date videe ; de nouveau programme : SCHEDULED ;
 *   <li>match absent de l'appli : cree seulement si les deux clubs sont reconnus avec certitude et
 *       la journee connue (championnat, phase de ligue des coupes d'Europe), sinon signale ; une
 *       affiche deja au calendrier n'est recreee que pour un tour suivant (championnat a 3 ou 4 tours).
 * </ul>
 */
@Service
@Transactional
public class FlashscoreSyncService {

    static final String LEAGUE_PHASE = "PHASE DE LIGUE";
    private static final Pattern LEAGUE_ROUND = Pattern.compile("^J\\d+$");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final MatchRepository matchRepository;
    private final TeamCompetitionStatusRepository statusRepository;
    private final FlashscoreTeamLinkRepository teamLinkRepository;
    private final FlashscoreMatchLinkRepository matchLinkRepository;
    private final FlashscoreProposalRepository proposalRepository;
    private final FlashscoreLogRepository logRepository;
    private final Clock clock;

    @Autowired
    public FlashscoreSyncService(
            MatchRepository matchRepository,
            TeamCompetitionStatusRepository statusRepository,
            FlashscoreTeamLinkRepository teamLinkRepository,
            FlashscoreMatchLinkRepository matchLinkRepository,
            FlashscoreProposalRepository proposalRepository,
            FlashscoreLogRepository logRepository) {
        this(
                matchRepository,
                statusRepository,
                teamLinkRepository,
                matchLinkRepository,
                proposalRepository,
                logRepository,
                Clock.system(FlashscoreEvent.PARIS));
    }

    FlashscoreSyncService(
            MatchRepository matchRepository,
            TeamCompetitionStatusRepository statusRepository,
            FlashscoreTeamLinkRepository teamLinkRepository,
            FlashscoreMatchLinkRepository matchLinkRepository,
            FlashscoreProposalRepository proposalRepository,
            FlashscoreLogRepository logRepository,
            Clock clock) {
        this.matchRepository = matchRepository;
        this.statusRepository = statusRepository;
        this.teamLinkRepository = teamLinkRepository;
        this.matchLinkRepository = matchLinkRepository;
        this.proposalRepository = proposalRepository;
        this.logRepository = logRepository;
        this.clock = clock;
    }

    /** Bilan d'une competition. */
    public record Counts(int updated, int created, int proposed) {}

    /** Valeurs visees par FlashScore pour un match. */
    record Target(LocalDate date, LocalTime time, MatchStatus status) {}

    public Counts sync(Competition competition, List<FlashscoreEvent> events, Long runId) {
        Context ctx = new Context(competition, runId);
        for (FlashscoreEvent e : events) {
            syncEvent(ctx, e);
        }
        return new Counts(ctx.updated, ctx.created, ctx.proposed);
    }

    private void syncEvent(Context ctx, FlashscoreEvent e) {
        if (e.unusualStage()) {
            log(
                    ctx,
                    "INFO",
                    null,
                    e,
                    "Statut FlashScore non pris en charge (code " + e.stage() + ") : " + e.homeName() + " – "
                            + e.awayName() + ", rien n'est modifie");
            return;
        }
        Team home = ctx.team(e.homeId(), e.homeName());
        Team away = ctx.team(e.awayId(), e.awayName());
        if (home == null || away == null) {
            return;
        }
        String round = roundLabel(ctx.competition, e.round());
        Target target = target(e);
        Optional<FlashscoreMatchLink> existing = matchLinkRepository
                .findById(e.id())
                .filter(l -> l.getMatch().getCompetition().getId().equals(ctx.competition.getId()));
        Match match = existing.map(FlashscoreMatchLink::getMatch)
                .orElseGet(() -> findMatch(ctx, home, away, round, target.date()));
        if (match == null) {
            createOrReport(ctx, e, home, away, round, target);
            return;
        }
        FlashscoreMatchLink link = existing.orElseGet(() -> newLink(e.id(), match));
        if (link == null) {
            return;
        }
        reconcile(ctx, e, match, link, target);
    }

    /** Lien FlashScore -> match ; null si le match est deja lie a un autre match FlashScore. */
    private FlashscoreMatchLink newLink(String flashscoreId, Match match) {
        if (matchLinkRepository.findByMatchId(match.getId()).isPresent()) {
            return null;
        }
        FlashscoreMatchLink link = new FlashscoreMatchLink();
        link.setFlashscoreId(flashscoreId);
        link.setMatch(match);
        return matchLinkRepository.save(link);
    }

    private void reconcile(Context ctx, FlashscoreEvent e, Match match, FlashscoreMatchLink link, Target target) {
        boolean played = match.getScore1() != null && match.getScore2() != null;
        boolean editable = match.getStatus() == MatchStatus.SCHEDULED || match.getStatus() == MatchStatus.POSTPONED;
        if (played || !editable || target.date() == null && target.status() == MatchStatus.SCHEDULED) {
            return;
        }
        if (sameAs(match, target)) {
            link.markSynced();
            dropPendingProposals(match);
            return;
        }
        // Rien a ecraser : pas de date, ou la bonne date sans heure (on complete l'heure).
        boolean blank = match.getDate() == null
                || match.getTime() == null
                        && match.getDate().equals(target.date())
                        && match.getStatus() == target.status();
        if (blank || link.untouchedSinceSync()) {
            String before = describe(match.getDate(), match.getTime(), match.getStatus());
            match.setDate(target.date());
            match.setTime(target.time());
            match.setStatus(target.status());
            matchRepository.save(match);
            link.markSynced();
            dropPendingProposals(match);
            ctx.updated++;
            log(ctx, "UPDATED", match, e, label(match) + " : " + before + " → " + describe(target));
            return;
        }
        propose(ctx, e, match, target);
    }

    private void propose(Context ctx, FlashscoreEvent e, Match match, Target target) {
        List<FlashscoreProposal> proposals = proposalRepository.findByMatchId(match.getId());
        boolean refused = proposals.stream()
                .anyMatch(p -> FlashscoreProposal.REJECTED.equals(p.getState())
                        && p.proposes(target.date(), target.time(), target.status()));
        if (refused) {
            return;
        }
        FlashscoreProposal pending = proposals.stream()
                .filter(p -> FlashscoreProposal.PENDING.equals(p.getState()))
                .findFirst()
                .orElse(null);
        if (pending != null && pending.proposes(target.date(), target.time(), target.status())) {
            return;
        }
        if (pending == null) {
            pending = new FlashscoreProposal();
            pending.setMatch(match);
            pending.setState(FlashscoreProposal.PENDING);
        }
        pending.setOldDate(match.getDate());
        pending.setOldTime(match.getTime());
        pending.setOldStatus(match.getStatus());
        pending.setNewDate(target.date());
        pending.setNewTime(target.time());
        pending.setNewStatus(target.status());
        pending.setCreatedAt(LocalDateTime.now(clock));
        proposalRepository.save(pending);
        ctx.proposed++;
        log(
                ctx,
                "PROPOSED",
                match,
                e,
                label(match) + " : modifie a la main ("
                        + describe(match.getDate(), match.getTime(), match.getStatus()) + "), FlashScore indique "
                        + describe(target) + " — a valider");
    }

    private void dropPendingProposals(Match match) {
        List<FlashscoreProposal> pending = proposalRepository.findByMatchId(match.getId()).stream()
                .filter(p -> FlashscoreProposal.PENDING.equals(p.getState()))
                .toList();
        if (!pending.isEmpty()) {
            proposalRepository.deleteAll(pending);
        }
    }

    private void createOrReport(Context ctx, FlashscoreEvent e, Team home, Team away, String round, Target target) {
        // Deja joue sur FlashScore, ou date passee : rien a programmer (les scores ne sont jamais importes).
        boolean past = "3".equals(e.stageType())
                || target.date() != null && target.date().isBefore(LocalDate.now(clock));
        if (past) {
            return;
        }
        // Meme affiche deja au calendrier (autre journee, numerotation differente) : on ne cree pas
        // de doublon, l'utilisateur tranche. Sauf si c'est un tour suivant du championnat.
        Optional<Match> samePair =
                ctx.matches.stream().filter(m -> samePair(m, home, away)).findFirst();
        if (samePair.isPresent() && !ctx.isNextLeg(home, away, round)) {
            log(
                    ctx,
                    "NOT_CREATED",
                    samePair.get(),
                    e,
                    home.getName() + " – " + away.getName() + " (" + e.round()
                            + ", " + describe(target) + ") : affiche deja au calendrier en "
                            + samePair.get().getRoundLabel()
                            + ", pas de creation automatique");
            return;
        }
        if (round == null) {
            log(
                    ctx,
                    "NOT_CREATED",
                    null,
                    e,
                    home.getName() + " – " + away.getName() + " (" + e.round()
                            + ") : absent de l'appli, tour non reconnu, a ajouter a la main si besoin");
            return;
        }
        Match created = new Match();
        created.setCompetition(ctx.competition);
        created.setRoundLabel(round);
        created.setTeam1(home);
        created.setTeam2(away);
        created.setDate(target.date());
        created.setTime(target.time());
        created.setStatus(target.status());
        created = matchRepository.save(created);
        ctx.matches.add(created);
        FlashscoreMatchLink link = new FlashscoreMatchLink();
        link.setFlashscoreId(e.id());
        link.setMatch(created);
        link.markSynced();
        matchLinkRepository.save(link);
        ctx.created++;
        log(ctx, "CREATED", created, e, label(created) + " ajoute au calendrier : " + describe(target));
    }

    /**
     * Match de l'appli correspondant : memes clubs dans le meme sens, de preference de la meme
     * journee ; parmi plusieurs matchs pas encore joues, le plus proche en date.
     */
    private Match findMatch(Context ctx, Team home, Team away, String round, LocalDate date) {
        List<Match> pair =
                ctx.matches.stream().filter(m -> samePair(m, home, away)).toList();
        if (round != null) {
            List<Match> sameRound = pair.stream()
                    .filter(m -> round.equalsIgnoreCase(m.getRoundLabel()))
                    .toList();
            if (sameRound.size() == 1) {
                return available(sameRound.get(0));
            }
        }
        List<Match> open = pair.stream()
                .filter(m -> m.getScore1() == null || m.getScore2() == null)
                .filter(m -> round == null
                        || !LEAGUE_ROUND.matcher(nullToEmpty(m.getRoundLabel())).matches()
                        || round.equalsIgnoreCase(m.getRoundLabel()))
                .filter(m -> matchLinkRepository.findByMatchId(m.getId()).isEmpty())
                .toList();
        if (open.isEmpty()) {
            return null;
        }
        if (open.size() == 1 || date == null) {
            return open.size() == 1 ? open.get(0) : null;
        }
        return open.stream()
                .min(Comparator.comparingLong(m ->
                        m.getDate() == null ? Long.MAX_VALUE : Math.abs(ChronoUnit.DAYS.between(date, m.getDate()))))
                .orElse(null);
    }

    /** Match deja lie a un autre match FlashScore : pas disponible. */
    private Match available(Match m) {
        return matchLinkRepository.findByMatchId(m.getId()).isPresent() ? null : m;
    }

    private static boolean samePair(Match m, Team home, Team away) {
        return m.getTeam1().getId().equals(home.getId()) && m.getTeam2().getId().equals(away.getId());
    }

    private static boolean plays(Match m, Team team) {
        return m.getTeam1().getId().equals(team.getId()) || m.getTeam2().getId().equals(team.getId());
    }

    private static boolean isLeagueRound(String label) {
        return LEAGUE_ROUND.matcher(nullToEmpty(label)).matches();
    }

    /** "J13" -> 13. */
    private static int leagueRound(String label) {
        return Integer.parseInt(label.substring(1));
    }

    /** Libelle de tour de l'appli : "J13" en championnat, phase de ligue en coupe d'Europe. */
    static String roundLabel(Competition competition, String flashscoreRound) {
        Integer n = FlashscoreParser.roundNumber(flashscoreRound);
        if (n == null) {
            return null;
        }
        if (competition.getType() == CompetitionType.LEAGUE) {
            return "J" + n;
        }
        return competition.getType() == CompetitionType.CONTINENTAL_CUP ? LEAGUE_PHASE : null;
    }

    static Target target(FlashscoreEvent e) {
        if (e.postponed()) {
            return new Target(null, null, MatchStatus.POSTPONED);
        }
        LocalDateTime kickoff = e.kickoffInParis();
        return kickoff == null
                ? new Target(null, null, MatchStatus.SCHEDULED)
                : new Target(kickoff.toLocalDate(), kickoff.toLocalTime(), MatchStatus.SCHEDULED);
    }

    private static boolean sameAs(Match m, Target t) {
        return m.getStatus() == t.status()
                && Objects.equals(m.getDate(), t.date())
                && Objects.equals(m.getTime(), t.time());
    }

    private static String label(Match m) {
        return m.getTeam1().getName() + " – " + m.getTeam2().getName() + " (" + m.getRoundLabel() + ")";
    }

    private static String describe(Target t) {
        return describe(t.date(), t.time(), t.status());
    }

    static String describe(LocalDate date, LocalTime time, MatchStatus status) {
        if (status == MatchStatus.POSTPONED) {
            return "reporte" + (date == null ? "" : " (" + date.format(DAY) + ")");
        }
        if (date == null) {
            return "sans date";
        }
        return date.format(DAY) + (time == null ? "" : " " + time.toString().substring(0, 5));
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    private void log(Context ctx, String kind, Match match, FlashscoreEvent e, String message) {
        FlashscoreLog entry = new FlashscoreLog();
        entry.setRunId(ctx.runId);
        entry.setKind(kind);
        entry.setCompetitionId(ctx.competition.getId());
        entry.setMatchId(match == null ? null : match.getId());
        entry.setFlashscoreId(e == null ? null : e.id());
        entry.setMessage(message.length() > 500 ? message.substring(0, 500) : message);
        logRepository.save(entry);
    }

    /** Etat d'une competition pendant le rapprochement. */
    private final class Context {
        final Competition competition;
        final Long runId;
        final List<Match> matches;
        final List<Team> candidates;
        final Map<String, FlashscoreTeamLink> links = new LinkedHashMap<>();
        final Set<Long> linkedTeams = new HashSet<>();
        final Set<String> reportedUnknown = new HashSet<>();
        /** Derniere journee de chaque club avant cet import. */
        final Map<Long, Integer> lastRounds = new HashMap<>();

        int updated;
        int created;
        int proposed;

        Context(Competition competition, Long runId) {
            this.competition = competition;
            this.runId = runId;
            this.matches =
                    new ArrayList<>(matchRepository.findByCompetitionIdOrderByDateAscTimeAsc(competition.getId()));
            Map<Long, Team> teams = new LinkedHashMap<>();
            for (Match m : matches) {
                teams.putIfAbsent(m.getTeam1().getId(), m.getTeam1());
                teams.putIfAbsent(m.getTeam2().getId(), m.getTeam2());
                if (isLeagueRound(m.getRoundLabel())) {
                    int round = leagueRound(m.getRoundLabel());
                    lastRounds.merge(m.getTeam1().getId(), round, Math::max);
                    lastRounds.merge(m.getTeam2().getId(), round, Math::max);
                }
            }
            for (TeamCompetitionStatus s : statusRepository.findByCompetitionId(competition.getId())) {
                teams.putIfAbsent(s.getTeam().getId(), s.getTeam());
            }
            this.candidates = new ArrayList<>(teams.values());
            for (FlashscoreTeamLink l : teamLinkRepository.findAll()) {
                links.put(l.getFlashscoreId(), l);
                linkedTeams.add(l.getTeam().getId());
            }
        }

        /**
         * Affiche rejouee lors d'un tour suivant (Macedoine, Suisse...) : les deux clubs n'ont aucun
         * match a cette journee, et le calendrier d'au moins l'un des deux s'arrete avant. Ecarte les
         * affiches inversees ou renumerotees, et la saison suivante deja en ligne sur FlashScore.
         */
        boolean isNextLeg(Team home, Team away, String round) {
            if (!isLeagueRound(round)) {
                return false;
            }
            int number = leagueRound(round);
            boolean beyondCalendar = lastRounds.getOrDefault(home.getId(), 0) < number
                    || lastRounds.getOrDefault(away.getId(), 0) < number;
            return beyondCalendar
                    && matches.stream()
                            .filter(m -> round.equalsIgnoreCase(m.getRoundLabel()))
                            .noneMatch(m -> plays(m, home) || plays(m, away));
        }

        /** Club de l'appli pour un club FlashScore ; null (et signale une fois) s'il n'est pas reconnu. */
        Team team(String flashscoreId, String flashscoreName) {
            FlashscoreTeamLink link = links.get(flashscoreId);
            if (link != null) {
                return link.getTeam();
            }
            List<Team> free = candidates.stream()
                    .filter(t -> !linkedTeams.contains(t.getId()))
                    .toList();
            Optional<Team> found = TeamNameMatcher.match(flashscoreName, free);
            if (found.isPresent()) {
                FlashscoreTeamLink created = new FlashscoreTeamLink();
                created.setFlashscoreId(flashscoreId);
                created.setFlashscoreName(flashscoreName);
                created.setTeam(found.get());
                teamLinkRepository.save(created);
                links.put(flashscoreId, created);
                linkedTeams.add(found.get().getId());
                return found.get();
            }
            if (reportedUnknown.add(flashscoreId)) {
                FlashscoreLog entry = new FlashscoreLog();
                entry.setRunId(runId);
                entry.setKind("UNKNOWN_TEAM");
                entry.setCompetitionId(competition.getId());
                entry.setFlashscoreId(flashscoreId);
                entry.setFlashscoreName(flashscoreName);
                entry.setMessage("Club FlashScore non reconnu : " + flashscoreName
                        + " (ses matchs sont ignores tant qu'il n'est pas associe)");
                logRepository.save(entry);
            }
            return null;
        }
    }
}
