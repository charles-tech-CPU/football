package com.charles.footresults.service;

import com.charles.footresults.domain.Match;
import com.charles.footresults.domain.MatchStatus;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Elo d'un championnat sur une saison (pronostics maison, cf. MatchPredictionService). Calcul pur,
 * sans base de donnees :
 *
 * <ul>
 *   <li>Notes de depart : {@link #START} pour tous, ou la note de fin de saison precedente
 *       ramenee aux 2/3 vers la moyenne ({@link #seed}).
 *   <li>Chaque match joue (statut COMPLETED, hors barrages) deplace les notes : K = {@link #K},
 *       multiplie selon l'ecart de buts comme le classement mondial des selections.
 *   <li>Avantage du terrain : {@link #HOME_ADVANTAGE} points pour le club qui recoit.
 *   <li>Pronostic d'un match : uniquement a partir des matchs joues <b>les jours precedents</b>
 *       (les matchs d'une meme date ne s'influencent pas), donc jamais du resultat du match lui-meme.
 *   <li>Probabilites a trois issues : resultat attendu Elo E (victoire = 1, nul = 0,5), nul d'autant
 *       plus probable que le match est equilibre ({@link #DRAW_MAX} a E = 0,5), victoire = E - nul/2.
 * </ul>
 */
final class LeagueElo {

    static final double START = 1500;
    static final double HOME_ADVANTAGE = 65;
    static final double K = 20;
    static final double DRAW_MAX = 0.30;
    /** Part de l'ecart a la moyenne conservee d'une saison a l'autre. */
    static final double CARRY_OVER = 2.0 / 3;

    private static final Pattern PLAYOFF = Pattern.compile("barrage", Pattern.CASE_INSENSITIVE);

    private static final Comparator<Match> BY_DATE = Comparator.comparing(
                    Match::getDate, Comparator.nullsLast(Comparator.<LocalDate>naturalOrder()))
            .thenComparing(Match::getId, Comparator.nullsLast(Comparator.<Long>naturalOrder()));

    private LeagueElo() {}

    /** Probabilites d'un match et notes des deux clubs juste avant. */
    record Odds(double homeWin, double draw, double awayWin, double homeElo, double awayElo) {

        /** Issue la plus probable : "HOME", "DRAW" ou "AWAY". */
        String predicted() {
            if (homeWin >= awayWin && homeWin >= draw) {
                return "HOME";
            }
            return awayWin >= draw ? "AWAY" : "DRAW";
        }

        /** Probabilite donnee a l'issue reelle ("HOME", "DRAW" ou "AWAY"). */
        double probabilityOf(String outcome) {
            return switch (outcome) {
                case "HOME" -> homeWin;
                case "AWAY" -> awayWin;
                default -> draw;
            };
        }
    }

    /** Pronostic de chaque match (par id) et notes finales (par club). */
    record Result(Map<Long, Odds> odds, Map<Long, Double> ratings) {}

    /** Match de championnat pronostiquable : tout sauf les barrages (confrontations a elimination). */
    static boolean isPredictable(Match m) {
        return m.getRoundLabel() == null || !PLAYOFF.matcher(m.getRoundLabel()).find();
    }

    /** Match qui deplace les notes : joue sur le terrain (pas un forfait), hors barrages. */
    static boolean isRated(Match m) {
        return m.getStatus() == MatchStatus.COMPLETED
                && m.getScore1() != null
                && m.getScore2() != null
                && isPredictable(m);
    }

    /** "HOME", "DRAW" ou "AWAY" d'un match joue. */
    static String outcome(Match m) {
        int diff = Integer.compare(m.getScore1(), m.getScore2());
        if (diff > 0) {
            return "HOME";
        }
        return diff < 0 ? "AWAY" : "DRAW";
    }

    /**
     * Rejoue la saison dans l'ordre chronologique. initial : notes de depart connues (clubs absents :
     * defaultRating). Les matchs sans date sont pronostiques avec les notes finales.
     */
    static Result run(List<Match> matches, Map<Long, Double> initial, double defaultRating) {
        Map<Long, Double> ratings = new HashMap<>(initial);
        Map<Long, Odds> odds = new LinkedHashMap<>();
        List<Match> ordered = matches.stream()
                .filter(LeagueElo::isPredictable)
                .sorted(BY_DATE)
                .toList();

        List<Match> sameDay = new ArrayList<>();
        for (Match m : ordered) {
            if (m.getDate() == null) {
                break;
            }
            if (!sameDay.isEmpty() && !Objects.equals(sameDay.get(0).getDate(), m.getDate())) {
                playDay(sameDay, ratings, odds, defaultRating);
                sameDay.clear();
            }
            sameDay.add(m);
        }
        playDay(sameDay, ratings, odds, defaultRating);
        for (Match m : ordered) {
            if (m.getDate() == null) {
                odds.put(m.getId(), oddsFor(m, ratings, defaultRating));
            }
        }
        return new Result(odds, ratings);
    }

    /** Pronostics de tous les matchs du jour d'abord, puis leurs resultats. */
    private static void playDay(
            List<Match> day, Map<Long, Double> ratings, Map<Long, Odds> odds, double defaultRating) {
        for (Match m : day) {
            odds.put(m.getId(), oddsFor(m, ratings, defaultRating));
        }
        for (Match m : day) {
            if (isRated(m)) {
                applyResult(m, ratings, defaultRating);
            }
        }
    }

    private static Odds oddsFor(Match m, Map<Long, Double> ratings, double defaultRating) {
        return odds(
                ratings.getOrDefault(m.getTeam1().getId(), defaultRating),
                ratings.getOrDefault(m.getTeam2().getId(), defaultRating));
    }

    static double expected(double home, double away) {
        return 1 / (1 + Math.pow(10, (away - home - HOME_ADVANTAGE) / 400));
    }

    static Odds odds(double home, double away) {
        double e = expected(home, away);
        double draw = DRAW_MAX * (1 - Math.abs(2 * e - 1));
        return new Odds(e - draw / 2, draw, 1 - e - draw / 2, home, away);
    }

    private static void applyResult(Match m, Map<Long, Double> ratings, double defaultRating) {
        Long homeId = m.getTeam1().getId();
        Long awayId = m.getTeam2().getId();
        double home = ratings.getOrDefault(homeId, defaultRating);
        double away = ratings.getOrDefault(awayId, defaultRating);
        double actual =
                switch (outcome(m)) {
                    case "HOME" -> 1;
                    case "AWAY" -> 0;
                    default -> 0.5;
                };
        double delta = K
                * InternationalRankingService.goalMultiplier(Math.abs(m.getScore1() - m.getScore2()))
                * (actual - expected(home, away));
        ratings.put(homeId, home + delta);
        ratings.put(awayId, away - delta);
    }

    /**
     * Notes de depart d'une saison a partir des notes finales de la precedente, ramenees vers la
     * moyenne. Les promus (absents la saison precedente) prennent la note moyenne des clubs partis
     * (relegues) ; {@link #START} si on ne sait pas.
     */
    static Map<Long, Double> seed(Map<Long, Double> previousFinal, Set<Long> currentTeams) {
        Map<Long, Double> seeded = new HashMap<>();
        double departedSum = 0;
        int departed = 0;
        for (Map.Entry<Long, Double> e : previousFinal.entrySet()) {
            double carried = START + CARRY_OVER * (e.getValue() - START);
            if (currentTeams.contains(e.getKey())) {
                seeded.put(e.getKey(), carried);
            } else {
                departedSum += carried;
                departed++;
            }
        }
        double newcomer = departed > 0 ? departedSum / departed : START;
        for (Long team : currentTeams) {
            seeded.putIfAbsent(team, newcomer);
        }
        return seeded;
    }
}
