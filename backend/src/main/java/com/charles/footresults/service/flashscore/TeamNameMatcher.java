package com.charles.footresults.service.flashscore;

import com.charles.footresults.domain.Team;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Reconnaissance "certaine" d'un club FlashScore parmi les clubs d'une competition : nom identique
 * une fois normalise (accents, casse, ponctuation, sigles FC/SC/FK...), ou bien tous les mots de
 * l'un contenus dans l'autre avec un seul candidat possible. Au moindre doute : pas de resultat,
 * le club est a associer a la main depuis l'ecran d'import.
 */
public final class TeamNameMatcher {

    private static final Set<String> NOISE = Set.of(
            "fc", "cf", "sc", "ac", "as", "fk", "sk", "nk", "if", "bk", "cd", "ud", "sd", "afc", "cfc", "club", "de",
            "la", "le", "les", "the", "kf", "pfc", "ks", "ssc", "sv", "vfb", "vfl", "tsg", "rc", "us", "sl", "ofk");

    private static final Pattern COUNTRY_SUFFIX = Pattern.compile("\\s*\\([A-Za-z]{3}\\)\\s*$");
    private static final Pattern DINAMO_ABBREVIATION = Pattern.compile("(?i)\\bdin\\.");

    private TeamNameMatcher() {}

    public static Optional<Team> match(String flashscoreName, Collection<Team> candidates) {
        String key = normalize(flashscoreName);
        if (key.isEmpty()) {
            return Optional.empty();
        }
        List<Team> exact = candidates.stream()
                .filter(t -> normalize(t.getName()).equals(key)
                        || compact(t.getName()).equals(compact(flashscoreName)))
                .toList();
        if (exact.size() == 1) {
            return Optional.of(exact.get(0));
        }
        if (exact.size() > 1) {
            return Optional.empty();
        }
        Set<String> words = words(key);
        List<Team> partial = candidates.stream()
                .filter(t -> {
                    Set<String> other = words(normalize(t.getName()));
                    return !other.isEmpty() && (other.containsAll(words) || words.containsAll(other));
                })
                .toList();
        return partial.size() == 1 ? Optional.of(partial.get(0)) : Optional.empty();
    }

    /** Nom sans accents, casse, ponctuation ni sigles (FC, SC, FK...), mots separes par un espace. */
    public static String normalize(String name) {
        if (name == null) {
            return "";
        }
        // Coupes d'Europe : FlashScore suffixe le pays ("Thoune (Sui)") ; "Din." = Dinamo.
        String cleaned = DINAMO_ABBREVIATION
                .matcher(COUNTRY_SUFFIX.matcher(name).replaceAll(""))
                .replaceAll("Dinamo ");
        String ascii = Normalizer.normalize(cleaned, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return Arrays.stream(ascii.toLowerCase(Locale.ROOT).split("[^a-z0-9]+"))
                .filter(w -> !w.isEmpty() && !NOISE.contains(w))
                .collect(Collectors.joining(" "));
    }

    private static String compact(String name) {
        return normalize(name).replace(" ", "");
    }

    private static Set<String> words(String normalized) {
        return normalized.isEmpty() ? Set.of() : new HashSet<>(Arrays.asList(normalized.split(" ")));
    }
}
