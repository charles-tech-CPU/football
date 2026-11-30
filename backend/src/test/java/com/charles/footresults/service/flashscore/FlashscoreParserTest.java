package com.charles.footresults.service.flashscore;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class FlashscoreParserTest {

    /** Extrait au format d'une page "calendrier" (meme match repete dans deux blocs). */
    static final String PAGE = "<script>cjs.initialFeeds['fixtures'] = { data: `SA÷1¬~ZA÷FRANCE: Ligue 1¬ZEE÷KIShoMk3¬"
            + "~AA÷vPHYnL97¬AD÷1796413500¬ADE÷1796413500¬AB÷1¬CR÷1¬AC÷1¬CX÷Toulouse¬ER÷Journée 13¬"
            + "PX÷MLmY2yB1¬AE÷Toulouse¬PY÷CjhkPw0k¬AF÷PSG¬"
            + "~AA÷Rep0rte1¬AD÷1796500000¬AB÷1¬CR÷1¬AC÷4¬ER÷Journée 13¬PX÷aaa¬AE÷Lens¬PY÷bbb¬AF÷Lille¬"
            + "~AA÷NoTeams1¬AD÷1796500000¬AB÷1¬AC÷1¬ER÷Journée 13¬"
            + "~AA÷vPHYnL97¬AD÷1796413500¬AB÷1¬AC÷1¬ER÷Journée 13¬PX÷MLmY2yB1¬AE÷Toulouse¬PY÷CjhkPw0k¬AF÷PSG¬`};</script>";

    @Test
    void litLesMatchsSansDoublon() {
        List<FlashscoreEvent> events = FlashscoreParser.parse(PAGE);

        assertThat(events).extracting(FlashscoreEvent::id).containsExactly("vPHYnL97", "Rep0rte1");
        FlashscoreEvent first = events.get(0);
        assertThat(first.homeName()).isEqualTo("Toulouse");
        assertThat(first.awayId()).isEqualTo("CjhkPw0k");
        assertThat(first.round()).isEqualTo("Journée 13");
        // 1796413500 = 2026-12-04 19:45 UTC = 20:45 a Paris.
        assertThat(first.kickoffInParis()).isEqualTo(LocalDateTime.of(2026, 12, 4, 20, 45));
        assertThat(first.postponed()).isFalse();
        assertThat(events.get(1).postponed()).isTrue();
    }

    @Test
    void pageSansDonnees() {
        assertThat(FlashscoreParser.parse("<html>rien</html>")).isEmpty();
    }

    @Test
    void numeroDeJournee() {
        assertThat(FlashscoreParser.roundNumber("Journée 13")).isEqualTo(13);
        assertThat(FlashscoreParser.roundNumber("Journee 2")).isEqualTo(2);
        assertThat(FlashscoreParser.roundNumber("Finale")).isNull();
        assertThat(FlashscoreParser.roundNumber(null)).isNull();
    }
}
