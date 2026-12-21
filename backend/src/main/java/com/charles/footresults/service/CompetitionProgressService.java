package com.charles.footresults.service;

import com.charles.footresults.domain.Competition;
import com.charles.footresults.domain.CompetitionType;
import com.charles.footresults.domain.MatchStatus;
import com.charles.footresults.dto.CompetitionProgressDto;
import com.charles.footresults.dto.MatchProgressRow;
import com.charles.footresults.repository.CompetitionRepository;
import com.charles.footresults.repository.MatchRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Avancement de tous les championnats et coupes d'Europe en un seul appel et 2 requetes SQL : la
 * page Competitions demandait auparavant les matchs de chaque competition (des centaines d'appels
 * simultanes), ce qui saturait le serveur. Les coupes nationales et les competitions de selections
 * n'ont pas de badge d'avancement sur cette page : elles ne sont pas renvoyees.
 */
@Service
@Transactional(readOnly = true)
public class CompetitionProgressService {

    static final List<CompetitionType> TRACKED_TYPES = List.of(CompetitionType.LEAGUE, CompetitionType.CONTINENTAL_CUP);

    private static final Pattern LEAGUE_ROUND = Pattern.compile("J(\\d{1,4})");

    private final CompetitionRepository competitionRepository;
    private final MatchRepository matchRepository;
    private final Clock clock;

    @Autowired
    public CompetitionProgressService(CompetitionRepository competitionRepository, MatchRepository matchRepository) {
        this(competitionRepository, matchRepository, Clock.system(ZoneId.of("Europe/Paris")));
    }

    CompetitionProgressService(
            CompetitionRepository competitionRepository, MatchRepository matchRepository, Clock clock) {
        this.competitionRepository = competitionRepository;
        this.matchRepository = matchRepository;
        this.clock = clock;
    }

    public List<CompetitionProgressDto> findAll() {
        LocalDate today = LocalDate.now(clock);
        Map<Long, List<MatchProgressRow>> matches = matchRepository.findProgressRows(TRACKED_TYPES).stream()
                .collect(Collectors.groupingBy(MatchProgressRow::competitionId));
        return competitionRepository.findByTypeIn(TRACKED_TYPES).stream()
                .map(c -> progress(c, matches.getOrDefault(c.getId(), List.of()), today))
                .toList();
    }

    private static CompetitionProgressDto progress(Competition c, List<MatchProgressRow> matches, LocalDate today) {
        List<MatchProgressRow> playoffs =
                matches.stream().filter(CompetitionProgressService::isPlayoff).toList();
        return new CompetitionProgressDto(
                c.getId(),
                matches.size(),
                (int) matches.stream().filter(m -> isLate(m, today)).count(),
                calendar(matches, c.getTotalRounds()),
                remaining(matches, c.getTotalRounds(), today),
                playoffs.size(),
                (int) playoffs.stream()
                        .filter(m -> isPendingTeam(m.team1Name()) || isPendingTeam(m.team2Name()))
                        .count());
    }

    /** Sans nombre de journees attendu, se base sur la derniere journee saisie. */
    private static CompetitionProgressDto.Calendar calendar(List<MatchProgressRow> matches, Integer totalRounds) {
        Map<Integer, Boolean> scheduledByRound = new HashMap<>();
        LocalDate firstUntimedDate = null;
        for (MatchProgressRow m : matches) {
            Integer round = leagueRound(m);
            if (round == null) continue;
            boolean scheduled = isScheduled(m);
            scheduledByRound.merge(round, scheduled, Boolean::logicalAnd);
            if (!scheduled
                    && m.date() != null
                    && (firstUntimedDate == null || m.date().isBefore(firstUntimedDate))) {
                firstUntimedDate = m.date();
            }
        }
        int total = totalRounds != null ? totalRounds : lastRound(matches);
        int complete = 0;
        Integer firstMissing = null;
        for (int round = 1; round <= total; round++) {
            if (Boolean.TRUE.equals(scheduledByRound.get(round))) {
                complete++;
            } else if (firstMissing == null) {
                firstMissing = round;
            }
        }
        return new CompetitionProgressDto.Calendar(total, complete, firstMissing, firstUntimedDate);
    }

    /**
     * Les journees de 2e phase reprennent parfois les numeros J1, J2... : c'est la presence d'un match
     * a jouer qui compte, pas le numero. Les matchs en retard sont deja signales a part.
     */
    private static CompetitionProgressDto.Remaining remaining(
            List<MatchProgressRow> matches, Integer totalRounds, LocalDate today) {
        List<MatchProgressRow> pending =
                matches.stream().filter(m -> !isSettled(m)).toList();
        Set<Integer> rounds = new HashSet<>();
        Set<String> otherRounds = new HashSet<>();
        for (MatchProgressRow m : pending) {
            if (isLate(m, today)) continue;
            Integer round = leagueRound(m);
            if (round == null) otherRounds.add(m.roundLabel());
            else rounds.add(round);
        }
        int missing = totalRounds == null ? 0 : Math.max(0, totalRounds - lastRound(matches));
        return new CompetitionProgressDto.Remaining(
                rounds.size() + missing, otherRounds.size(), pending.isEmpty() && missing == 0);
    }

    /** Plus rien a jouer : score saisi, ou forfait (meme sans son score). */
    private static boolean isSettled(MatchProgressRow m) {
        return (m.score1() != null && m.score2() != null) || m.status() == MatchStatus.FORFEIT;
    }

    private static boolean isDelayed(MatchProgressRow m) {
        return m.status() == MatchStatus.POSTPONED || m.status() == MatchStatus.SUSPENDED;
    }

    private static boolean isLate(MatchProgressRow m, LocalDate today) {
        if (isSettled(m)) return false;
        return isDelayed(m) || (m.date() != null && m.date().isBefore(today));
    }

    /** Date et horaire renseignes ; inutile pour un match joue, ou reporte (compte dans les retards). */
    private static boolean isScheduled(MatchProgressRow m) {
        return isSettled(m) || isDelayed(m) || (m.date() != null && m.time() != null);
    }

    /** "J12" -> 12 ; null pour les barrages, tours de coupe... */
    private static Integer leagueRound(MatchProgressRow m) {
        Matcher matcher = LEAGUE_ROUND.matcher(m.roundLabel());
        return matcher.matches() ? Integer.valueOf(matcher.group(1)) : null;
    }

    private static int lastRound(List<MatchProgressRow> matches) {
        int last = 0;
        for (MatchProgressRow m : matches) {
            Integer round = leagueRound(m);
            if (round != null) last = Math.max(last, round);
        }
        return last;
    }

    private static boolean isPlayoff(MatchProgressRow m) {
        return m.roundLabel().toUpperCase(Locale.ROOT).contains("BARRAGE");
    }

    private static boolean isPendingTeam(String name) {
        return name.toUpperCase(Locale.ROOT).startsWith("A DETERMINER");
    }
}
