package com.charles.footresults.service.flashscore;

import static org.assertj.core.api.Assertions.assertThat;

import com.charles.footresults.domain.Team;
import java.util.List;
import org.junit.jupiter.api.Test;

class TeamNameMatcherTest {

    private final Team lyon = team(1L, "OLYMPIQUE LYONNAIS");
    private final Team psg = team(2L, "PSG");
    private final Team saintEtienne = team(3L, "Saint-Étienne");
    private final Team sportingCp = team(4L, "Sporting CP");
    private final Team sportingBraga = team(5L, "Sporting Braga");
    private final Team rennes = team(6L, "Stade Rennais FC");

    @Test
    void nomIdentiqueAuxAccentsCasseEtSiglesPres() {
        List<Team> teams = List.of(lyon, psg, saintEtienne, rennes);
        assertThat(TeamNameMatcher.match("St-Etienne", teams)).isEmpty();
        assertThat(TeamNameMatcher.match("Saint Etienne", teams)).contains(saintEtienne);
        assertThat(TeamNameMatcher.match("PSG", teams)).contains(psg);
        assertThat(TeamNameMatcher.match("Olympique Lyonnais", teams)).contains(lyon);
    }

    @Test
    void motsInclusAvecUnSeulCandidat() {
        assertThat(TeamNameMatcher.match("Rennes", List.of(lyon, rennes))).isEmpty();
        assertThat(TeamNameMatcher.match("Stade Rennais", List.of(lyon, rennes)))
                .contains(rennes);
        assertThat(TeamNameMatcher.match("Braga", List.of(sportingCp, sportingBraga)))
                .contains(sportingBraga);
    }

    @Test
    void suffixePaysEtAbreviationDinamo() {
        Team thun = team(7L, "FC Thoune");
        Team zagreb = team(8L, "Dinamo Zagreb");
        assertThat(TeamNameMatcher.match("Thoune (Sui)", List.of(thun, zagreb))).contains(thun);
        assertThat(TeamNameMatcher.match("Din. Zagreb", List.of(thun, zagreb))).contains(zagreb);
    }

    @Test
    void auMoindreDouteRien() {
        assertThat(TeamNameMatcher.match("Sporting", List.of(sportingCp, sportingBraga)))
                .isEmpty();
        assertThat(TeamNameMatcher.match("Paris SG", List.of(psg))).isEmpty();
        assertThat(TeamNameMatcher.match("", List.of(psg))).isEmpty();
    }

    private static Team team(Long id, String name) {
        Team t = new Team(name, "France");
        t.setId(id);
        return t;
    }
}
