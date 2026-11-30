package com.charles.footresults.service;

import com.charles.footresults.domain.Competition;
import com.charles.footresults.domain.CompetitionType;
import com.charles.footresults.domain.Match;
import com.charles.footresults.domain.MatchPrediction;
import com.charles.footresults.domain.MatchStatus;
import com.charles.footresults.dto.MatchPredictionDto;
import com.charles.footresults.dto.PredictionAccuracyDto;
import com.charles.footresults.repository.CompetitionRepository;
import com.charles.footresults.repository.MatchPredictionRepository;
import com.charles.footresults.repository.MatchRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pronostics maison des matchs de championnat : Elo de la saison (cf. {@link LeagueElo}).
 *
 * <p>Un pronostic est <b>fige</b> (table match_prediction) des que le match est joue ou que son
 * jour est arrive : a chaque enregistrement d'un match du championnat, chaque nuit (1h, heure de
 * Paris) et au demarrage (rattrapage). Il ne repose que sur les matchs joues les jours precedents,
 * donc jamais sur le resultat qu'il pronostique, et ne bouge plus ensuite (une correction de score
 * plus ancienne ne le modifie pas). Il est recalcule seulement s'il devient caduc : equipes changees
 * ou inversees, ou match reporte (de nouveau a venir).
 *
 * <p>Les matchs a venir sont pronostiques a la volee avec les notes actuelles.
 */
@Service
@Transactional
public class MatchPredictionService {

    static final ZoneId PARIS = ZoneId.of("Europe/Paris");
    private static final Logger LOG = LoggerFactory.getLogger(MatchPredictionService.class);

    private final MatchRepository matchRepository;
    private final CompetitionRepository competitionRepository;
    private final MatchPredictionRepository predictionRepository;
    private final Clock clock;

    @Autowired
    public MatchPredictionService(
            MatchRepository matchRepository,
            CompetitionRepository competitionRepository,
            MatchPredictionRepository predictionRepository) {
        this(matchRepository, competitionRepository, predictionRepository, Clock.system(PARIS));
    }

    MatchPredictionService(
            MatchRepository matchRepository,
            CompetitionRepository competitionRepository,
            MatchPredictionRepository predictionRepository,
            Clock clock) {
        this.matchRepository = matchRepository;
        this.competitionRepository = competitionRepository;
        this.predictionRepository = predictionRepository;
        this.clock = clock;
    }

    /** Pronostics (figes ou a la volee) de tous les matchs des championnats demandes. */
    @Transactional(readOnly = true)
    public List<MatchPredictionDto> forCompetitions(Collection<Long> competitionIds) {
        List<MatchPredictionDto> result = new ArrayList<>();
        for (Competition league : leagues(competitionIds)) {
            List<Match> matches = matchRepository.findByCompetitionIdOrderByDateAscTimeAsc(league.getId());
            LeagueElo.Result elo = elo(league, matches);
            Map<Long, MatchPrediction> stored = storedFor(matches);
            for (Match m : matches) {
                MatchPrediction frozen = stored.get(m.getId());
                if (frozen != null && frozen.matches(m)) {
                    result.add(toDto(m, oddsOf(frozen), true));
                } else if (elo.odds().containsKey(m.getId())) {
                    result.add(toDto(m, elo.odds().get(m.getId()), false));
                }
            }
        }
        return result;
    }

    /** Fige les pronostics a figer d'un championnat (sans effet pour une autre competition). */
    public int freeze(Long competitionId) {
        return competitionRepository
                .findById(competitionId)
                .filter(c -> c.getType() == CompetitionType.LEAGUE)
                .map(this::freeze)
                .orElse(0);
    }

    /** Tous les championnats non clotures (tache de nuit, demarrage). */
    public int freezeAll() {
        int total = 0;
        for (Competition league : competitionRepository.findByType(CompetitionType.LEAGUE)) {
            if (!league.isClosed()) {
                total += freeze(league);
            }
        }
        return total;
    }

    /** Rattrapage au demarrage : les matchs deja joues recoivent leur pronostic d'avant-match. */
    @EventListener(ApplicationReadyEvent.class)
    public void freezeOnStartup() {
        try {
            int frozen = freezeAll();
            LOG.info("Pronostics figes au demarrage : {}", frozen);
        } catch (RuntimeException e) {
            LOG.warn("Pronostics non figes au demarrage", e);
        }
    }

    private int freeze(Competition league) {
        List<Match> matches = matchRepository.findByCompetitionIdOrderByDateAscTimeAsc(league.getId());
        LocalDate today = LocalDate.now(clock);
        Map<Long, MatchPrediction> stored = storedFor(matches);
        LeagueElo.Result elo = null;
        List<MatchPrediction> toSave = new ArrayList<>();
        List<MatchPrediction> toDelete = new ArrayList<>();
        for (Match m : matches) {
            MatchPrediction current = stored.get(m.getId());
            boolean due = isDue(m, today);
            if (current != null && (!due || !current.matches(m))) {
                toDelete.add(current);
                current = null;
            }
            if (due && current == null && LeagueElo.isPredictable(m)) {
                if (elo == null) {
                    elo = elo(league, matches);
                }
                toSave.add(newPrediction(m, elo.odds().get(m.getId())));
            }
        }
        predictionRepository.deleteAll(toDelete);
        predictionRepository.flush();
        predictionRepository.saveAll(toSave);
        return toSave.size();
    }

