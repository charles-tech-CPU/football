package com.charles.footresults.service.flashscore;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Un match lu sur une page publique FlashScore (cf. FlashscoreParser).
 *
 * @param id identifiant FlashScore du match (champ AA)
 * @param kickoff coup d'envoi (champ AD, secondes UTC) ; null si absent
 * @param stageType AB : 1 a venir, 2 en cours, 3 termine
 * @param stage AC : detail du statut (4 reporte, 5 annule...)
 * @param group groupe de phase 2 du bloc (ZA "MOLDAVIE: Super Liga - Groupe Relégation" -> "Groupe
 *     Relégation") ; null en saison reguliere
 * @param round ER : "Journée 13", "Finale"...
 * @param homeId PX : identifiant FlashScore du club qui recoit
 * @param homeName AE
 * @param awayId PY
 * @param awayName AF
 */
public record FlashscoreEvent(
        String id,
        Instant kickoff,
        String stageType,
        String stage,
        String group,
        String round,
        String homeId,
        String homeName,
        String awayId,
        String awayName) {

    static final ZoneId PARIS = ZoneId.of("Europe/Paris");

    /** Codes AC observes chez FlashScore : 4 = reporte ; 5 annule, 36 interrompu, 37 abandonne. */
    static final String STAGE_POSTPONED = "4";

    /** Le meme match, sous un autre libelle de journee. */
    FlashscoreEvent withRound(String newRound) {
        return new FlashscoreEvent(id, kickoff, stageType, stage, group, newRound, homeId, homeName, awayId, awayName);
    }

    public boolean postponed() {
        return STAGE_POSTPONED.equals(stage);
    }

    /** Statut que l'import ne sait pas traduire (annule, interrompu...) : journalise, rien n'est modifie. */
    public boolean unusualStage() {
        return !postponed() && !"1".equals(stage) && !"3".equals(stage) && "1".equals(stageType);
    }

    /** Coup d'envoi en heure de Paris ; null si inconnu. */
    public LocalDateTime kickoffInParis() {
        return kickoff == null ? null : LocalDateTime.ofInstant(kickoff, PARIS);
    }
}
