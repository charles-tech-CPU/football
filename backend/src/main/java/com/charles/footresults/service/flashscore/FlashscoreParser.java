package com.charles.footresults.service.flashscore;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lecture des matchs d'une page publique "calendrier" de FlashScore. La page embarque ses donnees
 * dans un format texte maison : des enregistrements separes par "~", des champs "CLE÷valeur"
 * separes par "¬" ; un match commence par "AA÷", un bloc de matchs (competition, groupe) par "ZA÷".
 * Aucun JavaScript n'est execute.
 */
public final class FlashscoreParser {

    private static final Pattern RECORD_START = Pattern.compile("~(?:AA|ZA)÷");
    private static final String GROUP_SEPARATOR = " - ";
    private static final Pattern ROUND_NUMBER =
            Pattern.compile("^journ(?:é|e)e\\s+(\\d+)$", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private FlashscoreParser() {}

    /** Matchs de la page, sans doublon (une page repete certains matchs dans plusieurs blocs). */
    public static List<FlashscoreEvent> parse(String html) {
        Map<String, FlashscoreEvent> events = new LinkedHashMap<>();
        Matcher m = RECORD_START.matcher(html);
        List<Integer> starts = new ArrayList<>();
        while (m.find()) {
            starts.add(m.start() + 1);
        }
        String group = null;
        for (int start : starts) {
            int end = endOfRecord(html, start);
            Map<String, String> fields = fields(html.substring(start, end));
            if (fields.containsKey("ZA")) {
                group = groupOf(fields.get("ZA"));
                continue;
            }
            FlashscoreEvent e = toEvent(fields, group);
            if (e != null) {
                events.putIfAbsent(e.id(), e);
            }
        }
        return new ArrayList<>(events.values());
    }

    /** "MOLDAVIE: Super Liga - Groupe Relégation" -> "Groupe Relégation" ; null sans groupe. */
    private static String groupOf(String title) {
        int sep = title.indexOf(GROUP_SEPARATOR);
        return sep < 0 ? null : title.substring(sep + GROUP_SEPARATOR.length()).trim();
    }

    private static int endOfRecord(String html, int start) {
        int end = html.length();
        for (char stop : new char[] {'~', '`', '"', '<'}) {
            int i = html.indexOf(stop, start);
            if (i >= 0 && i < end) {
                end = i;
            }
        }
        return end;
    }

    private static Map<String, String> fields(String record) {
        Map<String, String> fields = new HashMap<>();
        for (String part : record.split("¬")) {
            int sep = part.indexOf('÷');
            if (sep > 0) {
                fields.putIfAbsent(part.substring(0, sep), part.substring(sep + 1));
            }
        }
        return fields;
    }

    private static FlashscoreEvent toEvent(Map<String, String> f, String group) {
        String id = f.get("AA");
        if (isBlank(id)
                || isBlank(f.get("PX"))
                || isBlank(f.get("PY"))
                || isBlank(f.get("AE"))
                || isBlank(f.get("AF"))) {
            return null;
        }
        return new FlashscoreEvent(
                id,
                epoch(f.get("AD")),
                f.get("AB"),
                f.get("AC"),
                group,
                f.get("ER"),
                f.get("PX"),
                f.get("AE"),
                f.get("PY"),
                f.get("AF"));
    }

    private static Instant epoch(String value) {
        if (isBlank(value)) {
            return null;
        }
        try {
            return Instant.ofEpochSecond(Long.parseLong(value.trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** "Journée 13" -> 13 ; null pour un autre libelle (Finale, Qualification...). */
    public static Integer roundNumber(String round) {
        if (round == null) {
            return null;
        }
        Matcher m = ROUND_NUMBER.matcher(round.trim());
        return m.matches() ? Integer.valueOf(m.group(1)) : null;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
