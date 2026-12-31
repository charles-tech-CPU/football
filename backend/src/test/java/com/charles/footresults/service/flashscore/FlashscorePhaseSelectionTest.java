package com.charles.footresults.service.flashscore;

import static org.assertj.core.api.Assertions.assertThat;

import com.charles.footresults.domain.FlashscoreSource;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Choix du groupe de phase 2 et numerotation de ses journees (Moldavie, cf. V142). */
class FlashscorePhaseSelectionTest {

    private final List<FlashscoreEvent> events = List.of(
            event("regular", null, "Journée 21"),
            event("champ", "Groupe Championnat", "Journée 1"),
            event("champ-suite", "Groupe Championnat", "Journée 23"),
            event("releg", "Groupe Relégation", "Journée 1"));

    @Test
    void groupeRelegationIgnoreEtPhase2NumeroteeALaSuite() {
        FlashscoreSource moldavie = new FlashscoreSource();
        moldavie.setIgnoredGroup("relegation");
        moldavie.setRegularRounds(21);

        assertThat(FlashscoreImportService.selectPhase(moldavie, events))
                .extracting(e -> e.id() + " " + e.round())
                .containsExactly("regular Journée 21", "champ Journée 22", "champ-suite Journée 23");
    }

    @Test
    void autresChampionnatsInchanges() {
        assertThat(FlashscoreImportService.selectPhase(new FlashscoreSource(), events))
                .isEqualTo(events);
    }

    private static FlashscoreEvent event(String id, String group, String round) {
        return new FlashscoreEvent(id, null, "1", "1", group, round, "a", "Zimbru", "b", "Petrocub");
    }
}
