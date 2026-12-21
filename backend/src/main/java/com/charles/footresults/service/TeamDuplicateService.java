package com.charles.footresults.service;

import com.charles.footresults.domain.Team;
import com.charles.footresults.dto.TeamDto;
import com.charles.footresults.dto.TeamDuplicateDto;
import com.charles.footresults.dto.TeamPairCount;
import com.charles.footresults.repository.MatchRepository;
import com.charles.footresults.repository.TeamRepository;
import com.charles.footresults.service.flashscore.TeamNameMatcher;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Clubs probablement enregistres deux fois sous des noms proches. Simple suggestion : la fusion
 * (TeamService.merge) reste une decision prise a l'ecran, paire par paire.
 *
 * <p>Noms compares sans accents, casse, ponctuation ni sigles (FC, SC...), quel que soit l'ordre des
 * mots. Une paire est suggeree si les noms different de peu de lettres, ou si tous les mots de l'un
 * sont dans l'autre, a une faute de frappe pres ("ATLANTA" / "ATALANTA BERGAME"). Sont ecartes les clubs de pays differents (homonymes) et
 * ceux qui se sont deja affrontes : ce sont forcement deux clubs, et la fusion les refuse.
 */
@Service
@Transactional(readOnly = true)
public class TeamDuplicateService {

    /** Similarite minimale (0 a 1) : "PALERME" / "PARME" 0,71 ; "VLLAZNIA" / "VLLAZINA" 0,88. */
    private static final double MIN_SIMILARITY = 0.7;

    /** Similarite de deux mots a partir de laquelle ils sont le meme : "ATLANTA" / "ATALANTA" 0,88. */
    private static final double SAME_WORD = 0.8;

    private final TeamRepository teamRepository;
    private final MatchRepository matchRepository;

    public TeamDuplicateService(TeamRepository teamRepository, MatchRepository matchRepository) {
        this.teamRepository = teamRepository;
        this.matchRepository = matchRepository;
    }

    /** Paires suggerees, les plus ressemblantes d'abord. */
    public List<TeamDuplicateDto> findDuplicates() {
        Map<Long, Long> matchCounts = new HashMap<>();
        Set<Pair> opponents = new HashSet<>();
        for (TeamPairCount c : matchRepository.countByPair()) {
            matchCounts.merge(c.team1Id(), c.matches(), Long::sum);
            matchCounts.merge(c.team2Id(), c.matches(), Long::sum);
            opponents.add(Pair.of(c.team1Id(), c.team2Id()));
        }
        List<Club> clubs = teamRepository.findAll().stream()
                .filter(TeamDuplicateService::isClub)
                .map(Club::of)
                .toList();

        List<TeamDuplicateDto> pairs = new ArrayList<>();
        for (int i = 0; i < clubs.size(); i++) {
            for (int j = i + 1; j < clubs.size(); j++) {
                Team a = clubs.get(i).team();
                Team b = clubs.get(j).team();
                if (!maybeSameCountry(a, b) || opponents.contains(Pair.of(a.getId(), b.getId()))) continue;
                double similarity = similarity(clubs.get(i), clubs.get(j));
                if (similarity < MIN_SIMILARITY && !oneContainsTheOther(clubs.get(i), clubs.get(j))) continue;
                pairs.add(new TeamDuplicateDto(
                        TeamDto.from(a),
                        TeamDto.from(b),
                        (int) Math.round(similarity * 100),
                        matchCounts.getOrDefault(a.getId(), 0L),
                        matchCounts.getOrDefault(b.getId(), 0L)));
            }
        }
        pairs.sort(Comparator.comparingInt(TeamDuplicateDto::similarity)
                .reversed()
                .thenComparing(p -> p.team1().name()));
        return pairs;
    }

    /** Ni selection nationale, ni place "A DETERMINER" d'un tirage a venir. */
    private static boolean isClub(Team t) {
        return !t.isNationalTeam() && !t.getName().toUpperCase(Locale.ROOT).startsWith("A DETERMINER");
    }

    /** Un pays non renseigne ne permet pas d'ecarter la paire. */
    private static boolean maybeSameCountry(Team a, Team b) {
        return a.getCountry() == null
                || b.getCountry() == null
                || a.getCountry().equalsIgnoreCase(b.getCountry());
    }

    private static boolean oneContainsTheOther(Club a, Club b) {
        return containsWords(a, b) || containsWords(b, a);
    }

    /** Chaque mot de "part" se retrouve dans "whole", a une faute de frappe pres. */
    private static boolean containsWords(Club whole, Club part) {
        return part.words().stream()
                .allMatch(w -> whole.words().stream().anyMatch(other -> similarity(w, other) >= SAME_WORD));
    }

    private static double similarity(Club a, Club b) {
        return Math.max(similarity(a.name(), b.name()), similarity(a.sorted(), b.sorted()));
    }

    private static double similarity(String a, String b) {
        return 1 - (double) distance(a, b) / Math.max(a.length(), b.length());
    }

    /** Lettres ajoutees, retirees, remplacees ou inversees pour passer d'un nom a l'autre. */
    static int distance(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int replace = d[i - 1][j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                d[i][j] = Math.min(replace, Math.min(d[i - 1][j], d[i][j - 1]) + 1);
                boolean swapped =
                        i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1);
                if (swapped) d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
            }
        }
        return d[a.length()][b.length()];
    }

    /** Club et son nom normalise : colle, colle avec les mots tries, et mot par mot. */
    private record Club(Team team, String name, String sorted, Set<String> words) {
        static Club of(Team team) {
            String normalized = TeamNameMatcher.normalize(team.getName());
            // Nom fait uniquement de sigles, ou sans lettre latine : compare tel quel.
            if (normalized.isEmpty()) normalized = team.getName().toLowerCase(Locale.ROOT);
            String[] words = normalized.split(" ");
            String[] sorted = words.clone();
            Arrays.sort(sorted);
            return new Club(team, String.join("", words), String.join("", sorted), new HashSet<>(Arrays.asList(words)));
        }
    }

    /** Deux equipes, quel que soit l'ordre. */
    private record Pair(Long low, Long high) {
        static Pair of(Long a, Long b) {
            return a < b ? new Pair(a, b) : new Pair(b, a);
        }
    }
}