    /** A figer : match joue, ou dont le jour est arrive (pas encore saisi). */
    static boolean isDue(Match m, LocalDate today) {
        boolean played = m.getScore1() != null && m.getScore2() != null;
        boolean postponed = m.getStatus() == MatchStatus.POSTPONED || m.getStatus() == MatchStatus.SUSPENDED;
        return played || (!postponed && m.getDate() != null && !m.getDate().isAfter(today));
    }

    /** Taux de reussite des pronostics figes, par championnat (ceux qui en ont au moins un evalue). */
    @Transactional(readOnly = true)
    public List<PredictionAccuracyDto> accuracy() {
        Map<Long, MatchPrediction> stored = predictionRepository.findAll().stream()
                .collect(Collectors.toMap(MatchPrediction::getMatchId, Function.identity()));
        List<PredictionAccuracyDto> rows = new ArrayList<>();
        for (Competition league : competitionRepository.findByType(CompetitionType.LEAGUE)) {
            int evaluated = 0;
            int correct = 0;
            double probabilitySum = 0;
            for (Match m : matchRepository.findByCompetitionIdAndStatusInOrderByDateAscTimeAsc(
                    league.getId(), List.of(MatchStatus.COMPLETED))) {
                MatchPrediction p = stored.get(m.getId());
                if (p == null || !p.matches(m) || !LeagueElo.isRated(m)) {
                    continue;
                }
                LeagueElo.Odds odds = oddsOf(p);
                String outcome = LeagueElo.outcome(m);
                evaluated++;
                if (odds.predicted().equals(outcome)) {
                    correct++;
                }
                probabilitySum += odds.probabilityOf(outcome);
            }
            if (evaluated > 0) {
                rows.add(new PredictionAccuracyDto(
                        league.getId(),
                        league.getName(),
                        league.getCountry(),
                        league.getSeason(),
                        evaluated,
                        correct,
                        (double) correct / evaluated,
                        probabilitySum / evaluated));
            }
        }
        rows.sort(Comparator.comparingDouble(PredictionAccuracyDto::rate)
                .reversed()
                .thenComparing(PredictionAccuracyDto::competitionName));
        return rows;
    }

    private List<Competition> leagues(Collection<Long> competitionIds) {
        return competitionRepository.findAllById(new HashSet<>(competitionIds)).stream()
                .filter(c -> c.getType() == CompetitionType.LEAGUE)
                .sorted(Comparator.comparing(Competition::getId))
                .toList();
    }

    /** Elo de la saison, demarre des notes de fin de saison precedente du meme championnat. */
    private LeagueElo.Result elo(Competition league, List<Match> matches) {
        Set<Long> teams = new HashSet<>();
        for (Match m : matches) {
            teams.add(m.getTeam1().getId());
            teams.add(m.getTeam2().getId());
        }
        Map<Long, Double> initial = competitionRepository
                .findFirstByTypeAndCountryAndSeason(CompetitionType.LEAGUE, league.getCountry(), league.getSeason() - 1)
                .filter(previous -> !Objects.equals(previous.getId(), league.getId()))
                .map(previous -> LeagueElo.run(
                                matchRepository.findByCompetitionIdOrderByDateAscTimeAsc(previous.getId()),
                                Map.of(),
                                LeagueElo.START)
                        .ratings())
                .filter(ratings -> !ratings.isEmpty())
                .map(ratings -> LeagueElo.seed(ratings, teams))
                .orElse(Map.of());
        return LeagueElo.run(matches, initial, LeagueElo.START);
    }

    private Map<Long, MatchPrediction> storedFor(List<Match> matches) {
        if (matches.isEmpty()) {
            return Map.of();
        }
        return predictionRepository
                .findByMatchIdIn(matches.stream().map(Match::getId).toList())
                .stream()
                .collect(Collectors.toMap(MatchPrediction::getMatchId, Function.identity()));
    }

    private MatchPrediction newPrediction(Match m, LeagueElo.Odds odds) {
        MatchPrediction p = new MatchPrediction();
        p.setMatchId(m.getId());
        p.setHomeTeamId(m.getTeam1().getId());
        p.setAwayTeamId(m.getTeam2().getId());
        p.setHomeWin(odds.homeWin());
        p.setDraw(odds.draw());
        p.setAwayWin(odds.awayWin());
        p.setHomeElo((int) Math.round(odds.homeElo()));
        p.setAwayElo((int) Math.round(odds.awayElo()));
        p.setFrozenAt(LocalDateTime.now(clock));
        return p;
    }

    private static LeagueElo.Odds oddsOf(MatchPrediction p) {
        return new LeagueElo.Odds(p.getHomeWin(), p.getDraw(), p.getAwayWin(), p.getHomeElo(), p.getAwayElo());
    }

    private static MatchPredictionDto toDto(Match m, LeagueElo.Odds odds, boolean frozen) {
        Boolean correct = LeagueElo.isRated(m) ? odds.predicted().equals(LeagueElo.outcome(m)) : null;
        return new MatchPredictionDto(
                m.getId(),
                odds.homeWin(),
                odds.draw(),
                odds.awayWin(),
                (int) Math.round(odds.homeElo()),
                (int) Math.round(odds.awayElo()),
                frozen,
                odds.predicted(),
                correct);
    }
}
